package com.fitzy.audily

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fitzy.audily.audio.dsp.EffectProblem
import com.fitzy.audily.audio.dsp.TestSound
import com.fitzy.audily.audio.engine.EngineState
import com.fitzy.audily.audio.engine.Level
import com.fitzy.audily.ui.ProbeScreen
import java.io.File
import org.junit.Assert.assertEquals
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
class ProbeScreenTest {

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

    private val state = mutableStateOf(EngineState())

    private fun show(padding: PaddingValues = PaddingValues(24.dp)) = compose.setContent {
        ProbeScreen(state.value, "Test device, Android 16", padding, { state.value = EngineState(it) }, {})
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use {
            // captureToImage() waits for a hardware frame that Robolectric never delivers.
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    @Config(qualifiers = "w369dp-h905dp-420dpi")
    fun `phone selects a sound and reports the real state`() {
        show()
        compose.onNodeWithText("Muffled").performClick().assertIsSelected()
        save("cover")
        state.value = EngineState(TestSound.MUFFLED, EffectProblem(EffectProblem.Kind.CONTROL_LOST))
        compose.onNodeWithText("Not processing: another app took control of the effect").assertExists()
    }

    @Test
    @Config(qualifiers = "w707dp-h823dp-420dpi")
    fun `unfolded shows the level reading`() {
        state.value = EngineState(TestSound.SPEECH_LIFT, level = Level.Measured(-12f))
        show()
        compose.onNodeWithText("-12 dB").assertExists()
        save("unfolded")
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun `remote reaches every control`() {
        show(PaddingValues(horizontal = 48.dp, vertical = 27.dp))
        compose.onNode(hasText("Normal sound")).assertIsFocused()
        press(Key.DirectionDown)
        compose.onNodeWithText("Muffled").assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(TestSound.MUFFLED, state.value.sound)
        press(Key.DirectionDown)
        compose.onNodeWithText("Speech lift").assertIsFocused()
        save("tv")
        press(Key.DirectionLeft)
        compose.onNodeWithText("Check sound level").assertIsFocused()
    }

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }
}
