package io.github.frank94chan.bastionterm.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class SerialParity {
    NONE,
    ODD,
    EVEN,
    MARK,
    SPACE
}

@Serializable
enum class SerialStopBits {
    ONE,
    ONE_POINT_FIVE,
    TWO
}

@Serializable
enum class SerialFlowControl {
    NONE,
    RTS_CTS,
    DTR_DSR,
    XON_XOFF
}

@Serializable
data class SerialConfig(
    val baudRate: Int = 115200,
    val dataBits: Int = 8,
    val stopBits: SerialStopBits = SerialStopBits.ONE,
    val parity: SerialParity = SerialParity.NONE,
    val flowControl: SerialFlowControl = SerialFlowControl.NONE,
    val localEcho: Boolean = false,
    val sendCrLf: Boolean = true,
    val preferredVendorId: Int? = null,
    val preferredProductId: Int? = null,
    val preferredSerialNumber: String? = null,
    val deviceDisplayName: String? = null
) {
    fun formatSummary(): String {
        val parityChar = when (parity) {
            SerialParity.NONE -> 'N'
            SerialParity.ODD -> 'O'
            SerialParity.EVEN -> 'E'
            SerialParity.MARK -> 'M'
            SerialParity.SPACE -> 'S'
        }
        val stopStr = when (stopBits) {
            SerialStopBits.ONE -> "1"
            SerialStopBits.ONE_POINT_FIVE -> "1.5"
            SerialStopBits.TWO -> "2"
        }
        return "$baudRate $dataBits$parityChar$stopStr"
    }
}

@Serializable
data class TelnetConfig(
    val useTls: Boolean = false,
    val verifyTlsCertificate: Boolean = true
)

@Serializable
data class MoshConfig(
    val udpPortRange: String = "60000:61000",
    val enableLocalEchoPrediction: Boolean = true
)

data class UsbSerialDeviceDescriptor(
    val deviceId: Int,
    val vendorId: Int,
    val productId: Int,
    val portIndex: Int,
    val driverName: String,
    val productName: String?,
    val serialNumber: String?,
    val hasPermission: Boolean
) {
    val label: String
        get() = buildString {
            append(productName?.takeIf { it.isNotBlank() } ?: driverName)
            append(" (")
            append(String.format("%04X:%04X", vendorId, productId))
            if (!serialNumber.isNullOrBlank()) {
                append(" · ")
                append(serialNumber.take(12))
            }
            append(")")
        }
}

data class TerminalTransportTelemetry(
    val protocol: ConnectionProtocol = ConnectionProtocol.SSH2,
    val rttMs: Long? = null,
    val packetLossPercent: Float? = null,
    val roamingCount: Int = 0,
    val isCleartext: Boolean = false,
    val serialBaudRate: Int? = null,
    val detailText: String? = null
)
