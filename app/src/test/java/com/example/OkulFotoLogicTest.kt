package com.example

import com.example.data.EditParams
import com.example.domain.ImageEngine
import com.example.domain.PinSecurity
import com.example.domain.SizeParseResult
import com.example.domain.cleanStudentNo
import com.example.domain.compressNumberList
import com.example.domain.extractStudentNoFromFilename
import com.example.domain.parseClassSize
import com.example.domain.parseNumberList
import com.example.domain.sanitizeFolderName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OkulFotoLogicTest {

    @Test
    fun cleanStudentNo_numericOnly() {
        assertEquals("1234", cleanStudentNo(" 12-34a ", numericOnly = true))
        assertEquals("1234B", cleanStudentNo("1234 B", numericOnly = false))
    }

    @Test
    fun sanitizeFolderName_turkishAscii() {
        assertEquals("9-A Subesi", sanitizeFolderName("9-A Şubesi", asciiNames = true))
        assertEquals("10-C Igdir", sanitizeFolderName("10-C Iğdır", asciiNames = true))
    }

    @Test
    fun parseAndCompressRoster() {
        val parsed = parseNumberList("1-5, 10 11, 12; invalid", numericOnly = true)
        assertEquals(8, parsed.numbers.size)
        assertEquals(1, parsed.invalidCount)
        assertEquals("1-5, 10-12", compressNumberList(parsed.numbers))
    }

    @Test
    fun parseClassSize_bounds() {
        assertEquals(SizeParseResult.Valid(0), parseClassSize(""))
        assertEquals(SizeParseResult.Valid(32), parseClassSize("32"))
        assertEquals(SizeParseResult.Invalid, parseClassSize("0"))
        assertEquals(SizeParseResult.Invalid, parseClassSize("501"))
    }

    @Test
    fun extractStudentNoFromFilename_cases() {
        assertEquals("1042", extractStudentNoFromFilename("1042.jpg", numericOnly = true))
        assertEquals("205", extractStudentNoFromFilename("205_ahmet.png", numericOnly = true))
        assertEquals("", extractStudentNoFromFilename("IMG_9999.jpg", numericOnly = true))
    }

    @Test
    fun jpegPadding_respectsMinMaxAndAppMarkers() {
        // Minimal valid SOI + APP1 (EXIF dummy) + SOS stub
        val jpeg = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(),
            0xFF.toByte(), 0xE1.toByte(), 0x00, 0x06, 0x45, 0x78, 0x69, 0x66,
            0xFF.toByte(), 0xDA.toByte(), 0x00, 0x02, 0x01, 0x02,
            0xFF.toByte(), 0xD9.toByte()
        )
        val minBytes = 20 * 1024
        val maxBytes = 150 * 1024
        val padded = ImageEngine.padJpegWithComments(jpeg, minBytes, maxBytes)
        assertTrue("Expected >= $minBytes, got ${padded.size}", padded.size >= minBytes)
        assertTrue("Expected <= $maxBytes, got ${padded.size}", padded.size <= maxBytes)
        // SOI preserved
        assertEquals(0xFF.toByte(), padded[0])
        assertEquals(0xD8.toByte(), padded[1])
        // APP1 preserved before inserted COM marker
        assertEquals(0xFF.toByte(), padded[2])
        assertEquals(0xE1.toByte(), padded[3])
        assertEquals(0xFF.toByte(), padded[10])
        assertEquals(0xFE.toByte(), padded[11])
    }

    @Test
    fun cropGeometry_staysInBoundsWhenRotated90() {
        val geom = ImageEngine.computeCropRect(
            srcW = 1000,
            srcH = 2000,
            aspectRatio = 133f / 171f,
            params = EditParams(cx = 0.05f, cy = 0.95f, zoom = 1f, rotation90 = 1)
        )
        assertTrue(geom.cropW > 0f && geom.cropH > 0f)
        // Rotated 90 deg swaps effective width/height constraints cleanly
        assertTrue(geom.cropH <= 1000.5f)
        assertTrue(geom.cropW <= 2000.5f)
    }

    @Test
    fun pinSecurity_pbkdf2VerifyAndLockout() {
        val state = PinSecurity.createPin("2580")
        assertTrue(PinSecurity.verifyPin("2580", state))
        assertFalse(PinSecurity.verifyPin("1234", state))
        assertEquals(0L, PinSecurity.nextLockoutMillis(4, 1000L))
        assertEquals(31_000L, PinSecurity.nextLockoutMillis(5, 1000L))
        assertEquals(61_000L, PinSecurity.nextLockoutMillis(6, 1000L))
    }
}
