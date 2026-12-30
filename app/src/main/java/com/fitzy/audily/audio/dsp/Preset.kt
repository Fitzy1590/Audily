package com.fitzy.audily.audio.dsp

/** A fixed cut of the top end. The effects that add no delay cannot react to single S sounds. */
enum class DeEsser(val cutDb: Float) { OFF(0f), LIGHT(1.5f), ON(3f) }

/**
 * The preset table in SPEC.md. Speech lift is always balanced by [warmthDb], which carries the body
 * of a voice, because lift alone sounds thin. [shelfDb] is deep bass and [airDb] the top end.
 */
enum class Preset(
    val speechLiftDb: Float,
    val warmthDb: Float,
    val shelfDb: Float,
    val airDb: Float,
    val deEsser: DeEsser = DeEsser.OFF,
    /** How much louder quiet sound gets. Loud peaks are held, so more of it evens out the sound. */
    val raiseDb: Float = 2f,
    val liftsMids: Boolean = true,
) {
    TV_NEWS(4f, 4f, 3f, 2f),
    MOVIES(4f, 3.5f, 4f, 2.5f),
    MUSIC(2f, 1f, 5f, 3f),
    SPORTS(4f, 3f, 5f, 2f),
    GAMING(4f, 2f, 4f, 2f, liftsMids = false),
    NIGHT(4f, 4.5f, -5f, 1f, DeEsser.LIGHT, raiseDb = 5f),
}

/** Voice sounds to choose between by ear. They differ only in how much of the top of a voice is lifted. */
enum class VoiceSound(val speechLiftDb: Float, val warmthDb: Float) {
    WARM(2f, 4f),
    BALANCED(4f, 4f),
    CLEAR(6f, 4f),
}

/**
 * How long to hold back sound that arrives before the picture. Android's `DynamicsProcessing` works on
 * blocks of [frameMs], which makes sound about [aboutMs] late in Android's own code and changes nothing else.
 */
enum class SoundDelay(val frameMs: Float, val aboutMs: Int) {
    NONE(0f, 0), SHORTEST(5f, 4), SHORT(10f, 10), MIDDLE(20f, 20), LONG(40f, 40), LONGEST(80f, 85),
}

const val NIGHT_FROM = 22
const val NIGHT_TO = 7

fun isNight(hour: Int) = hour >= NIGHT_FROM || hour < NIGHT_TO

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
    /** Belongs to the TV and speaker, not to the sound, so presets never change it. */
    val delay: SoundDelay = SoundDelay.NONE,
    /** Use Night by itself from [NIGHT_FROM] to [NIGHT_TO]. */
    val nightHours: Boolean = false,
) {
    fun with(preset: Preset, auto: Boolean = false) = withTone(Settings(preset), auto)

    /** Takes the sound of [other] and keeps what is not part of it. */
    fun withTone(other: Settings, auto: Boolean) =
        other.copy(volumePercent = volumePercent, auto = auto, matchLoudness = matchLoudness, delay = delay, nightHours = nightHours)

    /** Only what shapes the sound, for comparing and remembering. */
    fun tone() = copy(volumePercent = 100, auto = false, matchLoudness = true, delay = SoundDelay.NONE, nightHours = false)
}
