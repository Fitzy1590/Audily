package com.fitzy.audily

import android.app.Application
import com.fitzy.audily.audio.dsp.TestSound
import com.fitzy.audily.audio.engine.EffectService
import com.fitzy.audily.audio.engine.EngineState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Runs on simulated audio, so it proves the service logic and not that any device applies the effect. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36])
class EffectServiceTest {

    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `choosing sounds keeps one notified service and turning off clears the state`() {
        EffectService.select(app, TestSound.MUFFLED)
        val service = Robolectric.buildService(EffectService::class.java, shadowOf(app).nextStartedService)
            .create().startCommand(0, 1)
        assertEquals(TestSound.MUFFLED, EffectService.state.value.sound)
        assertNull(EffectService.state.value.problem)
        assertNotNull(shadowOf(service.get()).lastForegroundNotification)

        EffectService.select(app, TestSound.SPEECH_LIFT)
        service.withIntent(shadowOf(app).nextStartedService).startCommand(0, 2)
        assertEquals(TestSound.SPEECH_LIFT, EffectService.state.value.sound)

        service.destroy()
        assertEquals(EngineState(), EffectService.state.value)
    }
}
