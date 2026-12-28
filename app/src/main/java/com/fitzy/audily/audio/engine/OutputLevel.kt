package com.fitzy.audily.audio.engine

import android.media.audiofx.Visualizer

/** Loudest reading over a sliding window, so a level heard in another app is still visible later. */
class RecentPeak(private val windowMs: Long = 60_000) {
    private val readings = ArrayDeque<Pair<Long, Float>>()

    /** Adds a reading in dB and returns the loudest one in the window, or null if it was all silence. */
    fun add(nowMs: Long, db: Float): Float? {
        if (db > SILENCE_DB) readings.addLast(nowMs to db)
        while (readings.isNotEmpty() && nowMs - readings.first().first > windowMs) readings.removeFirst()
        return readings.maxOfOrNull { it.second }
    }

    private companion object {
        const val SILENCE_DB = -80f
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
