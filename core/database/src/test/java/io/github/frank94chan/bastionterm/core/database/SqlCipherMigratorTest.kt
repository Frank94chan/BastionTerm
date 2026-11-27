package io.github.frank94chan.bastionterm.core.database

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

class SqlCipherMigratorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testDetectPlaintextDatabase() {
        val dbFile = tempFolder.newFile("sample.db")
        FileOutputStream(dbFile).use { fos ->
            // SQLite 3 标准明文魔数头
            fos.write("SQLite format 3\u0000".toByteArray(StandardCharsets.US_ASCII))
            fos.write(ByteArray(100))
        }

        assertTrue(SqlCipherMigrator.isPlaintextDatabase(dbFile))
    }

    @Test
    fun testDetectNonPlaintextDatabase() {
        val encryptedFile = tempFolder.newFile("encrypted.db")
        FileOutputStream(encryptedFile).use { fos ->
            // SQLCipher 密文随机盐值
            fos.write(byteArrayOf(0x12, 0x34, 0x56, 0x78, 0x9A.toByte(), 0xBC.toByte()))
            fos.write(ByteArray(100))
        }

        assertFalse(SqlCipherMigrator.isPlaintextDatabase(encryptedFile))
    }

    @Test
    fun testNonExistentOrEmptyDatabase() {
        assertFalse(SqlCipherMigrator.isPlaintextDatabase(null))
        assertFalse(SqlCipherMigrator.isPlaintextDatabase(File(tempFolder.root, "non_existent.db")))

        val emptyFile = tempFolder.newFile("empty.db")
        assertFalse(SqlCipherMigrator.isPlaintextDatabase(emptyFile))
    }
}

