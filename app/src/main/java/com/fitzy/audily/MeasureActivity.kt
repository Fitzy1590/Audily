package com.fitzy.audily

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.fitzy.audily.audio.dsp.SoundDelay
import com.fitzy.audily.audio.engine.Diagnostics
import com.fitzy.audily.sync.SyncRecorder
import com.fitzy.audily.sync.SyncResult
import com.fitzy.audily.ui.MeasureModel
import com.fitzy.audily.ui.MeasureScreen
import com.fitzy.audily.ui.mobile.phonePill
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Measures the sync test on a TV with this phone's camera and microphone. */
class MeasureActivity : ComponentActivity() {

    private val needed = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    private var allowed by mutableStateOf(false)
    private var refused by mutableStateOf(false)
    private var progress by mutableStateOf<Float?>(null)
    private var result by mutableStateOf<SyncResult?>(null)
    private var tvDelay by mutableStateOf(SoundDelay.NONE)
    private var recorder: SyncRecorder? = null
    private var running: Job? = null
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = allowed()
        refused = !allowed
    }

    private fun allowed() = needed.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val model = MeasureModel(
                allowed, refused, progress, result, recorder?.sharedClock == true, tvDelay,
                onAllow = { ask.launch(needed) },
                onMeasure = ::measure,
                onTvDelay = {
                    tvDelay = it
                    // The old result belongs to the old delay.
                    result = null
                },
            )
            MeasureScreen(
                model, phonePill,
                WindowInsets.safeDrawing.add(WindowInsets(16.dp, 16.dp, 16.dp, 16.dp)).asPaddingValues(),
            ) { modifier ->
                val upright = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
                AndroidView({ context -> SurfaceView(context).also(::connect) }, modifier.aspectRatio(if (upright) 9 / 16f else 16 / 9f, true))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        allowed = allowed()
    }

    /** The camera runs exactly as long as its picture is on screen. */
    private fun connect(view: SurfaceView) = view.holder.addCallback(object : SurfaceHolder.Callback {
        private var mine: SyncRecorder? = null

        override fun surfaceCreated(holder: SurfaceHolder) {
            val created = SyncRecorder(this@MeasureActivity) { result = SyncResult.Failed.NO_CAMERA }
            mine = created
            recorder = created
            holder.setFixedSize(created.size.width, created.size.height)
        }

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            // The first call can still have the size of the view.
            if (width == mine?.size?.width && height == mine?.size?.height) mine?.open(holder.surface)
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            running?.cancel()
            progress = null
            mine?.close()
            if (recorder === mine) recorder = null
            mine = null
        }
    })

    private fun measure() {
        val recorder = recorder ?: return
        result = null
        progress = 0f
        running = lifecycleScope.launch {
            val found = recorder.measure { progress = it }
            Diagnostics.record("sync $found, shared clock ${recorder.sharedClock}, tv delay $tvDelay")
            result = found
            progress = null
        }
    }
}
