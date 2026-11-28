package io.github.frank94chan.bastionterm.core.network.ssh

import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import com.jcraft.jsch.JSch
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class KeepAliveAntiIdlePolicyTest {

    private fun sampleHost(
        keepAliveSeconds: Int = 10,
        antiIdleMode: AntiIdleMode? = null,
        antiIdleIntervalSeconds: Int? = null,
        antiIdleCustomString: String? = null
    ) = Host(
        id = "h1",
        label = "MA5800",
        hostname = "10.0.0.1",
        keepAliveIntervalSeconds = keepAliveSeconds,
        antiIdleMode = antiIdleMode,
        antiIdleIntervalSeconds = antiIdleIntervalSeconds,
        antiIdleCustomString = antiIdleCustomString
    )

    @Test
    fun `applyKeepAliveSettings keeps SO_TIMEOUT synchronized with serverAliveInterval`() {
        val sess = JSch().getSession("admin", "10.0.0.1", 22)
        val intervalMs = SshSession.applyKeepAliveSettings(sess, 10)

        assertEquals(10_000, intervalMs)
        assertEquals(10_000, sess.serverAliveInterval)
        assertEquals(10_000, sess.timeout)
        assertEquals(SshSession.DEFAULT_SERVER_ALIVE_COUNT_MAX, sess.serverAliveCountMax)
    }

    @Test
    fun `applyKeepAliveSettings clamps out of range keepAlive values`() {
        val sessLow = JSch().getSession("admin", "10.0.0.1", 22)
        SshSession.applyKeepAliveSettings(sessLow, 1)
        assertEquals(5_000, sessLow.serverAliveInterval)
        assertEquals(5_000, sessLow.timeout)

        val sessHigh = JSch().getSession("admin", "10.0.0.1", 22)
        SshSession.applyKeepAliveSettings(sessHigh, 120)
        assertEquals(60_000, sessHigh.serverAliveInterval)
        assertEquals(60_000, sessHigh.timeout)
    }

    @Test
    fun `protocol only default emits no PTY anti-idle bytes`() {
        val settings = AppSettings()
        val host = sampleHost()
        val cfg = KeepAliveAntiIdlePolicy.resolveEffectiveConfig(host, settings)

        assertEquals(AntiIdleMode.PROTOCOL_ONLY, cfg.mode)
        assertNull(KeepAliveAntiIdlePolicy.buildAntiIdlePayload(cfg))
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldSendAntiIdle(
                config = cfg,
                isConnected = true,
                isLogonScriptRunning = false,
                nowElapsedMs = 1_000_000L,
                lastOutboundActivityElapsedMs = 0L
            )
        )
    }

    @Test
    fun `host override enables NUL anti-idle and respects idle threshold and script guard`() {
        val settings = AppSettings(antiIdleMode = AntiIdleMode.PROTOCOL_ONLY)
        val host = sampleHost(antiIdleMode = AntiIdleMode.PTY_NUL, antiIdleIntervalSeconds = 120)
        val cfg = KeepAliveAntiIdlePolicy.resolveEffectiveConfig(host, settings)

        assertEquals(AntiIdleMode.PTY_NUL, cfg.mode)
        assertEquals(120, cfg.intervalSeconds)
        assertArrayEquals(byteArrayOf(0x00), KeepAliveAntiIdlePolicy.buildAntiIdlePayload(cfg))

        // Idle time 119s < 120s -> should not fire
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldSendAntiIdle(
                config = cfg,
                isConnected = true,
                isLogonScriptRunning = false,
                nowElapsedMs = 120_000L,
                lastOutboundActivityElapsedMs = 1_000L
            )
        )
        // Logon script active -> should not fire
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldSendAntiIdle(
                config = cfg,
                isConnected = true,
                isLogonScriptRunning = true,
                nowElapsedMs = 300_000L,
                lastOutboundActivityElapsedMs = 0L
            )
        )
        // Idle time 120s & ready -> fires
        assertTrue(
            KeepAliveAntiIdlePolicy.shouldSendAntiIdle(
                config = cfg,
                isConnected = true,
                isLogonScriptRunning = false,
                nowElapsedMs = 120_000L,
                lastOutboundActivityElapsedMs = 0L
            )
        )
    }

    @Test
    fun `parseEscapeSequence decodes common terminal escapes`() {
        assertArrayEquals(byteArrayOf(0x00), KeepAliveAntiIdlePolicy.parseEscapeSequence("\\0"))
        assertArrayEquals(byteArrayOf(0x00), KeepAliveAntiIdlePolicy.parseEscapeSequence("\\x00"))
        assertArrayEquals(byteArrayOf('\r'.code.toByte(), '\n'.code.toByte()), KeepAliveAntiIdlePolicy.parseEscapeSequence("\\r\\n"))
        assertArrayEquals(" \\\t".toByteArray(), KeepAliveAntiIdlePolicy.parseEscapeSequence(" \\\\\\t"))
    }

    @Test
    fun `auto reconnect policy enforces guards and backoff bounds`() {
        assertEquals(2_000L, KeepAliveAntiIdlePolicy.computeReconnectBackoffMs(1))
        assertEquals(4_000L, KeepAliveAntiIdlePolicy.computeReconnectBackoffMs(2))
        assertEquals(8_000L, KeepAliveAntiIdlePolicy.computeReconnectBackoffMs(3))
        assertEquals(16_000L, KeepAliveAntiIdlePolicy.computeReconnectBackoffMs(4))
        assertEquals(30_000L, KeepAliveAntiIdlePolicy.computeReconnectBackoffMs(5))
        assertEquals(30_000L, KeepAliveAntiIdlePolicy.computeReconnectBackoffMs(9))

        assertTrue(
            KeepAliveAntiIdlePolicy.shouldAttemptAutoReconnect(
                protocol = ConnectionProtocol.SSH2,
                autoReconnectEnabled = true,
                wasConnectedOnce = true,
                userDisconnected = false,
                failure = IOException("Connection reset by peer")
            )
        )
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldAttemptAutoReconnect(
                protocol = ConnectionProtocol.SSH2,
                autoReconnectEnabled = true,
                wasConnectedOnce = true,
                userDisconnected = true,
                failure = IOException("Connection reset")
            )
        )
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldAttemptAutoReconnect(
                protocol = ConnectionProtocol.SSH2,
                autoReconnectEnabled = true,
                wasConnectedOnce = true,
                userDisconnected = false,
                failure = Exception("Auth fail")
            )
        )
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldAttemptAutoReconnect(
                protocol = ConnectionProtocol.SSH2,
                autoReconnectEnabled = false,
                wasConnectedOnce = true,
                userDisconnected = false,
                failure = null
            )
        )
    }

    @Test
    fun `credential auth failure detector separates auth errors from hostkey and network errors`() {
        val authFail = Exception("Auth fail for methods 'publickey,keyboard-interactive,password'")
        val wrappedAuthFail = RuntimeException("connect failed", Exception("USERAUTH fail"))
        val hostKeyChanged = Exception("HostKey has been changed: 10.0.0.1")
        val unknownHostKey = Exception("UnknownHostKey: 10.0.0.1")
        val networkTimeout = IOException("Connection timed out")

        assertTrue(KeepAliveAntiIdlePolicy.isCredentialAuthFailure(authFail))
        assertTrue(KeepAliveAntiIdlePolicy.isCredentialAuthFailure(wrappedAuthFail))
        assertFalse(KeepAliveAntiIdlePolicy.isCredentialAuthFailure(hostKeyChanged))
        assertFalse(KeepAliveAntiIdlePolicy.isCredentialAuthFailure(unknownHostKey))
        assertFalse(KeepAliveAntiIdlePolicy.isCredentialAuthFailure(networkTimeout))

        assertTrue(KeepAliveAntiIdlePolicy.isNonRetryableFailure(hostKeyChanged))
        assertTrue(KeepAliveAntiIdlePolicy.isNonRetryableFailure(authFail))

        assertTrue(
            KeepAliveAntiIdlePolicy.shouldPromptCredentialsOnRetry(
                protocol = ConnectionProtocol.SSH2,
                authType = AuthType.PASSWORD,
                failure = authFail
            )
        )
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldPromptCredentialsOnRetry(
                protocol = ConnectionProtocol.SSH2,
                authType = AuthType.PASSWORD,
                failure = hostKeyChanged
            )
        )
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldPromptCredentialsOnRetry(
                protocol = ConnectionProtocol.SSH2,
                authType = AuthType.PASSWORD,
                failure = networkTimeout
            )
        )
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldPromptCredentialsOnRetry(
                protocol = ConnectionProtocol.SSH2,
                authType = AuthType.KEY,
                failure = authFail
            )
        )
        assertFalse(
            KeepAliveAntiIdlePolicy.shouldPromptCredentialsOnRetry(
                protocol = ConnectionProtocol.TELNET,
                authType = AuthType.PASSWORD,
                failure = authFail
            )
        )
    }
}
