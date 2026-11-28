package io.github.frank94chan.bastionterm.core.security.crypto

import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.ExportVaultPayload
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.Identity
import io.github.frank94chan.bastionterm.core.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureVaultPackerTest {

    @Test
    fun testPackAndUnpackWithAesGcm() {
        val masterPassword = "MySecureSuperMasterPassword2026!".toCharArray()

        val samplePayload = ExportVaultPayload(
            version = 1,
            hosts = listOf(
                Host(
                    id = "host-1",
                    label = "Prod Database",
                    hostname = "10.0.0.15",
                    port = 22,
                    protocol = ConnectionProtocol.SSH2,
                    identityId = "ident-1",
                    tags = listOf("Prod", "DB")
                )
            ),
            identities = listOf(
                Identity(
                    id = "ident-1",
                    title = "Root Credential",
                    username = "root",
                    authType = AuthType.PASSWORD,
                    plainPassword = "super_secret_ssh_password"
                )
            )
        )

        // 1. AES-GCM 加密打包
        val encryptedVault = SecureVaultPacker.pack(samplePayload, masterPassword, SecureVaultPacker.CIPHER_AES_GCM)
        assertNotNull(encryptedVault)
        assertTrue("打包结果长度需包含头部和密文", encryptedVault.size > 56)

        // 2. 解包还原
        val restoredPayload = SecureVaultPacker.unpack(encryptedVault, masterPassword)
        assertEquals(1, restoredPayload.hosts.size)
        assertEquals("Prod Database", restoredPayload.hosts[0].label)
        assertEquals("10.0.0.15", restoredPayload.hosts[0].hostname)

        assertEquals(1, restoredPayload.identities.size)
        assertEquals("root", restoredPayload.identities[0].username)
        assertEquals("super_secret_ssh_password", restoredPayload.identities[0].plainPassword)
    }

    @Test
    fun testPackAndUnpackWithChaCha20Poly1305() {
        val masterPassword = "ChaCha20MasterPassword2026!".toCharArray()

        val samplePayload = ExportVaultPayload(
            version = 1,
            hosts = listOf(
                Host(
                    id = "host-chacha",
                    label = "Edge Gateway",
                    hostname = "192.168.1.1",
                    port = 2222
                )
            )
        )

        // ChaCha20-Poly1305 加密打包
        val encryptedVault = SecureVaultPacker.pack(samplePayload, masterPassword, SecureVaultPacker.CIPHER_CHACHA20_POLY1305)
        assertNotNull(encryptedVault)

        // 解密还原
        val restoredPayload = SecureVaultPacker.unpack(encryptedVault, masterPassword)
        assertEquals(1, restoredPayload.hosts.size)
        assertEquals("Edge Gateway", restoredPayload.hosts[0].label)
    }

    @Test
    fun testUnpackWithWrongMasterPasswordShouldFail() {
        val correctPassword = "CorrectPassword123".toCharArray()
        val wrongPassword = "WrongPassword456".toCharArray()

        val samplePayload = ExportVaultPayload(
            hosts = listOf(
                Host(id = "1", label = "Test", hostname = "127.0.0.1")
            )
        )

        val encryptedVault = SecureVaultPacker.pack(samplePayload, correctPassword)

        // 使用错误主密码解密应抛出异常 (AEAD 验签失败)
        assertThrows(Exception::class.java) {
            SecureVaultPacker.unpack(encryptedVault, wrongPassword)
        }
    }

    @Test
    fun testCorruptedMagicHeaderThrowsException() {
        val password = "Password123".toCharArray()
        val samplePayload = ExportVaultPayload()
        val encryptedVault = SecureVaultPacker.pack(samplePayload, password)

        // 篡改 Magic Header
        encryptedVault[0] = 0x00
        encryptedVault[1] = 0x00

        assertThrows(IllegalArgumentException::class.java) {
            SecureVaultPacker.unpack(encryptedVault, password)
        }
    }

    @Test
    fun testTamperedHeaderAadTriggersAuthFailure() {
        val password = "Password123".toCharArray()
        val samplePayload = ExportVaultPayload(
            hosts = listOf(Host(id = "1", label = "Test", hostname = "127.0.0.1"))
        )
        val encryptedVault = SecureVaultPacker.pack(samplePayload, password)

        // 篡改第 10 个字节 (Salt 区域)，此时 Magic 和 Version 依然正确，但 AAD 已被破坏
        val tamperedVault = encryptedVault.copyOf()
        tamperedVault[10] = (tamperedVault[10].toInt() xor 0xFF).toByte()

        assertThrows(Exception::class.java) {
            SecureVaultPacker.unpack(tamperedVault, password)
        }
    }

    @Test
    fun testPackRawRejectsEmptyMasterPassword() {
        assertThrows(IllegalArgumentException::class.java) {
            SecureVaultPacker.packRaw("test-payload".toByteArray(), CharArray(0))
        }
    }

    @Test
    fun testPackAndUnpackPreservesOptionalAppSettingsAndBackwardCompatibility() {
        val password = "SettingsMasterPassword2026!".toCharArray()
        val settings = AppSettings(
            defaultFontSizeSp = 18,
            themeMode = ThemeMode.DARK,
            amoledDarkEnabled = true,
            extraKeysRow1 = listOf("KEYBOARD", "ESC", "TAB", "CTRL_C"),
            antiIdleMode = AntiIdleMode.CUSTOM_STRING,
            antiIdleCustomString = " \\n",
            biometricLockEnabled = true
        )
        val payloadWithSettings = ExportVaultPayload(
            hosts = listOf(Host(id = "h1", label = "Srv", hostname = "10.0.0.1")),
            appSettings = settings
        )
        val packed = SecureVaultPacker.pack(payloadWithSettings, password)
        val restored = SecureVaultPacker.unpack(packed, password)
        assertEquals(settings, restored.appSettings)

        // 旧版无 appSettings 字段的 JSON 解包应自然兼容为 null
        val legacyJson = """{"version":1,"exportedAt":1,"appIdentifier":"io.github.frank94chan.bastionterm","hosts":[]}"""
        val legacyPacked = SecureVaultPacker.packRaw(legacyJson.toByteArray(Charsets.UTF_8), password)
        val legacyRestored = SecureVaultPacker.unpack(legacyPacked, password)
        assertNull(legacyRestored.appSettings)
    }
}
