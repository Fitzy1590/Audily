package com.fitzy.audily.audio.analyzer

import com.fitzy.audily.audio.dsp.Preset
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** What the playing app tells Android about its sound. */
enum class ContentHint { NONE, SPEECH, MOVIE, GAME }

/** One short capture. [level] is RMS in 8-bit steps; energies are in any one unit. */
data class Frame(val level: Float, val bassEnergy: Float, val totalEnergy: Float)

/**
 * Picks a preset from captures taken every [FRAME_MS]. Speech jumps between syllables and pauses, so
 * its level changes far more from one capture to the next than most music. Sports and Night are
 * never picked: sound alone cannot tell sport from other speech, and Night is the user's choice.
 */
class ContentAudioAnalyzer {

    private val frames = ArrayDeque<Frame>()
    private var silentFrames = 0
    private var leader: Preset? = null
    private var leaderSinceMs = 0L

    /** Returns a preset only at the moment it should replace [current]. */
    fun add(nowMs: Long, frame: Frame, hint: ContentHint, current: Preset): Preset? {
        silentFrames = if (frame.level < QUANTISATION_FLOOR) silentFrames + 1 else 0
        if (silentFrames >= SILENCE_FRAMES) {
            reset()
            return null
        }
        frames.addLast(frame)
        if (frames.size > WINDOW_FRAMES) frames.removeFirst()

        val candidate = if (frames.size < WINDOW_FRAMES) null else classify(movement(), bassShare(), hint)
        if (candidate != leader) {
            leader = candidate
            leaderSinceMs = nowMs
        }
        if (candidate == null || candidate == current || nowMs - leaderSinceMs < LEAD_MS) return null
        return candidate
    }

    /** Forgets everything heard so far. */
    fun reset() {
        frames.clear()
        leader = null
    }

    /** Average change in dB between captures, ignoring anything 30 dB below the loudest. */
    private fun movement(): Float {
        val levels = frames.map { 20 * log10(max(it.level, QUANTISATION_FLOOR)) }
        val floor = levels.max() - 30
        return levels.map { max(it, floor) }.zipWithNext { a, b -> abs(b - a) }.average().toFloat()
    }

    private fun bassShare(): Float {
        val total = frames.sumOf { it.totalEnergy.toDouble() }
        return if (total == 0.0) 0f else (frames.sumOf { it.bassEnergy.toDouble() } / total).toFloat()
    }

    companion object {
        const val FRAME_MS = 100L
        const val WINDOW_FRAMES = 40
        const val LEAD_MS = 3_500L
        private const val SILENCE_FRAMES = 20
        private const val QUANTISATION_FLOOR = 0.3f

        /**
         * Limits come from three speech and five music recordings captured the way Visualizer does it:
         * speech moved 5 to 9 dB, and all music but one drum and bass track moved 2 to 4 dB.
         */
        internal fun classify(movementDb: Float, bassShare: Float, hint: ContentHint): Preset? = when {
            hint == ContentHint.GAME -> Preset.GAMING
            hint == ContentHint.SPEECH -> Preset.TV_NEWS
            movementDb >= 5f && bassShare < 0.4f -> Preset.TV_NEWS
            // A film score is still part of the film, so never switch processing off for it.
            hint == ContentHint.MOVIE -> Preset.MOVIES
            movementDb < 4f || bassShare >= 0.4f -> Preset.MUSIC
            else -> null
        }
    }
}

/** Reads a frame from Visualizer's unsigned 8-bit [waveform] and its packed [fft]. */
fun frameOf(waveform: ByteArray, fft: ByteArray, sampleRateHz: Float): Frame {
    var sum = 0f
    var squares = 0f
    for (byte in waveform) {
        val sample = (byte.toInt() and 0xFF) - 128f
        sum += sample
        squares += sample * sample
    }
    val mean = sum / waveform.size
    val level = sqrt(max(0f, squares / waveform.size - mean * mean))

    var bass = 0f
    var total = 0f
    // Bin 0 holds two unrelated values: the constant part and the highest frequency.
    for (bin in 1 until fft.size / 2) {
        val re = fft[2 * bin].toFloat()
        val im = fft[2 * bin + 1].toFloat()
        val energy = re * re + im * im
        total += energy
        if (bin * sampleRateHz / fft.size < 120f) bass += energy
    }
    return Frame(level, bass, total)
}
