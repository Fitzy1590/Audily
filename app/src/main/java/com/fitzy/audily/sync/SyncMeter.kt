package com.fitzy.audily.sync

import com.fitzy.audily.audio.dsp.SoundDelay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

const val ROWS = 9
const val COLUMNS = 16

/**
 * One camera frame as the average brightness of [ROWS] by [COLUMNS] cells. A camera reads its rows one
 * after another over [skewNs], and [startNs] is when the first row began to collect light.
 */
class LightFrame(val startNs: Long, val exposureNs: Long, val skewNs: Long, val cells: FloatArray)

/** [startNs] is when the first sample was heard, on the same clock as the camera. */
class Recording(val samples: FloatArray, val rate: Int, val startNs: Long)

sealed interface SyncResult {
    /** [offsetMs] is how late the sound is, so early sound is negative. [spreadMs] covers chance only. */
    data class Measured(val offsetMs: Float, val spreadMs: Float, val pairs: Int) : SyncResult

    enum class Failed : SyncResult { NO_CAMERA, NO_FLASH, NO_BEEP, UNSTEADY }
}

/** The flash and the beep in the test video both last this long. */
private const val FLASH_S = 0.1
private const val BEEP_HZ = 2_000.0
private const val FEWEST = 10

/** Compares the flashes and beeps of the sync test. Both must be on one clock. */
fun measureSync(frames: List<LightFrame>, sound: Recording): SyncResult {
    if (frames.size < 30) return SyncResult.Failed.NO_CAMERA
    val zero = frames.first().startNs
    val flashes = flashes(frames, zero)
    if (flashes.size < FEWEST) return SyncResult.Failed.NO_FLASH
    val beeps = beeps(sound).map { it + (sound.startNs - zero) / 1e9 }
    if (beeps.size < FEWEST) return SyncResult.Failed.NO_BEEP
    // Flashes are at least 0.88 s apart, so the nearest beep is the right one up to 0.44 s.
    val all = flashes.map { flash -> (beeps.minBy { abs(it - flash) } - flash) * 1_000 }.sorted()
    val middle = all[all.size / 2]
    val used = all.filter { abs(it - middle) < 25 }
    if (used.size < FEWEST || used.size < flashes.size * 0.6) return SyncResult.Failed.UNSTEADY
    val mean = used.average()
    val deviation = sqrt(used.sumOf { (it - mean) * (it - mean) } / (used.size - 1))
    return SyncResult.Measured(mean.toFloat(), (2 * deviation / sqrt(used.size.toDouble())).toFloat(), used.size)
}

/** When each flash began, in seconds after [zeroNs]. */
private fun flashes(frames: List<LightFrame>, zeroNs: Long): List<Double> {
    val cells = ROWS * COLUMNS
    val dark = FloatArray(cells)
    val swing = FloatArray(cells) { cell ->
        val sorted = frames.map { it.cells[cell] }.sorted()
        dark[cell] = sorted[sorted.size / 2]
        sorted[(sorted.size * 0.97).toInt()] - dark[cell]
    }
    // The screen is what flashes. A quarter of its swing may be lost to a bright room, but not nearly all.
    if (swing.max() < 15) return emptyList()
    val screen = (0 until cells).filter { swing[it] > 0.6f * swing.max() }
    val light = frames.map { frame -> screen.map { maxOf(0f, frame.cells[it] - dark[it]) }.average() }
    val top = light.sorted()[(light.size * 0.98).toInt()]
    val found = mutableListOf<Double>()
    var i = 0
    while (i < frames.size) {
        if (light[i] <= 0.4 * top) {
            i++
            continue
        }
        var end = i
        while (end + 1 < frames.size && light[end + 1] > 0.4 * top) end++
        if (frames[end].startNs - frames[i].startNs < 200_000_000L && i >= 3 && end + 3 < frames.size) {
            // The middle of the light is known far more finely than the frames are spaced.
            var weight = 0.0
            var sum = 0.0
            for (n in i - 3..end + 3) if (light[n] > 0.03 * top) for (cell in screen) {
                val frame = frames[n]
                val row = (cell / COLUMNS + 0.5) / ROWS
                val time = (frame.startNs - zeroNs + frame.exposureNs / 2 + frame.skewNs * row) / 1e9
                val w = maxOf(0f, frame.cells[cell] - dark[cell])
                weight += w
                sum += w * time
            }
            found += sum / weight - FLASH_S / 2
        }
        i = end + 1
    }
    return found
}

/** When each beep began, in seconds after the recording began. */
private fun beeps(sound: Recording): List<Double> {
    // The strength of the beep's pitch in a sliding window of 2 ms, which hears it through a noisy room.
    val size = sound.rate / 500
    val step = 2 * PI * BEEP_HZ / sound.rate
    val strength = FloatArray(maxOf(0, sound.samples.size - size))
    var real = 0.0
    var imaginary = 0.0
    fun add(i: Int, sign: Int) {
        real += sign * sound.samples[i] * cos(step * i)
        imaginary += sign * sound.samples[i] * sin(step * i)
    }
    if (strength.isEmpty()) return emptyList()
    for (i in 0 until size) add(i, 1)
    for (i in strength.indices) {
        strength[i] = hypot(real, imaginary).toFloat() / size
        add(i, -1)
        add(i + size, 1)
    }
    val sorted = strength.filterIndexed { i, _ -> i % size == 0 }.sorted()
    val top = sorted[(sorted.size * 0.97).toInt()]
    if (top < 6 * sorted[sorted.size / 2] || top == 0f) return emptyList()
    val found = mutableListOf<Double>()
    for (i in 1 until strength.size) {
        if (strength[i] <= 0.25f * top || strength[i - 1] > 0.25f * top) continue
        // The window passes the limit when a quarter of it holds the beep.
        val time = (i + size * 0.75) / sound.rate
        if (found.isEmpty() || time - found.last() > 0.5) found += time
    }
    return found
}

/**
 * What the camera and microphone paths may still be out by. An estimate, not measured: their time
 * stamps leave room for a few milliseconds each, and so does a camera that runs in step with the screen.
 * Without a shared clock it is much more.
 */
fun marginMs(result: SyncResult.Measured, sharedClock: Boolean) = result.spreadMs + if (sharedClock) 10 else 40

/** The delay the TV should use, when it used [now] during the measurement. */
fun delayFor(offsetMs: Float, now: SoundDelay): SoundDelay {
    val wanted = now.aboutMs - offsetMs
    return SoundDelay.entries.minBy { abs(it.aboutMs - wanted) }
}

/** How much earlier the TV device itself must send sound, because no delay can do that. */
fun advanceMs(offsetMs: Float, now: SoundDelay) = ((offsetMs - now.aboutMs) / 10).roundToInt() * 10
