package io.github.frank94chan.bastionterm.core.security.crypto

import io.github.frank94chan.bastionterm.core.model.KeyPair
import io.github.frank94chan.bastionterm.core.model.KeyType
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.AsymmetricKeyParameter
import org.bouncycastle.crypto.params.ECPrivateKeyParameters
import org.bouncycastle.crypto.params.ECPublicKeyParameters
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.params.RSAKeyParameters
import org.bouncycastle.crypto.params.RSAPrivateCrtKeyParameters
import org.bouncycastle.crypto.util.OpenSSHPrivateKeyUtil
import org.bouncycastle.crypto.util.OpenSSHPublicKeyUtil
import org.bouncycastle.crypto.util.PrivateKeyFactory
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.math.ec.FixedPointCombMultiplier
import org.bouncycastle.openssl.PEMEncryptedKeyPair
import org.bouncycastle.openssl.PEMKeyPair
import org.bouncycastle.openssl.PEMParser
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator
import org.bouncycastle.openssl.jcajce.JceOpenSSLPKCS8DecryptorProviderBuilder
import org.bouncycastle.openssl.jcajce.JceOpenSSLPKCS8EncryptorBuilder
import org.bouncycastle.openssl.jcajce.JcePEMDecryptorProviderBuilder
import org.bouncycastle.pkcs.PKCS8EncryptedPrivateKeyInfo
import org.bouncycastle.util.encoders.Base64
import org.bouncycastle.util.io.pem.PemReader
import org.bouncycastle.util.io.pem.PemWriter
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.StringReader
import java.io.StringWriter
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.util.UUID

class InvalidKeyPassphraseException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)

class UnsupportedPrivateKeyException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)

object KeyGeneratorHelper {

    private val bcProvider by lazy { BouncyCastleProvider() }

    /**
     * 在应用内生成密钥对并转换为标准 OpenSSH / PKCS#8 PEM 格式；
     * 当传入非空 passphrase 时，使用 PBES2 (AES-256-CBC) 真正加密持久化私钥内容。
     */
    fun generateKeyPair(
        alias: String,
        keyType: KeyType = KeyType.ED25519,
        keySizeBits: Int = 4096,
        comment: String = "bastionterm@android",
        passphrase: String? = null
    ): KeyPair {
        val id = UUID.randomUUID().toString()
        val random = SecureRandom()
        val cleanPassphrase = passphrase?.takeIf { it.isNotEmpty() }

        when (keyType) {
            KeyType.ED25519 -> {
                val generator = Ed25519KeyPairGenerator()
                generator.init(Ed25519KeyGenerationParameters(random))
                val keyPair = generator.generateKeyPair()

                val privParams = keyPair.private as Ed25519PrivateKeyParameters
                val pubParams = keyPair.public as Ed25519PublicKeyParameters

                val pubEncoded = OpenSSHPublicKeyUtil.encodePublicKey(pubParams)
                val pubBase64 = Base64.toBase64String(pubEncoded)
                val pubOpenSsh = "ssh-ed25519 $pubBase64 $comment"
                val fingerprint = calculateSha256Fingerprint(pubEncoded)

                val privPem = if (cleanPassphrase != null) {
                    val privInfo = PrivateKeyInfoFactory.createPrivateKeyInfo(privParams)
                    val jcaPrivate = JcaPEMKeyConverter().setProvider(bcProvider).getPrivateKey(privInfo)
                    encryptPkcs8PrivateKey(jcaPrivate, cleanPassphrase, random)
                } else {
                    val privEncoded = OpenSSHPrivateKeyUtil.encodePrivateKey(privParams)
                    formatOpenSshPrivateKey(privEncoded)
                }

                return KeyPair(
                    id = id,
                    alias = alias,
                    keyType = KeyType.ED25519,
                    privateKeyOpenSsh = privPem,
                    publicKeyOpenSsh = pubOpenSsh,
                    fingerprintSha256 = fingerprint,
                    passphrase = cleanPassphrase
                )
            }
            KeyType.RSA -> {
                val kpg = KeyPairGenerator.getInstance("RSA")
                kpg.initialize(keySizeBits, random)
                val pair = kpg.generateKeyPair()

                val pubKey = pair.public as RSAPublicKey
                val pubWireBytes = encodeRsaPublicKeyToOpenSshWire(pubKey)
                val pubBase64 = Base64.toBase64String(pubWireBytes)
                val pubOpenSsh = "ssh-rsa $pubBase64 $comment"
                val fingerprint = calculateSha256Fingerprint(pubWireBytes)

                val privPem = if (cleanPassphrase != null) {
                    encryptPkcs8PrivateKey(pair.private, cleanPassphrase, random)
                } else {
                    val privBase64 = Base64.toBase64String(pair.private.encoded)
                    "-----BEGIN PRIVATE KEY-----\n" +
                        privBase64.chunked(64).joinToString("\n") +
                        "\n-----END PRIVATE KEY-----"
                }

                return KeyPair(
                    id = id,
                    alias = alias,
                    keyType = KeyType.RSA,
                    privateKeyOpenSsh = privPem,
                    publicKeyOpenSsh = pubOpenSsh,
                    fingerprintSha256 = fingerprint,
                    passphrase = cleanPassphrase
                )
            }
            KeyType.ECDSA -> {
                val kpg = KeyPairGenerator.getInstance("EC")
                kpg.initialize(256, random)
                val pair = kpg.generateKeyPair()

                val pubKey = pair.public as ECPublicKey
                val pubWireBytes = encodeEcdsaPublicKeyToOpenSshWire(pubKey)
                val pubBase64 = Base64.toBase64String(pubWireBytes)
                val pubOpenSsh = "ecdsa-sha2-nistp256 $pubBase64 $comment"
                val fingerprint = calculateSha256Fingerprint(pubWireBytes)

                val privPem = if (cleanPassphrase != null) {
                    encryptPkcs8PrivateKey(pair.private, cleanPassphrase, random)
                } else {
                    val privBase64 = Base64.toBase64String(pair.private.encoded)
                    "-----BEGIN PRIVATE KEY-----\n" +
                        privBase64.chunked(64).joinToString("\n") +
                        "\n-----END PRIVATE KEY-----"
                }

                return KeyPair(
                    id = id,
                    alias = alias,
                    keyType = KeyType.ECDSA,
                    privateKeyOpenSsh = privPem,
                    publicKeyOpenSsh = pubOpenSsh,
                    fingerprintSha256 = fingerprint,
                    passphrase = cleanPassphrase
                )
            }
            KeyType.SK_ED25519,
            KeyType.SK_ECDSA,
            KeyType.POST_QUANTUM_HYBRID -> {
                throw UnsupportedOperationException(
                    "当前版本暂不支持在应用内生成 ${keyType.name} 硬件或后量子密钥，请使用 Ed25519、RSA 或 ECDSA。"
                )
            }
        }
    }

    private fun encryptPkcs8PrivateKey(
        privateKey: PrivateKey,
        passphrase: String,
        random: SecureRandom
    ): String {
        val encryptor = JceOpenSSLPKCS8EncryptorBuilder(NISTObjectIdentifiers.id_aes256_CBC)
            .setProvider(bcProvider)
            .setRandom(random)
            .setPassword(passphrase.toCharArray())
            .build()
        val pemObject = JcaPKCS8Generator(privateKey, encryptor).generate()
        val sw = StringWriter()
        PemWriter(sw).use { writer ->
            writer.writeObject(pemObject)
        }
        return sw.toString().trim()
    }

    /**
     * RFC 4253 OpenSSH RSA 公钥 Wire Format 编码 (ssh-rsa + e + n)
     */
    private fun encodeRsaPublicKeyToOpenSshWire(pubKey: RSAPublicKey): ByteArray {
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)
        val typeBytes = "ssh-rsa".toByteArray(Charsets.US_ASCII)
        dos.writeInt(typeBytes.size)
        dos.write(typeBytes)
        writeMpint(dos, pubKey.publicExponent)
        writeMpint(dos, pubKey.modulus)
        dos.flush()
        return baos.toByteArray()
    }

    /**
     * RFC 5656 OpenSSH ECDSA 公钥 Wire Format 编码 (ecdsa-sha2-nistp256 + nistp256 + Q-point)
     */
    private fun encodeEcdsaPublicKeyToOpenSshWire(pubKey: ECPublicKey): ByteArray {
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)
        val typeBytes = "ecdsa-sha2-nistp256".toByteArray(Charsets.US_ASCII)
        val curveBytes = "nistp256".toByteArray(Charsets.US_ASCII)
        dos.writeInt(typeBytes.size)
        dos.write(typeBytes)
        dos.writeInt(curveBytes.size)
        dos.write(curveBytes)

        val point = pubKey.w
        val x = point.affineX.toByteArray()
        val y = point.affineY.toByteArray()
        val qBytes = ByteArray(1 + 32 + 32)
        qBytes[0] = 0x04
        copyPadded(x, qBytes, 1, 32)
        copyPadded(y, qBytes, 33, 32)

        dos.writeInt(qBytes.size)
        dos.write(qBytes)
        dos.flush()
        return baos.toByteArray()
    }

    private fun writeMpint(dos: DataOutputStream, value: BigInteger) {
        val bytes = value.toByteArray()
        dos.writeInt(bytes.size)
        dos.write(bytes)
    }

    private fun copyPadded(src: ByteArray, dest: ByteArray, destOffset: Int, targetLen: Int) {
        val srcLen = src.size
        if (srcLen > targetLen) {
            System.arraycopy(src, srcLen - targetLen, dest, destOffset, targetLen)
        } else {
            System.arraycopy(src, 0, dest, destOffset + (targetLen - srcLen), srcLen)
        }
    }

    private fun formatOpenSshPrivateKey(encoded: ByteArray): String {
        val base64 = Base64.toBase64String(encoded)
        return "-----BEGIN OPENSSH PRIVATE KEY-----\n" +
            base64.chunked(64).joinToString("\n") +
            "\n-----END OPENSSH PRIVATE KEY-----"
    }

    /**
     * 计算符合 OpenSSH ssh-keygen -lf 规范的标准 SHA256 指纹
     */
    fun calculateSha256Fingerprint(publicKeyBytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(publicKeyBytes)
        val base64 = Base64.toBase64String(digest).trimEnd('=')
        return "SHA256:$base64"
    }

    data class ParsedKeyResult(
        val publicKeyOpenSsh: String,
        val fingerprintSha256: String,
        val keyType: KeyType
    )

    /**
     * 解析导入的私钥（支持 PKCS#1、加密 PKCS#1、PKCS#8、加密 PKCS#8、以及含或不含 Passphrase 的 OpenSSH 私钥），
     * 精确推导真实 OpenSSH 公钥与 SHA-256 指纹；解密失败或格式无效时直接抛出明确异常，绝不伪造返回值。
     */
    fun parsePrivateKey(
        privateKeyText: String,
        passphrase: String? = null,
        comment: String = "imported"
    ): ParsedKeyResult {
        val trimmed = privateKeyText.trim()
        if (trimmed.isBlank()) {
            throw UnsupportedPrivateKeyException("私钥内容不能为空")
        }
        val commentStr = if (comment.isBlank()) "imported" else comment.trim()
        val keyParam: AsymmetricKeyParameter = if (trimmed.contains("BEGIN OPENSSH PRIVATE KEY")) {
            parseOpenSshPrivateKey(trimmed, passphrase)
        } else {
            parsePemPrivateKey(trimmed, passphrase)
        }

        val (pubWire, keyType, keyAlgPrefix) = deriveOpenSshPublicWire(keyParam)
        val b64 = Base64.toBase64String(pubWire)
        return ParsedKeyResult(
            publicKeyOpenSsh = "$keyAlgPrefix $b64 $commentStr",
            fingerprintSha256 = calculateSha256Fingerprint(pubWire),
            keyType = keyType
        )
    }

    private fun parseOpenSshPrivateKey(pemText: String, passphrase: String?): AsymmetricKeyParameter {
        val pemObj = PemReader(StringReader(pemText)).use { it.readPemObject() }
            ?: throw UnsupportedPrivateKeyException("无效的 OpenSSH PEM 私钥结构")
        val passBytes = passphrase?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
        return try {
            OpenSSHPrivateKeyUtil.parsePrivateKeyBlob(pemObj.content, passBytes)
        } catch (t: Throwable) {
            val msg = t.message.orEmpty()
            when {
                msg.contains("passphrase required", ignoreCase = true) -> {
                    throw InvalidKeyPassphraseException("该 OpenSSH 私钥受口令保护，请填写 Passphrase 后重试。", t)
                }
                msg.contains("check values are not the same", ignoreCase = true) ||
                    msg.contains("decrypt", ignoreCase = true) -> {
                    throw InvalidKeyPassphraseException("OpenSSH 私钥口令 (Passphrase) 错误。", t)
                }
                else -> {
                    throw UnsupportedPrivateKeyException("OpenSSH 私钥解析失败: ${t.localizedMessage ?: "格式不支持"}", t)
                }
            }
        } finally {
            passBytes?.fill(0)
        }
    }

    private fun parsePemPrivateKey(pemText: String, passphrase: String?): AsymmetricKeyParameter {
        val obj = PEMParser(StringReader(pemText)).use { parser ->
            parser.readObject()
        } ?: throw UnsupportedPrivateKeyException("无法识别的 PEM 私钥格式，请粘贴标准的 PKCS#1 / PKCS#8 / OpenSSH 私钥。")

        val passChars = passphrase?.takeIf { it.isNotEmpty() }?.toCharArray()
        return try {
            when (obj) {
                is PEMEncryptedKeyPair -> {
                    if (passChars == null) {
                        throw InvalidKeyPassphraseException("该加密 PEM 私钥需要口令 (Passphrase) 解密。")
                    }
                    val decProv = JcePEMDecryptorProviderBuilder().setProvider(bcProvider).build(passChars)
                    val decrypted = try {
                        obj.decryptKeyPair(decProv)
                    } catch (t: Throwable) {
                        throw InvalidKeyPassphraseException("PEM 私钥口令 (Passphrase) 错误或加密套件不受支持。", t)
                    }
                    PrivateKeyFactory.createKey(decrypted.privateKeyInfo)
                }
                is PKCS8EncryptedPrivateKeyInfo -> {
                    if (passChars == null) {
                        throw InvalidKeyPassphraseException("该加密 PKCS#8 私钥需要口令 (Passphrase) 解密。")
                    }
                    val decProv = JceOpenSSLPKCS8DecryptorProviderBuilder().setProvider(bcProvider).build(passChars)
                    val privInfo = try {
                        obj.decryptPrivateKeyInfo(decProv)
                    } catch (t: Throwable) {
                        throw InvalidKeyPassphraseException("PKCS#8 私钥口令 (Passphrase) 错误。", t)
                    }
                    PrivateKeyFactory.createKey(privInfo)
                }
                is PEMKeyPair -> PrivateKeyFactory.createKey(obj.privateKeyInfo)
                is PrivateKeyInfo -> PrivateKeyFactory.createKey(obj)
                else -> throw UnsupportedPrivateKeyException("不支持的私钥对象类型: ${obj.javaClass.simpleName}")
            }
        } finally {
            passChars?.fill('\u0000')
        }
    }

    private fun deriveOpenSshPublicWire(param: AsymmetricKeyParameter): Triple<ByteArray, KeyType, String> {
        return when (param) {
            is Ed25519PrivateKeyParameters -> {
                val pub = param.generatePublicKey()
                Triple(OpenSSHPublicKeyUtil.encodePublicKey(pub), KeyType.ED25519, "ssh-ed25519")
            }
            is RSAPrivateCrtKeyParameters -> {
                val pub = RSAKeyParameters(false, param.modulus, param.publicExponent)
                Triple(OpenSSHPublicKeyUtil.encodePublicKey(pub), KeyType.RSA, "ssh-rsa")
            }
            is ECPrivateKeyParameters -> {
                val q = FixedPointCombMultiplier().multiply(param.parameters.g, param.d).normalize()
                val pub = ECPublicKeyParameters(q, param.parameters)
                val wire = OpenSSHPublicKeyUtil.encodePublicKey(pub)
                val prefix = readWireStringPrefix(wire)
                Triple(wire, KeyType.ECDSA, prefix)
            }
            else -> throw UnsupportedPrivateKeyException("不支持的非对称私钥算法: ${param.javaClass.simpleName}")
        }
    }

    private fun readWireStringPrefix(wire: ByteArray): String {
        if (wire.size < 4) return "ecdsa-sha2-nistp256"
        val len = ((wire[0].toInt() and 0xFF) shl 24) or
            ((wire[1].toInt() and 0xFF) shl 16) or
            ((wire[2].toInt() and 0xFF) shl 8) or
            (wire[3].toInt() and 0xFF)
        if (len <= 0 || 4 + len > wire.size) return "ecdsa-sha2-nistp256"
        return String(wire, 4, len, Charsets.US_ASCII)
    }
}
