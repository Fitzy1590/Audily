package com.fitzy.audily.audio.dsp

import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sqrt

/** An EQ band. [upperHz] is its top edge; it starts where the previous band ends. */
data class Band(val upperHz: Float, val gainDb: Float)

data class CompressorBand(
    val upperHz: Float,
    val ratio: Float,
    val thresholdDb: Float,
    val makeupDb: Float,
)

/** Every value the system effect needs for one [Settings]. */
data class EffectPlan(
    val eq: List<Band>,
    val compressor: List<CompressorBand>,
    val volumeDb: Float,
    /** The RMS level that the limiter holds sound to. */
    val limiterDb: Float = LIMITER_DB,
)

private const val MIN_HZ = 20f

/**
 * Android's limiter follows the RMS level, not peaks. Peaks run 10 dB or more above RMS, so a limit near
 * 0 dBFS would let boosted sound clip. Above 100% the user has asked for more, so the limit rises with
 * the volume. Without that the limiter would take back nearly all of the boost from loud sound.
 */
private const val LIMITER_DB = -10f
private const val LIMITER_RISE_DB = 4f

private const val MUTE_DB = -96f

private val eqEdges = listOf(
    120f, 250f, 400f, 630f, 800f, 1_000f, 1_250f, 1_600f, 2_000f, 2_500f, 3_150f, 4_000f, 5_000f, 8_000f, 20_000f,
)

/**
 * [mixDb] is how far the device's own volume has lowered the sound before it reaches the effect. The
 * compressor follows it, so speech is evened out as much at low volume as at full volume. [matchDb]
 * raises or lowers the sound as if before the compressor, by moving its threshold the other way.
 */
fun Settings.plan(mixDb: Float = 0f, matchDb: Float = 0f) = EffectPlan(
    eqBands(),
    compressorBands().map { it.copy(thresholdDb = it.thresholdDb + mixDb - matchDb) },
    volumeDb(volumePercent) + matchDb,
    LIMITER_DB + LIMITER_RISE_DB * ((volumePercent - 100) / 100f).coerceIn(0f, 1f),
)

fun volumeDb(percent: Int) = if (percent <= 0) MUTE_DB else 20 * log10(percent / 100f)

fun Settings.eqBands(): List<Band> {
    var lower = MIN_HZ
    return eqEdges.map { upper ->
        val centre = sqrt(lower * upper)
        lower = upper
        // Warmth fades out slowly up to 1 kHz. A dip there takes the body out of a voice.
        val bass = when {
            upper <= 120f -> preset.shelfDb + warmthDb * 0.5f
            upper <= 250f -> preset.shelfDb + warmthDb
            // Night's bass cut stays below the body of voices.
            upper <= 400f -> maxOf(0f, preset.shelfDb) * 0.5f + warmthDb * 0.9f
            upper <= 630f -> warmthDb * 0.7f
            upper <= 800f -> warmthDb * 0.5f
            upper <= 1_000f -> warmthDb * 0.3f
            else -> 0f
        }
        val air = if (upper > 8_000f) preset.airDb else 0f
        // Half the lift at each edge of the speech band. Nothing above 5 kHz, where sibilance starts.
        val rise = ramp(centre, preset.liftFromHz / 2, preset.liftFromHz * 1.4f)
        val fall = if (centre < 5_000f) 1 - ramp(centre, 3_150f, 6_400f) else 0f
        Band(upper, bass + speechLiftDb * rise * fall + air)
    }
}

/** Goes smoothly from 0 at [from] to 1 at [to], measured in octaves. */
private fun ramp(hz: Float, from: Float, to: Float): Float {
    val t = (ln(hz / from) / ln(to / from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/**
 * Speech has far less energy above 5 kHz than below it. With one threshold for all bands only the middle
 * would be compressed, which dulls the 1 to 4 kHz lift and lets the top end stick out.
 */
private const val SIBILANCE_OFFSET_DB = -9f
private const val AIR_OFFSET_DB = -14f
private const val DE_ESSER_THRESHOLD_DB = -30f

private fun Settings.compressorBands(): List<CompressorBand> {
    val base = preset.compression
    val deEssRatio = when (deEsser) {
        DeEsser.OFF -> 0f
        DeEsser.LIGHT -> 0.5f
        DeEsser.ON -> 2f
    }
    return listOf(250f, 5_000f, 8_000f, 20_000f).map { upper ->
        val (ratio, threshold) = when (upper) {
            // Bass carries the most level, so full compression there would thin the sound.
            250f -> 1 + (base.ratio - 1) / 2 to base.thresholdDb
            5_000f -> base.ratio to base.thresholdDb
            8_000f -> base.ratio + deEssRatio to minOf(base.thresholdDb, DE_ESSER_THRESHOLD_DB) + SIBILANCE_OFFSET_DB
            else -> base.ratio to base.thresholdDb + AIR_OFFSET_DB
        }
        CompressorBand(upper, ratio, threshold, base.makeupDb)
    }
}
