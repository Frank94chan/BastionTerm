package io.github.frank94chan.bastionterm.core.security.crypto

import io.github.frank94chan.bastionterm.core.common.SecurityUtils
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 安全导出容器打包与解包器 (.btvault)
 * 格式规范：
 * - 0x00..0x03: Magic Header (0x42545654 = "BTVT")
 * - 0x04..0x05: Version (0x0001)
 * - 0x06: KDF Type (0x01 = Argon2id, 0x02 = PBKDF2-HMAC-SHA512)
 * - 0x07: Cipher Type (0x01 = AES-256-GCM, 0x02 = ChaCha20-Poly1305)
 * - 0x08..0x27: Salt (32 Bytes)
 * - 0x28..0x33: IV / Nonce (12 Bytes)
 * - 0x34..0x37: Payload Length (Int32)
 * - 0x38..EOF: Encrypted Payload + AEAD Auth Tag
 *
 * 核心安全加固：
 * - 头部 56 字节明文元数据强制绑定 AEAD 附加认证数据 (AAD)，防御任何元数据篡改
 * - 主密码与派生密钥严格在 finally 块中深度物理清零，防内存 dump 泄露
 */
object SecureVaultPacker {
    const val MAGIC_HEADER: Int = 0x42545654 // "BTVT"
    const val FORMAT_VERSION: Short = 1

    // KDF 算法
    const val KDF_ARGON2ID: Byte = 1
    const val KDF_PBKDF2_SHA512: Byte = 2

    // AEAD 对称加密算法
    const val CIPHER_AES_GCM: Byte = 1
    const val CIPHER_CHACHA20_POLY1305: Byte = 2

    private const val HEADER_SIZE = 56
    private const val SALT_SIZE = 32
    private const val IV_SIZE = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val AEAD_TAG_SIZE_BYTES = 16
    private const val KEY_SIZE_BYTES = 32 // 256 bits

    // Argon2id 安全参数配置 (64MB 内存开销，4 轮迭代，2 并行度 - 防 GPU / ASIC 暴力破解)
    private const val ARGON2_ITERATIONS = 4
    private const val ARGON2_MEMORY_KB = 65536
    private const val ARGON2_PARALLELISM = 2

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    /**
     * 将导出数据载荷使用主密码加密打包为二进制字节数组
     */
    fun pack(
        payload: ExportVaultPayload,
        masterPassword: CharArray,
        cipherType: Byte = CIPHER_AES_GCM
    ): ByteArray {
        val jsonString = json.encodeToString(payload)
        val plainBytes = jsonString.toByteArray(Charsets.UTF_8)
        try {
            return packRaw(plainBytes, masterPassword, cipherType)
        } finally {
            SecurityUtils.wipe(plainBytes)
        }
    }

    /**
     * 将二进制包通过主密码解密还原为 ExportVaultPayload 对象
     */
    fun unpack(vaultBytes: ByteArray, masterPassword: CharArray): ExportVaultPayload {
        val decryptedBytes = unpackRaw(vaultBytes, masterPassword)
        try {
            val jsonString = String(decryptedBytes, Charsets.UTF_8)
            return json.decodeFromString(jsonString)
        } finally {
            SecurityUtils.wipe(decryptedBytes)
        }
    }

    fun packRaw(
        plainBytes: ByteArray,
        masterPassword: CharArray,
        cipherType: Byte = CIPHER_AES_GCM
    ): ByteArray {
        require(masterPassword.isNotEmpty()) { "导出主密码不能为空" }
        val secureRandom = SecureRandom()
        val salt = ByteArray(SALT_SIZE).apply { secureRandom.nextBytes(this) }
        val iv = ByteArray(IV_SIZE).apply { secureRandom.nextBytes(this) }

        // AEAD 密文大小 = 明文长度 + 16 字节认证标签
        val cipherTextSize = plainBytes.size + AEAD_TAG_SIZE_BYTES

        // 预先组装规范的 56 字节头部，作为 AEAD AAD 附加认证数据
        val headerOut = ByteArrayOutputStream(HEADER_SIZE)
        DataOutputStream(headerOut).use { dos ->
            dos.writeInt(MAGIC_HEADER)
            dos.writeShort(FORMAT_VERSION.toInt())
            dos.writeByte(KDF_ARGON2ID.toInt())
            dos.writeByte(cipherType.toInt())
            dos.write(salt)
            dos.write(iv)
            dos.writeInt(cipherTextSize)
        }
        val headerBytes = headerOut.toByteArray()
        require(headerBytes.size == HEADER_SIZE) { "Header 尺寸异常: ${headerBytes.size}" }

        val derivedKey = deriveKeyArgon2id(masterPassword, salt)
        try {
            val encryptedBytes = when (cipherType) {
                CIPHER_AES_GCM -> {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    val keySpec = SecretKeySpec(derivedKey, "AES")
                    val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
                    cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec)
                    // 修复 HIGH-D04: 强制将 56 字节明文头部绑定为 AAD，防止元数据被中间人篡改
                    cipher.updateAAD(headerBytes)
                    cipher.doFinal(plainBytes)
                }
                CIPHER_CHACHA20_POLY1305 -> {
                    val cipher = Cipher.getInstance("ChaCha20-Poly1305")
                    val keySpec = SecretKeySpec(derivedKey, "ChaCha20")
                    val ivSpec = IvParameterSpec(iv)
                    cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)
                    // 修复 HIGH-D04: 绑定 AAD
                    cipher.updateAAD(headerBytes)
                    cipher.doFinal(plainBytes)
                }
                else -> throw IllegalArgumentException("不支持的对称加密算法类型: $cipherType")
            }

            val byteOut = ByteArrayOutputStream(HEADER_SIZE + encryptedBytes.size)
            byteOut.write(headerBytes)
            byteOut.write(encryptedBytes)
            return byteOut.toByteArray()
        } finally {
            SecurityUtils.wipe(derivedKey)
        }
    }

    fun unpackRaw(vaultBytes: ByteArray, masterPassword: CharArray): ByteArray {
        require(vaultBytes.size >= HEADER_SIZE) { "无效的配置文件大小，损坏的数据包！" }

        val headerBytes = vaultBytes.copyOfRange(0, HEADER_SIZE)
        val byteIn = ByteArrayInputStream(headerBytes)
        val cipherType: Byte
        val salt: ByteArray
        val iv: ByteArray
        val payloadSize: Int

        DataInputStream(byteIn).use { dis ->
            val magic = dis.readInt()
            require(magic == MAGIC_HEADER) { "无效的配置文件头 (Magic Header Mismatch)" }
            val version = dis.readShort()
            require(version <= FORMAT_VERSION) { "不支持的配置文件版本: $version" }
            val kdfType = dis.readByte()
            require(kdfType == KDF_ARGON2ID) { "不支持的 KDF 算法: $kdfType" }
            cipherType = dis.readByte()

            salt = ByteArray(SALT_SIZE).also { dis.readFully(it) }
            iv = ByteArray(IV_SIZE).also { dis.readFully(it) }
            payloadSize = dis.readInt()
            require(payloadSize > 0 && payloadSize == vaultBytes.size - HEADER_SIZE) {
                "非法的数据长度定义: $payloadSize, 实际数据体大小: ${vaultBytes.size - HEADER_SIZE}"
            }
        }

        val encryptedBytes = vaultBytes.copyOfRange(HEADER_SIZE, HEADER_SIZE + payloadSize)
        val derivedKey = deriveKeyArgon2id(masterPassword, salt)
        try {
            return when (cipherType) {
                CIPHER_AES_GCM -> {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    val keySpec = SecretKeySpec(derivedKey, "AES")
                    val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
                    cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec)
                    // 修复 HIGH-D04: 绑定 56 字节 Header 作为 AAD 进行防篡改校验
                    cipher.updateAAD(headerBytes)
                    cipher.doFinal(encryptedBytes)
                }
                CIPHER_CHACHA20_POLY1305 -> {
                    val cipher = Cipher.getInstance("ChaCha20-Poly1305")
                    val keySpec = SecretKeySpec(derivedKey, "ChaCha20")
                    val ivSpec = IvParameterSpec(iv)
                    cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
                    // 修复 HIGH-D04: 绑定 AAD
                    cipher.updateAAD(headerBytes)
                    cipher.doFinal(encryptedBytes)
                }
                else -> throw IllegalArgumentException("不支持的对称解密算法类型: $cipherType")
            }
        } finally {
            SecurityUtils.wipe(derivedKey)
        }
    }

    private fun deriveKeyArgon2id(password: CharArray, salt: ByteArray): ByteArray {
        val passwordBytes = SecurityUtils.charsToUtf8Bytes(password)
        try {
            val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withIterations(ARGON2_ITERATIONS)
                .withMemoryAsKB(ARGON2_MEMORY_KB)
                .withParallelism(ARGON2_PARALLELISM)
                .withSalt(salt)

            val generator = Argon2BytesGenerator()
            generator.init(builder.build())

            val derivedKey = ByteArray(KEY_SIZE_BYTES)
            generator.generateBytes(passwordBytes, derivedKey, 0, KEY_SIZE_BYTES)
            return derivedKey
        } finally {
            SecurityUtils.wipe(passwordBytes)
        }
    }
}
