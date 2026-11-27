package io.github.frank94chan.bastionterm.feature.terminal

import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor
import io.github.frank94chan.bastionterm.feature.terminal.model.SerialDeviceSelectionCoordinator
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSession
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4TerminalSessionAndCoordinatorTest {

    @Test
    fun `terminalSession exposes SFTP and port forwarding capabilities only for SSH2`() {
        val baseHost = Host(id = "h1", label = "Node", hostname = "10.0.0.1", port = 22)
        val ident = Identity(id = "i1", title = "root", username = "root", authType = AuthType.PASSWORD)

        val sshSession = TerminalSession(host = baseHost.copy(protocol = ConnectionProtocol.SSH2), identity = ident)
        assertTrue(sshSession.supportsSftp)
        assertTrue(sshSession.supportsPortForwarding)

        for (nonSsh in listOf(
            ConnectionProtocol.MOSH,
            ConnectionProtocol.TELNET,
            ConnectionProtocol.SERIAL,
            ConnectionProtocol.LOCAL_SHELL
        )) {
            val s = TerminalSession(host = baseHost.copy(protocol = nonSsh), identity = ident)
            assertFalse("${nonSsh.name} must not expose SFTP", s.supportsSftp)
            assertFalse("${nonSsh.name} must not expose PortForwarding", s.supportsPortForwarding)
        }
    }

    @Test
    fun `serialDeviceSelectionCoordinator resolves selected device and clears pending prompt`() = runTest {
        val coordinator = SerialDeviceSelectionCoordinator()
        val dev1 = UsbSerialDeviceDescriptor(1, 0x10C4, 0xEA60, 0, "Cp21xxSerialDriver", "UART-A", "001", true)
        val dev2 = UsbSerialDeviceDescriptor(2, 0x0403, 0x6001, 0, "FtdiSerialDriver", "FT232R", "002", true)

        val deferredSelection = async {
            coordinator.requestSelection(listOf(dev1, dev2))
        }
        testScheduler.advanceUntilIdle()
        assertEquals(2, coordinator.pendingPrompt.value?.devices?.size)

        coordinator.select(dev2)
        assertEquals(dev2, deferredSelection.await())
        assertNull(coordinator.pendingPrompt.value)
    }
}
