package io.github.frank94chan.bastionterm.core.network.ssh

import io.github.frank94chan.bastionterm.core.model.Host

/**
 * SSH 连接状态机封闭类
 */
sealed class SshConnectionState {
    object Idle : SshConnectionState()
    data class Connecting(val message: String) : SshConnectionState()
    data class Connected(val host: Host) : SshConnectionState()
    data class Error(val throwable: Throwable) : SshConnectionState()
    data class Disconnected(val reason: String) : SshConnectionState()
}
