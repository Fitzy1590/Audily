package com.fitzy.audily.audio.dsp

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** One band of Android's equalizer: a bell around [hz]. */
data class Band(val hz: Float, val gainDb: Float)

/** Every value the two system effects need for one [Settings]. [gainDb] is applied after the equalizer. */
data class EffectPlan(val eq: List<Band>, val gainDb: Float, val delay: SoundDelay = SoundDelay.NONE)

private const val MUTE_DB = -96f

/** Where speech lift is strongest. */
const val PEAK_HZ = 3_600f

/** [matchDb] raises or lowers the sound to bring apps to about the same loudness. */
fun Settings.plan(matchDb: Float = 0f): EffectPlan {
    val eq = eqBands()
    // Every preset comes out about equally loud, so a preset cannot win by being louder.
    return EffectPlan(eq, headroomDb(eq) - toneLoudnessDb(eq) + preset.raiseDb + matchDb + volumeDb(volumePercent), delay)
}

fun volumeDb(percent: Int) = if (percent <= 0) MUTE_DB else 20 * log10(percent / 100f)

/** Whole decibels, because Android's equalizer rounds to them. */
fun Settings.eqBands(): List<Band> {
    // The three lowest bands together carry the body of a voice. A dip in any of them sounds thin.
    val mids = warmthDb * 0.2f + if (preset.liftsMids) speechLiftDb * 0.6f else 0f
    return listOf(
        Band(60f, preset.shelfDb + warmthDb * 0.6f),
        // Deep bass stays mostly out of this band, where it would make voices boom.
        Band(230f, max(0f, preset.shelfDb) * 0.3f + warmthDb * 1.1f),
        Band(910f, mids),
        Band(PEAK_HZ, speechLiftDb * 0.9f),
        // Takes back the part of the lift that would spill into S sounds.
        Band(14_000f, preset.airDb - speechLiftDb * 0.2f - deEsser.cutDb),
    ).map { it.copy(gainDb = floor(it.gainDb + 0.5f)) }
}

private const val Q = 0.96f

/** What the equalizer does at [hz]. Within 0.2 dB of Android's own code. */
fun responseDb(eq: List<Band>, hz: Float): Float = eq.sumOf { band ->
    val ratio = hz / band.hz
    val away = (1 - ratio * ratio).pow(2)
    val width = (ratio / Q).pow(2)
    val boost = 10f.pow(abs(band.gainDb) / 10)
    val db = 10 * log10((away + width * boost) / (away + width))
    (if (band.gainDb < 0) -db else db).toDouble()
}.toFloat()

private val bandEnergy = floatArrayOf(7.56f, 9.69f, 9.59f, 7.37f, 2.88f)
private val sharedEnergy = floatArrayOf(126f, 115f, 125f, 104f)

/**
 * How far Android's equalizer lowers everything to leave room for its boosts, from LvmEffect_limitLevel
 * in EffectBundle.cpp, and never less than the largest boost. The gain stage puts this back.
 */
fun headroomDb(eq: List<Band>): Float {
    val boosts = eq.map { max(0f, it.gainDb) / 15 }
    val pairs = boosts.zipWithNext { a, b -> a * b }
    val energy = boosts.indices.sumOf { (boosts[it] * bandEnergy[it] * bandEnergy[it]).toDouble() } +
        pairs.indices.sumOf { (pairs[it] * sharedEnergy[it]).toDouble() }
    val estimate = floor(sqrt(energy).toFloat() - max(0f, pairs.sum() - 1) * 0.7f + 0.99f)
    return max(estimate, boosts.max() * 15)
}
