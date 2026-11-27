package io.github.frank94chan.bastionterm.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class SqlCipherRawKeyTest {

    @Test
    fun testFormatRawKeyProduces67ByteSqlCipherHexLiteral() {
        val key = ByteArray(32) { i -> ((i * 7) and 0xFF).toByte() }
        val raw = SqlCipherMigrator.formatRawKey(key)
        assertEquals(67, raw.size)
        val ascii = String(raw, StandardCharsets.US_ASCII)
        assertTrue(ascii.startsWith("x'"))
        assertTrue(ascii.endsWith("'"))
        assertEquals("x'00070e151c232a31383f464d545b626970777e858c939aa1a8afb6bdc4cbd2d9'", ascii)
    }

    @Test
    fun testFormatRawKeyRejectsNullOrInvalidLength() {
        assertThrows(IllegalArgumentException::class.java) {
            SqlCipherMigrator.formatRawKey(null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SqlCipherMigrator.formatRawKey(ByteArray(16))
        }
    }
}
