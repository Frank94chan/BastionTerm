package io.github.frank94chan.bastionterm.feature.terminal.model

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import io.github.frank94chan.bastionterm.core.network.ssh.SshConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 跨进程崩溃与 LMKD 容灾恢复加密存储引擎：
 * - 使用 Android Keystore AES-256-GCM 对会话历史快照进行全密文落盘，保护屏幕历史里的运维输出与账户信息；
 * - 所有写入通过单协程防抖异步执行于 Dispatchers.IO，零主线程阻塞。
 */
object SessionRecoveryStore {

    private const val TAG = "SessionRecoveryStore"
    private const val ENCRYPTED_SNAPSHOT_FILE = "session_recovery_snapshot.enc"
    private const val LEGACY_PLAINTEXT_FILE = "session_recovery_snapshot.json"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "BastionTermRecoverySnapshotKey"
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pendingSaveJob: Job? = null

    data class RecoverableSnapshot(
        val sessionId: String,
        val hostId: String,
        val hostLabel: String,
        val hostname: String,
        val port: Int,
        val username: String,
        val authType: String,
        val keyPairId: String?,
        val jumpHostId: String?,
        val customFont: String?,
        val colorSchemeName: String?,
        val fontSizeSp: Float,
        val bufferTailText: String,
        val timestamp: Long
    )

    private data class SnapshotRawPayload(
        val sessionId: String,
        val hostId: String,
        val hostLabel: String,
        val hostname: String,
        val port: Int,
        val username: String,
        val authType: String,
        val keyPairId: String?,
        val jumpHostId: String?,
        val customFont: String?,
        val colorSchemeName: String?,
        val fontSizeSp: Double,
        val sessionRef: TerminalSession
    )

    /**
     * 防抖异步加密保存当前活跃会话快照（供会话状态监听回调调用）
     */
    fun saveSnapshots(context: Context, sessions: List<TerminalSession>) {
        val appCtx = context.applicationContext
        val activePayloads = sessions.filter {
            it.connectionState is SshConnectionState.Connected || it.connectionState is SshConnectionState.Connecting
        }.map { s ->
            SnapshotRawPayload(
                sessionId = s.id,
                hostId = s.host.id,
                hostLabel = s.host.label,
                hostname = s.host.hostname,
                port = s.host.port,
                username = s.identity.username,
                authType = s.identity.authType.name,
                keyPairId = s.keyPair?.id,
                jumpHostId = s.host.jumpHostId,
                customFont = s.host.customFont,
                colorSchemeName = s.host.colorSchemeName,
                fontSizeSp = s.fontSizeSp.toDouble(),
                sessionRef = s
            )
        }

        pendingSaveJob?.cancel()
        if (activePayloads.isEmpty()) {
            ioScope.launch { clearSnapshots(appCtx) }
            return
        }

        pendingSaveJob = ioScope.launch {
            delay(400L)
            persistEncryptedPayloads(appCtx, activePayloads)
        }
    }

    private fun persistEncryptedPayloads(context: Context, payloads: List<SnapshotRawPayload>) {
        try {
            val jsonArray = JSONArray()
            val now = System.currentTimeMillis()
            for (p in payloads) {
                val tailText = p.sessionRef.buffer.getAllText(trimTrailingBlankLines = true)
                    .lines()
                    .takeLast(80)
                    .joinToString("\n")
                val obj = JSONObject().apply {
                    put("sessionId", p.sessionId)
                    put("hostId", p.hostId)
                    put("hostLabel", p.hostLabel)
                    put("hostname", p.hostname)
                    put("port", p.port)
                    put("username", p.username)
                    put("authType", p.authType)
                    put("keyPairId", p.keyPairId ?: "")
                    put("jumpHostId", p.jumpHostId ?: "")
                    put("customFont", p.customFont ?: "")
                    put("colorSchemeName", p.colorSchemeName ?: "")
                    put("fontSizeSp", p.fontSizeSp)
                    put("bufferTailText", tailText)
                    put("timestamp", now)
                }
                jsonArray.put(obj)
            }

            val plainBytes = jsonArray.toString().toByteArray(Charsets.UTF_8)
            val cipherBytes = encryptBytes(plainBytes)
            plainBytes.fill(0)

            val tmpFile = File(context.filesDir, "$ENCRYPTED_SNAPSHOT_FILE.tmp")
            val targetFile = File(context.filesDir, ENCRYPTED_SNAPSHOT_FILE)
            tmpFile.writeBytes(cipherBytes)
            if (targetFile.exists()) targetFile.delete()
            tmpFile.renameTo(targetFile)

            // 清理历史版本可能遗留的明文 JSON 快照
            File(context.filesDir, LEGACY_PLAINTEXT_FILE).takeIf { it.exists() }?.delete()
        } catch (t: Throwable) {
            Log.e(TAG, "加密写入会话容灾快照失败", t)
        }
    }

    /**
     * 读取解密最近一次保存的容灾快照（请在 IO 线程或协程 Dispatchers.IO 中调用）
     */
    fun loadSnapshots(context: Context): List<RecoverableSnapshot> {
        val encFile = File(context.filesDir, ENCRYPTED_SNAPSHOT_FILE)
        val jsonString: String = when {
            encFile.exists() && encFile.length() > GCM_IV_LEN -> {
                try {
                    val plain = decryptBytes(encFile.readBytes())
                    String(plain, Charsets.UTF_8).also { plain.fill(0) }
                } catch (t: Throwable) {
                    Log.w(TAG, "解密会话恢复快照失败，清理损坏快照: ${t.message}")
                    encFile.delete()
                    return emptyList()
                }
            }
            else -> {
                // 兼容读取并销毁最后一次历史明文快照
                val legacyFile = File(context.filesDir, LEGACY_PLAINTEXT_FILE)
                if (!legacyFile.exists()) return emptyList()
                try {
                    legacyFile.readText(Charsets.UTF_8).also { legacyFile.delete() }
                } catch (_: Throwable) {
                    legacyFile.delete()
                    return emptyList()
                }
            }
        }

        return try {
            val jsonArray = JSONArray(jsonString)
            val list = ArrayList<RecoverableSnapshot>(jsonArray.length())
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    RecoverableSnapshot(
                        sessionId = obj.optString("sessionId"),
                        hostId = obj.optString("hostId"),
                        hostLabel = obj.optString("hostLabel"),
                        hostname = obj.optString("hostname"),
                        port = obj.optInt("port", 22),
                        username = obj.optString("username"),
                        authType = obj.optString("authType"),
                        keyPairId = obj.optString("keyPairId").takeIf { it.isNotBlank() },
                        jumpHostId = obj.optString("jumpHostId").takeIf { it.isNotBlank() },
                        customFont = obj.optString("customFont").takeIf { it.isNotBlank() },
                        colorSchemeName = obj.optString("colorSchemeName").takeIf { it.isNotBlank() },
                        fontSizeSp = obj.optDouble("fontSizeSp", 14.0).toFloat(),
                        bufferTailText = obj.optString("bufferTailText"),
                        timestamp = obj.optLong("timestamp", 0L)
                    )
                )
            }
            list
        } catch (t: Throwable) {
            Log.w(TAG, "解析恢复快照 JSON 异常: ${t.message}")
            emptyList()
        }
    }

    fun hasRecoverableSnapshots(context: Context): Boolean {
        val enc = File(context.filesDir, ENCRYPTED_SNAPSHOT_FILE)
        val legacy = File(context.filesDir, LEGACY_PLAINTEXT_FILE)
        return (enc.exists() && enc.length() > GCM_IV_LEN) || (legacy.exists() && legacy.length() > 0)
    }

    fun clearSnapshots(context: Context) {
        pendingSaveJob?.cancel()
        try {
            File(context.filesDir, ENCRYPTED_SNAPSHOT_FILE).takeIf { it.exists() }?.delete()
            File(context.filesDir, LEGACY_PLAINTEXT_FILE).takeIf { it.exists() }?.delete()
        } catch (_: Throwable) {}
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val entry = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (entry != null) return entry.secretKey

        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        kg.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return kg.generateKey()
    }

    private fun encryptBytes(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        return ByteArrayOutputStream(iv.size + ct.size).apply {
            write(iv)
            write(ct)
        }.toByteArray()
    }

    private fun decryptBytes(packed: ByteArray): ByteArray {
        require(packed.size > GCM_IV_LEN) { "Invalid snapshot ciphertext length" }
        val iv = packed.copyOfRange(0, GCM_IV_LEN)
        val ct = packed.copyOfRange(GCM_IV_LEN, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ct)
    }
}
