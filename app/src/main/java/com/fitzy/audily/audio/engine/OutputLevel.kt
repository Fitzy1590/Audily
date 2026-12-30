package com.fitzy.audily.audio.engine

import android.media.audiofx.Visualizer
import com.fitzy.audily.audio.analyzer.Frame
import com.fitzy.audily.audio.analyzer.frameOf
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/** What the output mix shows about the sound that is playing. */
enum class Hearing { NOT_ALLOWED, UNAVAILABLE, QUIET, SOUND, SKIPPED }

/**
 * Decides whether playing sound passes through the mix that Audily changes. Sound sent straight to a
 * TV or receiver leaves the mix silent while Android still says that something is playing.
 */
class SoundCheck {
    private var lastSoundMs: Long? = null
    private var silentSinceMs: Long? = null

    fun add(nowMs: Long, peakDb: Float, playing: Boolean): Hearing {
        if (peakDb > SILENCE_DB) lastSoundMs = nowMs
        silentSinceMs = if (playing && peakDb <= SILENCE_DB) silentSinceMs ?: nowMs else null
        val last = lastSoundMs
        val silentSince = silentSinceMs
        return when {
            silentSince != null && nowMs - silentSince >= SKIPPED_AFTER_MS -> Hearing.SKIPPED
            last != null && nowMs - last <= RECENT_MS -> Hearing.SOUND
            else -> Hearing.QUIET
        }
    }

    private companion object {
        const val SILENCE_DB = -80f
        const val RECENT_MS = 5_000L
        const val SKIPPED_AFTER_MS = 10_000L
    }
}

/**
 * Works out how far the device's volume has lowered the sound that Audily receives. Some devices lower
 * it later, in hardware. There the mix gets louder than its volume allows, and this then stays at 0.
 */
class MixVolume {
    /** True once the mix has shown that the device lowers the sound after Audily. */
    var appliedLater = false
        private set
    private var tooLoud = 0
    private var lastDb = 0f

    /** [volumeDb] is null when the device's volume is unknown. Call this about once a second. */
    fun add(volumeDb: Float?, peakDb: Float): Float {
        val db = (volumeDb ?: 0f).coerceIn(LOWEST_DB, 0f)
        // Skip the first reading after a change, which still holds sound from before it.
        tooLoud = if (db == lastDb && peakDb > db + MARGIN_DB) tooLoud + 1 else 0
        lastDb = db
        if (tooLoud >= 2) appliedLater = true
        return if (appliedLater) 0f else db
    }

    private companion object {
        const val LOWEST_DB = -40f
        const val MARGIN_DB = 3f
    }
}

/**
 * Finds the slow change that brings each app to about the same loudness. It follows the average of up
 * to a minute, so it leaves the loud and quiet parts of a film or a song alone.
 */
class LoudnessMatch {
    private val levels = ArrayDeque<Float>()
    private var app: String? = null
    private var gainDb = 0f
    private var moving = false

    /** The average level so far, or null until enough has been heard. */
    var levelDb: Float? = null
        private set

    /**
     * [rmsDb] is the level of the app's own sound, without the device volume. Call this once a second.
     * Unless [allowed], the sound is measured but not changed.
     */
    fun add(rmsDb: Float, playing: String?, allowed: Boolean = true): Float {
        if (!allowed) gainDb = 0f
        if (playing != null && playing != app) {
            app = playing
            levels.clear()
            levelDb = null
        }
        if (rmsDb < SILENCE_DB) return gainDb
        levels.addLast(rmsDb)
        if (levels.size > WINDOW) levels.removeFirst()
        if (levels.size < ENOUGH) return gainDb
        // Pauses say nothing about how loud an app is.
        val mean = average(levels)
        val level = average(levels.filter { it > mean - 10 })
        levelDb = level
        if (!allowed) return 0f
        val wanted = (TARGET_DB - level).coerceIn(MOST_CUT_DB, MOST_LIFT_DB)
        // Small differences are not worth a change that could be heard.
        if (abs(wanted - gainDb) > 1.5f || moving) {
            val step = (wanted - gainDb).coerceIn(-1f, 0.5f)
            gainDb += step
            moving = abs(wanted - gainDb) > 0.25f
        }
        return gainDb
    }

    /** Averages power, because that is closer to how loudness adds up than averaging decibels. */
    private fun average(db: List<Float>) = 10 * log10(db.map { 10f.pow(it / 10) }.average().toFloat())

    private companion object {
        const val TARGET_DB = -16f
        const val MOST_CUT_DB = -3f
        const val MOST_LIFT_DB = 6f
        const val SILENCE_DB = -55f
        const val WINDOW = 60
        const val ENOUGH = 5
    }
}

data class Level(val peakDb: Float, val rmsDb: Float)

/** Level and short captures of the global output mix, before Audily changes it. Needs RECORD_AUDIO; nothing is recorded or kept. */
class OutputLevel private constructor(private val visualizer: Visualizer) {

    fun level(): Level? {
        val reading = Visualizer.MeasurementPeakRms()
        if (visualizer.getMeasurementPeakRms(reading) != Visualizer.SUCCESS) return null
        return Level(reading.mPeak / 100f, reading.mRms / 100f)
    }

    fun frame(): Frame? {
        val waveform = ByteArray(visualizer.captureSize)
        val fft = ByteArray(visualizer.captureSize)
        if (visualizer.getWaveForm(waveform) != Visualizer.SUCCESS) return null
        if (visualizer.getFft(fft) != Visualizer.SUCCESS) return null
        return frameOf(waveform, fft, visualizer.samplingRate / 1_000f)
    }

    fun release() = visualizer.release()

    companion object {
        fun open(): OutputLevel? {
            var visualizer: Visualizer? = null
            return try {
                visualizer = Visualizer(0)
                visualizer.measurementMode = Visualizer.MEASUREMENT_MODE_PEAK_RMS
                visualizer.captureSize = Visualizer.getCaptureSizeRange()[1]
                // Normalised captures would hide the level changes that mark speech.
                visualizer.scalingMode = Visualizer.SCALING_MODE_AS_PLAYED
                check(visualizer.setEnabled(true) == Visualizer.SUCCESS)
                OutputLevel(visualizer)
            } catch (_: RuntimeException) {
                visualizer?.release()
                null
            }
        }
    }
}
