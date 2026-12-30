package com.fitzy.audily.audio.dsp

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** Why the effect is not running. [detail] is an exception name or an Android error code. */
data class EffectProblem(val kind: Kind, val detail: String = "") {
    enum class Kind { CREATE_FAILED, ENABLE_FAILED, UPDATE_FAILED, CONTROL_LOST, DISABLED, SKIPPED }
}

/**
 * Applies an [EffectPlan] to the device's global output mix (audio session 0), which carries other apps'
 * sound. Android marks this use as deprecated, so every change of health goes to [onHealth], with
 * null meaning healthy. Use it from one thread.
 *
 * Both effects work sample by sample and add no delay in Android's own code. `DynamicsProcessing` works
 * on blocks and added 5 to 9 ms, so it only serves to delay sound on purpose. `BassBoost` removes the
 * deepest bass, so it is not used.
 */
class SoundEffects(private val onHealth: (EffectProblem?) -> Unit) {

    private var equalizer: Equalizer? = null
    private var gain: LoudnessEnhancer? = null
    private var delay: DynamicsProcessing? = null
    private var centresHz = emptyList<Float>()
    private var applied: EffectPlan? = null

    private val effects get() = listOfNotNull(equalizer, gain, delay)

    /** False when another app has an effect, or when Android's audio service has restarted. */
    val hasControl: Boolean get() = gain != null && effects.all { it.hasControl() }

    /** Creates the effects again from nothing. Android runs them in this order. */
    fun attach(plan: EffectPlan) {
        release()
        try {
            equalizer = Equalizer(PRIORITY, GLOBAL_SESSION).also { eq ->
                centresHz = (0 until eq.numberOfBands).map { eq.getCenterFreq(it.toShort()) / 1_000f }
            }
            gain = LoudnessEnhancer(GLOBAL_SESSION)
        } catch (e: RuntimeException) {
            release()
            onHealth(EffectProblem(EffectProblem.Kind.CREATE_FAILED, e.javaClass.simpleName))
            return
        }
        effects.forEach(::listen)
        if (hasControl) update(plan) else onHealth(EffectProblem(EffectProblem.Kind.CONTROL_LOST))
    }

    private fun listen(effect: AudioEffect) {
        effect.setControlStatusListener { source, control ->
            if (source !in effects) return@setControlStatusListener
            // Another app may have changed the values, so start clean when control comes back.
            if (control) applied = null
            onHealth(if (hasControl) null else EffectProblem(EffectProblem.Kind.CONTROL_LOST))
        }
        effect.setEnableStatusListener { source, enabled ->
            if (source in effects && !enabled) onHealth(EffectProblem(EffectProblem.Kind.DISABLED))
        }
    }

    /** Changes the running effects without recreating them, so the sound does not drop out. */
    fun update(plan: EffectPlan) {
        val equalizer = equalizer ?: return attach(plan)
        val gain = gain ?: return attach(plan)
        if (!hasControl) return
        try {
            val old = applied
            val setGain = { if (plan.gainDb != old?.gainDb) gain.setTargetGain((plan.gainDb * 100).roundToInt()) }
            // Lower before raising, so a change of preset is never louder than both presets.
            val gainFirst = old == null || plan.gainDb < old.gainDb
            if (gainFirst) setGain()
            if (plan.eq != old?.eq) {
                val (lowest, highest) = equalizer.bandLevelRange
                centresHz.forEachIndexed { i, hz ->
                    val level = (nearest(plan.eq, hz).gainDb * 100).roundToInt().coerceIn(lowest.toInt(), highest.toInt())
                    equalizer.setBandLevel(i.toShort(), level.toShort())
                }
            }
            if (!gainFirst) setGain()
            if (plan.delay != old?.delay) setDelay(plan.delay)
            applied = plan
        } catch (e: RuntimeException) {
            applied = null
            onHealth(EffectProblem(EffectProblem.Kind.UPDATE_FAILED, e.javaClass.simpleName))
            return
        }
        val failed = effects.map { it.setEnabled(true) }.find { it != AudioEffect.SUCCESS }
        onHealth(failed?.let { EffectProblem(EffectProblem.Kind.ENABLE_FAILED, it.toString()) })
    }

    /** The block size is fixed when the effect is created. Without a delay there is no effect at all. */
    private fun setDelay(wanted: SoundDelay) {
        val old = delay
        delay = null
        old?.release()
        if (wanted == SoundDelay.NONE) return
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, CHANNELS, false, 0, false, 0, false, 0, false,
        ).setPreferredFrameDuration(wanted.frameMs).build()
        delay = DynamicsProcessing(PRIORITY, GLOBAL_SESSION, config).also(::listen)
    }

    /** Names the effects that this device runs, because a manufacturer may replace Android's own. */
    fun describe() = effects.joinToString { "${it.descriptor.name} by ${it.descriptor.implementor}" } + ", bands $centresHz"

    fun release() {
        val old = effects
        equalizer = null
        gain = null
        delay = null
        applied = null
        old.forEach { it.release() }
    }

    /** Most devices have the bands of the plan. Others take the closest one. */
    private fun nearest(eq: List<Band>, hz: Float) = eq.minBy { abs(ln(it.hz / hz)) }

    private companion object {
        const val GLOBAL_SESSION = 0
        const val PRIORITY = 0
        const val CHANNELS = 2
    }
}
