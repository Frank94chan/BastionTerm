package io.github.frank94chan.bastionterm.core.designsystem.font

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

data class TerminalFontItem(
    val name: String,
    val isCustom: Boolean = false,
    val filePath: String? = null
)

/**
 * 全局终端字体共享仓库：位于 :core:designsystem 供 :feature:terminal 与 :feature:hosts 共用同一字体源，
 * 杜绝跨模块各自维护脱节列表。
 */
object TerminalFontRepository {

    private const val MAX_FONT_FILE_BYTES = 32 * 1024 * 1024

    val BUILTIN_FONTS = listOf(
        TerminalFontItem(TerminalFontDefaults.SYSTEM_MONOSPACE)
    )

    private val typefaceCache = ConcurrentHashMap<String, Typeface>()

    fun getTypeface(context: Context, fontName: String?): Typeface {
        val targetName = fontName?.trim().takeUnless { it.isNullOrBlank() }
            ?: TerminalFontDefaults.SYSTEM_MONOSPACE
        if (targetName == TerminalFontDefaults.SYSTEM_MONOSPACE || targetName.equals("Monospace", ignoreCase = true)) {
            return Typeface.MONOSPACE
        }
        return typefaceCache.getOrPut(targetName) {
            loadTypeface(context, targetName)
        }
    }

    private fun loadTypeface(context: Context, name: String): Typeface {
        val safeName = sanitizeFontBaseName(name)
        if (safeName.isEmpty()) return Typeface.MONOSPACE

        val customFontsDir = File(context.filesDir, "fonts")
        if (!customFontsDir.exists() || !customFontsDir.isDirectory) {
            return Typeface.MONOSPACE
        }

        val canonicalBase = runCatching { customFontsDir.canonicalPath }.getOrNull() ?: return Typeface.MONOSPACE
        val candidates = listOf(
            File(customFontsDir, safeName),
            File(customFontsDir, "$safeName.ttf"),
            File(customFontsDir, "$safeName.otf")
        )

        for (fontFile in candidates) {
            val canonicalFile = runCatching { fontFile.canonicalPath }.getOrNull() ?: continue
            if (!canonicalFile.startsWith(canonicalBase + File.separator)) continue
            if (fontFile.exists() && fontFile.isFile) {
                try {
                    return Typeface.createFromFile(fontFile)
                } catch (_: Exception) {
                }
            }
        }
        return Typeface.MONOSPACE
    }

    fun importCustomFont(context: Context, uri: Uri, customName: String): TerminalFontItem {
        val cleanName = sanitizeFontBaseName(customName)
        require(cleanName.isNotEmpty()) { "字体名称不能为空且不能包含路径分隔符" }

        val detectedExt = detectFontExtension(context, uri)
        val customFontsDir = File(context.filesDir, "fonts").apply { if (!exists()) mkdirs() }
        val canonicalBase = customFontsDir.canonicalPath
        val targetFile = File(customFontsDir, "$cleanName.$detectedExt")
        require(targetFile.canonicalPath.startsWith(canonicalBase + File.separator)) {
            "非法字体文件名路径校验失败"
        }

        val tempFile = File(customFontsDir, "$cleanName.$detectedExt.tmp")
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("无法读取所选字体文件流")
            stream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        total += read
                        require(total <= MAX_FONT_FILE_BYTES) {
                            "字体文件大小超过 32MB 上限"
                        }
                        output.write(buf, 0, read)
                    }
                }
            }

            require(isValidFontHeader(tempFile)) { "所选文件不是合法的 TTF 或 OTF 字体" }
            try {
                Typeface.createFromFile(tempFile)
            } catch (t: Throwable) {
                throw IllegalArgumentException("系统字体引擎无法解析该字体文件: ${t.localizedMessage}", t)
            }

            File(customFontsDir, "$cleanName.ttf").takeIf { it.exists() }?.delete()
            File(customFontsDir, "$cleanName.otf").takeIf { it.exists() }?.delete()
            check(tempFile.renameTo(targetFile)) { "保存校验后的字体文件失败" }
        } catch (t: Throwable) {
            if (tempFile.exists()) tempFile.delete()
            throw t
        }

        typefaceCache.remove(cleanName)
        return TerminalFontItem(
            name = cleanName,
            isCustom = true,
            filePath = targetFile.absolutePath
        )
    }

    fun deleteCustomFont(context: Context, fontName: String): Boolean {
        val safeName = sanitizeFontBaseName(fontName)
        if (safeName.isEmpty()) return false
        val customFontsDir = File(context.filesDir, "fonts")
        var removed = false
        for (ext in listOf("ttf", "otf")) {
            val f = File(customFontsDir, "$safeName.$ext")
            if (f.exists() && f.delete()) removed = true
        }
        typefaceCache.remove(safeName)
        return removed
    }

    fun getAvailableFonts(context: Context): List<TerminalFontItem> {
        val result = ArrayList<TerminalFontItem>(BUILTIN_FONTS)
        val customFontsDir = File(context.filesDir, "fonts")
        if (customFontsDir.exists() && customFontsDir.isDirectory) {
            customFontsDir.listFiles { f ->
                f.isFile && f.extension.lowercase() in listOf("ttf", "otf")
            }?.sortedBy { it.nameWithoutExtension.lowercase() }?.forEach { f ->
                result.add(
                    TerminalFontItem(
                        name = f.nameWithoutExtension,
                        isCustom = true,
                        filePath = f.absolutePath
                    )
                )
            }
        }
        return result
    }

    fun inferDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val cleaned = sanitizeFontBaseName(cursor.getString(idx).orEmpty())
                    if (cleaned.isNotEmpty()) return cleaned
                }
            }
        }
        return "CustomFont_${System.currentTimeMillis() % 10000}"
    }

    private fun sanitizeFontBaseName(raw: String): String {
        val stripped = raw
            .replace("..", "")
            .replace('/', '_')
            .replace('\\', '_')
            .trim()
            .removeSuffix(".ttf")
            .removeSuffix(".otf")
            .removeSuffix(".TTF")
            .removeSuffix(".OTF")
            .trim()
        return stripped.replace(Regex("[\\x00-\\x1f:*?\"<>|]"), "_").take(64)
    }

    private fun detectFontExtension(context: Context, uri: Uri): String {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        if (mime.contains("otf") || mime.contains("opentype")) return "otf"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx).orEmpty().lowercase()
                    if (name.endsWith(".otf")) return "otf"
                }
            }
        }
        if (uri.toString().lowercase().endsWith(".otf")) return "otf"
        return "ttf"
    }

    private fun isValidFontHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 12) return false
        return try {
            val header = ByteArray(4)
            file.inputStream().use { if (it.read(header) < 4) return false }
            val sigInt = ((header[0].toInt() and 0xFF) shl 24) or
                ((header[1].toInt() and 0xFF) shl 16) or
                ((header[2].toInt() and 0xFF) shl 8) or
                (header[3].toInt() and 0xFF)
            val ascii = String(header, Charsets.US_ASCII)
            sigInt == 0x00010000 || ascii == "OTTO" || ascii == "true" || ascii == "ttcf"
        } catch (_: Throwable) {
            false
        }
    }
}
