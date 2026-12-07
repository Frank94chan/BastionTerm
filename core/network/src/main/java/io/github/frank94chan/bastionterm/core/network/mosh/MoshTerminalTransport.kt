package io.github.frank94chan.bastionterm.core.network.mosh

import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.HostKeyVerificationRequest
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.TerminalTransportTelemetry
import io.github.frank94chan.bastionterm.core.network.ssh.SshSession
import io.github.frank94chan.bastionterm.core.network.transport.TerminalTransport
import com.jcraft.jsch.ChannelExec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * 纯 Kotlin Mosh SSP 传输引擎：
 * 1. 通过临时 SSH `ChannelExec` 在远端启动 `mosh-server new` 获取 UDP 端口与 AES-128-OCB 密钥；
 * 2. 使用 NIO DatagramChannel 收发加密 State Synchronization Protocol UDP 数据报；
 * 3. 支持 Wi-Fi/蜂窝切换时调用 `onNetworkChanged()` 无缝重建 UDP Socket 漫游重连，零会话中断。
 */
class MoshTerminalTransport(
    private val host: Host,
    private val identity: Identity,
    private val keyPair: KeyPair? = null,
    private val knownHostsFile: File? = null,
    private val strictHostKeyChecking: Boolean = true,
    private val onVerifyHostKey: (suspend (HostKeyVerificationRequest) -> Boolean)? = null
) : TerminalTransport {

    companion object {
        private val MOSH_CONNECT_REGEX = Regex("""MOSH CONNECT\s+(\d{1,5})\s+([A-Za-z0-9+/=]{20,28})""")
        private const val MTU_FRAGMENT_BYTES = 1200
        private const val HEARTBEAT_INTERVAL_MS = 3000L
        private const val RECEIVE_IDLE_SLEEP_MS = 12L
        private const val BOOTSTRAP_TIMEOUT_MS = 15_000L
    }

    override val protocol: ConnectionProtocol = ConnectionProtocol.MOSH
    override val supportsSftp: Boolean = false
    override val supportsPortForwarding: Boolean = false

    private val connectedFlag = AtomicBoolean(false)
    override val isConnected: Boolean
        get() = connectedFlag.get()

    private val _telemetryFlow = MutableStateFlow(
        TerminalTransportTelemetry(
            protocol = ConnectionProtocol.MOSH,
            isCleartext = false,
            detailText = "SSP AES-128-OCB"
        )
    )
    override val telemetryFlow: StateFlow<TerminalTransportTelemetry> = _telemetryFlow.asStateFlow()

    val predictionEngine = MoshPredictionEngine()

    private val sendSequence = AtomicLong(1L)
    private val nextInstructionNum = AtomicLong(1L)
    private val nextFragmentId = AtomicLong(1L)
    @Volatile
    private var lastServerSeqReceived = 0L
    @Volatile
    private var lastRemoteStateNum = 0L
    @Volatile
    private var lastRemoteTimestamp16 = 0xFFFF
    @Volatile
    private var lastServerPacketAtMs = 0L
    @Volatile
    private var lastHeartbeatSentAtMs = 0L
    @Volatile
    private var totalPacketsSent = 0L
    @Volatile
    private var lostOrRetriedPackets = 0L
    @Volatile
    private var roamingCount = 0

    private var remoteAddress: InetSocketAddress? = null
    private var ocbCipher: MoshOcbCipher? = null
    private val replayWindow = MoshReplayWindow()
    private val reassembler = MoshFragmentReassembler()

    private val socketLock = Any()
    @Volatile
    private var channel: DatagramChannel? = null
    private val rebindRequested = AtomicBoolean(false)

    private val unackedUserActions = mutableMapOf<Long, MoshUserAction>()
    private val pendingOutgoingActions = mutableListOf<MoshUserAction>()
    private val sendQueueLock = Any()

    private var transportScope: CoroutineScope? = null
    private var ioLoopJob: Job? = null

    override suspend fun connect(
        termType: String,
        columns: Int,
        rows: Int,
        onOutputBytes: (ByteArray, Int) -> Unit,
        onProgress: ((String) -> Unit)?
    ) {
        if (!host.jumpHostId.isNullOrBlank()) {
            throw UnsupportedOperationException("Mosh 基于端到端 UDP 通信，暂不支持经过 SSH 跳板机转发。")
        }

        val bootstrapStartNs = System.nanoTime()
        val (udpPort, keyBytes, targetIp) = bootstrapViaSsh(
            termType = termType,
            columns = columns,
            rows = rows,
            onProgress = onProgress
        )

        val cipher = MoshOcbCipher(keyBytes)
        java.util.Arrays.fill(keyBytes, 0.toByte())
        ocbCipher = cipher
        replayWindow.reset()

        val resolvedIp = targetIp ?: InetAddress.getByName(host.hostname)
        remoteAddress = InetSocketAddress(resolvedIp, udpPort)
        openAndBindDatagramChannel()
        connectedFlag.set(true)

        val initialRttMs = ((System.nanoTime() - bootstrapStartNs) / 1_000_000L).coerceIn(1L, 5000L)
        _telemetryFlow.value = TerminalTransportTelemetry(
            protocol = ConnectionProtocol.MOSH,
            rttMs = initialRttMs,
            roamingCount = 0,
            isCleartext = false,
            detailText = "UDP :$udpPort · AES-OCB"
        )
        onProgress?.invoke("[✔] Mosh UDP 通道已就绪 (${resolvedIp.hostAddress}:$udpPort)。")

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        transportScope = scope

        // 首次连接同步一次终端窗口尺寸与初始保活心跳
        enqueueAction(MoshUserAction.Resize(columns, rows))
        sendInstructionNow(forceHeartbeat = true)

        ioLoopJob = scope.launch {
            runUdpEventLoop(onOutputBytes)
        }
    }

    private suspend fun bootstrapViaSsh(
        termType: String,
        columns: Int,
        rows: Int,
        onProgress: ((String) -> Unit)?
    ): Triple<Int, ByteArray, InetAddress?> = withContext(Dispatchers.IO) {
        val bootstrapSsh = SshSession(
            host = host,
            identity = identity,
            keyPair = keyPair,
            jumpHostSession = null,
            knownHostsFile = knownHostsFile,
            strictHostKeyChecking = strictHostKeyChecking,
            onVerifyHostKey = onVerifyHostKey
        )
        try {
            onProgress?.invoke("[1/2] 正在通过 SSH 引导启动远端 mosh-server...")
            bootstrapSsh.connect(
                termType = termType,
                columns = columns,
                rows = rows,
                openShell = false,
                onProgress = onProgress
            )
            val sshSess = bootstrapSsh.session
                ?: throw IllegalStateException("SSH 引导会话尚未就绪")
            val remoteInet = runCatching {
                InetAddress.getByName(host.hostname)
            }.getOrNull()

            val rangeArg = host.moshConfig?.udpPortRange?.trim()
                ?.takeIf { it.matches(Regex("""^\d+(:\d+)?$""")) }
                ?.let { " -p $it" }
                ?: ""
            val command = "LC_ALL=en_US.UTF-8 mosh-server new -s -c 256 -l LANG=C.UTF-8$rangeArg"

            val exec = sshSess.openChannel("exec") as ChannelExec
            exec.setCommand(command)
            val stdout = exec.inputStream
            val stderr = exec.extInputStream
            exec.connect(BOOTSTRAP_TIMEOUT_MS.toInt())

            val outBuf = ByteArrayOutputStream()
            val tmp = ByteArray(1024)
            val deadline = System.currentTimeMillis() + BOOTSTRAP_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline && isActive) {
                while (stdout.available() > 0) {
                    val n = stdout.read(tmp)
                    if (n > 0) outBuf.write(tmp, 0, n)
                }
                val currentText = outBuf.toString(Charsets.UTF_8.name())
                val match = MOSH_CONNECT_REGEX.find(currentText)
                if (match != null) {
                    val port = match.groupValues[1].toIntOrNull()
                        ?: throw IllegalStateException("无效的 Mosh UDP 端口")
                    val keyBytes = MoshOcbCipher.decodeBase64Key(match.groupValues[2])
                    try {
                        exec.disconnect()
                    } catch (_: Throwable) {}
                    return@withContext Triple(port, keyBytes, remoteInet)
                }
                if (exec.isClosed && stdout.available() <= 0) {
                    break
                }
                delay(40L)
            }

            val errText = runCatching {
                stderr.readBytes().toString(Charsets.UTF_8)
            }.getOrDefault("")
            val combined = (outBuf.toString(Charsets.UTF_8.name()) + "\n" + errText).trim()
            try {
                exec.disconnect()
            } catch (_: Throwable) {}
            throw IllegalStateException(
                if (combined.contains("not found", ignoreCase = true)) {
                    "远端服务器未安装 mosh-server，请先在服务端执行 apt/dnf install mosh。"
                } else {
                    "未能从服务端获取 MOSH CONNECT 握手参数: ${combined.take(240)}"
                }
            )
        } finally {
            bootstrapSsh.disconnect()
        }
    }

    private fun openAndBindDatagramChannel() {
        val target = remoteAddress ?: return
        synchronized(socketLock) {
            runCatching { channel?.close() }
            val ch = DatagramChannel.open()
            ch.configureBlocking(false)
            ch.connect(target)
            channel = ch
        }
    }

    private suspend fun runUdpEventLoop(onOutputBytes: (ByteArray, Int) -> Unit) {
        val recvBuffer = ByteBuffer.allocate(2048)
        var lastSendTimeMs = System.currentTimeMillis()
        lastServerPacketAtMs = lastSendTimeMs

        while (coroutineContext.isActive && connectedFlag.get()) {
            if (rebindRequested.compareAndSet(true, false)) {
                openAndBindDatagramChannel()
                roamingCount++
                updateTelemetry(detail = "网络漫游切换 #$roamingCount")
                sendInstructionNow(forceHeartbeat = true)
                lastSendTimeMs = System.currentTimeMillis()
            }

            var receivedAny = false
            val activeCh = channel
            if (activeCh != null) {
                while (coroutineContext.isActive && connectedFlag.get()) {
                    recvBuffer.clear()
                    val bytesRead = runCatching { activeCh.read(recvBuffer) }.getOrElse { -1 }
                    if (bytesRead <= 0) break
                    receivedAny = true
                    recvBuffer.flip()
                    val raw = ByteArray(bytesRead)
                    recvBuffer.get(raw)
                    handleIncomingDatagram(raw, onOutputBytes)
                }
            }

            val now = System.currentTimeMillis()
            val hasPending = synchronized(sendQueueLock) { pendingOutgoingActions.isNotEmpty() }
            if (hasPending || (now - lastSendTimeMs >= HEARTBEAT_INTERVAL_MS)) {
                sendInstructionNow(forceHeartbeat = true)
                lastSendTimeMs = now
            }

            if (!receivedAny) {
                delay(RECEIVE_IDLE_SLEEP_MS)
            }
        }
    }

    private fun handleIncomingDatagram(
        raw: ByteArray,
        onOutputBytes: (ByteArray, Int) -> Unit
    ) {
        val cipher = ocbCipher ?: return
        val decoded = runCatching { cipher.decrypt(raw) }.getOrNull() ?: return
        if (decoded.direction != MoshDirection.SERVER_TO_CLIENT) return
        if (!replayWindow.acceptAndMark(decoded.sequence)) return

        val now = System.currentTimeMillis()
        lastServerPacketAtMs = now
        if (decoded.sequence > lastServerSeqReceived) {
            if (lastServerSeqReceived > 0 && decoded.sequence > lastServerSeqReceived + 1) {
                lostOrRetriedPackets += (decoded.sequence - lastServerSeqReceived - 1)
            }
            lastServerSeqReceived = decoded.sequence
        }
        lastRemoteTimestamp16 = decoded.timestamp16

        val now16 = MoshOcbCipher.currentTimestamp16(now)
        val measuredRtt = MoshOcbCipher.computeTimestampDeltaMs(now16, decoded.timestampReply16)
        if (measuredRtt != null) {
            updateTelemetry(rttMs = measuredRtt)
        }

        val fragment = runCatching { MoshProtoCodec.decodeFragment(decoded.fragmentPayload) }.getOrNull()
            ?: return
        val compressed = reassembler.offer(fragment) ?: return
        val instBytes = runCatching { MoshProtoCodec.zlibDecompressBounded(compressed) }.getOrNull()
            ?: return
        val inst = runCatching { MoshProtoCodec.decodeTransportInstruction(instBytes) }.getOrNull()
            ?: return

        if (inst.newNum > lastRemoteStateNum) {
            lastRemoteStateNum = inst.newNum
        }
        if (inst.ackNum > 0L) {
            synchronized(sendQueueLock) {
                val iter = unackedUserActions.keys.iterator()
                while (iter.hasNext()) {
                    if (iter.next() <= inst.ackNum) iter.remove()
                }
            }
        }

        if (inst.diff.isNotEmpty()) {
            val hostActions = runCatching { MoshProtoCodec.decodeHostMessage(inst.diff) }.getOrDefault(emptyList())
            for (action in hostActions) {
                when (action) {
                    is MoshHostAction.HostBytes -> {
                        if (action.bytes.isNotEmpty()) {
                            predictionEngine.onServerOutputReceived()
                            onOutputBytes(action.bytes, action.bytes.size)
                        }
                    }
                    is MoshHostAction.EchoAck -> {
                        predictionEngine.onEchoAck(action.echoAckNum)
                    }
                    is MoshHostAction.Resize -> Unit
                }
            }
        }
    }

    override fun write(data: ByteArray) {
        if (!connectedFlag.get() || data.isEmpty()) return
        val copy = data.copyOf()
        val seq = nextInstructionNum.get()
        predictionEngine.onLocalInput(
            seqNum = seq,
            bytes = copy,
            currentRttMs = _telemetryFlow.value.rttMs,
            enabled = host.moshConfig?.enableLocalEchoPrediction != false
        )
        enqueueAction(MoshUserAction.Keystroke(copy))
        transportScope?.launch {
            sendInstructionNow(forceHeartbeat = false)
        }
    }

    override fun resizePty(columns: Int, rows: Int, widthPx: Int, heightPx: Int) {
        if (!connectedFlag.get()) return
        enqueueAction(MoshUserAction.Resize(columns.coerceAtLeast(10), rows.coerceAtLeast(4)))
        transportScope?.launch {
            sendInstructionNow(forceHeartbeat = false)
        }
    }

    private fun enqueueAction(action: MoshUserAction) {
        synchronized(sendQueueLock) {
            pendingOutgoingActions.add(action)
        }
    }

    private fun sendInstructionNow(forceHeartbeat: Boolean) {
        val cipher = ocbCipher ?: return
        if (channel == null) return

        val actionsToSend: List<MoshUserAction>
        val oldNum: Long
        val newNum: Long
        synchronized(sendQueueLock) {
            if (pendingOutgoingActions.isEmpty() && !forceHeartbeat) return
            if (pendingOutgoingActions.isNotEmpty()) {
                val base = nextInstructionNum.getAndIncrement() - 1L
                oldNum = base
                newNum = base + 1L
                actionsToSend = pendingOutgoingActions.toList()
                pendingOutgoingActions.clear()
                actionsToSend.lastOrNull()?.let { unackedUserActions[newNum] = it }
            } else {
                val cur = nextInstructionNum.get() - 1L
                oldNum = cur
                newNum = cur
                actionsToSend = unackedUserActions.entries.sortedBy { it.key }.map { it.value }
            }
        }

        val payloadBytes = if (actionsToSend.isEmpty()) ByteArray(0) else MoshProtoCodec.encodeUserMessage(actionsToSend)
        val instruction = MoshTransportInstruction(
            protocolVersion = MoshProtoCodec.PROTOCOL_VERSION,
            oldNum = oldNum,
            newNum = newNum,
            ackNum = lastRemoteStateNum,
            throwawayNum = lastRemoteStateNum,
            diff = payloadBytes
        )
        val compressed = MoshProtoCodec.zlibCompress(MoshProtoCodec.encodeTransportInstruction(instruction))
        val fragId = nextFragmentId.getAndIncrement()
        val now16 = MoshOcbCipher.currentTimestamp16()
        val tsReply = lastRemoteTimestamp16

        var offset = 0
        var fragIdx = 0
        do {
            val chunkLen = (compressed.size - offset).coerceAtMost(MTU_FRAGMENT_BYTES)
            val end = offset + chunkLen
            val isFinal = end >= compressed.size
            val chunk = compressed.copyOfRange(offset, end)
            val encodedFrag = MoshProtoCodec.encodeFragment(
                MoshFragment(
                    instructionId = fragId,
                    fragmentNum = fragIdx,
                    isFinal = isFinal,
                    payload = chunk
                )
            )
            val seq = sendSequence.getAndIncrement()
            val packet = cipher.encrypt(
                direction = MoshDirection.CLIENT_TO_SERVER,
                sequence = seq,
                timestamp16 = now16,
                timestampReply16 = tsReply,
                fragmentPayload = encodedFrag
            )
            synchronized(socketLock) {
                val activeCh = channel
                if (activeCh != null) {
                    runCatching {
                        activeCh.write(ByteBuffer.wrap(packet))
                        totalPacketsSent++
                        lastHeartbeatSentAtMs = System.currentTimeMillis()
                    }.onFailure {
                        lostOrRetriedPackets++
                        rebindRequested.set(true)
                    }
                }
            }
            offset = end
            fragIdx++
        } while (offset < compressed.size)
    }

    override suspend fun probeRttMs(): Long? = _telemetryFlow.value.rttMs

    override suspend fun sendKeepAlive(): Boolean = withContext(Dispatchers.IO) {
        if (!connectedFlag.get()) return@withContext false
        val now = System.currentTimeMillis()
        if (now - lastHeartbeatSentAtMs >= HEARTBEAT_INTERVAL_MS) {
            sendInstructionNow(forceHeartbeat = true)
        }
        true
    }

    override fun onNetworkChanged() {
        if (!connectedFlag.get()) return
        rebindRequested.set(true)
    }

    private fun updateTelemetry(rttMs: Long? = _telemetryFlow.value.rttMs, detail: String? = null) {
        val total = totalPacketsSent.coerceAtLeast(1L)
        val lossPct = ((lostOrRetriedPackets.toFloat() / total.toFloat()) * 100f).coerceIn(0f, 100f)
        _telemetryFlow.value = _telemetryFlow.value.copy(
            rttMs = rttMs,
            packetLossPercent = if (lostOrRetriedPackets > 0L) lossPct else 0f,
            roamingCount = roamingCount,
            detailText = detail ?: _telemetryFlow.value.detailText
        )
    }

    override fun disconnect() {
        connectedFlag.set(false)
        predictionEngine.clear()
        ioLoopJob?.cancel()
        transportScope?.cancel()
        transportScope = null
        synchronized(socketLock) {
            runCatching { channel?.close() }
            channel = null
        }
        ocbCipher?.clearKey()
        ocbCipher = null
    }
}
