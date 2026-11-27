package io.github.frank94chan.bastionterm.core.network.sftp

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpProgressMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.Vector
import java.util.concurrent.atomic.AtomicBoolean

typealias RemoteFileItem = io.github.frank94chan.bastionterm.core.model.RemoteFileItem

class SftpClientManager(private val session: Session) {

    @Volatile
    private var sftpChannel: ChannelSftp? = null

    val isConnected: Boolean
        get() = sftpChannel?.isConnected == true

    suspend fun open() = withContext(Dispatchers.IO) {
        if (!session.isConnected) throw IllegalStateException("SSH 主会话未连接")
        if (sftpChannel?.isConnected == true) return@withContext
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(10000)
        sftpChannel = channel
    }

    suspend fun pwd(): String = withContext(Dispatchers.IO) {
        val channel = sftpChannel ?: throw IllegalStateException("SFTP 通道未就绪")
        channel.pwd() ?: "/"
    }

    suspend fun listFiles(remotePath: String): List<RemoteFileItem> = withContext(Dispatchers.IO) {
        val channel = sftpChannel ?: throw IllegalStateException("SFTP 通道未就绪")
        @Suppress("UNCHECKED_CAST")
        val entries = channel.ls(remotePath) as Vector<ChannelSftp.LsEntry>

        entries.filter { it.filename != "." && it.filename != ".." }.map { entry ->
            val fullPath = if (remotePath.endsWith("/")) "$remotePath${entry.filename}" else "$remotePath/${entry.filename}"
            val attrs = entry.attrs
            RemoteFileItem(
                name = entry.filename,
                path = fullPath,
                sizeBytes = attrs.size,
                isDirectory = attrs.isDir,
                isSymlink = attrs.isLink,
                permissions = attrs.permissionsString,
                lastModifiedEpochSec = attrs.mTime.toLong()
            )
        }
    }

    suspend fun downloadFile(
        remotePath: String,
        outputStream: OutputStream,
        offset: Long = 0,
        cancelSignal: AtomicBoolean? = null,
        onProgress: (bytesTransferred: Long) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val channel = sftpChannel ?: throw IllegalStateException("SFTP 通道未就绪")
        val monitor = object : SftpProgressMonitor {
            private var transferred = offset
            override fun init(op: Int, src: String?, dest: String?, max: Long) {}
            override fun count(count: Long): Boolean {
                if (cancelSignal?.get() == true) {
                    return false
                }
                transferred += count
                onProgress(transferred)
                return cancelSignal?.get() != true
            }
            override fun end() {}
        }
        val mode = if (offset > 0L) ChannelSftp.RESUME else ChannelSftp.OVERWRITE
        channel.get(remotePath, outputStream, monitor, mode, offset)
    }

    suspend fun uploadFile(
        inputStream: InputStream,
        remotePath: String,
        offset: Long = 0,
        cancelSignal: AtomicBoolean? = null,
        onProgress: (bytesTransferred: Long) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val channel = sftpChannel ?: throw IllegalStateException("SFTP 通道未就绪")
        if (offset > 0) {
            var remaining = offset
            val discardBuf = ByteArray(8192)
            while (remaining > 0) {
                if (cancelSignal?.get() == true) {
                    throw java.util.concurrent.CancellationException("用户取消上传")
                }
                val skipped = inputStream.skip(remaining)
                if (skipped > 0) {
                    remaining -= skipped
                } else {
                    val toRead = minOf(remaining, discardBuf.size.toLong()).toInt()
                    val read = inputStream.read(discardBuf, 0, toRead)
                    if (read <= 0) break
                    remaining -= read
                }
            }
        }
        val monitor = object : SftpProgressMonitor {
            private var transferred = offset
            override fun init(op: Int, src: String?, dest: String?, max: Long) {}
            override fun count(count: Long): Boolean {
                if (cancelSignal?.get() == true) {
                    return false
                }
                transferred += count
                onProgress(transferred)
                return cancelSignal?.get() != true
            }
            override fun end() {}
        }
        val mode = if (offset > 0L) ChannelSftp.RESUME else ChannelSftp.OVERWRITE
        channel.put(inputStream, remotePath, monitor, mode)
    }

    suspend fun chmod(remotePath: String, permissionsOctal: Int) = withContext(Dispatchers.IO) {
        val channel = sftpChannel ?: throw IllegalStateException("SFTP 通道未就绪")
        channel.chmod(permissionsOctal, remotePath)
    }

    suspend fun rename(oldPath: String, newPath: String) = withContext(Dispatchers.IO) {
        val channel = sftpChannel ?: throw IllegalStateException("SFTP 通道未就绪")
        channel.rename(oldPath, newPath)
    }

    suspend fun deleteFile(remotePath: String) = withContext(Dispatchers.IO) {
        val channel = sftpChannel ?: throw IllegalStateException("SFTP 通道未就绪")
        channel.rm(remotePath)
    }

    suspend fun deleteFileOrDir(remotePath: String, isDirectory: Boolean) = withContext(Dispatchers.IO) {
        val channel = sftpChannel ?: throw IllegalStateException("SFTP 通道未就绪")
        if (!isDirectory) {
            channel.rm(remotePath)
        } else {
            deleteDirectoryRecursive(channel, remotePath)
        }
    }

    private fun deleteDirectoryRecursive(channel: ChannelSftp, dirPath: String) {
        @Suppress("UNCHECKED_CAST")
        val entries = channel.ls(dirPath) as Vector<ChannelSftp.LsEntry>
        for (entry in entries) {
            if (entry.filename == "." || entry.filename == "..") continue
            val childPath = if (dirPath.endsWith("/")) "$dirPath${entry.filename}" else "$dirPath/${entry.filename}"
            if (entry.attrs.isDir && !entry.attrs.isLink) {
                deleteDirectoryRecursive(channel, childPath)
            } else {
                channel.rm(childPath)
            }
        }
        channel.rmdir(dirPath)
    }

    suspend fun makeDirectory(remotePath: String) = withContext(Dispatchers.IO) {
        val channel = sftpChannel ?: throw IllegalStateException("SFTP 通道未就绪")
        channel.mkdir(remotePath)
    }

    fun close() {
        try {
            sftpChannel?.disconnect()
        } catch (_: Exception) {
        } finally {
            sftpChannel = null
        }
    }
}
