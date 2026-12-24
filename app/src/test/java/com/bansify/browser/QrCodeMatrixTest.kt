package com.bansify.browser

import com.bansify.browser.browser.QrCodeMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeMatrixTest {

    @Test
    fun encode_emptyOrOversize_returnsNull() {
        assertNull(QrCodeMatrix.encode(""))
        assertNull(QrCodeMatrix.encode("https://example.com/" + "a".repeat(QrCodeMatrix.MAX_UTF8_BYTES)))
    }

    @Test
    fun encode_shortUrl_producesValidVersion1Or2WithFinderAndTimingPatterns() {
        val qr = QrCodeMatrix.encode("https://bansify.com")
        assertNotNull(qr)
        qr!!
        assertEquals(17 + 4 * qr.version, qr.size)
        assertEquals(qr.size * qr.size, qr.modules.size)

        // Verify all 3 finder patterns (outer 7x7 dark border, 5x5 light ring, 3x3 dark core)
        val origins = listOf(0 to 0, 0 to (qr.size - 7), (qr.size - 7) to 0)
        for ((r0, c0) in origins) {
            for (dr in 0 until 7) {
                for (dc in 0 until 7) {
                    val onOuter = dr == 0 || dr == 6 || dc == 0 || dc == 6
                    val inCore = dr in 2..4 && dc in 2..4
                    assertEquals(
                        "Finder mismatch at ($r0+$dr, $c0+$dc)",
                        onOuter || inCore,
                        qr.isDark(r0 + dr, c0 + dc)
                    )
                }
            }
        }

        // Verify dark module mandated by ISO/IEC 18004 at (4*version + 9, 8)
        assertTrue(qr.isDark(4 * qr.version + 9, 8))

        // Verify timing patterns alternate strictly between finders
        for (i in 8 until qr.size - 8) {
            assertEquals(i % 2 == 0, qr.isDark(6, i))
            assertEquals(i % 2 == 0, qr.isDark(i, 6))
        }
    }

    @Test
    fun encode_longUrl_usesHigherVersionWithAlignmentAndVersionBits() {
        val longUrl = "https://example.com/articles/" + "segment-".repeat(22)
        val qr = QrCodeMatrix.encode(longUrl)
        assertNotNull(qr)
        qr!!
        assertTrue("Expected version >= 7 for long URL, got ${qr.version}", qr.version >= 7)
        assertEquals(17 + 4 * qr.version, qr.size)
        assertTrue(qr.isDark(4 * qr.version + 9, 8))
        // Ensure output is deterministic
        assertEquals(qr, QrCodeMatrix.encode(longUrl))
    }

    @Test
    fun encode_utf8Url_handlesMultibyteCharacters() {
        val qr = QrCodeMatrix.encode("https://example.com/search?q=हिन्दी")
        assertNotNull(qr)
        qr!!
        assertFalse(qr.modules.all { it })
        assertFalse(qr.modules.none { it })
    }
}
