package io.github.frank94chan.bastionterm.core.security.crypto

import io.github.frank94chan.bastionterm.core.model.KeyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyGeneratorHelperTest {

    @Test
    fun testGeneratePlainAndEncryptedEd25519RoundTrip() {
        val plain = KeyGeneratorHelper.generateKeyPair(
            alias = "ed-plain",
            keyType = KeyType.ED25519
        )
        assertTrue(plain.privateKeyOpenSsh.contains("BEGIN OPENSSH PRIVATE KEY"))
        assertTrue(plain.publicKeyOpenSsh.startsWith("ssh-ed25519 "))
        val parsedPlain = KeyGeneratorHelper.parsePrivateKey(plain.privateKeyOpenSsh, comment = "user@host")
        assertEquals(KeyType.ED25519, parsedPlain.keyType)
        assertEquals(plain.fingerprintSha256, parsedPlain.fingerprintSha256)

        val secret = "StrongPassphrase!2026"
        val encrypted = KeyGeneratorHelper.generateKeyPair(
            alias = "ed-enc",
            keyType = KeyType.ED25519,
            passphrase = secret
        )
        assertTrue(encrypted.privateKeyOpenSsh.contains("BEGIN ENCRYPTED PRIVATE KEY"))
        assertThrows(InvalidKeyPassphraseException::class.java) {
            KeyGeneratorHelper.parsePrivateKey(encrypted.privateKeyOpenSsh, passphrase = null)
        }
        assertThrows(InvalidKeyPassphraseException::class.java) {
            KeyGeneratorHelper.parsePrivateKey(encrypted.privateKeyOpenSsh, passphrase = "wrong")
        }
        val decrypted = KeyGeneratorHelper.parsePrivateKey(encrypted.privateKeyOpenSsh, passphrase = secret)
        assertEquals(encrypted.fingerprintSha256, decrypted.fingerprintSha256)
        assertEquals(KeyType.ED25519, decrypted.keyType)
    }

    @Test
    fun testGenerateEncryptedEcdsaAndRsaRoundTrip() {
        val pass = "KeySecret#99"
        val ecdsa = KeyGeneratorHelper.generateKeyPair(
            alias = "ecdsa-key",
            keyType = KeyType.ECDSA,
            passphrase = pass
        )
        assertTrue(ecdsa.privateKeyOpenSsh.contains("BEGIN ENCRYPTED PRIVATE KEY"))
        val parsedEc = KeyGeneratorHelper.parsePrivateKey(ecdsa.privateKeyOpenSsh, passphrase = pass)
        assertEquals(KeyType.ECDSA, parsedEc.keyType)
        assertEquals(ecdsa.fingerprintSha256, parsedEc.fingerprintSha256)

        val rsa = KeyGeneratorHelper.generateKeyPair(
            alias = "rsa-key",
            keyType = KeyType.RSA,
            keySizeBits = 2048,
            passphrase = pass
        )
        assertTrue(rsa.privateKeyOpenSsh.contains("BEGIN ENCRYPTED PRIVATE KEY"))
        val parsedRsa = KeyGeneratorHelper.parsePrivateKey(rsa.privateKeyOpenSsh, passphrase = pass)
        assertEquals(KeyType.RSA, parsedRsa.keyType)
        assertEquals(rsa.fingerprintSha256, parsedRsa.fingerprintSha256)
        assertNotEquals(ecdsa.fingerprintSha256, rsa.fingerprintSha256)
    }

    @Test
    fun testParseBlankOrCorruptedPrivateKeyThrowsUnsupported() {
        assertThrows(UnsupportedPrivateKeyException::class.java) {
            KeyGeneratorHelper.parsePrivateKey("   ")
        }
        assertThrows(UnsupportedPrivateKeyException::class.java) {
            KeyGeneratorHelper.parsePrivateKey("not a valid key")
        }
    }
}
