package io.github.frank94chan.bastionterm.core.data.serial

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.domain.repository.ActiveSerialHandle
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SerialPortGateway
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.SerialFlowControl
import io.github.frank94chan.bastionterm.core.model.SerialParity
import io.github.frank94chan.bastionterm.core.model.SerialStopBits
import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.hoho.android.usbserial.util.SerialInputOutputManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android USB Host + usb-serial-for-android 串口设备网关：
 * 支持主流 CH34x / CP210x / FTDI / PL2303 / CDC-ACM 芯片识别、
 * Android 16 显式 PendingIntent 权限申请（配对抑锁防止指纹屏误弹出）以及异步字节流泵。
 */
@Singleton
class AndroidUsbSerialGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appLockRepository: AppLockRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : SerialPortGateway {

    companion object {
        private const val ACTION_USB_PERMISSION = "io.github.frank94chan.bastionterm.USB_SERIAL_PERMISSION"
        private const val PERMISSION_TIMEOUT_MS = 30_000L
        private const val WRITE_TIMEOUT_MS = 1000
    }

    private val usbManager: UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val _attachedDevicesFlow = MutableStateFlow<List<UsbSerialDeviceDescriptor>>(emptyList())
    override val attachedDevicesFlow: StateFlow<List<UsbSerialDeviceDescriptor>> =
        _attachedDevicesFlow.asStateFlow()

    private val hotplugReceiverRegistered = AtomicBoolean(false)

    init {
        registerHotplugObserverIfNeeded()
        refreshDevices()
    }

    private fun registerHotplugObserverIfNeeded() {
        if (!hotplugReceiverRegistered.compareAndSet(false, true)) return
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                if (action == UsbManager.ACTION_USB_DEVICE_ATTACHED ||
                    action == UsbManager.ACTION_USB_DEVICE_DETACHED
                ) {
                    refreshDevices()
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }
    }

    override fun refreshDevices(): List<UsbSerialDeviceDescriptor> {
        val manager = usbManager ?: run {
            _attachedDevicesFlow.value = emptyList()
            return emptyList()
        }
        val drivers = runCatching {
            UsbSerialProber.getDefaultProber().findAllDrivers(manager)
        }.getOrDefault(emptyList())

        val list = mutableListOf<UsbSerialDeviceDescriptor>()
        for (driver in drivers) {
            val device = driver.device
            val hasPerm = runCatching { manager.hasPermission(device) }.getOrDefault(false)
            val driverName = driver.javaClass.simpleName.removeSuffix("SerialDriver")
            val safeProduct = runCatching { device.productName }.getOrNull()
            val safeSerial = if (hasPerm) runCatching { device.serialNumber }.getOrNull() else null
            driver.ports.forEachIndexed { idx, _ ->
                list += UsbSerialDeviceDescriptor(
                    deviceId = device.deviceId,
                    vendorId = device.vendorId,
                    productId = device.productId,
                    portIndex = idx,
                    driverName = driverName.ifBlank { "USB-Serial" },
                    productName = safeProduct,
                    serialNumber = safeSerial,
                    hasPermission = hasPerm
                )
            }
        }
        _attachedDevicesFlow.value = list
        return list
    }

    override suspend fun requestPermission(deviceId: Int): Boolean = withContext(ioDispatcher) {
        val manager = usbManager ?: return@withContext false
        val driver = findDriverByDeviceId(manager, deviceId) ?: return@withContext false
        val device = driver.device
        if (manager.hasPermission(device)) {
            refreshDevices()
            return@withContext true
        }

        val deferred = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_USB_PERMISSION) return
                val targetDevice = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                if (targetDevice == null || targetDevice.deviceId == device.deviceId) {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    deferred.complete(granted || manager.hasPermission(device))
                }
            }
        }

        val permissionIntent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            device.deviceId,
            permissionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        appLockRepository.setSuppressNextBackgroundLock(true)
        try {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(ACTION_USB_PERMISSION),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            manager.requestPermission(device, pendingIntent)
            val granted = withTimeoutOrNull(PERMISSION_TIMEOUT_MS) { deferred.await() }
                ?: manager.hasPermission(device)
            refreshDevices()
            granted
        } finally {
            appLockRepository.setSuppressNextBackgroundLock(false)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    override suspend fun openConnection(
        descriptor: UsbSerialDeviceDescriptor,
        config: SerialConfig,
        onBytesReceived: (ByteArray, Int) -> Unit,
        onIoError: (Throwable) -> Unit
    ): ActiveSerialHandle = withContext(ioDispatcher) {
        val manager = usbManager ?: throw IllegalStateException("当前设备不支持 Android USB Host 服务")
        val driver = findDriverByDeviceId(manager, descriptor.deviceId)
            ?: throw IllegalStateException("未检测到目标 USB 串口设备 (${descriptor.label})，请检查 OTG 线缆连接")

        if (!manager.hasPermission(driver.device)) {
            val granted = requestPermission(descriptor.deviceId)
            if (!granted) {
                throw SecurityException("未获得 USB 串口设备访问权限")
            }
        }

        val port: UsbSerialPort = driver.ports.getOrNull(descriptor.portIndex)
            ?: driver.ports.firstOrNull()
            ?: throw IllegalStateException("目标 USB 设备不包含可用串口通道")

        val connection: UsbDeviceConnection = manager.openDevice(driver.device)
            ?: throw IllegalStateException("无法打开 USB 设备连接句柄")

        try {
            port.open(connection)
            port.setParameters(
                config.baudRate.coerceIn(300, 3_000_000),
                config.dataBits.coerceIn(5, 8),
                when (config.stopBits) {
                    SerialStopBits.ONE -> UsbSerialPort.STOPBITS_1
                    SerialStopBits.ONE_POINT_FIVE -> UsbSerialPort.STOPBITS_1_5
                    SerialStopBits.TWO -> UsbSerialPort.STOPBITS_2
                },
                when (config.parity) {
                    SerialParity.NONE -> UsbSerialPort.PARITY_NONE
                    SerialParity.ODD -> UsbSerialPort.PARITY_ODD
                    SerialParity.EVEN -> UsbSerialPort.PARITY_EVEN
                    SerialParity.MARK -> UsbSerialPort.PARITY_MARK
                    SerialParity.SPACE -> UsbSerialPort.PARITY_SPACE
                }
            )
            val targetFlow = when (config.flowControl) {
                SerialFlowControl.NONE -> UsbSerialPort.FlowControl.NONE
                SerialFlowControl.RTS_CTS -> UsbSerialPort.FlowControl.RTS_CTS
                SerialFlowControl.DTR_DSR -> UsbSerialPort.FlowControl.DTR_DSR
                SerialFlowControl.XON_XOFF -> UsbSerialPort.FlowControl.XON_XOFF
            }
            runCatching {
                if (port.supportedFlowControl.contains(targetFlow)) {
                    port.setFlowControl(targetFlow)
                }
            }
            runCatching { port.setDTR(true) }
            runCatching { port.setRTS(true) }

            val ioManager = SerialInputOutputManager(port, object : SerialInputOutputManager.Listener {
                override fun onNewData(data: ByteArray) {
                    if (data.isNotEmpty()) {
                        onBytesReceived(data, data.size)
                    }
                }

                override fun onRunError(e: Exception) {
                    onIoError(e)
                }
            }).apply {
                writeTimeout = WRITE_TIMEOUT_MS
            }
            ioManager.start()

            AndroidSerialHandle(port, connection, ioManager)
        } catch (t: Throwable) {
            runCatching { port.close() }
            runCatching { connection.close() }
            throw t
        }
    }

    private fun findDriverByDeviceId(manager: UsbManager, deviceId: Int): UsbSerialDriver? {
        return runCatching {
            UsbSerialProber.getDefaultProber().findAllDrivers(manager)
        }.getOrDefault(emptyList()).firstOrNull { it.device.deviceId == deviceId }
    }

    private class AndroidSerialHandle(
        private val port: UsbSerialPort,
        private val connection: UsbDeviceConnection,
        private val ioManager: SerialInputOutputManager
    ) : ActiveSerialHandle {
        private val closed = AtomicBoolean(false)

        override fun write(data: ByteArray) {
            if (closed.get() || data.isEmpty()) return
            ioManager.writeAsync(data)
        }

        override fun setDtrRts(dtr: Boolean, rts: Boolean) {
            if (closed.get()) return
            runCatching { port.setDTR(dtr) }
            runCatching { port.setRTS(rts) }
        }

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            runCatching { ioManager.stop() }
            runCatching { port.close() }
            runCatching { connection.close() }
        }
    }
}
