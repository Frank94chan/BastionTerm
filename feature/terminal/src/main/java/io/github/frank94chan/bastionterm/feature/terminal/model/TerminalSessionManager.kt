package io.github.frank94chan.bastionterm.feature.terminal.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.frank94chan.bastionterm.core.domain.repository.SerialPortGateway
import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.TerminalScrollbackDefaults
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.TerminalTransportTelemetry
import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor
import io.github.frank94chan.bastionterm.core.network.local.LocalShellTerminalTransport
import io.github.frank94chan.bastionterm.core.network.mosh.MoshTerminalTransport
import io.github.frank94chan.bastionterm.core.network.serial.CloseableSerialPort
import io.github.frank94chan.bastionterm.core.network.serial.SerialTerminalTransport
import io.github.frank94chan.bastionterm.core.network.ssh.HostKeyVerificationRequest
import io.github.frank94chan.bastionterm.core.network.ssh.KeepAliveAntiIdlePolicy
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import io.github.frank94chan.bastionterm.core.network.ssh.SshSession
import io.github.frank94chan.bastionterm.core.network.telnet.TelnetTerminalTransport
import io.github.frank94chan.bastionterm.core.network.transport.SshTerminalTransport
import io.github.frank94chan.bastionterm.core.network.transport.TerminalTransport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * 全局多会话 Tab 标签页生命周期与多协议传输管理器：
 * - 支持 SSH2（多跳 ProxyJump / SFTP / PortForward）、MOSH（Pure-Kotlin SSP + UDP 漫游）、
 *   TELNET（RFC IAC/NAWS/TLS）、SERIAL（USB OTG 串口）与 LOCAL_SHELL（Android 沙盒终端）；
 * - 严密清理连接、脚本、端口转发、SFTP 与遥测探针协程；
 * - 支持网络切换通知活跃 Mosh 会话无缝重绑定 UDP Socket。
 */
class TerminalSessionManager(
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    var snippetResolver: (suspend (snippetId: String) -> List<String>?)? = null,
    var portForwardRulesResolver: (suspend (hostId: String) -> List<PortForwardRule>)? = null,
    var knownHostsFile: File? = null,
    var strictHostKeyChecking: Boolean = true,
    var onVerifyHostKey: (suspend (HostKeyVerificationRequest) -> Boolean)? = null,
    var serialPortGateway: SerialPortGateway? = null,
    var localShellWorkingDir: File? = null,
    var rttHudEnabledProvider: (() -> Boolean)? = null,
    var onSelectSerialDevice: (suspend (List<UsbSerialDeviceDescriptor>) -> UsbSerialDeviceDescriptor?)? = null,
    var appSettingsProvider: (() -> AppSettings)? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        private const val RTT_PROBE_INTERVAL_MS = 5000L
        internal const val ACTIVE_TRAFFIC_PROBE_SKIP_MS = 8_000L
        private const val KEEPALIVE_TIMEOUT_GRACE_MS = 5_000L
        private const val MIN_SERVICE_PULSE_SECONDS = 5L
        private const val MAX_SERVICE_PULSE_SECONDS = 25L

        internal fun shouldSkipActiveTrafficProbe(
            nowMs: Long,
            lastInboundMs: Long,
            lastOutboundMs: Long,
            skipWindowMs: Long = ACTIVE_TRAFFIC_PROBE_SKIP_MS
        ): Boolean {
            val latestTrafficMs = maxOf(lastInboundMs, lastOutboundMs)
            return latestTrafficMs > 0L && (nowMs - latestTrafficMs) in 0L until skipWindowMs
        }

        internal fun monotonicNowMs(): Long = try {
            android.os.SystemClock.elapsedRealtime()
        } catch (_: Throwable) {
            System.nanoTime() / 1_000_000L
        }

        @Volatile
        private var instance: TerminalSessionManager? = null

        fun activeInstanceOrNull(): TerminalSessionManager? = instance

        fun getInstance(
            scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            snippetResolver: ((suspend (snippetId: String) -> List<String>?)?) = null,
            portForwardRulesResolver: ((suspend (hostId: String) -> List<PortForwardRule>)?) = null,
            knownHostsFile: File? = null,
            strictHostKeyChecking: Boolean? = null,
            onVerifyHostKey: ((suspend (HostKeyVerificationRequest) -> Boolean)?) = null,
            serialPortGateway: SerialPortGateway? = null,
            localShellWorkingDir: File? = null,
            rttHudEnabledProvider: (() -> Boolean)? = null,
            onSelectSerialDevice: ((suspend (List<UsbSerialDeviceDescriptor>) -> UsbSerialDeviceDescriptor?)?) = null,
            appSettingsProvider: (() -> AppSettings)? = null
        ): TerminalSessionManager {
            return instance ?: synchronized(this) {
                instance ?: TerminalSessionManager(
                    scope = scope,
                    snippetResolver = snippetResolver,
                    portForwardRulesResolver = portForwardRulesResolver,
                    knownHostsFile = knownHostsFile,
                    strictHostKeyChecking = strictHostKeyChecking ?: true,
                    onVerifyHostKey = onVerifyHostKey,
                    serialPortGateway = serialPortGateway,
                    localShellWorkingDir = localShellWorkingDir,
                    rttHudEnabledProvider = rttHudEnabledProvider,
                    onSelectSerialDevice = onSelectSerialDevice,
                    appSettingsProvider = appSettingsProvider
                ).also { instance = it }
            }.apply {
                snippetResolver?.let { this.snippetResolver = it }
                portForwardRulesResolver?.let { this.portForwardRulesResolver = it }
                knownHostsFile?.let { this.knownHostsFile = it }
                strictHostKeyChecking?.let { this.strictHostKeyChecking = it }
                onVerifyHostKey?.let { this.onVerifyHostKey = it }
                serialPortGateway?.let { this.serialPortGateway = it }
                localShellWorkingDir?.let { this.localShellWorkingDir = it }
                rttHudEnabledProvider?.let { this.rttHudEnabledProvider = it }
                onSelectSerialDevice?.let { this.onSelectSerialDevice = it }
                appSettingsProvider?.let { this.appSettingsProvider = it }
            }
        }
    }

    val sessions = mutableStateListOf<TerminalSession>()
    var activeSessionId by mutableStateOf<String?>(null)

    val activeSession: TerminalSession?
        get() = sessions.find { it.id == activeSessionId } ?: sessions.firstOrNull()

    var onSessionsChanged: ((sessions: List<TerminalSession>) -> Unit)? = null

    private fun isKeepAliveEligibleProtocol(protocol: ConnectionProtocol): Boolean {
        return protocol == ConnectionProtocol.SSH2 ||
            protocol == ConnectionProtocol.TELNET ||
            protocol == ConnectionProtocol.MOSH
    }

    private fun probeAndRecoverSessionAsync(session: TerminalSession, transport: TerminalTransport) {
        if (!session.keepAliveProbeInFlight.compareAndSet(false, true)) {
            return
        }
        scope.launch(ioDispatcher) {
            try {
                maybeDispatchAntiIdle(session, transport)
                val timeoutMs = session.host.keepAliveIntervalSeconds.coerceIn(5, 60) * 1000L + KEEPALIVE_TIMEOUT_GRACE_MS
                val alive = withTimeoutOrNull(timeoutMs) {
                    runCatching { transport.sendKeepAlive() }.getOrDefault(false)
                } ?: false
                if (!alive && !session.userDisconnected) {
                    // Explicitly tear down dead/half-open socket so read loop wakes up for recovery.
                    runCatching { transport.disconnect() }
                }
            } finally {
                session.keepAliveProbeInFlight.set(false)
            }
        }
    }

    fun notifyNetworkChanged(networkAvailable: Boolean = true) {
        val snapshot = runCatching { sessions.toList() }.getOrDefault(emptyList())
        snapshot.forEach { session ->
            runCatching { session.transport?.onNetworkChanged() }
        }
        if (networkAvailable) {
            snapshot.forEach { session ->
                val transport = session.transport ?: return@forEach
                if ((session.host.protocol == ConnectionProtocol.SSH2 || session.host.protocol == ConnectionProtocol.TELNET) &&
                    session.connectionState is SshConnectionState.Connected &&
                    !session.userDisconnected
                ) {
                    probeAndRecoverSessionAsync(session, transport)
                }
            }
        }
    }

    /**
     * 前台保活服务 (TerminalSessionService) 在 WakeLock 保护下周期触发的并发保活脉冲：
     * - 为每个活跃 Tab（含非前台后台 Tab）独立协程并发探活，避免单个死链阻塞其余 Tab；
     * - 覆盖 SSH2、Telnet 与 Mosh（UDP NAT 保活），并按需触发 VTY 防空闲写入。
     */
    fun performBackgroundKeepAliveTick() {
        val snapshot = runCatching { sessions.toList() }.getOrDefault(emptyList())
        if (snapshot.isEmpty()) return
        val nowMs = monotonicNowMs()
        snapshot.forEach { session ->
            if (!isKeepAliveEligibleProtocol(session.host.protocol)) return@forEach
            val transport = session.transport ?: return@forEach
            if (session.connectionState !is SshConnectionState.Connected || session.userDisconnected) {
                return@forEach
            }
            if (shouldSkipActiveTrafficProbe(
                    nowMs = nowMs,
                    lastInboundMs = session.lastInboundOutputElapsedMs,
                    lastOutboundMs = transport.lastOutboundActivityElapsedMs()
                )
            ) {
                maybeDispatchAntiIdle(session, transport, nowMs)
                return@forEach
            }
            probeAndRecoverSessionAsync(session, transport)
        }
    }

    /**
     * 计算所有活跃会话中最紧凑的保活脉冲周期（秒），供前台服务动态调整唤醒节拍。
     */
    fun recommendedKeepAlivePulseIntervalSeconds(): Long {
        val snapshot = runCatching { sessions.toList() }.getOrDefault(emptyList())
        val settings = appSettingsProvider?.invoke() ?: AppSettings()
        val minSeconds = snapshot
            .filter { it.isLiveConnection }
            .mapNotNull { session ->
                when (session.host.protocol) {
                    ConnectionProtocol.SSH2, ConnectionProtocol.TELNET -> {
                        val keepAliveSec = session.host.keepAliveIntervalSeconds.coerceIn(5, 60).toLong()
                        val antiIdleCfg = KeepAliveAntiIdlePolicy.resolveEffectiveConfig(session.host, settings)
                        if (antiIdleCfg.mode != AntiIdleMode.PROTOCOL_ONLY) {
                            minOf(keepAliveSec, antiIdleCfg.intervalSeconds.toLong())
                        } else {
                            keepAliveSec
                        }
                    }
                    ConnectionProtocol.MOSH -> 15L
                    else -> null
                }
            }
            .minOrNull()
            ?: settings.defaultKeepAliveSeconds.toLong()
        return minSeconds.coerceIn(MIN_SERVICE_PULSE_SECONDS, MAX_SERVICE_PULSE_SECONDS)
    }

    data class SessionOpenSpec(
        val host: Host,
        val identity: Identity,
        val keyPair: KeyPair? = null,
        val jumpHostConfig: JumpHostConfig? = null,
        val autoStartForwards: List<PortForwardRule> = emptyList(),
        val initialCols: Int = 80,
        val initialRows: Int = 24
    )

    fun openSession(
        host: Host,
        identity: Identity,
        keyPair: KeyPair? = null,
        jumpHostConfig: JumpHostConfig? = null,
        autoStartForwards: List<PortForwardRule> = emptyList(),
        initialCols: Int = 80,
        initialRows: Int = 24,
        onSessionOutput: ((TerminalSession) -> Unit)? = null
    ): TerminalSession {
        return openSessions(
            specs = listOf(
                SessionOpenSpec(
                    host = host,
                    identity = identity,
                    keyPair = keyPair,
                    jumpHostConfig = jumpHostConfig,
                    autoStartForwards = autoStartForwards,
                    initialCols = initialCols,
                    initialRows = initialRows
                )
            ),
            onSessionOutput = onSessionOutput
        ).first()
    }

    /**
     * Opens one or more terminal sessions in order, focuses the first created session,
     * and initiates all underlying transport connections concurrently.
     */
    private fun configuredMaxScrollbackLines(): Int {
        val raw = appSettingsProvider?.invoke()?.terminalMaxScrollbackLines
            ?: TerminalScrollbackDefaults.DEFAULT_LINES
        return TerminalScrollbackDefaults.sanitize(raw)
    }

    fun openSessions(
        specs: List<SessionOpenSpec>,
        onSessionOutput: ((TerminalSession) -> Unit)? = null
    ): List<TerminalSession> {
        if (specs.isEmpty()) return emptyList()
        val scrollbackLimit = configuredMaxScrollbackLines()
        val created = specs.map { spec ->
            TerminalSession(
                host = spec.host,
                identity = spec.identity,
                keyPair = spec.keyPair,
                jumpHostConfig = spec.jumpHostConfig,
                autoStartForwards = spec.autoStartForwards,
                initialCols = spec.initialCols,
                initialRows = spec.initialRows,
                maxScrollbackLines = scrollbackLimit
            )
        }
        sessions.addAll(created)
        activeSessionId = created.first().id
        created.forEach { session ->
            connectSession(session, onSessionOutput)
        }
        return created
    }

    private fun buildJumpSessionChain(cfg: JumpHostConfig?): SshSession? {
        if (cfg == null) return null
        val upstream = buildJumpSessionChain(cfg.nextHop)
        return SshSession(
            host = cfg.host,
            identity = cfg.identity,
            keyPair = cfg.keyPair,
            jumpHostSession = upstream,
            knownHostsFile = knownHostsFile,
            strictHostKeyChecking = strictHostKeyChecking,
            onVerifyHostKey = onVerifyHostKey,
            monotonicClockMs = { monotonicNowMs() }
        )
    }

    private fun cancelAuxJobsAndClean(session: TerminalSession) {
        session.scriptJob?.cancel()
        session.forwardAutoStartJob?.cancel()
        session.tunnelObserverJob?.cancel()
        session.telemetryJob?.cancel()
        session.rttProbeJob?.cancel()
        session.updateTunnelStates(emptyMap())
        session.moshPredictedEcho = ""
        session.cancelAllSftpTransfersAndClose()
    }

    private sealed interface AttemptOutcome {
        object CleanExit : AttemptOutcome
        data class UnexpectedDrop(val reason: String, val error: Throwable? = null) : AttemptOutcome
        data class ConnectFailure(val error: Throwable) : AttemptOutcome
    }

    fun connectSession(
        session: TerminalSession,
        onSessionOutput: ((TerminalSession) -> Unit)? = null
    ) {
        session.userDisconnected = false
        session.wasConnectedOnce = false
        session.autoReconnectJob?.cancel()
        session.readJob?.cancel()
        cancelAuxJobsAndClean(session)
        session.telemetry = TerminalTransportTelemetry(protocol = session.host.protocol)
        session.isRestoredSnapshot = false
        session.hasUnreadOutput = false
        session.hasPendingBell = false
        if (session.parser.onBell == null) {
            session.parser.onBell = {
                if (session.id != activeSessionId) {
                    session.hasPendingBell = true
                }
            }
        }

        session.readJob = scope.launch {
            val outcome = executeConnectionCycle(
                session = session,
                clearBuffer = true,
                statusMessage = "正在建立 ${session.host.protocol.name} 会话 (${session.host.label})...",
                onSessionOutput = onSessionOutput
            )
            handleConnectionCycleOutcome(session, outcome, onSessionOutput)
        }
    }

    private suspend fun handleConnectionCycleOutcome(
        session: TerminalSession,
        initialOutcome: AttemptOutcome,
        onSessionOutput: ((TerminalSession) -> Unit)?
    ) {
        if (initialOutcome is AttemptOutcome.CleanExit) return

        val settings = appSettingsProvider?.invoke() ?: AppSettings()
        val firstError = when (initialOutcome) {
            is AttemptOutcome.UnexpectedDrop -> initialOutcome.error
            is AttemptOutcome.ConnectFailure -> initialOutcome.error
            AttemptOutcome.CleanExit -> null
        }

        val canRetry = KeepAliveAntiIdlePolicy.shouldAttemptAutoReconnect(
            protocol = session.host.protocol,
            autoReconnectEnabled = settings.autoReconnectOnNetworkDrop,
            wasConnectedOnce = session.wasConnectedOnce,
            userDisconnected = session.userDisconnected,
            failure = firstError
        )
        if (!canRetry) {
            finalizeFailureOrDisconnect(session, initialOutcome, onSessionOutput)
            return
        }

        val maxAttempts = settings.autoReconnectMaxAttempts.coerceIn(1, 10)
        var attempt = 1
        var latestOutcome: AttemptOutcome = initialOutcome
        while (attempt <= maxAttempts && !session.userDisconnected) {
            val backoffMs = KeepAliveAntiIdlePolicy.computeReconnectBackoffMs(attempt)
            session.connectionState = SshConnectionState.Connecting(
                "网络波动，第 $attempt/$maxAttempts 次静默重连..."
            )
            onSessionsChanged?.invoke(sessions.toList())
            session.parser.feed(
                "\r\n\u001B[33m[连接保活自愈] 检测到连接中断，将在 ${backoffMs / 1000} 秒后尝试第 $attempt/$maxAttempts 次自动重连...\u001B[0m\r\n"
            )
            session.onOutputReceived?.invoke()
            onSessionOutput?.invoke(session)

            delay(backoffMs)
            if (session.userDisconnected) return

            val outcome = executeConnectionCycle(
                session = session,
                clearBuffer = false,
                statusMessage = "正在第 $attempt/$maxAttempts 次重连 (${session.host.label})...",
                onSessionOutput = onSessionOutput
            )
            when (outcome) {
                AttemptOutcome.CleanExit -> return
                is AttemptOutcome.UnexpectedDrop -> {
                    latestOutcome = outcome
                    if (session.userDisconnected) return
                    val currentSettings = appSettingsProvider?.invoke() ?: settings
                    if (!currentSettings.autoReconnectOnNetworkDrop) {
                        finalizeFailureOrDisconnect(session, outcome, onSessionOutput)
                        return
                    }
                    // If the session had re-entered Connected before dropping again, reset attempt counter.
                    attempt = if (outcome.error == null) 1 else attempt + 1
                }
                is AttemptOutcome.ConnectFailure -> {
                    latestOutcome = outcome
                    if (session.userDisconnected) return
                    if (KeepAliveAntiIdlePolicy.isNonRetryableFailure(outcome.error)) {
                        finalizeFailureOrDisconnect(session, outcome, onSessionOutput)
                        return
                    }
                    attempt++
                }
            }
        }

        if (!session.userDisconnected) {
            finalizeFailureOrDisconnect(session, latestOutcome, onSessionOutput)
        }
    }

    private fun finalizeFailureOrDisconnect(
        session: TerminalSession,
        outcome: AttemptOutcome,
        onSessionOutput: ((TerminalSession) -> Unit)?
    ) {
        when (outcome) {
            AttemptOutcome.CleanExit -> Unit
            is AttemptOutcome.UnexpectedDrop -> {
                session.connectionState = SshConnectionState.Disconnected(outcome.reason)
                onSessionsChanged?.invoke(sessions.toList())
                session.parser.feed("\r\n\u001B[33m[连接中断] ${outcome.reason}。\u001B[0m\r\n")
                session.onOutputReceived?.invoke()
                onSessionOutput?.invoke(session)
            }
            is AttemptOutcome.ConnectFailure -> {
                val e = outcome.error
                session.connectionState = SshConnectionState.Error(e)
                onSessionsChanged?.invoke(sessions.toList())
                val errMsg = "\r\n\u001B[1;31m[连接失败 / 中断] ${e.localizedMessage ?: e.message ?: "连接超时或设备不可达"}\u001B[0m\r\n" +
                    "\u001B[90m提示: 请检查主机地址、端口/硬件权限或认证凭据后重试。\u001B[0m\r\n"
                session.parser.feed(errMsg)
                session.onOutputReceived?.invoke()
                onSessionOutput?.invoke(session)
            }
        }
    }

    private suspend fun executeConnectionCycle(
        session: TerminalSession,
        clearBuffer: Boolean,
        statusMessage: String,
        onSessionOutput: ((TerminalSession) -> Unit)?
    ): AttemptOutcome {
        session.connectionState = SshConnectionState.Connecting(statusMessage)
        onSessionsChanged?.invoke(sessions.toList())
        if (clearBuffer) {
            session.buffer.clearScreen()
            session.parser.feed("\u001B[1;34m=== BastionTerm 工作站会话初始化 [${session.host.protocol.name}] ===\u001B[0m\r\n")
            session.parser.feed("目标节点: ${session.host.label} (${session.displaySubtitle})\r\n")
            session.parser.feed("----------------------------------------\r\n")
            session.onOutputReceived?.invoke()
            onSessionOutput?.invoke(session)
        }

        var activeTransport: TerminalTransport? = null
        return try {
            val createdTransport = createTransportForSession(session)
            activeTransport = createdTransport
            session.transport = createdTransport

            session.telemetryJob = scope.launch {
                createdTransport.telemetryFlow.collect { tel ->
                    session.telemetry = tel
                }
            }

            if (createdTransport is MoshTerminalTransport) {
                scope.launch {
                    createdTransport.predictionEngine.predictedText.collect { pred ->
                        session.moshPredictedEcho = pred
                        session.onOutputReceived?.invoke()
                    }
                }
            }

            val streamClosedDeferred = CompletableDeferred<Boolean>()
            val serialDisconnectSignal = if (createdTransport is SerialTerminalTransport) {
                CompletableDeferred<Boolean>().also { def ->
                    createdTransport.setOnIoError { _ ->
                        if (!def.isCompleted) def.complete(true)
                    }
                }
            } else null

            createdTransport.connect(
                termType = "xterm-256color",
                columns = session.currentCols,
                rows = session.currentRows,
                onOutputBytes = { bytes, len ->
                    session.parser.feed(bytes, len)
                    session.onOutputReceived?.invoke()
                    onSessionOutput?.invoke(session)
                },
                onProgress = { step ->
                    session.parser.feed("\u001B[36m$step\u001B[0m\r\n")
                    session.onOutputReceived?.invoke()
                    onSessionOutput?.invoke(session)
                }
            )

            session.wasConnectedOnce = true
            session.connectionState = SshConnectionState.Connected(session.host)
            val connectedAtNs = System.nanoTime()
            fun traceLogon(event: String) {
                val elapsedMs = (System.nanoTime() - connectedAtNs) / 1_000_000L
                runCatching {
                    android.util.Log.d(
                        "LogonScriptTrace",
                        "[session=${session.id.take(8)} +${elapsedMs}ms] $event"
                    )
                }
            }
            if (createdTransport is SshTerminalTransport) {
                createdTransport.sshSession.writeTraceLogger = { msg -> traceLogon("ssh:$msg") }
            }
            traceLogon("connected protocol=${session.host.protocol.name}")

            onSessionsChanged?.invoke(sessions.toList())
            session.parser.feed("\u001B[32m[✔] 会话连接就绪，已挂载交互终端。\u001B[0m\r\n\r\n")
            session.onOutputReceived?.invoke()
            onSessionOutput?.invoke(session)

            if (createdTransport is SshTerminalTransport) {
                mountSshPortForwards(session, createdTransport, onSessionOutput)
            }

            mountLogonScript(session, createdTransport, ::traceLogon)
            mountKeepAliveAndProbeLoop(session, createdTransport)

            var firstRemoteOutputLogged = false
            fun handleRemoteBytes(bytes: ByteArray, len: Int) {
                if (!firstRemoteOutputLogged && len > 0) {
                    firstRemoteOutputLogged = true
                    traceLogon("first_remote_output bytes=$len")
                }
                if (len > 0) {
                    session.lastInboundOutputElapsedMs = monotonicNowMs()
                }
                session.parser.feed(bytes, len)
                if (len > 0 && session.id != activeSessionId && !session.hasUnreadOutput) {
                    session.hasUnreadOutput = true
                }
                session.onOutputReceived?.invoke()
                onSessionOutput?.invoke(session)
            }

            val streamErrored = when (createdTransport) {
                is SshTerminalTransport -> createdTransport.runReadLoop { bytes, len ->
                    handleRemoteBytes(bytes, len)
                }
                is TelnetTerminalTransport -> createdTransport.runReadLoop { bytes, len ->
                    handleRemoteBytes(bytes, len)
                }
                is LocalShellTerminalTransport -> createdTransport.runReadLoop { bytes, len ->
                    handleRemoteBytes(bytes, len)
                }
                is SerialTerminalTransport -> serialDisconnectSignal?.await() ?: false
                is MoshTerminalTransport -> {
                    try {
                        while (!session.userDisconnected && createdTransport.isConnected) {
                            delay(250L)
                        }
                        false
                    } catch (_: Throwable) {
                        streamClosedDeferred.complete(false)
                        false
                    }
                }
                else -> false
            }

            val exitStatus = if (createdTransport is SshTerminalTransport) {
                createdTransport.lastExitStatus()
            } else {
                0
            }
            cancelAuxJobsAndClean(session)
            runCatching { createdTransport.disconnect() }

            if (session.userDisconnected || session.connectionState !is SshConnectionState.Connected) {
                AttemptOutcome.CleanExit
            } else {
                val unexpected = streamErrored || (createdTransport is SshTerminalTransport && exitStatus < 0)
                if (unexpected) {
                    AttemptOutcome.UnexpectedDrop(
                        reason = if (streamErrored) "底层连接或硬件通道中断" else "SSH 会话意外断开 (无退出码)",
                        error = null
                    )
                } else {
                    session.connectionState = SshConnectionState.Disconnected("会话已结束")
                    onSessionsChanged?.invoke(sessions.toList())
                    session.parser.feed("\r\n\u001B[33m[会话已结束] 连接已关闭。\u001B[0m\r\n")
                    session.onOutputReceived?.invoke()
                    onSessionOutput?.invoke(session)
                    AttemptOutcome.CleanExit
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            cancelAuxJobsAndClean(session)
            runCatching { activeTransport?.disconnect() }
            AttemptOutcome.CleanExit
        } catch (e: Exception) {
            cancelAuxJobsAndClean(session)
            runCatching { activeTransport?.disconnect() }
            session.transport = null
            AttemptOutcome.ConnectFailure(e)
        }
    }

    private fun createTransportForSession(session: TerminalSession): TerminalTransport {
        return when (session.host.protocol) {
            ConnectionProtocol.SSH2 -> {
                val jumpChain = buildJumpSessionChain(session.jumpHostConfig)
                val ssh = SshSession(
                    host = session.host,
                    identity = session.identity,
                    keyPair = session.keyPair,
                    jumpHostSession = jumpChain,
                    knownHostsFile = knownHostsFile,
                    strictHostKeyChecking = strictHostKeyChecking,
                    onVerifyHostKey = onVerifyHostKey,
                    monotonicClockMs = { monotonicNowMs() }
                )
                SshTerminalTransport(ssh)
            }
            ConnectionProtocol.MOSH -> {
                if (session.jumpHostConfig != null || !session.host.jumpHostId.isNullOrBlank()) {
                    throw UnsupportedOperationException("Mosh 基于端到端 UDP 通信，暂不支持经过 SSH 跳板机转发。")
                }
                MoshTerminalTransport(
                    host = session.host,
                    identity = session.identity,
                    keyPair = session.keyPair,
                    knownHostsFile = knownHostsFile,
                    strictHostKeyChecking = strictHostKeyChecking,
                    onVerifyHostKey = onVerifyHostKey
                )
            }
            ConnectionProtocol.TELNET -> {
                TelnetTerminalTransport(host = session.host)
            }
            ConnectionProtocol.LOCAL_SHELL -> {
                LocalShellTerminalTransport(workingDir = localShellWorkingDir)
            }
            ConnectionProtocol.SERIAL -> {
                val gateway = serialPortGateway
                    ?: throw IllegalStateException("未初始化 USB 串口驱动网关")
                val cfg: SerialConfig = session.host.serialConfig ?: SerialConfig()
                SerialTerminalTransport(host = session.host, config = cfg) { onBytes, onErr ->
                    val devices = gateway.refreshDevices()
                    if (devices.isEmpty()) {
                        throw IllegalStateException("未检测到已插入的 USB 串口设备，请插入 OTG 转接线后重试")
                    }
                    val target = matchPreferredSerialDevice(devices, cfg)
                        ?: if (devices.size == 1 && cfg.preferredVendorId == null) {
                            devices.first()
                        } else {
                            onSelectSerialDevice?.invoke(devices)
                                ?: throw IllegalStateException("已取消 USB 串口设备选择")
                        }
                    val handle = gateway.openConnection(
                        descriptor = target,
                        config = cfg,
                        onBytesReceived = onBytes,
                        onIoError = onErr
                    )
                    object : CloseableSerialPort {
                        override fun write(data: ByteArray) = handle.write(data)
                        override fun setDtrRts(dtr: Boolean, rts: Boolean) = handle.setDtrRts(dtr, rts)
                        override fun close() = handle.close()
                    }
                }
            }
        }
    }

    private fun matchPreferredSerialDevice(
        devices: List<UsbSerialDeviceDescriptor>,
        cfg: SerialConfig
    ): UsbSerialDeviceDescriptor? {
        val vid = cfg.preferredVendorId ?: return null
        val pid = cfg.preferredProductId
        val serial = cfg.preferredSerialNumber
        return devices.firstOrNull { d ->
            d.vendorId == vid &&
                (pid == null || d.productId == pid) &&
                (serial.isNullOrBlank() || d.serialNumber == serial)
        }
    }

    private fun mountSshPortForwards(
        session: TerminalSession,
        sshTransport: SshTerminalTransport,
        onSessionOutput: ((TerminalSession) -> Unit)?
    ) {
        val forwardController = sshTransport.getOrCreatePortForwardingController() ?: return
        session.tunnelObserverJob?.cancel()
        session.tunnelObserverJob = scope.launch {
            forwardController.tunnelStatesFlow.collect { map ->
                session.updateTunnelStates(map)
            }
        }
        session.forwardAutoStartJob = scope.launch(Dispatchers.IO) {
            val resolvedAutoRules = runCatching {
                portForwardRulesResolver?.invoke(session.host.id)?.filter { it.autoStart }
            }.getOrNull() ?: session.autoStartForwards.filter { it.autoStart }

            for (rule in resolvedAutoRules) {
                if (!isActive || !sshTransport.isConnected) break
                runCatching {
                    val assignedPort = forwardController.startForward(rule)
                    val displayPort = if (assignedPort > 0) assignedPort else rule.bindPort
                    session.parser.feed("\u001B[36m[端口转发] 已激活 ${rule.name} (:${displayPort})\u001B[0m\r\n")
                }.onFailure { err ->
                    session.parser.feed("\u001B[33m[端口转发失败] ${rule.name}: ${err.localizedMessage ?: err.message ?: "端口绑定异常"}\u001B[0m\r\n")
                }
                session.onOutputReceived?.invoke()
                onSessionOutput?.invoke(session)
            }
        }
    }

    private fun mountLogonScript(
        session: TerminalSession,
        transport: TerminalTransport,
        trace: (String) -> Unit = {}
    ) {
        session.scriptJob = scope.launch(Dispatchers.IO) {
            trace("mount_logon_enter snippetId=${session.host.snippetId} inlineLines=${session.host.autoRunCommands.size}")
            val targetSnippetId = session.host.snippetId
            val commandsToRun: List<String> = if (!targetSnippetId.isNullOrBlank()) {
                val resolved = snippetResolver?.invoke(targetSnippetId)
                trace("snippet_resolved found=${resolved != null} lines=${resolved?.size ?: 0}")
                if (!resolved.isNullOrEmpty()) resolved else session.host.autoRunCommands
            } else {
                session.host.autoRunCommands
            }
            if (commandsToRun.isNotEmpty()) {
                var sendIndex = 0
                trace("executeScript_start totalLines=${commandsToRun.size}")
                io.github.frank94chan.bastionterm.core.terminal.LogonScriptExecutor.executeScript(
                    lines = commandsToRun,
                    initialDelayMs = 800L,
                    onSend = { data ->
                        val idx = sendIndex++
                        trace("script_onSend idx=$idx bytes=${data.toByteArray(Charsets.UTF_8).size} connected=${transport.isConnected}")
                        transport.write(data)
                    },
                    isSessionConnected = { transport.isConnected }
                )
                trace("executeScript_done sentChunks=$sendIndex")
            } else {
                trace("mount_logon_skip empty")
            }
        }
    }

    private fun mountKeepAliveAndProbeLoop(session: TerminalSession, transport: TerminalTransport) {
        if (transport is MoshTerminalTransport ||
            transport is SerialTerminalTransport ||
            transport is LocalShellTerminalTransport
        ) {
            return
        }
        val keepAlivePeriodMs = session.host.keepAliveIntervalSeconds.coerceIn(5, 60) * 1000L
        session.rttProbeJob = scope.launch(Dispatchers.IO) {
            var lastProtocolProbeMs = monotonicNowMs()
            while (isActive && transport.isConnected) {
                delay(RTT_PROBE_INTERVAL_MS)
                if (!transport.isConnected) break
                val nowMs = monotonicNowMs()
                maybeDispatchAntiIdle(session, transport, nowMs)
                val hasRecentTraffic = shouldSkipActiveTrafficProbe(
                    nowMs = nowMs,
                    lastInboundMs = session.lastInboundOutputElapsedMs,
                    lastOutboundMs = transport.lastOutboundActivityElapsedMs()
                )
                val hudEnabled = rttHudEnabledProvider?.invoke() ?: true
                if (hudEnabled && !hasRecentTraffic) {
                    if (session.keepAliveProbeInFlight.compareAndSet(false, true)) {
                        val probeResult = try {
                            runCatching { transport.probeRttMs() }.getOrNull()
                        } finally {
                            session.keepAliveProbeInFlight.set(false)
                        }
                        lastProtocolProbeMs = nowMs
                        if (probeResult == null && !session.userDisconnected) {
                            runCatching { transport.disconnect() }
                            break
                        }
                    }
                } else if (hasRecentTraffic) {
                    lastProtocolProbeMs = nowMs
                } else if (nowMs - lastProtocolProbeMs >= keepAlivePeriodMs) {
                    if (session.keepAliveProbeInFlight.compareAndSet(false, true)) {
                        val alive = try {
                            runCatching { transport.sendKeepAlive() }.getOrDefault(false)
                        } finally {
                            session.keepAliveProbeInFlight.set(false)
                        }
                        lastProtocolProbeMs = nowMs
                        if (!alive && !session.userDisconnected) {
                            runCatching { transport.disconnect() }
                            break
                        }
                    }
                }
            }
        }
    }

    private fun maybeDispatchAntiIdle(
        session: TerminalSession,
        transport: TerminalTransport,
        nowMs: Long = monotonicNowMs()
    ) {
        if (session.host.protocol != ConnectionProtocol.SSH2) return
        val settings = appSettingsProvider?.invoke() ?: AppSettings()
        val cfg = KeepAliveAntiIdlePolicy.resolveEffectiveConfig(session.host, settings)
        val shouldSend = KeepAliveAntiIdlePolicy.shouldSendAntiIdle(
            config = cfg,
            isConnected = session.connectionState is SshConnectionState.Connected && transport.isConnected,
            isLogonScriptRunning = session.scriptJob?.isActive == true,
            nowElapsedMs = nowMs,
            lastOutboundActivityElapsedMs = transport.lastOutboundActivityElapsedMs()
        )
        if (!shouldSend) return
        val payload = KeepAliveAntiIdlePolicy.buildAntiIdlePayload(cfg) ?: return
        transport.sendAntiIdle(payload)
    }

    fun restoreFromSnapshots(
        snapshots: List<SessionRecoveryStore.RecoverableSnapshot>,
        resolveHost: (String) -> Host?,
        resolveIdentity: (String?) -> Identity?,
        resolveKeyPair: (String?) -> KeyPair?,
        resolveJumpHostConfig: (Host) -> JumpHostConfig? = { null },
        resolveAutoForwards: (Host) -> List<PortForwardRule> = { emptyList() },
        defaultCols: Int = 80,
        defaultRows: Int = 24
    ): Int {
        if (snapshots.isEmpty() || sessions.isNotEmpty()) return 0
        var restoredCount = 0
        for (snap in snapshots) {
            val host = resolveHost(snap.hostId) ?: Host(
                id = snap.hostId,
                label = snap.hostLabel,
                hostname = snap.hostname,
                port = snap.port,
                jumpHostId = snap.jumpHostId,
                customFont = snap.customFont,
                fontSizeSp = snap.fontSizeSp.toInt().coerceIn(8, 32),
                colorSchemeName = snap.colorSchemeName ?: "Catppuccin Mocha"
            )
            val identity = resolveIdentity(host.identityId) ?: Identity(
                id = "restored-${snap.sessionId}",
                title = snap.username,
                username = snap.username,
                authType = runCatching { AuthType.valueOf(snap.authType) }.getOrDefault(AuthType.PASSWORD),
                keyId = snap.keyPairId
            )
            val keyPair = resolveKeyPair(identity.keyId ?: snap.keyPairId)
            val jumpConfig = resolveJumpHostConfig(host)
            val autoForwards = resolveAutoForwards(host)

            val session = TerminalSession(
                id = snap.sessionId.ifBlank { java.util.UUID.randomUUID().toString() },
                host = host,
                identity = identity,
                keyPair = keyPair,
                jumpHostConfig = jumpConfig,
                autoStartForwards = autoForwards,
                initialCols = defaultCols,
                initialRows = defaultRows,
                maxScrollbackLines = configuredMaxScrollbackLines()
            ).apply {
                isRestoredSnapshot = true
                fontSizeSp = snap.fontSizeSp.coerceIn(8f, 32f)
                connectionState = SshConnectionState.Disconnected("系统后台回收已断开 (离线历史快照)")
                if (snap.bufferTailText.isNotBlank()) {
                    parser.feed(snap.bufferTailText.replace("\n", "\r\n"))
                }
                parser.feed("\r\n\u001B[90m──── 离线快照恢复边界（以上为进程被回收前遗留输出，网络连接已断开）────\u001B[0m\r\n")
            }
            sessions.add(session)
            restoredCount++
        }
        if (sessions.isNotEmpty() && activeSessionId == null) {
            activeSessionId = sessions.first().id
        }
        return restoredCount
    }

    fun hasRestoredOfflineSnapshots(): Boolean = sessions.any { it.isRestoredSnapshot }

    fun reconnectAllRestoredSnapshots(onSessionOutput: ((TerminalSession) -> Unit)? = null) {
        sessions.filter { it.isRestoredSnapshot }.forEach { s ->
            reconnectSession(s.id, onSessionOutput)
        }
    }

    fun dismissRestoredOfflineSnapshots() {
        val toRemove = sessions.filter { it.isRestoredSnapshot }
        if (toRemove.isEmpty()) return
        toRemove.forEach { closeSession(it.id) }
    }

    fun switchTo(id: String) {
        val target = sessions.find { it.id == id } ?: return
        activeSessionId = id
        target.hasUnreadOutput = false
        target.hasPendingBell = false
    }

    fun closeSession(id: String) {
        val index = sessions.indexOfFirst { it.id == id }
        if (index >= 0) {
            val sessionToClose = sessions[index]
            sessionToClose.userDisconnected = true
            sessionToClose.autoReconnectJob?.cancel()
            sessionToClose.readJob?.cancel()
            cancelAuxJobsAndClean(sessionToClose)
            scope.launch(ioDispatcher) {
                sessionToClose.recorder?.close()
                sessionToClose.transport?.disconnect()
            }
            sessions.removeAt(index)
            onSessionsChanged?.invoke(sessions.toList())

            if (activeSessionId == id) {
                activeSessionId = when {
                    sessions.isEmpty() -> null
                    index < sessions.size -> sessions[index].id
                    else -> sessions.last().id
                }
            }
        }
    }

    fun duplicateSession(
        id: String,
        onSessionOutput: ((TerminalSession) -> Unit)? = null
    ): TerminalSession? {
        val original = sessions.find { it.id == id } ?: return null
        return openSession(
            host = original.host,
            identity = original.identity,
            keyPair = original.keyPair,
            jumpHostConfig = original.jumpHostConfig,
            autoStartForwards = original.autoStartForwards,
            initialCols = original.currentCols,
            initialRows = original.currentRows,
            onSessionOutput = onSessionOutput
        )
    }

    fun reconnectSession(
        id: String,
        onSessionOutput: ((TerminalSession) -> Unit)? = null
    ) {
        val session = sessions.find { it.id == id } ?: return
        session.userDisconnected = true
        session.autoReconnectJob?.cancel()
        session.readJob?.cancel()
        cancelAuxJobsAndClean(session)
        scope.launch(ioDispatcher) {
            try {
                session.transport?.disconnect()
            } catch (_: Exception) {}
            withContext(Dispatchers.Main) {
                session.transport = null
                session.isRestoredSnapshot = false
                session.connectionState = SshConnectionState.Connecting("正在重新连接...")
                onSessionsChanged?.invoke(sessions.toList())
                session.parser.feed("\r\n\u001B[36m[正在重新连接...] 正在重建 ${session.host.protocol.name} 传输通道...\u001B[0m\r\n")
                session.onOutputReceived?.invoke()
                connectSession(session, onSessionOutput)
            }
        }
    }

    fun closeAllSessions() {
        val all = sessions.toList()
        sessions.clear()
        activeSessionId = null
        onSessionsChanged?.invoke(emptyList())
        scope.launch(ioDispatcher) {
            for (s in all) {
                s.userDisconnected = true
                s.autoReconnectJob?.cancel()
                s.readJob?.cancel()
                cancelAuxJobsAndClean(s)
                s.recorder?.close()
                s.transport?.disconnect()
            }
        }
    }

    fun getLiveSessions(): List<TerminalSession> =
        sessions.filter { it.isLiveConnection }

    fun isHostInLiveSession(hostId: String): Boolean =
        sessions.any { it.host.id == hostId && it.isLiveConnection }

    /**
     * 当当前活动会话处于连接失败 ([SshConnectionState.Error]) 状态时将其自动关闭，
     * 避免残留无效报错标签页；已连接过并断开 ([SshConnectionState.Disconnected]) 的会话保留以查看历史输出。
     */
    fun closeActiveSessionIfError(): Boolean {
        val current = activeSession ?: return false
        if (current.connectionState !is SshConnectionState.Error) return false
        closeSession(current.id)
        return true
    }

    fun getConnectedSessions(): List<TerminalSession> {
        return sessions.filter {
            it.connectionState is SshConnectionState.Connected &&
                (it.transport == null || it.transport?.isConnected == true)
        }
    }

    fun sendBatchCommand(
        targetSessionIds: Set<String>,
        command: String,
        appendEnter: Boolean = true
    ): List<TerminalSession> {
        if (command.isEmpty() || targetSessionIds.isEmpty()) return emptyList()

        val targetSessions = sessions.filter {
            it.id in targetSessionIds &&
                it.connectionState is SshConnectionState.Connected &&
                (it.transport == null || it.transport?.isConnected == true)
        }

        if (targetSessions.isEmpty()) return emptyList()

        val lines = command.split("\n").map { it.trimEnd('\r') }
        val isMultiLine = lines.size > 1

        for (session in targetSessions) {
            val activeTransport = session.transport ?: continue
            scope.launch(ioDispatcher) {
                try {
                    if (isMultiLine) {
                        io.github.frank94chan.bastionterm.core.terminal.LogonScriptExecutor.executeScript(
                            lines = lines,
                            initialDelayMs = 0L,
                            onSend = { data -> activeTransport.write(data) },
                            isSessionConnected = { activeTransport.isConnected }
                        )
                    } else {
                        val payload = if (appendEnter && !command.endsWith("\r") && !command.endsWith("\n")) {
                            "$command\r"
                        } else {
                            command
                        }
                        activeTransport.write(payload)
                    }
                } catch (_: Exception) {}
            }
        }

        return targetSessions
    }
}
