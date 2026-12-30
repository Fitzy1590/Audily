package com.fitzy.audily

import com.fitzy.audily.audio.analyzer.ContentAudioAnalyzer
import com.fitzy.audily.audio.analyzer.ContentHint
import com.fitzy.audily.audio.analyzer.Frame
import com.fitzy.audily.audio.analyzer.frameOf
import com.fitzy.audily.audio.dsp.Preset
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentAudioAnalyzerTest {

    private val analyzer = ContentAudioAnalyzer()
    private var now = 0L

    /** Level jumps 12 dB every second capture, about 6 dB on average, as syllables and pauses do. */
    private fun speech(i: Int) = Frame(if (i / 2 % 2 == 0) 20f else 5f, 1f, 10f)
    private fun music(i: Int) = Frame(if (i % 2 == 0) 20f else 16f, 2f, 10f)

    /** Feeds [ms] of sound and returns the time of the first switch, counted from the start. */
    private fun play(ms: Int, current: Preset, hint: ContentHint = ContentHint.NONE, frame: (Int) -> Frame): Pair<Long, Preset>? {
        val start = now
        for (i in 0 until ms / 100) {
            val picked = analyzer.add(now, frame(i), hint, current)
            now += 100
            if (picked != null) return now - 100 - start to picked
        }
        return null
    }

    @Test
    fun `music replaces speech only after leading for 3_5 seconds`() {
        assertNull(play(10_000, Preset.TV_NEWS, frame = ::speech))
        val (at, picked) = play(20_000, Preset.TV_NEWS, frame = ::music)!!
        assertEquals(Preset.MUSIC, picked)
        assertTrue("$at", at >= 3_500)
    }

    @Test
    fun `a lead that is broken before 3_5 seconds changes nothing`() {
        // The window fills after 3.9 s, so music has led for about 1 s when speech returns.
        assertNull(play(5_000, Preset.TV_NEWS, frame = ::music))
        assertNull(play(20_000, Preset.TV_NEWS, frame = ::speech))
    }

    @Test
    fun `silence keeps the preset`() {
        play(3_000, Preset.TV_NEWS, frame = ::music)
        assertNull(play(20_000, Preset.TV_NEWS) { Frame(0f, 0f, 0f) })
    }

    @Test
    fun `what the app declares separates films and games, and films never lose processing`() {
        assertEquals(Preset.MOVIES, play(20_000, Preset.TV_NEWS, ContentHint.MOVIE, ::music)!!.second)
        analyzer.reset()
        assertEquals(Preset.GAMING, play(20_000, Preset.TV_NEWS, ContentHint.GAME, ::music)!!.second)
        analyzer.reset()
        assertEquals(Preset.TV_NEWS, play(20_000, Preset.MOVIES, ContentHint.MOVIE, ::speech)!!.second)
    }

    @Test
    fun `capture is read as level and bass share`() {
        val wave = ByteArray(1024) { (128 + 64 * sin(2 * PI * it / 64)).toInt().toByte() }
        // Bin 2 is 94 Hz and bin 20 is 938 Hz.
        val fft = ByteArray(1024).also { it[4] = 30; it[41] = 40; it[0] = 100 }
        val frame = frameOf(wave, fft, 48_000f)
        assertEquals(45.2f, frame.level, 0.5f)
        assertEquals(900f, frame.bassEnergy)
        assertEquals(2_500f, frame.totalEnergy)
    }
}
