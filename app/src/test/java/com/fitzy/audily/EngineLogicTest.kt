package com.fitzy.audily

import android.content.pm.ApplicationInfo
import com.fitzy.audily.audio.dsp.CompressorBand
import com.fitzy.audily.audio.dsp.DeEsser
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.dsp.VoiceSound
import com.fitzy.audily.audio.dsp.boostIsSpent
import com.fitzy.audily.audio.dsp.eqBands
import com.fitzy.audily.audio.dsp.fairComparison
import com.fitzy.audily.audio.dsp.loudnessChangeDb
import com.fitzy.audily.audio.dsp.plan
import com.fitzy.audily.audio.dsp.volumeDb
import com.fitzy.audily.audio.engine.Diagnostics
import com.fitzy.audily.audio.engine.EngineState
import com.fitzy.audily.audio.engine.Hearing
import com.fitzy.audily.audio.engine.LoudnessMatch
import com.fitzy.audily.audio.engine.MixVolume
import com.fitzy.audily.audio.engine.SoundCheck
import com.fitzy.audily.audio.engine.usualPreset
import com.fitzy.audily.ui.gainAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineLogicTest {

    @Test
    fun `speech lift reaches its setting and never touches bass or sibilance`() {
        for (preset in Preset.entries) {
            val bands = Settings(preset, speechLiftDb = 12f, warmthDb = 0f).eqBands()
            assertEquals(12f, gainAt(bands, preset.peakHz), 0.1f)
            for (band in bands.filter { it.upperHz <= 120f }) assertEquals(preset.shelfDb, band.gainDb)
            assertEquals(0f, bands.single { it.upperHz == 8_000f }.gainDb)
        }
    }

    @Test
    fun `only Night lowers bass`() {
        for (preset in Preset.entries) {
            val lowest = Settings(preset).eqBands().filter { it.upperHz <= 250f }.minOf { it.gainDb }
            assertEquals(preset == Preset.NIGHT, lowest < 0f)
        }
    }

    /** Gain on a steady band at [levelDb], using the formula in Android's DPFrequency.cpp. */
    private fun CompressorBand.gainAt(levelDb: Float) =
        makeupDb - maxOf(0f, levelDb - thresholdDb) * (1 - 1 / ratio)

    /**
     * Luke heard version 0.8 as thin: it lifted 1 to 4 kHz far above the body of the voice. Compression
     * treats everything from 250 Hz to 5 kHz alike, so the EQ alone decides that balance.
     */
    @Test
    fun `no voice sound is thin`() {
        for (preset in Preset.entries.filter { it != Preset.MUSIC && it != Preset.GAMING }) for (voice in VoiceSound.entries) {
            val eq = Settings(preset, voice.speechLiftDb, voice.warmthDb).eqBands()
            fun at(hz: Float) = eq.single { it.upperHz == hz }.gainDb
            val top = eq.filter { it.upperHz in 1_250f..5_000f }.maxOf { it.gainDb }
            assertTrue("$preset $voice", top - at(400f) <= 3f)
            assertTrue("$preset $voice", top - at(630f) <= 3f)
        }
        assertEquals(VoiceSound.BALANCED.speechLiftDb, Preset.TV_NEWS.speechLiftDb)
        assertEquals(VoiceSound.BALANCED.warmthDb, Preset.TV_NEWS.warmthDb)
    }

    @Test
    fun `Music is fuller but not compressed`() {
        val plan = Settings(Preset.MUSIC).plan()
        assertTrue(plan.eq.filter { it.upperHz <= 250f }.all { it.gainDb >= 2f })
        assertTrue(plan.compressor.all { it.gainAt(-14f) == 0f })
    }

    @Test
    fun `volume runs from silence to plus 6 dB`() {
        assertEquals(0f, volumeDb(100), 0f)
        assertEquals(6.02f, volumeDb(200), 0.01f)
        assertTrue(volumeDb(0) <= -90f)
    }

    @Test
    fun `de-esser only compresses 5 to 8 kHz harder and never boosts it`() {
        for (preset in Preset.entries) {
            val bands = Settings(preset, deEsser = DeEsser.ON).plan().compressor
            val without = Settings(preset, deEsser = DeEsser.OFF).plan().compressor
            bands.zip(without).forEach { (with, plain) ->
                if (with.upperHz != 8_000f) assertEquals(plain, with)
                assertTrue(with.ratio >= plain.ratio && with.thresholdDb <= plain.thresholdDb)
                assertEquals(plain.makeupDb, with.makeupDb)
            }
            assertTrue(bands[2].ratio > without[2].ratio)
        }
    }

    @Test
    fun `choosing a preset resets tuning and keeps volume`() {
        val changed = Settings(Preset.TV_NEWS, speechLiftDb = 11f, volumePercent = 150).with(Preset.NIGHT)
        assertEquals(Settings(Preset.NIGHT, volumePercent = 150), changed)
        assertEquals(Preset.NIGHT.speechLiftDb, changed.speechLiftDb)
    }

    @Test
    fun `sound that stays silent in the mix for ten seconds is reported as skipped`() {
        val check = SoundCheck()
        assertEquals(Hearing.QUIET, check.add(0, -96f, playing = false))
        assertEquals(Hearing.SOUND, check.add(1_000, -20f, playing = true))
        assertEquals(Hearing.SOUND, check.add(2_000, -96f, playing = true))
        assertEquals(Hearing.QUIET, check.add(11_999, -96f, playing = true))
        assertEquals(Hearing.SKIPPED, check.add(12_000, -96f, playing = true))
        assertEquals(Hearing.QUIET, check.add(13_000, -96f, playing = false))
        assertEquals(Hearing.SOUND, check.add(14_000, -30f, playing = true))
    }

    @Test
    fun `diagnostics record nothing until turned on`() {
        Diagnostics.record("before")
        assertFalse("before" in Diagnostics.report("1", EngineState(), Settings()))
        Diagnostics.on = true
        Diagnostics.record("after")
        assertTrue("after" in Diagnostics.report("1", EngineState(), Settings()))
        Diagnostics.on = false
    }

    @Test
    fun `speech is evened out as much at low volume as at full volume`() {
        for (preset in Preset.entries) {
            val full = Settings(preset).plan().compressor
            val quiet = Settings(preset).plan(mixDb = -20f).compressor
            full.zip(quiet).forEach { (a, b) -> assertEquals(a.gainAt(-14f), b.gainAt(-34f), 0.01f) }
        }
    }

    @Test
    fun `device volume is followed until the mix proves it is applied later`() {
        val follows = MixVolume()
        repeat(5) { assertEquals(-20f, follows.add(-20f, peakDb = -21f)) }
        // Sound from before a change is still in the first reading.
        assertEquals(-30f, follows.add(-30f, peakDb = -21f))
        assertEquals(-30f, follows.add(-30f, peakDb = -31f))
        assertEquals(0f, follows.add(null, peakDb = -1f))

        val later = MixVolume()
        repeat(2) { later.add(-20f, peakDb = -2f) }
        assertEquals(0f, later.add(-20f, peakDb = -2f))
        assertEquals(0f, later.add(-25f, peakDb = -40f))
    }

    @Test
    fun `only apps with one kind of sound have a usual preset`() {
        assertEquals(Preset.MOVIES, usualPreset("com.netflix.ninja"))
        assertEquals(Preset.GAMING, usualPreset("any", ApplicationInfo.CATEGORY_GAME))
        assertEquals(null, usualPreset("com.google.android.youtube.tv", ApplicationInfo.CATEGORY_VIDEO))
    }

    @Test
    fun `quiet and loud apps end up close, slowly, and pauses change nothing`() {
        fun settle(level: Float, match: LoudnessMatch = LoudnessMatch(), app: String = "a"): Float {
            var gain = 0f
            repeat(60) { gain = match.add(level, app) }
            return gain
        }
        assertEquals(6f, settle(-27f), 0.3f)
        assertEquals(-3f, settle(-10f), 0.3f)
        assertEquals(0f, settle(-15f))

        val match = LoudnessMatch()
        val before = settle(-20f, match)
        repeat(100) { assertEquals(before, match.add(-90f, "a")) }
        var last = before
        repeat(60) {
            val next = match.add(-10f, "b")
            assertTrue(last - next in 0f..1f)
            last = next
        }
        assertEquals(-3f, last, 0.3f)
    }

    @Test
    fun `matched sound is compressed as if the app had been that loud`() {
        val plain = Settings(Preset.MOVIES).plan()
        val matched = Settings(Preset.MOVIES).plan(matchDb = 6f)
        assertEquals(plain.volumeDb + 6f, matched.volumeDb)
        plain.compressor.zip(matched.compressor).forEach { (a, b) -> assertEquals(a.gainAt(-14f), b.gainAt(-20f), 0.01f) }
    }

    @Test
    fun `changing the preset keeps volume and loudness matching`() {
        val next = Settings(volumePercent = 150, matchLoudness = false).with(Preset.MUSIC)
        assertEquals(Settings(Preset.MUSIC, volumePercent = 150, matchLoudness = false), next)
    }

    /** Averages over seven recordings from a simulation of Android's effect, at -27, -20 and -14 dB. */
    @Test
    fun `estimated loudness agrees with the simulation`() {
        val simulated = mapOf(
            Preset.TV_NEWS to listOf(5.1f, 3f, 0f),
            Preset.MOVIES to listOf(5.5f, 3.4f, 0.1f),
            Preset.MUSIC to listOf(1.8f, 1.6f, -0.2f),
            Preset.SPORTS to listOf(4.8f, 2.8f, -0.1f),
            Preset.GAMING to listOf(3.7f, 1.8f, -0.7f),
            Preset.NIGHT to listOf(3.9f, 0.8f, -1.9f),
        )
        for ((preset, expected) in simulated) {
            listOf(-27f, -20f, -14f).zip(expected).forEach { (level, change) ->
                assertEquals("$preset at $level", change, Settings(preset).plan().loudnessChangeDb(level), 1f)
            }
        }
    }

    @Test
    fun `both sides of a comparison are equally loud and neither is raised`() {
        for (preset in Preset.entries) for (level in listOf(-35f, -27f, -20f)) {
            val fair = Settings(preset, volumePercent = 200).fairComparison(mixDb = 0f, levelDb = level)
            assertEquals(fair.original.loudnessChangeDb(level), fair.audily.loudnessChangeDb(level), 0.7f)
            assertTrue(fair.original.volumeDb <= 0f && fair.audily.volumeDb <= 0f)
        }
    }

    @Test
    fun `raising the volume is heard on loud sound too, and says when little room is left`() {
        fun gained(level: Float) = Settings(volumePercent = 200).plan().loudnessChangeDb(level) -
            Settings().plan().loudnessChangeDb(level)
        assertTrue("${gained(-27f)}", gained(-27f) > 5f)
        assertTrue("${gained(-14f)}", gained(-14f) > 2.5f)
        assertEquals(-10f, Settings().plan().limiterDb)
        assertTrue(Settings(volumePercent = 200).boostIsSpent(0f, 0f, -11f))
        assertFalse(Settings(volumePercent = 200).boostIsSpent(0f, 0f, -27f))
        assertFalse(Settings().boostIsSpent(0f, 0f, -11f))
    }
}
