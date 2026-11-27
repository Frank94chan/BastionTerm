package io.github.frank94chan.bastionterm.feature.terminal.model

import io.github.frank94chan.bastionterm.core.model.UsbSerialDeviceDescriptor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveSerialSelectionPrompt(
    val devices: List<UsbSerialDeviceDescriptor>,
    val selection: CompletableDeferred<UsbSerialDeviceDescriptor?>
)

/**
 * 串口 USB 设备交互式选择协调器：
 * 当主机未绑定硬件或同时接入多台串口转换器时，弹出选择对话框。
 */
@Singleton
class SerialDeviceSelectionCoordinator @Inject constructor() {

    private val mutex = Mutex()
    private val _pendingPrompt = MutableStateFlow<ActiveSerialSelectionPrompt?>(null)
    val pendingPrompt: StateFlow<ActiveSerialSelectionPrompt?> = _pendingPrompt.asStateFlow()

    suspend fun requestSelection(
        devices: List<UsbSerialDeviceDescriptor>
    ): UsbSerialDeviceDescriptor? {
        return mutex.withLock {
            val deferred = CompletableDeferred<UsbSerialDeviceDescriptor?>()
            _pendingPrompt.value = ActiveSerialSelectionPrompt(devices, deferred)
            try {
                deferred.await()
            } finally {
                _pendingPrompt.value = null
            }
        }
    }

    fun select(device: UsbSerialDeviceDescriptor?) {
        val current = _pendingPrompt.value ?: return
        if (!current.selection.isCompleted) {
            current.selection.complete(device)
        }
        _pendingPrompt.value = null
    }
}
