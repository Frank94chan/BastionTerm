package io.github.frank94chan.bastionterm.core.database

import android.content.Context
import android.util.Log
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets

/**
 * SQLCipher 数据库兼容性与无损迁移器：
 * 1. 统一格式化标准 SQLCipher Raw Key ("x'<64hex>'", 67 bytes US-ASCII) 避免 256k PBKDF2 重复推导及明文迁移不匹配；
 * 2. 支持旧版明文 SQLite 平滑加密导出；
 * 3. 支持历史采用 32B 二进制口令 (PBKDF2) 加密的旧测试库在启动时无损在线 PRAGMA rekey 升级至 Raw Key。
 */
object SqlCipherMigrator {

    private const val TAG = "SqlCipherMigrator"
    private val HEX_ASCII = "0123456789abcdef".toByteArray(StandardCharsets.US_ASCII)

    /**
     * 将 32 字节 (256-bit) 主密钥格式化为 SQLCipher 原生 Raw Key 字节数组 ("x'<64hex>'")，
     * 全程在字节数组完成编码，避免在 JVM 堆中创建不可变 String 副本。
     */
    @JvmStatic
    fun formatRawKey(dbKey: ByteArray?): ByteArray {
        require(dbKey != null && dbKey.size == 32) {
            "SQLCipher Raw Key 必须为精确 32 字节 (256-bit)，当前: ${dbKey?.size ?: 0}"
        }
        val out = ByteArray(67)
        out[0] = 'x'.code.toByte()
        out[1] = '\''.code.toByte()
        var pos = 2
        for (b in dbKey) {
            val v = b.toInt() and 0xFF
            out[pos++] = HEX_ASCII[v ushr 4]
            out[pos++] = HEX_ASCII[v and 0x0F]
        }
        out[pos] = '\''.code.toByte()
        return out
    }

    /**
     * 判断数据库文件是否为未加密的普通 SQLite 明文数据库
     */
    @JvmStatic
    fun isPlaintextDatabase(file: File?): Boolean {
        if (file == null || !file.exists() || file.length() < 16) {
            return false
        }
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(16)
                val read = fis.read(header)
                if (read == 16) {
                    val magic = String(header, StandardCharsets.US_ASCII)
                    magic.startsWith("SQLite format 3")
                } else {
                    false
                }
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * 将旧版明文 SQLite 数据库平滑无损迁移为 SQLCipher 加密数据库
     */
    @JvmStatic
    fun tryMigratePlaintextToEncrypted(
        context: Context,
        dbFile: File,
        dbKey: ByteArray?
    ): Boolean {
        if (dbKey == null || dbKey.size != 32) return false
        if (!isPlaintextDatabase(dbFile)) return false

        Log.i(TAG, "检测到旧版明文 SQLite 数据库，正在启动 SQLCipher Raw Key 无损迁移...")
        val parentDir = dbFile.parentFile ?: return false
        val backupPlaintext = File(parentDir, "${dbFile.name}.plaintext_bak")
        val encryptedTemp = File(parentDir, "${dbFile.name}.encrypted_tmp")

        if (backupPlaintext.exists()) backupPlaintext.delete()
        if (encryptedTemp.exists()) encryptedTemp.delete()

        try {
            System.loadLibrary("sqlcipher")
        } catch (t: Throwable) {
            Log.e(TAG, "加载 sqlcipher 动态库失败", t)
            return false
        }

        var sourcePlaintextDb: SQLiteDatabase? = null
        try {
            if (!dbFile.renameTo(backupPlaintext)) {
                Log.e(TAG, "重命名原明文数据库失败")
                return false
            }

            sourcePlaintextDb = SQLiteDatabase.openOrCreateDatabase(
                backupPlaintext.absolutePath,
                "",
                null,
                null
            )

            val keyHex = bytesToHex(dbKey)
            val targetPath = encryptedTemp.absolutePath.replace("'", "''")
            sourcePlaintextDb.rawExecSQL("ATTACH DATABASE '$targetPath' AS encrypted KEY \"x'$keyHex'\";")
            sourcePlaintextDb.rawExecSQL("SELECT sqlcipher_export('encrypted');")
            sourcePlaintextDb.rawExecSQL("DETACH DATABASE encrypted;")

            sourcePlaintextDb.close()
            sourcePlaintextDb = null

            if (encryptedTemp.exists() && encryptedTemp.length() > 0 && !isPlaintextDatabase(encryptedTemp)) {
                if (encryptedTemp.renameTo(dbFile)) {
                    Log.i(TAG, "SQLCipher 明文迁移成功！已完成 Raw Key 加密定型。")
                    backupPlaintext.delete()
                    return true
                }
            }
            throw IllegalStateException("加密目标文件重命名失败")
        } catch (t: Throwable) {
            Log.e(TAG, "SQLCipher 无缝迁移遇到异常，回滚保留明文数据", t)
            try {
                sourcePlaintextDb?.close()
            } catch (_: Throwable) {}
            if (encryptedTemp.exists()) encryptedTemp.delete()
            if (backupPlaintext.exists()) {
                if (!dbFile.exists()) {
                    backupPlaintext.renameTo(dbFile)
                } else {
                    backupPlaintext.delete()
                }
            }
            return false
        }
    }

    /**
     * 兼容历史旧版 SupportOpenHelperFactory(byte[32]) (PBKDF2 路径) 建立的加密数据库：
     * 探测能否用旧 32B 二进制口令解锁；若成功则在事务安全状态下立即执行 PRAGMA rekey 永久转为标准 Raw Key。
     */
    @JvmStatic
    fun tryRekeyLegacyBinaryPassphraseToRawKey(
        context: Context,
        dbFile: File,
        legacyBinaryKey: ByteArray?
    ): Boolean {
        if (legacyBinaryKey == null || legacyBinaryKey.size != 32) return false
        if (!dbFile.exists() || isPlaintextDatabase(dbFile)) return false

        try {
            System.loadLibrary("sqlcipher")
        } catch (t: Throwable) {
            Log.e(TAG, "加载 sqlcipher 动态库失败", t)
            return false
        }

        var legacyDb: SQLiteDatabase? = null
        return try {
            legacyDb = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                legacyBinaryKey,
                null,
                SQLiteDatabase.OPEN_READWRITE,
                null
            )
            // 验证旧 PBKDF2 口令确实成功解开 sqlite_master
            legacyDb.rawQuery("SELECT count(*) FROM sqlite_master", null).use { cursor ->
                if (!cursor.moveToFirst()) {
                    throw IllegalStateException("Legacy DB 探针查询失败")
                }
            }
            try {
                legacyDb.rawExecSQL("PRAGMA wal_checkpoint(TRUNCATE);")
            } catch (_: Throwable) {}

            val keyHex = bytesToHex(legacyBinaryKey)
            legacyDb.rawExecSQL("PRAGMA rekey = \"x'$keyHex'\";")
            legacyDb.close()
            legacyDb = null
            Log.i(TAG, "旧版 PBKDF2 SQLCipher 数据库已无损在线 rekey 升级为 Raw Key 格式。")
            true
        } catch (t: Throwable) {
            Log.w(TAG, "旧版 PBKDF2 探针未能打开数据库 (非 PBKDF2 库或密钥不匹配): ${t.message}")
            false
        } finally {
            try {
                legacyDb?.close()
            } catch (_: Throwable) {}
        }
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }
}
