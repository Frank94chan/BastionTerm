package io.github.frank94chan.bastionterm.core.network.ssh

import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import java.io.ByteArrayOutputStream

data class EffectiveAntiIdleConfig(
    val mode: AntiIdleMode,
    val intervalSeconds: Int,
    val customString: String
)

/**
 * VTY 防空闲踢线 (Anti-Idle) 与断网静默自动重连的纯逻辑策略辅助工具
 */
object KeepAliveAntiIdlePolicy {

    const val MIN_ANTI_IDLE_SECONDS = 15
    const val MAX_ANTI_IDLE_SECONDS = 1800

    fun resolveEffectiveConfig(host: Host, settings: AppSettings): EffectiveAntiIdleConfig {
        val mode = host.antiIdleMode ?: settings.antiIdleMode
        val intervalSeconds = (host.antiIdleIntervalSeconds ?: settings.antiIdleIntervalSeconds)
            .coerceIn(MIN_ANTI_IDLE_SECONDS, MAX_ANTI_IDLE_SECONDS)
        val customString = host.antiIdleCustomString ?: settings.antiIdleCustomString
        return EffectiveAntiIdleConfig(
            mode = mode,
            intervalSeconds = intervalSeconds,
            customString = customString
        )
    }

    /**
     * 计算应发送给远端 PTY 的防空闲字节序列；当处于 PROTOCOL_ONLY 时返回 null
     */
    fun buildAntiIdlePayload(config: EffectiveAntiIdleConfig): ByteArray? {
        return when (config.mode) {
            AntiIdleMode.PROTOCOL_ONLY -> null
            AntiIdleMode.PTY_NUL -> byteArrayOf(0x00)
            AntiIdleMode.CUSTOM_STRING -> {
                val parsed = parseEscapeSequence(config.customString)
                if (parsed.isEmpty()) byteArrayOf('\n'.code.toByte()) else parsed
            }
        }
    }

    /**
     * 解析转义字符串（支持 \0 / \n / \r / \t / \\ / \xNN），确保任意自定义控制符可安全下发
     */
    fun parseEscapeSequence(raw: String): ByteArray {
        if (raw.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    '0' -> {
                        out.write(0x00)
                        i += 2
                        continue
                    }
                    'n' -> {
                        out.write('\n'.code)
                        i += 2
                        continue
                    }
                    'r' -> {
                        out.write('\r'.code)
                        i += 2
                        continue
                    }
                    't' -> {
                        out.write('\t'.code)
                        i += 2
                        continue
                    }
                    '\\' -> {
                        out.write('\\'.code)
                        i += 2
                        continue
                    }
                    'x', 'X' -> {
                        if (i + 3 < raw.length) {
                            val hex = raw.substring(i + 2, i + 4)
                            val byteVal = hex.toIntOrNull(16)
                            if (byteVal != null) {
                                out.write(byteVal)
                                i += 4
                                continue
                            }
                        }
                    }
                }
            }
            // Append single char UTF-8 encoded (handles multi-byte chars cleanly)
            val charBytes = ch.toString().toByteArray(Charsets.UTF_8)
            out.write(charBytes)
            i++
        }
        return out.toByteArray()
    }

    /**
     * 判断当前会话在“空闲时长、连接就绪、脚本状态”约束下是否应当触发一次 PTY Anti-Idle 写入
     */
    fun shouldSendAntiIdle(
        config: EffectiveAntiIdleConfig,
        isConnected: Boolean,
        isLogonScriptRunning: Boolean,
        nowElapsedMs: Long,
        lastOutboundActivityElapsedMs: Long
    ): Boolean {
        if (config.mode == AntiIdleMode.PROTOCOL_ONLY) return false
        if (!isConnected || isLogonScriptRunning) return false
        val thresholdMs = config.intervalSeconds * 1000L
        return (nowElapsedMs - lastOutboundActivityElapsedMs) >= thresholdMs
    }

    /**
     * 计算指数退避延迟（ms）：attempt 从 1 开始 -> 2s, 4s, 8s, 16s, 30s...
     */
    fun computeReconnectBackoffMs(attempt: Int): Long {
        if (attempt <= 1) return 2_000L
        val exp = 1L shl (attempt - 1).coerceAtMost(4)
        return (2_000L * exp).coerceAtMost(30_000L)
    }

    fun shouldAttemptAutoReconnect(
        protocol: ConnectionProtocol,
        autoReconnectEnabled: Boolean,
        wasConnectedOnce: Boolean,
        userDisconnected: Boolean,
        failure: Throwable?
    ): Boolean {
        if (!autoReconnectEnabled || !wasConnectedOnce || userDisconnected) return false
        if (protocol != ConnectionProtocol.SSH2) return false
        if (failure != null && isNonRetryableFailure(failure)) return false
        return true
    }

    fun isHostKeyFailure(throwable: Throwable): Boolean {
        var cur: Throwable? = throwable
        while (cur != null) {
            val msg = (cur.message ?: "").lowercase()
            if ("hostkey" in msg ||
                "unknownhostkey" in msg ||
                "host key" in msg ||
                ("reject" in msg && "key" in msg)
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    /**
     * 判断连接异常是否属于用户名/密码等身份认证失败（严格排除 HostKey 指纹校验类异常）。
     */
    fun isCredentialAuthFailure(throwable: Throwable): Boolean {
        if (isHostKeyFailure(throwable)) return false
        var cur: Throwable? = throwable
        while (cur != null) {
            val msg = (cur.message ?: "").lowercase()
            if ("auth fail" in msg ||
                "auth cancel" in msg ||
                "userauth" in msg ||
                "authentication fail" in msg ||
                "authentication failed" in msg
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    /**
     * 判断用户在异常态点击“重试连接”时，是否应先自动弹出凭据修改对话框而非直接重连。
     */
    fun shouldPromptCredentialsOnRetry(
        protocol: ConnectionProtocol,
        authType: AuthType,
        failure: Throwable?
    ): Boolean {
        if (protocol != ConnectionProtocol.SSH2) return false
        if (authType != AuthType.PASSWORD) return false
        return failure != null && isCredentialAuthFailure(failure)
    }

    fun isNonRetryableFailure(throwable: Throwable): Boolean =
        isHostKeyFailure(throwable) || isCredentialAuthFailure(throwable)
}
