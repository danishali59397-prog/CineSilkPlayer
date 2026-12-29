package com.example

import com.example.audio.AudioPreset
import com.example.audio.SilkDspConfig
import com.example.audio.SilkDspCurveCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilkDspCurveCalculatorTest {

    @Test
    fun `default config is Normal untouched bypass`() {
        val defaultConfig = SilkDspConfig()
        assertEquals(AudioPreset.NORMAL, defaultConfig.preset)
        assertFalse(defaultConfig.btAutoSwitchEnabled)

        val params = SilkDspCurveCalculator.compute(defaultConfig)
        assertTrue(params.bypass)
        assertFalse(params.mbcEnabled)
        assertFalse(params.limiterEnabled)
        assertEquals(0f, params.inputGainDb, 0.001f)
        assertTrue(params.bandGainsDb.all { it == 0f })
    }

    @Test
    fun `earbuds silk warms sub-bass and softens harsh 8kHz sibilance with limiter`() {
        val silk = SilkDspCurveCalculator.presetDefaults(AudioPreset.EARBUDS_SILK)
        val params = SilkDspCurveCalculator.compute(silk)

        assertFalse(params.bypass)
        assertTrue(params.limiterEnabled)
        // Warm sub-bass (62 Hz = index 1) is positive
        assertTrue("Expected warm sub-bass boost", params.bandGainsDb[1] > 1.5f)
        // Harsh 8 kHz sibilance (index 8) is smoothly attenuated
        assertTrue("Expected 8kHz sibilance dip", params.bandGainsDb[8] < -2.0f)
    }

    @Test
    fun `crystal dialogue boosts 1-4kHz speech and rolls off low-end rumble`() {
        val dialogue = SilkDspCurveCalculator.presetDefaults(AudioPreset.CRYSTAL_DIALOGUE)
        val params = SilkDspCurveCalculator.compute(dialogue)

        assertFalse(params.bypass)
        assertTrue(params.mbcEnabled)
        // Sub-bass rumble (31 Hz = index 0) is cut
        assertTrue("Expected low-end rumble cut", params.bandGainsDb[0] < -3.0f)
        // Speech core (1kHz = index 5, 2kHz = index 6) is boosted clearly
        assertTrue("Expected 1kHz voice lift", params.bandGainsDb[5] > 2.5f)
        assertTrue("Expected 2kHz voice lift", params.bandGainsDb[6] > 3.5f)
    }

    @Test
    fun `night cinema applies stronger dynamic leveling than music studio`() {
        val night = SilkDspCurveCalculator.compute(SilkDspCurveCalculator.presetDefaults(AudioPreset.NIGHT_CINEMA))
        val music = SilkDspCurveCalculator.compute(SilkDspCurveCalculator.presetDefaults(AudioPreset.MUSIC_STUDIO))

        assertTrue(night.limiterThresholdDb < music.limiterThresholdDb)
        assertTrue(night.mbcRatios[2] > music.mbcRatios[2])
    }

    @Test
    fun `safe volume boost clamps input gain and enables anti-clipping limiter`() {
        val boosted = SilkDspConfig(
            preset = AudioPreset.CUSTOM_PRO,
            volumeBoostPercent = 250, // intentionally above max 200%
            eqBandsDb = List(10) { 20f } // intentionally above +12 dB
        )
        val params = SilkDspCurveCalculator.compute(boosted)

        assertFalse(params.bypass)
        assertTrue(params.limiterEnabled)
        assertTrue(params.inputGainDb <= 7.5f)
        assertTrue(params.bandGainsDb.all { it in -12f..12f })
    }
}
