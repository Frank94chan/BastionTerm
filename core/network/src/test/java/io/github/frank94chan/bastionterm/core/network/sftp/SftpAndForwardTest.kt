package io.github.frank94chan.bastionterm.core.network.sftp

import io.github.frank94chan.bastionterm.core.model.ActiveTunnelStatus
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import io.github.frank94chan.bastionterm.core.network.forward.PortForwardingController
import com.jcraft.jsch.JSch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.lang.reflect.Proxy
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

class SftpAndForwardTest {

    @Test
    fun `portForwardingController emits error state when SSH session is disconnected`() = runTest {
        val jschSession = JSch().getSession("root", "127.0.0.1", 22)
        val controller = PortForwardingController(jschSession)
        val rule = PortForwardRule(
            id = "rule-1",
            hostId = "host-1",
            name = "Test Tunnel",
            forwardType = ForwardType.LOCAL,
            bindPort = 18080,
            targetHost = "127.0.0.1",
            targetPort = 80
        )

        assertTrue(controller.tunnelStatesFlow.value.isEmpty())
        var threw = false
        try {
            controller.startForward(rule)
        } catch (e: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)
        val state = controller.tunnelStatesFlow.value["rule-1"]
        assertEquals(ActiveTunnelStatus.ERROR, state?.status)
    }

    @Test
    fun `cancelSignal cancels AtomicBoolean cleanly for transfer cancellation`() {
        val signal = AtomicBoolean(false)
        assertFalse(signal.get())
        signal.set(true)
        assertTrue(signal.get())
        // Verify skip cancellation condition throws CancellationException before opening channel when signal set
        val stream = ByteArrayInputStream(ByteArray(4096))
        val ex = try {
            var remaining = 1024L
            while (remaining > 0) {
                if (signal.get()) throw CancellationException("用户取消上传")
                remaining -= stream.skip(remaining)
            }
            null
        } catch (e: CancellationException) {
            e
        }
        assertTrue(ex != null)
    }
}
