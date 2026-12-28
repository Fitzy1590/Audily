package com.fitzy.audily

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import com.fitzy.audily.audio.engine.EffectService
import com.fitzy.audily.ui.ProbeScreen

class MainActivity : ComponentActivity() {

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val askLevel = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val sound = EffectService.state.value.sound
        // Sending the same sound again makes the service open the level meter.
        if (granted && sound != null) EffectService.select(this, sound)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val isTv = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK ==
            Configuration.UI_MODE_TYPE_TELEVISION
        val device = getString(R.string.device, Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE)
        setContent {
            val state by EffectService.state.collectAsState()
            val padding = if (isTv) {
                PaddingValues(horizontal = 48.dp, vertical = 27.dp)
            } else {
                WindowInsets.safeDrawing.add(WindowInsets(24.dp, 24.dp, 24.dp, 24.dp)).asPaddingValues()
            }
            ProbeScreen(
                state = state,
                device = device,
                padding = padding,
                onSelect = { sound ->
                    if (sound != null) requestNotifications()
                    EffectService.select(this, sound)
                },
                onAllowLevel = { askLevel.launch(Manifest.permission.RECORD_AUDIO) },
            )
        }
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) askNotifications.launch(permission)
    }
}
