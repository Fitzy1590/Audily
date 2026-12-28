package com.fitzy.audily.audio.dsp

/**
 * Compressor strength. Thresholds are RMS levels per band. Except for NIGHT's HEAVY, make-up gives
 * back what is taken from loud sound (-14 dB), so turning Audily on never makes it quieter.
 */
enum class Compression(val ratio: Float, val thresholdDb: Float, val makeupDb: Float) {
    OFF(1f, 0f, 0f),
    LIGHT(1.5f, -24f, 3.5f),
    MEDIUM(2f, -26f, 6f),
    HEAVY(3f, -30f, 9f),
}

enum class DeEsser { OFF, LIGHT, ON }

/**
 * The preset table in SPEC.md. Speech lift is always balanced by [warmthDb], which carries the body
 * of a voice, because lift alone sounds thin. [shelfDb] moves all bass and [airDb] the top end.
 */
enum class Preset(
    val speechLiftDb: Float,
    val warmthDb: Float,
    val shelfDb: Float,
    val airDb: Float,
    val deEsser: DeEsser,
    val compression: Compression,
    val liftFromHz: Float = 1_000f,
) {
    TV_NEWS(4f, 3f, 1.5f, 1.5f, DeEsser.LIGHT, Compression.LIGHT),
    MOVIES(3f, 2f, 3f, 1.5f, DeEsser.LIGHT, Compression.MEDIUM),
    MUSIC(1f, 1f, 2f, 1.5f, DeEsser.OFF, Compression.OFF),
    SPORTS(4f, 2.5f, 1f, 1f, DeEsser.LIGHT, Compression.MEDIUM),
    GAMING(3f, 1.5f, 2f, 2f, DeEsser.OFF, Compression.LIGHT, liftFromHz = 2_000f),
    NIGHT(4.5f, 2f, -3f, 0f, DeEsser.LIGHT, Compression.HEAVY),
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
    /** Audily picks the preset. Any choice the user makes about tone turns this off. */
    val auto: Boolean = false,
    val matchLoudness: Boolean = true,
) {
    fun with(preset: Preset, auto: Boolean = false) = withTone(Settings(preset), auto)

    /** Takes the sound of [other] and keeps what is not part of it. */
    fun withTone(other: Settings, auto: Boolean) =
        other.copy(volumePercent = volumePercent, auto = auto, matchLoudness = matchLoudness)

    /** Only what shapes the sound, for comparing and remembering. */
    fun tone() = copy(volumePercent = 100, auto = false, matchLoudness = true)
}
