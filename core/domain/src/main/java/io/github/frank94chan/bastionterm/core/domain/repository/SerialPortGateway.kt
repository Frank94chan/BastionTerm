package io.github.frank94chan.bastionterm.core.domain.repository

import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor
import kotlinx.coroutines.flow.StateFlow

interface ActiveSerialHandle {
    fun write(data: ByteArray)
    fun setDtrRts(dtr: Boolean, rts: Boolean)
    fun close()
}

/**
 * 纯 JVM 串口设备发现、USB OTG 权限申请与读写契约接口。
 */
interface SerialPortGateway {
    val attachedDevicesFlow: StateFlow<List<UsbSerialDeviceDescriptor>>

    fun refreshDevices(): List<UsbSerialDeviceDescriptor>

    suspend fun requestPermission(deviceId: Int): Boolean

    suspend fun openConnection(
        descriptor: UsbSerialDeviceDescriptor,
        config: SerialConfig,
        onBytesReceived: (ByteArray, Int) -> Unit,
        onIoError: (Throwable) -> Unit
    ): ActiveSerialHandle
}
