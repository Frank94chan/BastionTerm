package io.github.frank94chan.bastionterm.core.network.ssh

import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.KeyPair
import com.jcraft.jsch.Channel
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.net.Socket

class SshAlgorithmCompatibilityTest {

    @Test
    fun testModernDefaultAlgorithmIsolation() {
        val modernConfig = SshSession.buildSessionAlgorithmConfig(legacyAlgorithmsEnabled = false)

        val serverHostKey = modernConfig["server_host_key"].orEmpty()
        assertTrue(serverHostKey.contains("ssh-ed25519"))
        assertTrue(serverHostKey.contains("rsa-sha2-256"))
        assertFalse("Modern profile must exclude ssh-rsa", serverHostKey.split(",").contains("ssh-rsa"))

        val kex = modernConfig["kex"].orEmpty()
        assertTrue(kex.contains("curve25519-sha256"))
        assertFalse("Modern profile must exclude sha1 KEX", kex.contains("-sha1"))

        val ciphers = modernConfig["cipher.s2c"].orEmpty()
        assertTrue(ciphers.contains("chacha20-poly1305@openssh.com"))
        assertTrue(ciphers.contains("aes256-gcm@openssh.com"))
        assertFalse("Modern profile must exclude CBC/3DES", ciphers.contains("-cbc"))

        val macs = modernConfig["mac.s2c"].orEmpty()
        assertTrue(macs.contains("hmac-sha2-256"))
        assertFalse("Modern profile must exclude hmac-sha1", macs.contains("hmac-sha1"))
    }

    @Test
    fun testLegacyAlgorithmOptInAndZeroGlobalPollution() {
        val legacyHost = Host(
            id = "legacy-host",
            label = "Legacy Server",
            hostname = "192.168.1.100",
            port = 22,
            legacyAlgorithmsEnabled = true
        )
        val identity = Identity(
            id = "test-id",
            title = "root",
            username = "root",
            authType = AuthType.PASSWORD,
            plainPassword = "pass"
        )
        val sshSession = SshSession(host = legacyHost, identity = identity)
        assertNotNull(sshSession)

        val legacyConfig = SshSession.buildSessionAlgorithmConfig(legacyAlgorithmsEnabled = true)
        assertTrue(legacyConfig["server_host_key"].orEmpty().split(",").contains("ssh-rsa"))
        assertTrue(legacyConfig["kex"].orEmpty().contains("diffie-hellman-group1-sha1"))
        assertTrue(legacyConfig["cipher.s2c"].orEmpty().contains("3des-cbc"))
        assertTrue(legacyConfig["cipher.s2c"].orEmpty().contains("aes128-cbc"))
        assertTrue(legacyConfig["mac.s2c"].orEmpty().contains("hmac-sha1"))

        // 确认 SshSession 构造不会再污染 JSch 全局静态配置
        val globalCipher = JSch.getConfig("cipher.s2c").orEmpty()
        assertFalse("JSch global cipher.s2c should not contain 3des-cbc injected by us", globalCipher.contains("3des-cbc,aes128-cbc"))
    }

    @Test
    fun testClearChannelConnectTimeoutPreventsBlockingWindowChange() {
        val channel = ChannelShell::class.java.getDeclaredConstructor().apply {
            isAccessible = true
        }.newInstance()

        val timeoutField = Channel::class.java.getDeclaredField("connectTimeout").apply {
            isAccessible = true
        }
        timeoutField.setInt(channel, 10_000)
        assertEquals(10_000, timeoutField.getInt(channel))

        SshSession.clearChannelConnectTimeout(channel)
        assertEquals(0, timeoutField.getInt(channel))
    }

    @Test
    fun testConfigureLowLatencySocketEnablesTcpNoDelayAndBuffers() {
        Socket().use { socket ->
            SshSession.configureLowLatencySocket(socket)
            assertTrue(socket.tcpNoDelay)
            assertTrue(socket.receiveBufferSize >= SshSession.SOCKET_RECEIVE_BUFFER_BYTES)
        }

        ServerSocket(0).use { server ->
            val factory = SshSession.createLowLatencySocketFactory()
            factory.createSocket("127.0.0.1", server.localPort).use { client ->
                server.accept().use {
                    assertTrue(client.tcpNoDelay)
                    assertTrue(client.receiveBufferSize >= SshSession.SOCKET_RECEIVE_BUFFER_BYTES)
                }
            }
        }
    }
}
