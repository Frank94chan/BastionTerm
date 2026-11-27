package io.github.frank94chan.bastionterm.core.network.forward

import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.PortForwardRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class PortForwardRuleTest {

    @Test
    fun testLocalPortForwardRule() {
        val rule = PortForwardRule(
            id = "rule-1",
            hostId = "host-1",
            name = "MySQL Forward",
            forwardType = ForwardType.LOCAL,
            bindAddress = "127.0.0.1",
            bindPort = 3307,
            targetHost = "127.0.0.1",
            targetPort = 3306,
            autoStart = true
        )

        assertNotNull(rule)
        assertEquals(ForwardType.LOCAL, rule.forwardType)
        assertEquals(3307, rule.bindPort)
        assertEquals(3306, rule.targetPort)
        assertEquals(true, rule.autoStart)
    }

    @Test
    fun testDynamicSocks5Rule() {
        val rule = PortForwardRule(
            id = "rule-socks",
            hostId = "host-2",
            name = "SOCKS5 Proxy",
            forwardType = ForwardType.DYNAMIC_SOCKS5,
            bindAddress = "127.0.0.1",
            bindPort = 1080,
            targetHost = "0.0.0.0",
            targetPort = 0,
            autoStart = false
        )

        assertEquals(ForwardType.DYNAMIC_SOCKS5, rule.forwardType)
        assertEquals(1080, rule.bindPort)
        assertFalse(rule.autoStart)
    }
}
