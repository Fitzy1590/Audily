package com.fitzy.audily

import android.content.pm.ApplicationInfo
import com.fitzy.audily.audio.dsp.DeEsser
import com.fitzy.audily.audio.dsp.PEAK_HZ
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.dsp.SoundDelay
import com.fitzy.audily.audio.dsp.VoiceSound
import com.fitzy.audily.audio.dsp.boostIsSpent
import com.fitzy.audily.audio.dsp.eqBands
import com.fitzy.audily.audio.dsp.fairComparison
import com.fitzy.audily.audio.dsp.headroomDb
import com.fitzy.audily.audio.dsp.loudnessChangeDb
import com.fitzy.audily.audio.dsp.plan
import com.fitzy.audily.audio.dsp.responseDb
import com.fitzy.audily.audio.dsp.volumeDb
import com.fitzy.audily.audio.engine.Diagnostics
import com.fitzy.audily.audio.engine.EngineState
import com.fitzy.audily.audio.engine.Hearing
import com.fitzy.audily.audio.engine.LoudnessMatch
import com.fitzy.audily.audio.engine.MixVolume
import com.fitzy.audily.audio.engine.SoundCheck
import com.fitzy.audily.audio.engine.usualPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineLogicTest {

    @Test
    fun `speech lift is strongest at its peak and leaves bass and the top end alone`() {
        for (preset in Preset.entries) {
            fun at(hz: Float) = responseDb(Settings(preset, speechLiftDb = 12f).eqBands(), hz) -
                responseDb(Settings(preset, speechLiftDb = 0f).eqBands(), hz)
            assertEquals(12f, at(PEAK_HZ), 1.5f)
            assertEquals(0f, at(60f), 0.5f)
            assertTrue(at(10_000f) < 4f)
        }
    }

    @Test
    fun `only Night lowers bass, and Sports and Music have the most`() {
        val bass = Preset.entries.associateWith { responseDb(Settings(it).eqBands(), 45f) }
        assertEquals(listOf(Preset.NIGHT), bass.filterValues { it < 0f }.keys.toList())
        assertTrue(bass.getValue(Preset.SPORTS) > bass.getValue(Preset.TV_NEWS))
        fun overVoice(preset: Preset) = bass.getValue(preset) - responseDb(Settings(preset).eqBands(), 1_000f)
        assertEquals(Preset.MUSIC, Preset.entries.maxBy(::overVoice))
    }

    /** Luke heard version 0.8 as thin: it lifted 1 to 4 kHz far above the body of the voice. */
    @Test
    fun `no voice sound is thin`() {
        for (preset in Preset.entries.filter { it != Preset.GAMING }) for (voice in VoiceSound.entries) {
            val warmth = if (preset == Preset.MUSIC) preset.warmthDb else voice.warmthDb
            val lift = if (preset == Preset.MUSIC) preset.speechLiftDb else voice.speechLiftDb
            val eq = Settings(preset, lift, warmth).eqBands()
            val top = listOf(1_250f, 2_500f, 3_600f, 5_000f).maxOf { responseDb(eq, it) }
            for (hz in listOf(200f, 320f, 500f)) assertTrue("$preset $voice $hz", top - responseDb(eq, hz) <= 3f)
        }
        assertEquals(VoiceSound.BALANCED.speechLiftDb, Preset.TV_NEWS.speechLiftDb)
        assertEquals(VoiceSound.BALANCED.warmthDb, Preset.TV_NEWS.warmthDb)
    }

    /** Measured by running EffectBundle.cpp, the code behind Android's equalizer. */
    @Test
    fun `the equalizer model agrees with Android's own code`() {
        fun eq(vararg gains: Int) = Settings().eqBands().mapIndexed { i, band -> band.copy(gainDb = gains[i].toFloat()) }
        val lift = eq(0, 0, 0, 6, 0)
        for ((hz, db) in listOf(1_500f to 2.2f, 2_500f to 4.7f, 3_600f to 6f, 7_000f to 2.9f)) {
            assertEquals(db, responseDb(lift, hz), 0.2f)
        }
        assertEquals(6f, headroomDb(eq(6, 0, 0, 0, 0)), 0.01f)
        assertEquals(7f, headroomDb(eq(0, 6, 0, 0, 0)))
        assertEquals(11f, headroomDb(eq(4, 5, 3, 4, -1)))
        assertEquals(12f, headroomDb(eq(6, 6, 3, 4, -1)))
        assertEquals(9f, headroomDb(eq(6, 3, 1, 1, 2)))
    }

    @Test
    fun `volume runs from silence to plus 6 dB`() {
        assertEquals(0f, volumeDb(100), 0f)
        assertEquals(6.02f, volumeDb(200), 0.01f)
        assertTrue(volumeDb(0) <= -90f)
    }

    @Test
    fun `softening S sounds only lowers the top end`() {
        for (preset in Preset.entries) {
            val soft = Settings(preset, deEsser = DeEsser.ON).eqBands()
            val plain = Settings(preset, deEsser = DeEsser.OFF).eqBands()
            assertEquals(plain.dropLast(1), soft.dropLast(1))
            assertEquals(plain.last().gainDb - 3f, soft.last().gainDb)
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
    fun `volume and matching only move the gain after the equalizer`() {
        val plain = Settings(Preset.MOVIES).plan()
        val moved = Settings(Preset.MOVIES, volumePercent = 200).plan(matchDb = 3f)
        assertEquals(plain.eq, moved.eq)
        assertEquals(plain.gainDb + 9.02f, moved.gainDb, 0.01f)
        assertTrue(Settings(volumePercent = 0).plan().gainDb < -80f)
    }

    @Test
    fun `changing the preset keeps volume and loudness matching`() {
        val next = Settings(volumePercent = 150, matchLoudness = false).with(Preset.MUSIC)
        assertEquals(Settings(Preset.MUSIC, volumePercent = 150, matchLoudness = false), next)
    }

    /** Averages over seven recordings run through Android's own effect code, at -27, -20 and -14 dB. */
    @Test
    fun `estimated loudness agrees with Android's own code`() {
        val simulated = mapOf(
            Preset.TV_NEWS to listOf(2.2f, 1.5f, -0.7f),
            Preset.MOVIES to listOf(2.3f, 1.5f, -0.8f),
            Preset.MUSIC to listOf(2.3f, 1.6f, -0.7f),
            Preset.SPORTS to listOf(2.3f, 1.6f, -0.7f),
            Preset.GAMING to listOf(2.3f, 1.6f, -0.6f),
            Preset.NIGHT to listOf(4.7f, 3.2f, 0.3f),
        )
        for ((preset, expected) in simulated) {
            listOf(-27f, -20f, -14f).zip(expected).forEach { (level, change) ->
                assertEquals("$preset at $level", change, Settings(preset).plan().loudnessChangeDb(level), 1f)
            }
        }
    }

    @Test
    fun `a sync delay survives presets and comparisons but is never kept as part of a sound`() {
        val settings = Settings(delay = SoundDelay.MIDDLE)
        assertEquals(SoundDelay.NONE, Settings().plan().delay)
        assertEquals(SoundDelay.MIDDLE, settings.with(Preset.SPORTS).plan().delay)
        val fair = settings.fairComparison(-20f)
        assertEquals(listOf(SoundDelay.MIDDLE, SoundDelay.MIDDLE), listOf(fair.original.delay, fair.audily.delay))
        assertEquals(SoundDelay.NONE, settings.tone().delay)
    }

    @Test
    fun `both sides of a comparison are equally loud and neither is raised`() {
        for (preset in Preset.entries) for (level in listOf(-35f, -27f, -20f, -12f)) {
            val fair = Settings(preset, volumePercent = 200).fairComparison(level)
            assertEquals(fair.original.loudnessChangeDb(level), fair.audily.loudnessChangeDb(level), 0.2f)
            assertTrue(fair.original.gainDb <= 0f && fair.audily.gainDb <= Settings(preset).plan().gainDb)
        }
    }

    @Test
    fun `raising the volume is heard on loud sound too, and says when little room is left`() {
        fun gained(level: Float) = Settings(volumePercent = 200).plan().loudnessChangeDb(level) -
            Settings().plan().loudnessChangeDb(level)
        assertTrue("${gained(-27f)}", gained(-27f) > 4.5f)
        assertTrue("${gained(-14f)}", gained(-14f) > 1f)
        assertTrue(Settings(volumePercent = 200).boostIsSpent(0f, -11f))
        assertFalse(Settings(volumePercent = 200).boostIsSpent(0f, -27f))
        assertFalse(Settings().boostIsSpent(0f, -11f))
    }
}
