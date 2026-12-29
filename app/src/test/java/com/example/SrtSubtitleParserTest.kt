package com.example

import com.example.player.SrtSubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SrtSubtitleParserTest {

    @Test
    fun `parses standard SRT blocks and strips HTML tags`() {
        val raw = """
            1
            00:00:01,000 --> 00:00:03,500
            <i>Welcome to CineSilk</i>

            2
            00:00:05,200 --> 00:00:08,000
            Crystal clear dialogue.
        """.trimIndent()

        val cues = SrtSubtitleParser.parse(raw)
        assertEquals(2, cues.size)
        assertEquals("Welcome to CineSilk", cues[0].text)
        assertEquals(1000L, cues[0].startMs)
        assertEquals(3500L, cues[0].endMs)
        assertEquals("Crystal clear dialogue.", cues[1].text)
    }

    @Test
    fun `applies positive and negative subtitle sync delay`() {
        val cues = SrtSubtitleParser.parse(
            """
            1
            00:00:10,000 --> 00:00:12,000
            Delayed line
            """.trimIndent()
        )
        // With 0ms delay, active at 10500ms
        assertEquals("Delayed line", SrtSubtitleParser.findActiveCue(cues, 10500L, 0))
        // With +1000ms delay (subtitles shown later), NOT active at 10500ms, active at 11500ms
        assertEquals("", SrtSubtitleParser.findActiveCue(cues, 10500L, 1000))
        assertEquals("Delayed line", SrtSubtitleParser.findActiveCue(cues, 11500L, 1000))
        // With -1000ms delay (subtitles shown earlier), active at 9500ms
        assertEquals("Delayed line", SrtSubtitleParser.findActiveCue(cues, 9500L, -1000))
    }

    @Test
    fun `parses basic WebVTT and ASS dialogue lines`() {
        val vtt = """
            WEBVTT

            00:02.000 --> 00:04.500
            Hello WebVTT
        """.trimIndent()
        val vttCues = SrtSubtitleParser.parse(vtt)
        assertEquals(1, vttCues.size)
        assertEquals("Hello WebVTT", vttCues[0].text)

        val ass = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:05.00,0:00:07.50,Default,,0,0,0,,{\i1}Line one\NLine two
        """.trimIndent()
        val assCues = SrtSubtitleParser.parse(ass)
        assertEquals(1, assCues.size)
        assertTrue(assCues[0].text.contains("Line one\nLine two"))
    }
}
