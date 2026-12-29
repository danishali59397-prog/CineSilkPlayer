package com.example

import com.example.audio.HearingCurveCalculator
import com.example.audio.HearingResponse
import com.example.player.LrcLyricsParser
import com.example.player.M3uPlaylistParser
import com.example.player.PictureGradingConfig
import com.example.player.SubtitleAutoMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UltraEditionTest {

    @Test
    fun m3uParser_parsesMetadataLogosGroupsAndSkipsInvalidLines() {
        val raw = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://img.example.com/news.png" group-title="News, World",Cine News HD
            #EXTVLCOPT:http-user-agent=Test
            https://stream.example.com/news/index.m3u8
            #EXTINF:-1 tvg-logo="https://img.example.com/doc.png",Earth Doc
            #EXTGRP:Documentaries
            http://stream.example.com/earth.ts
            not-a-valid-url
            https://stream.example.com/bare/live.m3u8
        """.trimIndent()

        val channels = M3uPlaylistParser.parse(raw, "TestList")
        assertEquals(3, channels.size)

        assertEquals("Cine News HD", channels[0].name)
        assertEquals("News, World", channels[0].groupTitle)
        assertEquals("https://img.example.com/news.png", channels[0].logoUrl)
        assertEquals("https://stream.example.com/news/index.m3u8", channels[0].streamUrl)
        assertEquals("TestList", channels[0].playlistName)

        assertEquals("Earth Doc", channels[1].name)
        assertEquals("Documentaries", channels[1].groupTitle)
        assertEquals("http://stream.example.com/earth.ts", channels[1].streamUrl)

        assertEquals("live.m3u8", channels[2].name)
        assertEquals("General", channels[2].groupTitle)
    }

    @Test
    fun m3uParser_returnsEmptyForBlankInput() {
        assertTrue(M3uPlaylistParser.parse("").isEmpty())
        assertTrue(M3uPlaylistParser.parse("   \n#EXTM3U\n").isEmpty())
    }

    @Test
    fun lrcParser_parsesTimestampsOffsetMultiTagsAndFindsActiveLine() {
        val raw = """
            [ar:CineSilk]
            [offset:500]
            [00:10.00][00:30.250]Chorus line
            [00:05.5]Intro line
            [00:20.00]
            [00:45.10]Outro line
        """.trimIndent()

        val lines = LrcLyricsParser.parse(raw)
        assertEquals(4, lines.size)

        // Sorted with +500ms offset applied
        assertEquals(6_000L, lines[0].timestampMs)
        assertEquals("Intro line", lines[0].text)
        assertEquals(10_500L, lines[1].timestampMs)
        assertEquals("Chorus line", lines[1].text)
        assertEquals(30_750L, lines[2].timestampMs)
        assertEquals("Chorus line", lines[2].text)
        assertEquals(45_600L, lines[3].timestampMs)
        assertEquals("Outro line", lines[3].text)

        assertEquals(-1, LrcLyricsParser.findActiveLineIndex(lines, 1_000L))
        assertEquals(0, LrcLyricsParser.findActiveLineIndex(lines, 6_000L))
        assertEquals(1, LrcLyricsParser.findActiveLineIndex(lines, 15_000L))
        assertEquals(2, LrcLyricsParser.findActiveLineIndex(lines, 30_750L))
        assertEquals(3, LrcLyricsParser.findActiveLineIndex(lines, 99_000L))
    }

    @Test
    fun subtitleAutoMatcher_normalizesScoresAndPicksBestSubtitle() {
        assertEquals(
            "interstellar 2014",
            SubtitleAutoMatcher.normalizeTitle("Interstellar.2014.1080p.BluRay.x265.HEVC.AAC.mp4")
        )

        val candidates = listOf(
            "notes.txt",
            "Dune.Part.Two.2024.srt",
            "Interstellar.2014.ENG.srt",
            "Interstellar.2014.Directors.Cut.vtt"
        )

        val best = SubtitleAutoMatcher.pickBestMatch("Interstellar.2014.4K.HDR.mkv", candidates)
        assertEquals("Interstellar.2014.ENG.srt", best)

        val noMatch = SubtitleAutoMatcher.pickBestMatch("Completely.Different.Movie.mp4", candidates)
        assertNull(noMatch)

        assertEquals(1.0f, SubtitleAutoMatcher.scoreMatch("Blade.Runner.1080p.mp4", "Blade Runner.srt"), 0.001f)
    }

    @Test
    fun hearingCurveCalculator_computesProfileAndRoundTripsEncoding() {
        val allClear = HearingCurveCalculator.computeProfile(
            deviceName = "AirBuds",
            leftResponses = List(6) { HearingResponse.HEAR_CLEARLY },
            rightResponses = List(6) { HearingResponse.HEAR_CLEARLY }
        )
        assertTrue(allClear.isNeutral)

        val asym = HearingCurveCalculator.computeProfile(
            deviceName = "Sony|WF;1000",
            leftResponses = List(6) { HearingResponse.HEAR_CLEARLY },
            rightResponses = List(6) { HearingResponse.NO }
        )
        assertFalse(asym.isNeutral)
        assertEquals(10, asym.leftBandsDb.size)
        assertEquals(10, asym.rightBandsDb.size)
        assertTrue(asym.balanceOffset > 0.2f)
        assertTrue(asym.rightBandsDb.all { it in 0f..6f })

        val encoded = HearingCurveCalculator.encodeMap(mapOf("p1" to asym, "p2" to allClear))
        val decoded = HearingCurveCalculator.decodeMap(encoded)
        assertEquals(2, decoded.size)
        val restored = decoded["Sony WF 1000"]
        assertNotNull(restored)
        assertEquals(asym.balanceOffset, restored!!.balanceOffset, 0.01f)
        assertEquals(10, restored.rightBandsDb.size)
    }

    @Test
    fun pictureGradingConfig_roundTripsCsvAndClampsOutOfRangeValues() {
        val neutral = PictureGradingConfig()
        assertTrue(neutral.isNeutral)

        val custom = PictureGradingConfig(
            contrast = 1.25f,
            saturation = 1.15f,
            warmth = 0.20f,
            brightness = 8.5f,
            crispness = 0.40f
        )
        assertFalse(custom.isNeutral)

        val decoded = PictureGradingConfig.decodeCsv(custom.encodeCsv())
        assertEquals(1.25f, decoded.contrast, 0.01f)
        assertEquals(1.15f, decoded.saturation, 0.01f)
        assertEquals(0.20f, decoded.warmth, 0.01f)
        assertEquals(8.5f, decoded.brightness, 0.1f)
        assertEquals(0.40f, decoded.crispness, 0.01f)

        val clamped = PictureGradingConfig.decodeCsv("9.0,-2.0,5.0,-100.0,3.0")
        assertEquals(1.6f, clamped.contrast, 0.001f)
        assertEquals(0.0f, clamped.saturation, 0.001f)
        assertEquals(0.4f, clamped.warmth, 0.001f)
        assertEquals(-40f, clamped.brightness, 0.001f)
        assertEquals(1.0f, clamped.crispness, 0.001f)
    }
}
