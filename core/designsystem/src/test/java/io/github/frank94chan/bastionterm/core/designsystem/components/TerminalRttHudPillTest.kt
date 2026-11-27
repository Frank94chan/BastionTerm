package io.github.frank94chan.bastionterm.core.designsystem.components

import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.TerminalTransportTelemetry
import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalRttHudPillTest {

    @Test
    fun `formatCompactHudLabel renders all protocol states concisely without overflow`() {
        assertEquals(
            "SSH · 42ms",
            formatCompactHudLabel(
                TerminalTransportTelemetry(protocol = ConnectionProtocol.SSH2, rttMs = 42L),
                isConnected = true,
                isConnecting = false
            )
        )
        assertEquals(
            "MOSH · 18ms",
            formatCompactHudLabel(
                TerminalTransportTelemetry(protocol = ConnectionProtocol.MOSH, rttMs = 18L),
                isConnected = true,
                isConnecting = false
            )
        )
        assertEquals(
            "TELNET 明文 · 9ms",
            formatCompactHudLabel(
                TerminalTransportTelemetry(protocol = ConnectionProtocol.TELNET, isCleartext = true, rttMs = 9L),
                isConnected = true,
                isConnecting = false
            )
        )
        assertEquals(
            "TELNET TLS · 15ms",
            formatCompactHudLabel(
                TerminalTransportTelemetry(protocol = ConnectionProtocol.TELNET, isCleartext = false, rttMs = 15L),
                isConnected = true,
                isConnecting = false
            )
        )
        assertEquals(
            "SER · 115200",
            formatCompactHudLabel(
                TerminalTransportTelemetry(protocol = ConnectionProtocol.SERIAL, serialBaudRate = 115200),
                isConnected = true,
                isConnecting = false
            )
        )
        assertEquals(
            "LOCAL SH",
            formatCompactHudLabel(
                TerminalTransportTelemetry(protocol = ConnectionProtocol.LOCAL_SHELL),
                isConnected = true,
                isConnecting = false
            )
        )
        assertEquals(
            "MOSH · 连接中",
            formatCompactHudLabel(
                TerminalTransportTelemetry(protocol = ConnectionProtocol.MOSH),
                isConnected = false,
                isConnecting = true
            )
        )
        assertEquals(
            "SSH · 离线",
            formatCompactHudLabel(
                TerminalTransportTelemetry(protocol = ConnectionProtocol.SSH2),
                isConnected = false,
                isConnecting = false
            )
        )
    }
}
