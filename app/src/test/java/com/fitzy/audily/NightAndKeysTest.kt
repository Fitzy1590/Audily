package com.fitzy.audily

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.dsp.isNight
import com.fitzy.audily.audio.engine.BootReceiver
import com.fitzy.audily.audio.engine.Diagnostics
import com.fitzy.audily.audio.engine.EngineState
import com.fitzy.audily.audio.engine.PlayingApp
import com.fitzy.audily.audio.engine.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class NightAndKeysTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = SettingsStore.get(context)

    @Test
    fun `night hours cross midnight`() {
        assertEquals(listOf(true, true, true, false, false), listOf(22, 0, 6, 7, 21).map(::isNight))
    }

    @Test
    fun `Night comes on for the night and the earlier sound comes back`() {
        store.set(Settings(Preset.MUSIC, speechLiftDb = 6f, nightHours = true, auto = true))
        store.followNight(22)
        assertEquals(Preset.NIGHT, store.settings.value.preset)
        assertFalse(store.settings.value.auto)
        store.followNight(7)
        assertEquals(Settings(Preset.MUSIC, speechLiftDb = 6f, nightHours = true, auto = true), store.settings.value)
    }

    @Test
    fun `a choice made during the night stays`() {
        store.set(Settings(Preset.MUSIC, nightHours = true))
        store.followNight(23)
        store.set(store.settings.value.with(Preset.MOVIES))
        store.followNight(1)
        store.followNight(8)
        assertEquals(Preset.MOVIES, store.settings.value.preset)
    }

    @Test
    fun `a restart turns Audily on only if it was on`() {
        val boot = Intent(Intent.ACTION_BOOT_COMPLETED)
        val app = shadowOf(context as android.app.Application)
        store.resume = false
        BootReceiver().onReceive(context, boot)
        assertNull(app.nextStartedService)
        store.resume = true
        BootReceiver().onReceive(context, boot)
        assertNotNull(app.nextStartedService)
    }

    @Test
    fun `number keys pick presets`() {
        store.set(Settings())
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        activity.onKeyDown(KeyEvent.KEYCODE_3, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_3))
        assertEquals(Preset.MUSIC, store.settings.value.preset)
    }

    @Test
    fun `the diagnostics file does not name the playing app`() {
        val state = EngineState(app = PlayingApp("com.secret.app", "Secret", null))
        val report = Diagnostics.report("test", state, Settings())
        assertTrue("ecret" !in report)
    }
}
