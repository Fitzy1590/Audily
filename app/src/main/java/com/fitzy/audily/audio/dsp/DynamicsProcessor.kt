package com.fitzy.audily.audio.dsp

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing

/** Why the effect is not running. [detail] is an exception name or an Android error code. */
data class EffectProblem(val kind: Kind, val detail: String = "") {
    enum class Kind { CREATE_FAILED, ENABLE_FAILED, UPDATE_FAILED, CONTROL_LOST, DISABLED, SKIPPED }
}

/**
 * Applies [Settings] to the device's global output mix (audio session 0), which carries other apps'
 * sound. Android marks this use as deprecated, so every change of health goes to [onHealth], with
 * null meaning healthy. Use it from one thread.
 */
class DynamicsProcessor(private val onHealth: (EffectProblem?) -> Unit) {

    private var effect: DynamicsProcessing? = null
    private var applied: EffectPlan? = null
    private var wantEnabled = false

    /** False when another app has the effect, or when Android's audio service has restarted. */
    val hasControl: Boolean get() = effect?.hasControl() == true

    /** Creates the effect again from nothing. */
    fun attach(settings: Settings) {
        release()
        val plan = settings.plan()
        val created = try {
            DynamicsProcessing(PRIORITY, GLOBAL_SESSION, config(plan))
        } catch (e: RuntimeException) {
            onHealth(EffectProblem(EffectProblem.Kind.CREATE_FAILED, e.javaClass.simpleName))
            return
        }
        effect = created
        applied = plan
        created.setControlStatusListener { source, control ->
            if (source !== effect) return@setControlStatusListener
            // Another app may have changed the values, so start clean when control comes back.
            if (control) applied = null
            onHealth(if (control) null else EffectProblem(EffectProblem.Kind.CONTROL_LOST))
        }
        created.setEnableStatusListener { source, enabled ->
            if (source === effect && wantEnabled && !enabled) onHealth(EffectProblem(EffectProblem.Kind.DISABLED))
        }
        if (created.hasControl()) enable(created, !settings.unprocessed) else onHealth(EffectProblem(EffectProblem.Kind.CONTROL_LOST))
    }

    /** Changes the running effect without recreating it, so the sound does not drop out. */
    fun update(settings: Settings) {
        val current = effect ?: return attach(settings)
        if (!current.hasControl()) return
        val plan = settings.plan()
        try {
            val old = applied
            plan.eq.forEachIndexed { i, band ->
                if (band != old?.eq?.get(i)) current.setPreEqBandAllChannelsTo(i, band.toEffect())
            }
            plan.compressor.forEachIndexed { i, band ->
                if (band != old?.compressor?.get(i)) current.setMbcBandAllChannelsTo(i, band.toEffect())
            }
            if (plan.volumeDb != old?.volumeDb) current.setPostEqBandAllChannelsTo(0, volumeBand(plan))
            applied = plan
        } catch (e: RuntimeException) {
            applied = null
            onHealth(EffectProblem(EffectProblem.Kind.UPDATE_FAILED, e.javaClass.simpleName))
            return
        }
        enable(current, !settings.unprocessed)
    }

    fun release() {
        val old = effect ?: return
        effect = null
        applied = null
        old.release()
    }

    private fun enable(target: DynamicsProcessing, enabled: Boolean) {
        wantEnabled = enabled
        val result = target.setEnabled(enabled)
        onHealth(
            if (result == AudioEffect.SUCCESS) null
            else EffectProblem(EffectProblem.Kind.ENABLE_FAILED, result.toString()),
        )
    }

    private fun config(plan: EffectPlan): DynamicsProcessing.Config {
        val eq = DynamicsProcessing.Eq(true, true, plan.eq.size)
        plan.eq.forEachIndexed { i, band -> eq.setBand(i, band.toEffect()) }
        val compressor = DynamicsProcessing.Mbc(true, true, plan.compressor.size)
        plan.compressor.forEachIndexed { i, band -> compressor.setBand(i, band.toEffect()) }
        val volume = DynamicsProcessing.Eq(true, true, 1).apply { setBand(0, volumeBand(plan)) }
        return DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            CHANNELS,
            true, plan.eq.size,
            true, plan.compressor.size,
            true, 1,
            true,
        )
            .setPreEqAllChannelsTo(eq)
            .setMbcAllChannelsTo(compressor)
            .setPostEqAllChannelsTo(volume)
            .setLimiterAllChannelsTo(limiter())
            .build()
    }

    private fun Band.toEffect() = DynamicsProcessing.EqBand(true, upperHz, gainDb)

    private fun CompressorBand.toEffect() = DynamicsProcessing.MbcBand(
        true, upperHz, 5f, 120f, ratio, thresholdDb, KNEE_DB, NO_GATE_DB, 1f, 0f, makeupDb,
    )

    /** Volume sits after the compressor and before the limiter. */
    private fun volumeBand(plan: EffectPlan) = DynamicsProcessing.EqBand(true, 20_000f, plan.volumeDb)

    /**
     * Android's limiter follows the RMS level, not peaks. Peaks run roughly 10 dB above RMS, so a
     * threshold near 0 dBFS would let boosted sound clip. It still cannot guarantee a peak ceiling.
     */
    private fun limiter() = DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 20f, -10f, 0f)

    private companion object {
        const val GLOBAL_SESSION = 0
        const val PRIORITY = 0
        const val CHANNELS = 2
        const val KNEE_DB = 6f
        const val NO_GATE_DB = -90f
    }
}
