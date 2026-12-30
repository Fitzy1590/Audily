package com.fitzy.audily

import android.app.Application
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import com.fitzy.audily.audio.dsp.EffectProblem
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.dsp.SoundDelay
import com.fitzy.audily.audio.engine.EffectService
import com.fitzy.audily.audio.engine.EngineState
import com.fitzy.audily.audio.engine.SettingsStore
import com.fitzy.audily.audio.engine.Side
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

/** The parts of Android's five-band equalizer that Audily reads back. */
@Implements(Equalizer::class)
class ControlledEqualizer : ControlledEffect() {
    override fun getDefaultParameter(parameter: ByteBuffer): Optional<ByteBuffer> {
        val request = parameter.duplicate().order(ByteOrder.nativeOrder()).apply { rewind() }
        val reply = ByteBuffer.allocate(4).order(ByteOrder.nativeOrder())
        when (request.getInt()) {
            Equalizer.PARAM_NUM_BANDS -> reply.putShort(5)
            Equalizer.PARAM_LEVEL_RANGE -> reply.putShort(-1500).putShort(1500)
            Equalizer.PARAM_CENTER_FREQ -> reply.putInt(listOf(60, 230, 910, 3_600, 14_000)[request.getInt()] * 1_000)
            else -> reply.putShort(0)
        }
        return Optional.of(reply.apply { flip() })
    }
}

@Implements(DynamicsProcessing::class)
class ControlledDynamics : ControlledEffect() {
    init {
        running++
    }

    @Implementation
    override fun native_release() {
        running--
    }

    /** The only value that DynamicsProcessing reads back is its channel count. */
    override fun getDefaultParameter(parameter: ByteBuffer): Optional<ByteBuffer> =
        Optional.of(ByteBuffer.allocate(4).order(ByteOrder.nativeOrder()).putInt(2).apply { flip() })

    companion object {
        var running = 0
    }
}

/** Runs on simulated audio, so it proves the service logic and not that any device applies the effect. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], shadows = [ControlledEffect::class, ControlledEqualizer::class, ControlledDynamics::class])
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

        for (delay in SoundDelay.entries + SoundDelay.NONE) {
            store.set(store.settings.value.copy(delay = delay))
            ShadowLooper.idleMainLooper()
            assertNull("$delay", EffectService.state.value.problem)
            assertEquals("$delay", if (delay == SoundDelay.NONE) 0 else 1, ControlledDynamics.running)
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

    @Test
    fun `comparing needs sound first and stops when Audily is turned off`() {
        val service = Robolectric.buildService(EffectService::class.java, Intent()).create().startCommand(0, 1)
        EffectService.compare(Side.ORIGINAL)
        assertNull(EffectService.state.value.side)
        service.destroy()
        assertNull(EffectService.state.value.side)
    }

    @Test
    fun `Auto uses the sound kept for the playing app and keeps the volume`() {
        val manager = app.getSystemService(MediaSessionManager::class.java)
        val session = MediaSession(app, "player")
        val controller = session.controller
        shadowOf(controller).setPackageName("com.example.player")
        shadowOf(controller).setPlaybackState(
            PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build(),
        )
        shadowOf(manager).addController(controller)
        val store = SettingsStore.get(app)
        val kept = Settings(Preset.SPORTS, warmthDb = 5f)
        store.pin("com.example.player", kept)
        store.set(Settings(Preset.MUSIC, volumePercent = 150, auto = true))

        val service = Robolectric.buildService(EffectService::class.java, Intent()).create().startCommand(0, 1)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertEquals("com.example.player", EffectService.state.value.app?.packageName)
        assertEquals(kept.copy(volumePercent = 150, auto = true), store.settings.value)

        // A preset chosen by hand stays, whatever is kept.
        store.set(store.settings.value.with(Preset.NIGHT))
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertEquals(Preset.NIGHT, store.settings.value.preset)
        store.pin("com.example.player", null)
        assertTrue(store.pins.value.isEmpty())
        service.destroy()
    }
}
