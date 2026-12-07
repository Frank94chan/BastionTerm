package io.github.frank94chan.bastionterm.feature.terminal.sftp

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class LocalPickedFileMeta(
    val displayName: String,
    val sizeBytes: Long
)

interface SftpStreamGateway {
    fun inspectLocalUri(uriString: String): LocalPickedFileMeta
    fun openInputStream(uriString: String): InputStream?
    fun openOutputStream(uriString: String): OutputStream?
}

@Singleton
class AndroidSftpStreamGateway @Inject constructor(
    @ApplicationContext private val context: Context
) : SftpStreamGateway {

    override fun inspectLocalUri(uriString: String): LocalPickedFileMeta {
        val uri = Uri.parse(uriString)
        var name: String? = null
        var size: Long = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val fallbackName = "upload_${System.currentTimeMillis()}"
        val rawName = name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: fallbackName
        val safeName = sanitizePickedFileName(rawName) ?: fallbackName
        return LocalPickedFileMeta(
            displayName = safeName,
            sizeBytes = size
        )
    }

    private fun sanitizePickedFileName(rawName: String): String? {
        val base = rawName.replace('\\', '/').substringAfterLast('/').trim()
        if (base.isEmpty() || base == "." || base == ".." || base.contains("..")) {
            return null
        }
        val cleaned = base.filter { it != '\u0000' && it.code >= 0x20 }
        return cleaned.takeIf { it.isNotEmpty() && it != "." && it != ".." }
    }

    override fun openInputStream(uriString: String): InputStream? {
        return context.contentResolver.openInputStream(Uri.parse(uriString))
    }

    override fun openOutputStream(uriString: String): OutputStream? {
        return context.contentResolver.openOutputStream(Uri.parse(uriString))
    }
}
