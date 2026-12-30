package com.fitzy.audily

import android.Manifest
import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.engine.Diagnostics
import com.fitzy.audily.audio.engine.EffectService
import com.fitzy.audily.audio.engine.QuickTile
import com.fitzy.audily.audio.engine.SettingsStore
import com.fitzy.audily.ui.QuickPanel
import com.fitzy.audily.ui.ScreenModel
import com.fitzy.audily.ui.mobile.MobileScreen
import com.fitzy.audily.ui.mobile.phonePill
import com.fitzy.audily.ui.tv.TvScreen
import com.fitzy.audily.ui.tv.tvPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class MainActivity : ComponentActivity() {

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val askLevel = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && EffectService.state.value.on) EffectService.turnOn(this)
        // Without listening, Auto can still go by the app that is playing.
        val possible = granted || EffectService.state.value.appAccess
        if (possible && autoAfterPermission) SettingsStore.get(this).run { set(settings.value.copy(auto = true)) }
        if (!possible && autoAfterPermission) message = getString(R.string.auto_refused)
        autoAfterPermission = false
    }
    private var autoAfterPermission = false
    private var message by mutableStateOf<String?>(null)
    private var logging by mutableStateOf(Diagnostics.on)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val isTv = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK ==
            Configuration.UI_MODE_TYPE_TELEVISION
        autoAfterPermission = savedInstanceState?.getBoolean(AUTO_ASKED) == true
        val store = SettingsStore.get(this)
        setContent {
            val engine by EffectService.state.collectAsState()
            val settings by store.settings.collectAsState()
            val pins by store.pins.collectAsState()
            val app = engine.app?.packageName
            val quick = this is QuickActivity
            val model = ScreenModel(
                engine, settings, logging, message,
                onPower = ::setPower,
                onSettings = {
                    store.set(it)
                    if (quick && !engine.on) setPower(true)
                },
                onCheckSound = { askLevel.launch(Manifest.permission.RECORD_AUDIO) },
                onAuto = ::setAuto,
                onLogging = {
                    Diagnostics.on = it
                    logging = it
                },
                onExport = ::export,
                pinned = pins[app],
                onPin = {
                    if (app != null) {
                        store.pin(app, it)
                        if (it != null) store.set(it.copy(auto = true))
                    }
                },
                onAppAccess = ::askAppAccess,
                onCompare = EffectService::compare,
                onAddTile = if (isTv || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null else ::addTile,
                onSync = { startActivity(Intent(this, SyncActivity::class.java)) },
                onMeasure = { startActivity(Intent(this, MeasureActivity::class.java)) }
                    .takeIf { !isTv && packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA) },
            )
            if (quick) {
                val edge = if (isTv) 48.dp else 16.dp
                val padding = WindowInsets.safeDrawing.add(WindowInsets(edge, edge, edge, edge)).asPaddingValues()
                QuickPanel(model, if (isTv) tvPill else phonePill, isTv, padding, ::finish)
            } else if (isTv) {
                TvScreen(model)
            } else {
                val tabletop by remember { tabletop() }.collectAsState(false)
                MobileScreen(
                    model,
                    tabletop,
                    WindowInsets.safeDrawing.add(WindowInsets(16.dp, 16.dp, 16.dp, 16.dp)).asPaddingValues(),
                )
            }
        }
    }

    /** Folding can recreate the screen while Android's permission question is open. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(AUTO_ASKED, autoAfterPermission)
    }

    /** Keyboard shortcuts: 1 to 6 pick a preset, A switches Auto, P switches Audily. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount > 0 || !event.hasNoModifiers()) return super.onKeyDown(keyCode, event)
        val store = SettingsStore.get(this)
        val preset = Preset.entries.getOrNull(keyCode - KeyEvent.KEYCODE_1)
        when {
            preset != null -> store.set(store.settings.value.with(preset))
            keyCode == KeyEvent.KEYCODE_A -> setAuto(!store.settings.value.auto)
            keyCode == KeyEvent.KEYCODE_P -> setPower(!EffectService.state.value.on)
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    /** A comparison lowers the sound, so it must not go on unseen. */
    override fun onStop() {
        super.onStop()
        EffectService.compare(null)
    }

    private fun tabletop() = WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this).map { info ->
        info.displayFeatures.filterIsInstance<FoldingFeature>().any {
            it.state == FoldingFeature.State.HALF_OPENED && it.orientation == FoldingFeature.Orientation.HORIZONTAL
        }
    }

    private fun setPower(on: Boolean) {
        if (!on) return EffectService.turnOff(this)
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(permission)
        }
        EffectService.turnOn(this)
    }

    private fun setAuto(on: Boolean) {
        val permission = Manifest.permission.RECORD_AUDIO
        if (on && checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            autoAfterPermission = true
            return askLevel.launch(permission)
        }
        val store = SettingsStore.get(this)
        store.set(store.settings.value.copy(auto = on))
    }

    private fun askAppAccess() {
        message = getString(R.string.app_access_blocked)
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            message = getString(R.string.app_access_missing)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun addTile() = getSystemService(StatusBarManager::class.java).requestAddTileService(
        ComponentName(this, QuickTile::class.java),
        getString(R.string.app_name),
        Icon.createWithResource(this, R.drawable.ic_notification),
        mainExecutor,
    ) {}

    private fun export() {
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        val text = Diagnostics.report(version, EffectService.state.value, SettingsStore.get(this).settings.value)
        lifecycleScope.launch {
            val name = withContext(Dispatchers.IO) { Diagnostics.export(applicationContext, text) }
            message = if (name == null) getString(R.string.export_failed) else getString(R.string.exported, name)
        }
    }

    private companion object {
        const val AUTO_ASKED = "autoAsked"
    }
}
