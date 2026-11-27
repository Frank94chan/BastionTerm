package io.github.frank94chan.bastionterm.core.database.converter

import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.BackspaceMode
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.MoshConfig
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.SerialFlowControl
import io.github.frank94chan.bastionterm.core.model.SerialParity
import io.github.frank94chan.bastionterm.core.model.SerialStopBits
import io.github.frank94chan.bastionterm.core.model.TelnetConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTypeConvertersTest {

    @Test
    fun testStringListJsonSerializationAndDeserialization() {
        val original = listOf("prod-server", "tag:k8s", "region=ap-east-1", "has,comma", "has\"quotes\"")
        val jsonStr = AppTypeConverters.fromStringList(original)
        assertTrue(jsonStr.startsWith("[") && jsonStr.endsWith("]"))

        val deserialized = AppTypeConverters.toStringList(jsonStr)
        assertEquals(original, deserialized)
    }

    @Test
    fun testEmptyAndNullStringList() {
        assertEquals("[]", AppTypeConverters.fromStringList(null))
        assertEquals("[]", AppTypeConverters.fromStringList(emptyList()))
        assertEquals(emptyList<String>(), AppTypeConverters.toStringList(null))
        assertEquals(emptyList<String>(), AppTypeConverters.toStringList(""))
        assertEquals(emptyList<String>(), AppTypeConverters.toStringList("[]"))
    }

    @Test
    fun testBackwardCompatibilityWithCommaSeparatedStrings() {
        val legacyValue = "web,db,redis"
        val parsed = AppTypeConverters.toStringList(legacyValue)
        assertEquals(listOf("web", "db", "redis"), parsed)
    }

    @Test
    fun testEnumConvertersWithFallbacks() {
        assertEquals("SSH2", AppTypeConverters.fromProtocol(ConnectionProtocol.SSH2))
        assertEquals(ConnectionProtocol.SSH2, AppTypeConverters.toProtocol("SSH2"))
        assertEquals(ConnectionProtocol.SSH2, AppTypeConverters.toProtocol("INVALID_VALUE"))
        assertEquals(ConnectionProtocol.SSH2, AppTypeConverters.toProtocol(null))

        assertEquals("PASSWORD", AppTypeConverters.fromAuthType(AuthType.PASSWORD))
        assertEquals(AuthType.KEY, AppTypeConverters.toAuthType("KEY"))
        assertEquals(AuthType.PASSWORD, AppTypeConverters.toAuthType("UNKNOWN"))

        assertEquals("ED25519", AppTypeConverters.fromKeyType(KeyType.ED25519))
        assertEquals(KeyType.RSA, AppTypeConverters.toKeyType("RSA"))
        assertEquals(KeyType.ED25519, AppTypeConverters.toKeyType("GARBAGE"))

        assertEquals("LOCAL", AppTypeConverters.fromForwardType(ForwardType.LOCAL))
        assertEquals(ForwardType.REMOTE, AppTypeConverters.toForwardType("REMOTE"))
        assertEquals(ForwardType.LOCAL, AppTypeConverters.toForwardType("NONE"))

        assertEquals("DEL_ASCII_127", AppTypeConverters.fromBackspaceMode(BackspaceMode.DEL_ASCII_127))
        assertEquals(BackspaceMode.CTRL_H_ASCII_8, AppTypeConverters.toBackspaceMode("CTRL_H_ASCII_8"))
        assertEquals(BackspaceMode.DEL_ASCII_127, AppTypeConverters.toBackspaceMode(null))
    }

    @Test
    fun testPhase4ProtocolEnumsAndConfigJsonRoundTrip() {
        for (proto in ConnectionProtocol.entries) {
            assertEquals(proto, AppTypeConverters.toProtocol(AppTypeConverters.fromProtocol(proto)))
        }

        val serial = SerialConfig(
            baudRate = 9600,
            dataBits = 7,
            stopBits = SerialStopBits.TWO,
            parity = SerialParity.EVEN,
            flowControl = SerialFlowControl.RTS_CTS,
            localEcho = true,
            sendCrLf = false,
            preferredVendorId = 0x1A86,
            preferredProductId = 0x7523,
            preferredSerialNumber = "USB-999",
            deviceDisplayName = "CH340"
        )
        val serialJson = AppTypeConverters.fromSerialConfig(serial)
        assertEquals(serial, AppTypeConverters.toSerialConfig(serialJson))
        assertNull(AppTypeConverters.fromSerialConfig(null))
        assertNull(AppTypeConverters.toSerialConfig("{malformed json"))

        val telnet = TelnetConfig(useTls = true, verifyTlsCertificate = false)
        assertEquals(telnet, AppTypeConverters.toTelnetConfig(AppTypeConverters.fromTelnetConfig(telnet)))
        assertNull(AppTypeConverters.toTelnetConfig(""))

        val mosh = MoshConfig(udpPortRange = "60010:60020", enableLocalEchoPrediction = false)
        assertEquals(mosh, AppTypeConverters.toMoshConfig(AppTypeConverters.fromMoshConfig(mosh)))
        assertNull(AppTypeConverters.toMoshConfig("invalid"))

        assertNull(AppTypeConverters.fromAntiIdleMode(null))
        assertNull(AppTypeConverters.toAntiIdleMode(null))
        assertNull(AppTypeConverters.toAntiIdleMode("INVALID_MODE"))
        for (mode in AntiIdleMode.entries) {
            assertEquals(mode, AppTypeConverters.toAntiIdleMode(AppTypeConverters.fromAntiIdleMode(mode)))
        }
    }
}
