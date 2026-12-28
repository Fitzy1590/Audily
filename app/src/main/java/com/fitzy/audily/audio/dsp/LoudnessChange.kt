package com.fitzy.audily.audio.dsp

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Share of the energy in each EQ band, in dB. The average of three speech and four music recordings. */
private val typicalSound = floatArrayOf(
    -6.6f, -7f, -6.6f, -8f, -12.5f, -13.6f, -13.5f, -16.1f, -20.9f, -21.7f, -21.3f, -21.9f, -25.7f, -26.6f, -26.4f,
)

/** How much each EQ band adds to loudness, from the K weighting in ITU-R BS.1770. */
private val earWeight = floatArrayOf(
    -2.1f, -0.3f, -0.1f, 0f, 0.2f, 0.5f, 1f, 1.8f, 2.7f, 3.4f, 3.7f, 3.9f, 4f, 4f, 4f,
)

/** Sound moves around its average, so the compressor is judged at a common level and at a loud one. */
private val aroundAverage = floatArrayOf(0f, 6f)

/**
 * How much louder this plan makes typical sound whose average level is [levelDb], in dB. Audily never
 * sees the processed sound, so this is an estimate. Against a simulation of Android's effect on seven
 * recordings, from -27 to -14 dB, it was within 1.6 dB nine times in ten and at most 1.9 dB out.
 */
fun EffectPlan.loudnessChangeDb(levelDb: Float): Float {
    val moments = aroundAverage.map { power(it) to power(it + changeAt(levelDb + it)) }
    return decibels(moments.sumOf { it.second } / moments.sumOf { it.first })
}

private fun EffectPlan.changeAt(levelDb: Float): Float {
    val input = eq.mapIndexed { i, band -> power(typicalSound[i] + band.gainDb + levelDb) }
    val gains = FloatArray(eq.size)
    var from = 0
    for (band in compressor) {
        val to = eq.indexOfLast { it.upperHz <= band.upperHz } + 1
        val over = max(0f, decibels(input.subList(from, to).sum()) - band.thresholdDb)
        for (i in from until to) gains[i] = eq[i].gainDb + band.makeupDb - over * (1 - 1 / band.ratio)
        from = to
    }
    val weights = eq.indices.map { power(typicalSound[it] + earWeight[it]) }
    val louder = decibels(eq.indices.sumOf { weights[it] * power(gains[it]) } / weights.sum()) + volumeDb
    val output = decibels(eq.indices.sumOf { power(typicalSound[it] + levelDb + gains[it]) }) + volumeDb
    return louder - max(0f, output - limiterDb)
}

/** True when the sound is already so loud that a good part of a boost above 100% has nowhere to go. */
fun Settings.boostIsSpent(mixDb: Float, matchDb: Float, levelDb: Float): Boolean {
    if (volumePercent <= 100) return false
    val gained = plan(mixDb, matchDb).loudnessChangeDb(levelDb) -
        copy(volumePercent = 100).plan(mixDb, matchDb).loudnessChangeDb(levelDb)
    return gained < volumeDb(volumePercent) * 0.75f
}

/** Two plans for hearing [Settings] and the original sound at the same loudness. The louder is lowered. */
data class FairComparison(val original: EffectPlan, val audily: EffectPlan, val louderByDb: Float)

/** [levelDb] is the average level of the sound that reaches the effect. */
fun Settings.fairComparison(mixDb: Float, levelDb: Float): FairComparison {
    val audily = copy(volumePercent = 100).plan(mixDb)
    val change = audily.loudnessChangeDb(levelDb)
    val original = EffectPlan(
        audily.eq.map { it.copy(gainDb = 0f) },
        audily.compressor.map { it.copy(ratio = 1f, thresholdDb = 0f, makeupDb = 0f) },
        min(0f, change),
    )
    return FairComparison(original, audily.copy(volumeDb = -max(0f, change)), change)
}

private fun power(db: Float) = 10.0.pow(db / 10.0)

private fun decibels(power: Double) = (10 * log10(power)).toFloat()
