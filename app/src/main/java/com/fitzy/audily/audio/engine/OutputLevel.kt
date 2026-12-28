package com.fitzy.audily.audio.engine

import android.media.audiofx.Visualizer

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

/** Peak level of the global output mix. Needs RECORD_AUDIO; nothing is recorded or kept. */
class OutputLevel private constructor(private val visualizer: Visualizer) {

    fun peakDb(): Float? {
        val reading = Visualizer.MeasurementPeakRms()
        if (visualizer.getMeasurementPeakRms(reading) != Visualizer.SUCCESS) return null
        return reading.mPeak / 100f
    }

    fun release() = visualizer.release()

    companion object {
        fun open(): OutputLevel? {
            var visualizer: Visualizer? = null
            return try {
                visualizer = Visualizer(0)
                visualizer.measurementMode = Visualizer.MEASUREMENT_MODE_PEAK_RMS
                check(visualizer.setEnabled(true) == Visualizer.SUCCESS)
                OutputLevel(visualizer)
            } catch (_: RuntimeException) {
                visualizer?.release()
                null
            }
        }
    }
}
