package com.example

import com.example.audio.BluetoothLatencyStore
import com.example.player.ByteRange
import com.example.player.ChapterParser
import com.example.player.HttpRangeParser
import com.example.player.QrCodeGenerator
import com.example.player.SrtSubtitleParser
import com.example.player.SubtitleCue
import com.example.update.UpdateVersionLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FlagshipFeaturesTest {

    @Test
    fun `update version comparison checks strictly greater`() {
        assertTrue(UpdateVersionLogic.isUpdateAvailable(localVersionCode = 10, remoteVersionCode = 11))
        assertFalse(UpdateVersionLogic.isUpdateAvailable(localVersionCode = 10, remoteVersionCode = 10))
        assertFalse(UpdateVersionLogic.isUpdateAvailable(localVersionCode = 12, remoteVersionCode = 10))
    }

    @Test
    fun `normalize repo slug handles urls and invalid inputs`() {
        assertEquals("owner/repo", UpdateVersionLogic.normalizeRepoSlug("https://github.com/owner/repo.git"))
        assertEquals("owner/repo", UpdateVersionLogic.normalizeRepoSlug("  owner/repo/  "))
        assertEquals("my-org/cinesilk.android", UpdateVersionLogic.normalizeRepoSlug("http://github.com/my-org/cinesilk.android"))
        assertEquals("", UpdateVersionLogic.normalizeRepoSlug("not-a-valid-repo"))
        assertEquals("", UpdateVersionLogic.normalizeRepoSlug("owner/repo/extra"))
    }

    @Test
    fun `http range parser handles full open suffix and invalid ranges`() {
        assertEquals(ByteRange(0L, 99L), HttpRangeParser.parseRangeHeader("bytes=0-99", 1000L))
        assertEquals(ByteRange(500L, 999L), HttpRangeParser.parseRangeHeader("bytes=500-", 1000L))
        assertEquals(ByteRange(800L, 999L), HttpRangeParser.parseRangeHeader("bytes=-200", 1000L))
        assertEquals(ByteRange(0L, 999L), HttpRangeParser.parseRangeHeader("bytes=0-5000", 1000L))
        assertNull(HttpRangeParser.parseRangeHeader("bytes=1000-1200", 1000L))
        assertNull(HttpRangeParser.parseRangeHeader("bytes=500-100", 1000L))
        assertNull(HttpRangeParser.parseRangeHeader("items=0-10", 1000L))
        assertNull(HttpRangeParser.parseRangeHeader(null, 1000L))
    }

    @Test
    fun `qr code generator outputs valid square matrix with finder patterns`() {
        val url = "http://192.168.1.42:8088"
        val matrix = QrCodeGenerator.encode(url)
        val size = matrix.size
        assertTrue("Expected standard QR v1-v4 size, got $size", size in listOf(21, 25, 29, 33))
        assertTrue(matrix.all { it.size == size })
        // Top-left finder pattern center 3x3 should be dark
        assertTrue(matrix[3][3])
        assertTrue(matrix[0][0])
        assertTrue(matrix[6][6])
        // Top-right and bottom-left finder corners
        assertTrue(matrix[0][size - 1])
        assertTrue(matrix[size - 1][0])
        // Dark module required by QR spec
        assertTrue(matrix[size - 8][8])
    }

    @Test
    fun `bluetooth latency calibration computes rounded clamped median`() {
        assertEquals(0, BluetoothLatencyStore.computeCalibratedOffsetMs(emptyList()))
        // Median of [110, 122, 128, 130, 490] -> 128 -> rounded to nearest 5ms = 130
        assertEquals(130, BluetoothLatencyStore.computeCalibratedOffsetMs(listOf(490L, 110L, 128L, 130L, 122L)))
        // Even count median of [-40, -20, 0, 20] -> -10
        assertEquals(-10, BluetoothLatencyStore.computeCalibratedOffsetMs(listOf(-40L, 20L, 0L, -20L)))
        // Extreme outliers clamped to +-500ms
        assertEquals(500, BluetoothLatencyStore.computeCalibratedOffsetMs(listOf(9999L, 8000L, 1200L)))
        assertEquals(-500, BluetoothLatencyStore.computeCalibratedOffsetMs(listOf(-9999L, -750L)))
    }

    @Test
    fun `subtitle search matches case insensitively and respects empty queries`() {
        val cues = listOf(
            SubtitleCue(0L, 2000L, "Hello there, traveler."),
            SubtitleCue(3000L, 5000L, "Silence falls over the valley."),
            SubtitleCue(6000L, 8000L, "HELLO again!")
        )
        val matches = SrtSubtitleParser.searchCues(cues, "hello")
        assertEquals(2, matches.size)
        assertEquals(0L, matches[0].startMs)
        assertEquals(6000L, matches[1].startMs)
        assertTrue(SrtSubtitleParser.searchCues(cues, "   ").isEmpty())
        assertTrue(SrtSubtitleParser.searchCues(emptyList(), "hello").isEmpty())
    }

    @Test
    fun `chapter parser extracts synthetic mp4 chpl atom`() {
        val bos = ByteArrayOutputStream()
        // 4-byte fake atom size
        bos.write(byteArrayOf(0, 0, 0, 64))
        // 'chpl'
        bos.write("chpl".toByteArray(Charsets.US_ASCII))
        // version(1) + flags(3) + reserved(4)
        bos.write(ByteArray(8))
        // count = 2
        bos.write(2)
        // Entry 1: 0s -> "Opening"
        val title1 = "Opening".toByteArray(Charsets.UTF_8)
        bos.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(0L).array())
        bos.write(title1.size)
        bos.write(title1)
        // Entry 2: 90s (90 * 10_000_000 100ns units) -> "Act I"
        val title2 = "Act I".toByteArray(Charsets.UTF_8)
        bos.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(90L * 10_000_000L).array())
        bos.write(title2.size)
        bos.write(title2)

        val chapters = ChapterParser.parseMp4Chpl(bos.toByteArray())
        assertEquals(2, chapters.size)
        assertEquals("Opening", chapters[0].title)
        assertEquals(0L, chapters[0].startMs)
        assertEquals("Act I", chapters[1].title)
        assertEquals(90_000L, chapters[1].startMs)
    }

    @Test
    fun `chapter parser extracts synthetic mkv ebml chapters`() {
        val bos = ByteArrayOutputStream()
        // Chapters EBML root ID: 0x10 0x43 0xA7 0x70
        bos.write(byteArrayOf(0x10, 0x43, 0xA7.toByte(), 0x70))
        // Chapter 1: 120_000ms = 120_000_000_000ns
        val ns1 = 120_000_000_000L
        val ns1Bytes = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(ns1).array()
        bos.write(0x91)
        bos.write(0x88) // VINT len = 8
        bos.write(ns1Bytes)
        val name1 = "Climax".toByteArray(Charsets.UTF_8)
        bos.write(0x85)
        bos.write(0x80 or name1.size)
        bos.write(name1)

        val chapters = ChapterParser.parseMkvChapters(bos.toByteArray())
        assertNotNull(chapters)
        assertEquals(1, chapters.size)
        assertEquals("Climax", chapters[0].title)
        assertEquals(120_000L, chapters[0].startMs)
    }
}
