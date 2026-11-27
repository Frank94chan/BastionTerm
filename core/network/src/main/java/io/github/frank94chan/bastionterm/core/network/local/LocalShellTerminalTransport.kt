package io.github.frank94chan.bastionterm.core.network.local

import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.TerminalTransportTelemetry
import io.github.frank94chan.bastionterm.core.network.transport.TerminalTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android 沙盒交互式本地 Shell 传输实现 (`/system/bin/sh`)。
 */
class LocalShellTerminalTransport(
    private val shellPath: String = "/system/bin/sh",
    private val workingDir: File? = null
) : TerminalTransport {

    override val protocol: ConnectionProtocol = ConnectionProtocol.LOCAL_SHELL
    override val supportsSftp: Boolean = false
    override val supportsPortForwarding: Boolean = false

    private val connectedFlag = AtomicBoolean(false)
    override val isConnected: Boolean
        get() = connectedFlag.get() && process?.isAlive == true

    private val _telemetryFlow = MutableStateFlow(
        TerminalTransportTelemetry(
            protocol = ConnectionProtocol.LOCAL_SHELL,
            isCleartext = false,
            detailText = "沙盒 Local Shell"
        )
    )
    override val telemetryFlow: StateFlow<TerminalTransportTelemetry> = _telemetryFlow.asStateFlow()

    @Volatile
    private var process: Process? = null
    @Volatile
    private var outputStream: OutputStream? = null

    private val writeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "local-shell-writer").apply { isDaemon = true }
    }

    override suspend fun connect(
        termType: String,
        columns: Int,
        rows: Int,
        onOutputBytes: (ByteArray, Int) -> Unit,
        onProgress: ((String) -> Unit)?
    ) {
        withContext(Dispatchers.IO) {
            onProgress?.invoke("[1/1] 正在启动本地交互 Shell ($shellPath)...")
            val resolvedShell = listOf(shellPath, "/system/bin/sh", "/bin/sh")
                .firstOrNull { File(it).canExecute() }
                ?: shellPath
            val pb = ProcessBuilder(resolvedShell, "-i")
            pb.redirectErrorStream(true)
            workingDir?.takeIf { it.exists() && it.isDirectory }?.let { pb.directory(it) }
            pb.environment().apply {
                put("TERM", termType)
                put("COLUMNS", columns.coerceAtLeast(20).toString())
                put("LINES", rows.coerceAtLeast(6).toString())
                workingDir?.let { put("HOME", it.absolutePath) }
            }
            val started = pb.start()
            process = started
            outputStream = started.outputStream
            connectedFlag.set(true)
        }
        onProgress?.invoke("[✔] 本地沙盒 Shell 已启动（受 Android 应用沙盒权限约束）。")
    }

    suspend fun runReadLoop(onOutputBytes: (ByteArray, Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val stream = process?.inputStream ?: return@withContext false
        val buffer = ByteArray(4096)
        var errored = false
        try {
            while (kotlin.coroutines.coroutineContext.isActive && connectedFlag.get()) {
                val read = stream.read(buffer)
                if (read > 0) {
                    onOutputBytes(buffer, read)
                } else if (read == -1) {
                    break
                }
            }
        } catch (_: Throwable) {
            errored = true
        }
        connectedFlag.set(false)
        errored
    }

    override fun write(data: ByteArray) {
        if (!isConnected || writeExecutor.isShutdown) return
        val copy = data.copyOf()
        writeExecutor.execute {
            runCatching {
                val normalized = copy.map { b ->
                    if (b == '\r'.code.toByte()) '\n'.code.toByte() else b
                }.toByteArray()
                outputStream?.apply {
                    write(normalized)
                    flush()
                }
            }
        }
    }

    override fun resizePty(columns: Int, rows: Int, widthPx: Int, heightPx: Int) {
        // 标准无 PTY 管道不注入 stty 命令以防干扰交互输入
    }

    override fun disconnect() {
        connectedFlag.set(false)
        val p = process
        process = null
        runCatching { outputStream?.close() }
        outputStream = null
        p?.destroy()
        runCatching {
            if (p != null && p.isAlive) {
                p.destroyForcibly()
            }
        }
        try {
            writeExecutor.shutdown()
            if (!writeExecutor.awaitTermination(200, TimeUnit.MILLISECONDS)) {
                writeExecutor.shutdownNow()
            }
        } catch (_: Throwable) {
            writeExecutor.shutdownNow()
        }
    }
}
