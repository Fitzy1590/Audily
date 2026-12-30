package com.fitzy.audily

import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.fitzy.audily.audio.engine.EffectService
import com.fitzy.audily.audio.engine.SettingsStore
import com.fitzy.audily.ui.SyncScreen
import com.fitzy.audily.ui.mobile.phonePill
import com.fitzy.audily.ui.tv.tvPill

/** Plays a flash and a beep that belong together, to see and hear whether they arrive together. */
class SyncActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val tv = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
        val store = SettingsStore.get(this)
        setContent {
            val engine by EffectService.state.collectAsState()
            val settings by store.settings.collectAsState()
            val edge = if (tv) 27.dp else 16.dp
            SyncScreen(
                engine.on, settings, tv, if (tv) tvPill else phonePill,
                WindowInsets.safeDrawing.add(WindowInsets(edge * 2, edge, edge * 2, edge)).asPaddingValues(),
                onPower = { if (it) EffectService.turnOn(this) else EffectService.turnOff(this) },
                onSettings = {
                    store.set(it)
                    // The delay does nothing while Audily is off.
                    if (!engine.on) EffectService.turnOn(this)
                },
            ) { modifier ->
                AndroidView({ context ->
                    VideoView(context).apply {
                        // The remote belongs to the controls.
                        isFocusable = false
                        // Also runs after returning to the screen, where the video would otherwise stay stopped.
                        setOnPreparedListener {
                            it.isLooping = true
                            start()
                        }
                        setVideoURI(Uri.parse("android.resource://$packageName/${R.raw.sync_test}"))
                    }
                }, modifier)
            }
        }
    }
}
