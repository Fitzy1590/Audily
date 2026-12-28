package com.fitzy.audily.audio.dsp

/** Compressor strength. Thresholds are RMS levels per band. Starting values, to be tuned by ear. */
enum class Compression(val ratio: Float, val thresholdDb: Float, val makeupDb: Float) {
    OFF(1f, 0f, 0f),
    LIGHT(1.5f, -24f, 1f),
    MEDIUM(2.5f, -28f, 3f),
    HEAVY(4f, -34f, 6f),
}

enum class DeEsser { OFF, LIGHT, ON }

/** The preset table in SPEC.md. [shelfDb] covers all bass; [warmthDb] covers 120 to 250 Hz. */
enum class Preset(
    val speechLiftDb: Float,
    val warmthDb: Float,
    val shelfDb: Float,
    val deEsser: DeEsser,
    val compression: Compression,
    val liftFromHz: Float = 1_000f,
) {
    TV_NEWS(6.5f, 1.5f, 0f, DeEsser.ON, Compression.LIGHT),
    MOVIES(3f, 0f, 3f, DeEsser.LIGHT, Compression.MEDIUM),
    MUSIC(0f, 0f, 0f, DeEsser.OFF, Compression.OFF),
    SPORTS(5f, 0f, 0f, DeEsser.ON, Compression.MEDIUM),
    GAMING(4f, 0f, 0f, DeEsser.OFF, Compression.LIGHT, liftFromHz = 2_000f),
    NIGHT(6f, 0f, -3f, DeEsser.ON, Compression.HEAVY),
    ;

    /** Where speech lift is strongest. */
    val peakHz get() = maxOf(2_500f, liftFromHz * 1.4f)
}

/** What the user has chosen. Choosing a preset resets the tuning to that preset's values. */
data class Settings(
    val preset: Preset = Preset.TV_NEWS,
    val speechLiftDb: Float = preset.speechLiftDb,
    val warmthDb: Float = preset.warmthDb,
    val deEsser: DeEsser = preset.deEsser,
    val volumePercent: Int = 100,
) {
    /** Music leaves the sound alone, volume included. */
    val unprocessed get() = preset == Preset.MUSIC

    fun with(preset: Preset) = Settings(preset, volumePercent = volumePercent)
}
