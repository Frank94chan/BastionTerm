package io.github.frank94chan.bastionterm.core.database

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 数据库主密钥获取或 Keystore 解包失败异常（明确区分 Keystore 失效与普通 SQL 异常，严禁覆盖现有密钥）。
 */
class DatabaseKeyException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

/**
 * 数据库加密主密钥提供者 (SQLCipher Database Master Key Provider)
 * 采用 Android Keystore 硬件级 TEE/StrongBox 保护，生成并安全存储 256 位高强度数据库加密口令。
 */
object DatabaseKeyProvider {

    private const val TAG = "DatabaseKeyProvider"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "BastionTermDatabaseMasterKey"
    private const val PREFS_NAME = "bastionterm_db_sec_prefs"
    private const val PREF_ENCRYPTED_DB_KEY = "encrypted_db_key_hex"
    private const val PREF_DB_KEY_IV = "db_key_iv_hex"
    private const val GCM_TAG_LENGTH_BITS = 128

    @Synchronized
    fun getOrCreateDatabaseKey(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encryptedHex = prefs.getString(PREF_ENCRYPTED_DB_KEY, null)
        val ivHex = prefs.getString(PREF_DB_KEY_IV, null)

        val masterKey = try {
            getOrCreateMasterKey()
        } catch (t: Throwable) {
            throw DatabaseKeyException("初始化或读取 Android Keystore 硬件主密钥失败", t)
        }

        if (encryptedHex != null && ivHex != null) {
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val iv = hexToBytes(ivHex)
                val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
                cipher.init(Cipher.DECRYPT_MODE, masterKey, spec)
                val decrypted = cipher.doFinal(hexToBytes(encryptedHex))
                if (decrypted.size == 32) {
                    return decrypted
                }
                throw DatabaseKeyException("解密得到的数据库主密钥长度异常: ${decrypted.size} bytes")
            } catch (t: Throwable) {
                if (t is DatabaseKeyException) throw t
                Log.e(TAG, "Android Keystore 解密数据库主密钥失败，已拒绝覆盖现有密钥", t)
                throw DatabaseKeyException("Android Keystore 解密数据库主密钥失败，已阻止覆盖现有密钥以防数据丢失", t)
            }
        }

        // 仅在首次初始化（尚无历史密文密钥）时生成高强度 256 位 (32 字节) 随机口令
        val random = SecureRandom()
        val newDbKey = ByteArray(32)
        random.nextBytes(newDbKey)

        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, masterKey)
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(newDbKey)

            val persisted = prefs.edit()
                .putString(PREF_ENCRYPTED_DB_KEY, bytesToHex(encryptedBytes))
                .putString(PREF_DB_KEY_IV, bytesToHex(iv))
                .commit()
            if (!persisted) {
                throw DatabaseKeyException("持久化数据库加密主密钥失败")
            }
        } catch (t: Throwable) {
            if (t is DatabaseKeyException) throw t
            Log.e(TAG, "加密并持久化数据库主密钥失败", t)
            throw DatabaseKeyException("无法使用 Android Keystore 安全持久化数据库主密钥", t)
        }

        return newDbKey
    }

    @Synchronized
    fun resetCorruptedKey(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cleared = prefs.edit()
            .remove(PREF_ENCRYPTED_DB_KEY)
            .remove(PREF_DB_KEY_IV)
            .commit()
        if (!cleared) {
            Log.w(TAG, "同步清空损坏主密钥持久化条目返回 false")
        }
        try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "清理损坏 Keystore 条目时发生非致命异常: ${t.message}")
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
        keyStore.load(null)

        if (keyStore.containsAlias(KEY_ALIAS)) {
            val entry = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
            if (entry != null) {
                return entry.secretKey
            }
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    private fun hexToBytes(hex: String): ByteArray {
        val len = hex.length
        val data = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            data[i / 2] = ((Character.digit(hex[i], 16) shl 4) + Character.digit(hex[i + 1], 16)).toByte()
            i += 2
        }
        return data
    }
}

