package io.github.frank94chan.bastionterm.feature.terminal.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.frank94chan.bastionterm.core.model.ActiveTunnelState
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.JumpHostSpec
import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.model.TerminalTransportTelemetry
import io.github.frank94chan.bastionterm.core.network.sftp.SftpClientManager
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import io.github.frank94chan.bastionterm.core.network.ssh.SshSession
import io.github.frank94chan.bastionterm.core.network.transport.SshTerminalTransport
import io.github.frank94chan.bastionterm.core.network.transport.TerminalTransport
import io.github.frank94chan.bastionterm.core.terminal.AsciinemaRecorder
import io.github.frank94chan.bastionterm.core.terminal.TerminalBuffer
import io.github.frank94chan.bastionterm.core.terminal.TerminalParser
import io.github.frank94chan.bastionterm.feature.terminal.ui.TerminalSizingMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 支持多级 ProxyJump 级联链的跳板机不可变配置快照
 */
data class JumpHostConfig(
    val host: Host,
    val identity: Identity,
    val keyPair: KeyPair? = null,
    val nextHop: JumpHostConfig? = null
)

fun JumpHostSpec.toJumpHostConfig(): JumpHostConfig = JumpHostConfig(
    host = host,
    identity = identity,
    keyPair = keyPair,
    nextHop = nextHop?.toJumpHostConfig()
)

/**
 * 独立的终端 Tab 会话状态模型：
 * 拥有独立 TerminalBuffer、TerminalParser（已对接无损增量 UTF-8 解码录像与 DSR 回传）、
 * 实时端口转发隧道状态与可复用的会话级 SFTP 通道管理器。
 */
class TerminalSession(
    val id: String = UUID.randomUUID().toString(),
    val host: Host,
    var identity: Identity,
    val keyPair: KeyPair? = null,
    val jumpHostConfig: JumpHostConfig? = null,
    val autoStartForwards: List<PortForwardRule> = emptyList(),
    initialCols: Int = 80,
    initialRows: Int = 24,
    maxScrollbackLines: Int = 5000
) {
    var title by mutableStateOf(host.label)
    var customLabel by mutableStateOf<String?>(null)

    val buffer = TerminalBuffer(
        columns = initialCols,
        rows = initialRows,
        maxScrollback = maxScrollbackLines
    )
    val parser = TerminalParser(
        buffer = buffer,
        onDecodedText = { decoded -> recorder?.recordOutput(decoded) },
        onResponse = { reply -> transport?.write(reply) }
    )

    var transport: TerminalTransport? by mutableStateOf(null)
    val sshSession: SshSession?
        get() = (transport as? SshTerminalTransport)?.sshSession
    val supportsSftp: Boolean
        get() = transport?.supportsSftp ?: (host.protocol == ConnectionProtocol.SSH2)
    val supportsPortForwarding: Boolean
        get() = transport?.supportsPortForwarding ?: (host.protocol == ConnectionProtocol.SSH2)

    var telemetry by mutableStateOf(TerminalTransportTelemetry(protocol = host.protocol))
        internal set
    var moshPredictedEcho by mutableStateOf("")
        internal set

    var connectionState: SshConnectionState by mutableStateOf(SshConnectionState.Idle)
    var isRestoredSnapshot: Boolean by mutableStateOf(false)

    val isLiveConnection: Boolean
        get() = connectionState is SshConnectionState.Connected ||
            connectionState is SshConnectionState.Connecting

    var sizingMode by mutableStateOf(TerminalSizingMode.AUTO_FREE_ZOOM)
    var targetColumns by mutableIntStateOf(initialCols)
    var fontSizeSp by mutableFloatStateOf(host.fontSizeSp.toFloat())
    var currentCols by mutableIntStateOf(initialCols)
    var currentRows by mutableIntStateOf(initialRows)
    var backspaceMode by mutableStateOf(host.backspaceMode)
    var scrollOffsetLines by mutableIntStateOf(0)
    var scrollOffsetPx by mutableFloatStateOf(0f)
    var hasUnreadOutput by mutableStateOf(false)
    var hasPendingBell by mutableStateOf(false)
    val hasBackgroundAlert: Boolean
        get() = hasUnreadOutput || hasPendingBell
    internal val keepAliveProbeInFlight = AtomicBoolean(false)
    @Volatile
    internal var lastInboundOutputElapsedMs: Long = 0L

    var isRecording by mutableStateOf(false)
    var recorder: AsciinemaRecorder? = null
    var recordingFilePath: String? = null

    var readJob: Job? = null
    var scriptJob: Job? = null
    var forwardAutoStartJob: Job? = null
    var tunnelObserverJob: Job? = null
    var telemetryJob: Job? = null
    var rttProbeJob: Job? = null
    var autoReconnectJob: Job? = null
    @Volatile
    var userDisconnected: Boolean = false
    @Volatile
    var wasConnectedOnce: Boolean = false
    val createdAtEpochMs: Long = System.currentTimeMillis()

    var onOutputReceived: (() -> Unit)? = null

    private val _tunnelStatesFlow = MutableStateFlow<Map<String, ActiveTunnelState>>(emptyMap())
    val tunnelStatesFlow: StateFlow<Map<String, ActiveTunnelState>> = _tunnelStatesFlow.asStateFlow()
    var activeTunnels by mutableStateOf<Map<String, ActiveTunnelState>>(emptyMap())
        private set

    private val sftpLock = Any()
    @Volatile
    private var sftpClientManager: SftpClientManager? = null
    private val activeSftpCancelSignals = Collections.synchronizedSet(mutableSetOf<AtomicBoolean>())

    internal fun updateTunnelStates(states: Map<String, ActiveTunnelState>) {
        _tunnelStatesFlow.value = states
        activeTunnels = states
    }

    fun getOrCreateSftpManager(): SftpClientManager? {
        val currentSsh = sshSession ?: return null
        synchronized(sftpLock) {
            val existing = sftpClientManager
            if (existing != null) return existing
            val created = currentSsh.createSftpClientManager() ?: return null
            sftpClientManager = created
            return created
        }
    }

    fun registerSftpCancelSignal(signal: AtomicBoolean) {
        activeSftpCancelSignals.add(signal)
    }

    fun unregisterSftpCancelSignal(signal: AtomicBoolean) {
        activeSftpCancelSignals.remove(signal)
    }

    fun cancelAllSftpTransfersAndClose() {
        val signals = synchronized(activeSftpCancelSignals) {
            activeSftpCancelSignals.toList().also { activeSftpCancelSignals.clear() }
        }
        signals.forEach { it.set(true) }
        val toClose = synchronized(sftpLock) {
            sftpClientManager.also { sftpClientManager = null }
        }
        try {
            toClose?.close()
        } catch (_: Throwable) {}
    }

    val displayTitle: String
        get() = customLabel ?: buffer.windowTitle?.takeIf { it.isNotBlank() } ?: host.label

    val displaySubtitle: String
        get() = when (host.protocol) {
            ConnectionProtocol.SSH2 -> "${identity.username}@${host.hostname}:${host.port}"
            ConnectionProtocol.MOSH -> "mosh://${identity.username}@${host.hostname}:${host.port}"
            ConnectionProtocol.TELNET -> "telnet://${host.hostname}:${host.port}"
            ConnectionProtocol.SERIAL -> host.serialConfig?.formatSummary() ?: "USB Serial"
            ConnectionProtocol.LOCAL_SHELL -> "Android Sandbox /system/bin/sh"
        }
}
