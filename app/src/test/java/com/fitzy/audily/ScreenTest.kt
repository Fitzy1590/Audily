package com.fitzy.audily

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fitzy.audily.audio.dsp.EffectProblem
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.dsp.SoundDelay
import com.fitzy.audily.audio.engine.EngineState
import com.fitzy.audily.audio.engine.Hearing
import com.fitzy.audily.audio.engine.PlayingApp
import com.fitzy.audily.sync.SyncResult
import com.fitzy.audily.ui.MeasureModel
import com.fitzy.audily.ui.MeasureScreen
import com.fitzy.audily.ui.QuickPanel
import com.fitzy.audily.ui.ScreenModel
import com.fitzy.audily.ui.SyncScreen
import com.fitzy.audily.ui.mobile.MobileScreen
import com.fitzy.audily.ui.mobile.phonePill
import com.fitzy.audily.ui.tv.TvScreen
import com.fitzy.audily.ui.tv.tvPill
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
@OptIn(ExperimentalTestApi::class)
class ScreenTest {

    /** A TV has no touch mode. This must be set before the activity starts. */
    @get:Rule(order = 0)
    val touchMode = TestRule { base, description ->
        object : Statement() {
            override fun evaluate() {
                val tv = "television" in description.getAnnotation(Config::class.java).qualifiers
                InstrumentationRegistry.getInstrumentation().setInTouchMode(!tv)
                base.evaluate()
            }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val engine = mutableStateOf(EngineState(on = true, hearing = Hearing.SOUND, appAccess = true, app = PlayingApp("yt", "YouTube", null), matchDb = 3.5f))
    private val message = mutableStateOf<String?>(null)
    private val pinned = mutableStateOf<Settings?>(null)
    private val settings = mutableStateOf(Settings())

    @Composable
    private fun model() = ScreenModel(
        engine.value, settings.value, false, message.value,
        { engine.value = EngineState(it) }, { settings.value = it },
        {}, { settings.value = settings.value.copy(auto = it) }, {}, {},
        pinned = pinned.value, onPin = { pinned.value = it?.tone() },
        onCompare = { engine.value = engine.value.copy(side = it) },
    )

    private fun phone(tabletop: Boolean = false) =
        compose.setContent { MobileScreen(model(), tabletop, PaddingValues(16.dp)) }

    private fun save(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        // captureToImage() waits for a hardware frame that Robolectric never delivers.
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    @Config(qualifiers = "w369dp-h1400dp-420dpi")
    fun `cover screen changes preset and tuning and reports the real state`() {
        phone()
        compose.onNodeWithText("Processing").assertExists()
        save("cover")
        compose.onNodeWithText("Night").performClick().assertIsSelected().assertHeightIsAtLeast(48.dp)
        assertEquals(Preset.NIGHT, settings.value.preset)
        compose.onNodeWithContentDescription("Volume").performTouchInput { swipeRight(startX = centerX) }
        assertEquals(200, settings.value.volumePercent)
        engine.value = EngineState(true, EffectProblem(EffectProblem.Kind.CONTROL_LOST))
        compose.onNodeWithText("Not processing: another sound app is in control", substring = true).assertExists()
        save("cover-problem")
    }

    @Test
    @Config(qualifiers = "w369dp-h1400dp-420dpi")
    fun `Music has working volume and tone`() {
        phone()
        compose.onNodeWithText("Music").performClick().assertIsSelected()
        compose.onNodeWithText("Processing").assertExists()
        compose.onNodeWithContentDescription("Volume").performTouchInput { swipeRight(startX = centerX) }
        assertEquals(200, settings.value.volumePercent)
        engine.value = engine.value.copy(boostSpent = true)
        compose.onNodeWithText("already close to the loudest", substring = true).assertExists()
        save("cover-music")
    }

    @Test
    @Config(qualifiers = "w369dp-h1400dp-420dpi")
    fun `changing the tone or the preset turns Auto off, and volume does not`() {
        phone()
        fun auto() = compose.onNodeWithText("Auto").performClick().assertIsSelected()
        auto()
        save("cover-auto")
        compose.onNodeWithContentDescription("Volume").performTouchInput { swipeRight(startX = centerX) }
        assertTrue(settings.value.auto)
        compose.onNodeWithContentDescription("Warmth").performTouchInput { swipeRight(startX = centerX) }
        assertTrue(!settings.value.auto)
        auto()
        compose.onNodeWithText("Movies").performClick()
        assertTrue(!settings.value.auto)
    }

    @Test
    @Config(qualifiers = "w707dp-h823dp-420dpi")
    fun `unfolded puts curve and controls side by side`() {
        phone()
        save("unfolded")
    }

    @Test
    @Config(qualifiers = "w823dp-h707dp-land-420dpi")
    fun `half folded keeps controls below the hinge`() {
        phone(tabletop = true)
        val top = compose.onNodeWithText("Preset").fetchSemanticsNode().boundsInRoot.top
        assertTrue(top >= compose.onRoot().fetchSemanticsNode().size.height / 2)
        save("tabletop")
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun `remote reaches and changes every control`() {
        engine.value = EngineState()
        compose.setContent { TvScreen(model()) }
        compose.onNodeWithText("Turn on").assertIsFocused()
        press(Key.DirectionCenter)
        assertTrue(engine.value.on)
        press(Key.DirectionRight)
        repeat(3) { press(Key.DirectionDown) }
        press(Key.DirectionCenter)
        assertTrue(settings.value.preset in listOf(Preset.GAMING, Preset.NIGHT))
        save("tv-preset")
        repeat(4) { if (!volumeFocused()) press(Key.DirectionDown) }
        compose.onNodeWithContentDescription("Volume").assertIsFocused()
        val before = settings.value.volumePercent
        press(Key.DirectionRight)
        assertEquals(before + 5, settings.value.volumePercent)
        press(Key.DirectionLeft)
        assertEquals(before, settings.value.volumePercent)
        save("tv-volume")
        for (name in listOf("Speech lift", "Warmth", "Soften harsh S sounds")) {
            press(Key.DirectionDown)
            compose.onNodeWithContentDescription(name).assertIsFocused()
        }
        save("tv-end")
        // Left always adjusts a slider, so the way back to the left column is through the presets.
        repeat(7) { press(Key.DirectionUp) }
        compose.onNodeWithText("Auto").assertIsFocused()
        press(Key.DirectionCenter)
        assertTrue(settings.value.auto)
        save("tv-auto")
        press(Key.DirectionLeft)
        compose.onNodeWithText("Turn off").assertIsFocused()
        repeat(6) { press(Key.DirectionDown) }
        compose.onNodeWithText("Export diagnostics").assertIsFocused()
        save("tv-extras")
        message.value = compose.activity.getString(R.string.app_access_missing)
        repeat(4) { press(Key.DirectionUp) }
        compose.onNodeWithText("Let Audily see which app is playing").assertIsFocused()
        compose.onNodeWithText("allow_listener", substring = true).assertIsDisplayed()
        save("tv-message")
    }

    @Test
    @Config(qualifiers = "w369dp-h880dp-420dpi")
    fun `the quick panel stays open after a choice and keeps it for the app`() {
        var closed = false
        compose.setContent { QuickPanel(model(), phonePill, tv = false, PaddingValues(16.dp)) { closed = true } }
        compose.onNodeWithText("Movies").performClick().assertIsSelected()
        compose.onNodeWithText("Always use Movies for YouTube").performClick()
        compose.onNodeWithText("Always using Movies for YouTube").assertIsSelected()
        assertEquals(Preset.MOVIES, pinned.value?.preset)
        assertTrue(!closed)
        save("quick")
        engine.value = engine.value.copy(canCompare = true, louderByDb = 4.2f)
        compose.onNodeWithText("Compare at the same loudness").performClick()
        compose.onNodeWithText("Original").assertIsSelected()
        compose.onNodeWithText("Warm").performClick().assertIsSelected()
        save("quick-compare")
        compose.onNodeWithText("Keep Warm").performClick()
        assertEquals(2f, settings.value.speechLiftDb)
        assertEquals(null, engine.value.side)
        compose.onRoot().performTouchInput { click(Offset(centerX, 20f)) }
        assertTrue(closed)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun `the quick panel works with a remote`() {
        compose.setContent { QuickPanel(model(), tvPill, tv = true, PaddingValues(48.dp)) {} }
        compose.onNodeWithText("Turn off").assertIsFocused()
        press(Key.DirectionDown)
        compose.onNodeWithText("Auto").assertIsFocused()
        repeat(2) { press(Key.DirectionDown) }
        press(Key.DirectionCenter)
        save("tv-quick")
        assertTrue(settings.value.preset in listOf(Preset.MUSIC, Preset.SPORTS))
        repeat(2) { press(Key.DirectionDown) }
        press(Key.DirectionCenter)
        assertEquals(settings.value.preset, pinned.value?.preset)
    }

    private fun sync(tv: Boolean) = compose.setContent {
        SyncScreen(
            engine.value.on, settings.value, tv, if (tv) tvPill else phonePill, PaddingValues(if (tv) 27.dp else 16.dp),
            { engine.value = EngineState(it) }, { settings.value = it },
        ) { Box(it.background(Color.White)) }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun `the sync test compares and delays with a remote`() {
        sync(tv = true)
        compose.onNodeWithText("Audily is on. Turn off").assertIsFocused()
        press(Key.DirectionCenter)
        assertTrue(!engine.value.on)
        press(Key.DirectionDown)
        repeat(3) { press(Key.DirectionRight) }
        assertEquals(SoundDelay.MIDDLE, settings.value.delay)
        save("tv-sync")
    }

    @Test
    @Config(qualifiers = "w369dp-h880dp-420dpi")
    fun `the sync test fits the cover screen`() {
        sync(tv = false)
        compose.onNodeWithContentDescription("Delay sound").performTouchInput { swipeRight(startX = centerX) }
        assertEquals(SoundDelay.LONGEST, settings.value.delay)
        save("sync")
    }

    private var tvDelay by mutableStateOf(SoundDelay.NONE)

    private fun measure(result: SyncResult?, progress: Float? = null, allowed: Boolean = true) = compose.setContent {
        MeasureScreen(
            MeasureModel(allowed, false, progress, result, true, tvDelay, {}, {}, { tvDelay = it }), phonePill, PaddingValues(16.dp),
        ) { Box(it.aspectRatio(9 / 16f, true).background(Color.DarkGray)) }
    }

    @Test
    @Config(qualifiers = "w369dp-h880dp-420dpi")
    fun `an early sound names the delay to set on the TV`() {
        measure(SyncResult.Measured(-24f, 2f, 23))
        compose.onNodeWithText("Sound is 24 ms early").assertIsDisplayed()
        compose.onNodeWithText("Give or take about 12 ms", substring = true).assertIsDisplayed()
        compose.onNodeWithText("set Delay sound to: About 20 ms", substring = true).assertIsDisplayed()
        save("measure-early")
    }

    @Test
    @Config(qualifiers = "w369dp-h880dp-420dpi")
    fun `late and small offsets do not suggest a delay`() {
        val shown = mutableStateOf(SyncResult.Measured(62f, 2f, 23))
        compose.setContent {
            MeasureScreen(MeasureModel(true, false, null, shown.value, true, tvDelay, {}, {}, {}), phonePill, PaddingValues(16.dp)) {}
        }
        compose.onNodeWithText("about 60 ms earlier", substring = true).assertExists()
        shown.value = SyncResult.Measured(-9f, 2f, 23)
        compose.onNodeWithText("nothing needs to change", substring = true).assertExists()
        shown.value = SyncResult.Measured(20f, 2f, 23)
        tvDelay = SoundDelay.MIDDLE
        compose.onNodeWithText("set Delay sound to: Off", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = "w369dp-h880dp-420dpi")
    fun `the measuring screen explains itself first`() {
        measure(null)
        compose.onNodeWithText("Start measuring").assertExists()
        save("measure")
    }

    @Test
    @Config(qualifiers = "w707dp-h823dp-420dpi")
    fun `the measuring screen runs unfolded`() {
        measure(null, progress = 0.4f)
        save("measure-unfolded")
    }

    private fun volumeFocused() =
        compose.onNodeWithContentDescription("Volume").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }
}
