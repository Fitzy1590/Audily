package com.fitzy.audily

import android.app.Application
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import com.fitzy.audily.audio.dsp.EffectProblem
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.engine.EffectService
import com.fitzy.audily.audio.engine.EngineState
import com.fitzy.audily.audio.engine.SettingsStore
import com.fitzy.audily.audio.engine.label
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Optional
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioEffect
import org.robolectric.shadows.ShadowLooper

/** Robolectric's effect never has control. This one can gain and lose it. */
@Implements(AudioEffect::class)
open class ControlledEffect : ShadowAudioEffect() {
    @Implementation
    fun hasControl() = control

    companion object {
        var control = true
    }
}

@Implements(DynamicsProcessing::class)
class ControlledDynamics : ControlledEffect() {
    /** The only value that DynamicsProcessing reads back is its channel count. */
    override fun getDefaultParameter(parameter: ByteBuffer): Optional<ByteBuffer> =
        Optional.of(ByteBuffer.allocate(4).order(ByteOrder.nativeOrder()).putInt(2).apply { flip() })
}

/** Runs on simulated audio, so it proves the service logic and not that any device applies the effect. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], shadows = [ControlledEffect::class, ControlledDynamics::class])
class EffectServiceTest {

    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `turning on attaches the effect and settings change it while it runs`() {
        EffectService.turnOn(app)
        val service = Robolectric.buildService(EffectService::class.java, shadowOf(app).nextStartedService)
            .create().startCommand(0, 1)
        assertTrue(EffectService.state.value.on)
        assertNull(EffectService.state.value.problem)

        val store = SettingsStore.get(app)
        for (preset in Preset.entries) {
            store.set(Settings(preset, volumePercent = 200))
            ShadowLooper.idleMainLooper()
            assertNull("$preset", EffectService.state.value.problem)
            val title = shadowOf(service.get()).lastForegroundNotification.extras.getString("android.title")
            assertEquals("${app.getString(preset.label)} is on", title)
        }

        service.destroy()
        assertEquals(EngineState(), EffectService.state.value)
    }

    @Test
    fun `losing control is retried once and then reported`() {
        ControlledEffect.control = true
        val service = Robolectric.buildService(EffectService::class.java, Intent()).create().startCommand(0, 1)
        ControlledEffect.control = false
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)
        assertEquals(EffectProblem.Kind.CONTROL_LOST, EffectService.state.value.problem?.kind)
        service.destroy()
        ControlledEffect.control = true
    }

    @Test
    fun `the notification can turn Audily off`() {
        val service = Robolectric.buildService(EffectService::class.java, Intent()).create().startCommand(0, 1)
        val stop = shadowOf(service.get()).lastForegroundNotification.actions.single().actionIntent
        service.get().onStartCommand(shadowOf(stop).savedIntent, 0, 2)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }
}
