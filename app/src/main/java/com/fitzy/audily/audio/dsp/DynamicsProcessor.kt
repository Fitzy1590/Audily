package com.fitzy.audily.audio.dsp

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing

/** Why the effect is not running. [detail] is an exception name or an Android error code. */
data class EffectProblem(val kind: Kind, val detail: String = "") {
    enum class Kind { CREATE_FAILED, ENABLE_FAILED, CONTROL_LOST, DISABLED }
}

/**
 * Applies a [TestSound] to the device's global output mix (audio session 0), which carries other
 * apps' sound. Android marks this use as deprecated, so every failure is reported to [onProblem].
 */
class DynamicsProcessor(private val onProblem: (EffectProblem) -> Unit) {

    private var effect: DynamicsProcessing? = null

    fun start(sound: TestSound) {
        release()
        val created = try {
            DynamicsProcessing(PRIORITY, GLOBAL_SESSION, config(sound))
        } catch (e: RuntimeException) {
            onProblem(EffectProblem(EffectProblem.Kind.CREATE_FAILED, e.javaClass.simpleName))
            return
        }
        effect = created
        val result = created.setEnabled(true)
        if (result != AudioEffect.SUCCESS) {
            release()
            onProblem(EffectProblem(EffectProblem.Kind.ENABLE_FAILED, result.toString()))
            return
        }
        created.setControlStatusListener { source, hasControl ->
            if (source === effect && !hasControl) onProblem(EffectProblem(EffectProblem.Kind.CONTROL_LOST))
        }
        created.setEnableStatusListener { source, enabled ->
            if (source === effect && !enabled) onProblem(EffectProblem(EffectProblem.Kind.DISABLED))
        }
    }

    fun release() {
        val old = effect ?: return
        effect = null
        old.release()
    }

    private fun config(sound: TestSound): DynamicsProcessing.Config {
        val eq = DynamicsProcessing.Eq(true, true, sound.bands.size)
        sound.bands.forEachIndexed { i, band ->
            eq.setBand(i, DynamicsProcessing.EqBand(true, band.upperHz, band.gainDb))
        }
        return DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            CHANNELS,
            true, sound.bands.size,
            false, 0,
            false, 0,
            true,
        )
            .setPreEqAllChannelsTo(eq)
            .setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -2f, 0f))
            .build()
    }

    private companion object {
        const val GLOBAL_SESSION = 0
        const val PRIORITY = 0
        const val CHANNELS = 2
    }
}
