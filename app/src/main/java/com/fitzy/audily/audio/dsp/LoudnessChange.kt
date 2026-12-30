package com.fitzy.audily.audio.dsp

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Centres of the parts that typical sound is split into. */
private val centres = floatArrayOf(
    49f, 173f, 316f, 502f, 710f, 894f, 1_118f, 1_414f, 1_789f, 2_236f, 2_806f, 3_550f, 4_472f, 6_325f, 12_649f,
)

/** Share of the energy in each part, in dB. The average of three speech and four music recordings. */
private val typicalSound = floatArrayOf(
    -6.6f, -7f, -6.6f, -8f, -12.5f, -13.6f, -13.5f, -16.1f, -20.9f, -21.7f, -21.3f, -21.9f, -25.7f, -26.6f, -26.4f,
)

/** How much each part adds to loudness, from the K weighting in ITU-R BS.1770. */
private val earWeight = floatArrayOf(
    -2.1f, -0.3f, -0.1f, 0f, 0.2f, 0.5f, 1f, 1.8f, 2.7f, 3.4f, 3.7f, 3.9f, 4f, 4f, 4f,
)

/** How much louder the tone alone makes typical sound. */
fun toneLoudnessDb(eq: List<Band>) = change(eq) { typicalSound[it] + earWeight[it] }

private fun change(eq: List<Band>, share: (Int) -> Float): Float {
    val before = centres.indices.sumOf { power(share(it)) }
    return decibels(centres.indices.sumOf { power(share(it) + responseDb(eq, centres[it])) } / before)
}

/** How much the gain stage holds back peaks in sound that would average [levelDb] without it. */
private fun heldBackDb(levelDb: Float) = 1.4f * ln(1 + exp((levelDb + 16.5f) / 2))

/**
 * How much louder this plan makes typical sound whose average level is [levelDb], in dB. Audily never
 * sees the processed sound, so this is an estimate. Against Android's own effect code on seven
 * recordings, from -27 to -13 dB, it was within 1.4 dB nine times in ten and at most 2.2 dB out.
 */
fun EffectPlan.loudnessChangeDb(levelDb: Float): Float {
    val gain = gainDb - headroomDb(eq)
    return toneLoudnessDb(eq) + gain - heldBackDb(levelDb + change(eq) { typicalSound[it] } + gain)
}

/** True when the sound is already so loud that a good part of a boost above 100% has nowhere to go. */
fun Settings.boostIsSpent(matchDb: Float, levelDb: Float): Boolean {
    if (volumePercent <= 100) return false
    val gained = plan(matchDb).loudnessChangeDb(levelDb) -
        copy(volumePercent = 100).plan(matchDb).loudnessChangeDb(levelDb)
    return gained < volumeDb(volumePercent) * 0.6f
}

/** Two plans for hearing [Settings] and the original sound at the same loudness. The louder is lowered. */
data class FairComparison(val original: EffectPlan, val audily: EffectPlan)

/** [levelDb] is the average level of the sound that reaches the effect. */
fun Settings.fairComparison(levelDb: Float): FairComparison {
    var audily = copy(volumePercent = 100).plan()
    var original = EffectPlan(audily.eq.map { it.copy(gainDb = 0f) }, 0f, delay)
    // Lowering a side also frees its peaks, so one step falls short on loud sound.
    repeat(10) {
        val louder = audily.loudnessChangeDb(levelDb) - original.loudnessChangeDb(levelDb)
        audily = audily.copy(gainDb = audily.gainDb - max(0f, louder))
        original = original.copy(gainDb = original.gainDb - max(0f, -louder))
    }
    return FairComparison(original, audily)
}

private fun power(db: Float) = 10.0.pow(db / 10.0)

private fun decibels(power: Double) = (10 * log10(power)).toFloat()
