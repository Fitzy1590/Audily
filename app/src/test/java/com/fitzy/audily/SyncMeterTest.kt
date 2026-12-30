package com.fitzy.audily

import com.fitzy.audily.audio.dsp.SoundDelay
import com.fitzy.audily.sync.COLUMNS
import com.fitzy.audily.sync.LightFrame
import com.fitzy.audily.sync.ROWS
import com.fitzy.audily.sync.Recording
import com.fitzy.audily.sync.SyncResult
import com.fitzy.audily.sync.advanceMs
import com.fitzy.audily.sync.delayFor
import com.fitzy.audily.sync.measureSync
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs on made-up camera frames and sound, so it proves the arithmetic and not any phone's timestamps. */
class SyncMeterTest {

    private val random = Random(5)
    private val starts = generateSequence(1.5) { it + (53 + random.nextInt(19)) / 60.0 }.takeWhile { it < 24 }.toList()

    private fun frames(fps: Double, exposure: Double, skew: Double, flash: Boolean = true) = List((25 * fps).toInt()) { n ->
        val start = 0.013 + n / fps
        LightFrame((start * 1e9).toLong() + 7_000_000_000L, (exposure * 1e9).toLong(), (skew * 1e9).toLong(), FloatArray(ROWS * COLUMNS) { cell ->
            val row = cell / COLUMNS
            val from = start + skew * (row + 0.5) / ROWS
            val lit = starts.sumOf { max(0.0, min(from + exposure, it + 0.1) - max(from, it)) } / exposure
            val screen = flash && row in 2..6 && cell % COLUMNS in 3..12
            // White is brighter than the camera can show, as with a locked exposure in a dark room.
            (30 + random.nextGaussian() + if (screen) min(200.0, lit * 260) else 0.0).toFloat()
        })
    }

    private fun sound(offsetMs: Double, beep: Boolean = true): Recording {
        val rate = 48_000
        val samples = FloatArray(rate * 25) { (random.nextGaussian() * 0.01).toFloat() }
        // The beep, then an echo that fades, as in a room.
        if (beep) for (start in starts) for ((late, level) in listOf(0.0 to 0.1, 0.011 to 0.04, 0.023 to 0.03)) {
            val first = ((start + offsetMs / 1_000 + late + 2) * rate).toInt() - 2 * rate + rate / 5
            for (i in 0 until rate / 10) if (first + i in samples.indices) {
                samples[first + i] += (level * sin(2 * PI * 2_000 * i / rate) * (1 - exp(-i / 20.0))).toFloat()
            }
        }
        // Started 0.2 s before the camera's clock began to count.
        return Recording(samples, rate, 7_000_000_000L - 200_000_000L)
    }

    @Test
    fun `known offsets are measured within 5 ms at the frame rates Audily uses`() {
        for ((fps, exposure, skew) in listOf(Triple(30.0, 1 / 30.5, 0.02), Triple(30.0, 0.01, 0.012), Triple(29.97, 0.017, 0.03), Triple(30.0, 0.006, 0.01), Triple(24.0, 0.01, 0.02))) {
            for (offset in listOf(-120.0, -24.0, 0.0, 9.0, 85.0, 300.0)) {
                val result = measureSync(frames(fps, exposure, skew), sound(offset)) as SyncResult.Measured
                println("$fps fps, ${exposure * 1_000} ms: true $offset read ${result.offsetMs} +/- ${result.spreadMs}, ${result.pairs}")
                assertEquals("$fps fps, $offset ms", offset.toFloat(), result.offsetMs, 5f)
                assertTrue(result.spreadMs < 6)
            }
        }
    }

    @Test
    fun `a missing flash or beep is reported instead of a number`() {
        val seen = frames(30.0, 0.02, 0.02)
        assertEquals(SyncResult.Failed.NO_FLASH, measureSync(frames(30.0, 0.02, 0.02, flash = false), sound(0.0)))
        assertEquals(SyncResult.Failed.NO_BEEP, measureSync(seen, sound(0.0, beep = false)))
        assertEquals(SyncResult.Failed.NO_CAMERA, measureSync(emptyList(), sound(0.0)))
    }

    @Test
    fun `the advice counts the delay already in use`() {
        assertEquals(SoundDelay.MIDDLE, delayFor(-22f, SoundDelay.NONE))
        assertEquals(SoundDelay.LONG, delayFor(-22f, SoundDelay.MIDDLE))
        assertEquals(SoundDelay.NONE, delayFor(20f, SoundDelay.MIDDLE))
        assertEquals(SoundDelay.NONE, delayFor(60f, SoundDelay.NONE))
        assertEquals(60, advanceMs(62f, SoundDelay.NONE))
        assertEquals(40, advanceMs(62f, SoundDelay.MIDDLE))
    }
}
