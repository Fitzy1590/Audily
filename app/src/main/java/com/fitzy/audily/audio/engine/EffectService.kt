package com.fitzy.audily.audio.engine

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.fitzy.audily.QuickActivity
import com.fitzy.audily.R
import com.fitzy.audily.audio.analyzer.ContentAudioAnalyzer
import com.fitzy.audily.audio.analyzer.ContentHint
import com.fitzy.audily.audio.dsp.SoundEffects
import com.fitzy.audily.audio.dsp.EffectPlan
import com.fitzy.audily.audio.dsp.EffectProblem
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.dsp.VoiceSound
import com.fitzy.audily.audio.dsp.boostIsSpent
import com.fitzy.audily.audio.dsp.fairComparison
import com.fitzy.audily.audio.dsp.loudnessChangeDb
import com.fitzy.audily.audio.dsp.plan
import java.time.LocalTime
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which side of a comparison at equal loudness is playing. */
enum class Side(val voice: VoiceSound? = null) {
    ORIGINAL,
    ENHANCED,
    WARM(VoiceSound.WARM),
    BALANCED(VoiceSound.BALANCED),
    CLEAR(VoiceSound.CLEAR),
}

/** The settings heard on this side. */
fun Settings.on(side: Side) =
    side.voice?.let { copy(speechLiftDb = it.speechLiftDb, warmthDb = it.warmthDb) } ?: this

/** What the engine has reported. */
data class EngineState(
    val on: Boolean = false,
    val problem: EffectProblem? = null,
    val hearing: Hearing = Hearing.NOT_ALLOWED,
    /** True when Android lets Audily see which app is playing. */
    val appAccess: Boolean = false,
    val app: PlayingApp? = null,
    /** How much loudness matching changes the playing sound, or null when it cannot work. */
    val matchDb: Float? = null,
    /** True once enough has been heard to compare at equal loudness. */
    val canCompare: Boolean = false,
    val side: Side? = null,
    /** How much louder Audily is than the original in normal use, while comparing. */
    val louderByDb: Float? = null,
    /** True when the sound is too loud already for the volume slider to add much. */
    val boostSpent: Boolean = false,
)

/** Keeps the effect attached while other apps are on screen. */
class EffectService : Service() {

    private val scope = MainScope()
    private val handler = Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val store by lazy { SettingsStore.get(this) }
    private val processor = SoundEffects(::onHealth)
    private var retried = false
    private var shown: Preset? = null
    private var output: OutputLevel? = null
    private var soundCheck = SoundCheck()
    private var mixVolume = MixVolume()
    private var mixDb = 0f
    private var match = LoudnessMatch()
    private var matchDb = 0f
    /** Fixed while comparing, so neither side changes level. */
    private var compareLevelDb = 0f

    private val reattach = Runnable {
        Diagnostics.record("reattach")
        output?.release()
        output = null
        openLevel()
        attach()
    }

    private val poll = object : Runnable {
        override fun run() {
            // Android gives no event when its audio service restarts. Losing control is the only sign.
            if (state.value.problem == null && !processor.hasControl) onHealth(EffectProblem(EffectProblem.Kind.DISABLED))
            checkSound()
            hint = contentHint()
            if (state.value.side == null) store.followNight(LocalTime.now().hour)
            checkApp()
            handler.postDelayed(this, POLL_MS)
        }
    }

    private val analyzer = ContentAudioAnalyzer()
    private var hint = ContentHint.NONE
    private val analyze = object : Runnable {
        override fun run() {
            val settings = store.settings.value
            val listening = settings.auto && state.value.side == null && audio.isMusicActive && appChoice() == null
            val frame = if (listening) output?.frame() else null
            if (frame == null) {
                analyzer.reset()
            } else {
                analyzer.add(SystemClock.elapsedRealtime(), frame, hint, settings.preset)?.let {
                    Diagnostics.record("auto $it")
                    store.set(settings.with(it, auto = true))
                }
            }
            handler.postDelayed(this, if (listening) ContentAudioAnalyzer.FRAME_MS else POLL_MS)
        }
    }

    private val outputs = object : AudioDeviceCallback() {
        private var ready = false

        override fun onAudioDevicesAdded(added: Array<AudioDeviceInfo>) {
            // The first call lists what is already connected.
            if (ready) changed() else ready = true
        }

        override fun onAudioDevicesRemoved(removed: Array<AudioDeviceInfo>) = changed()

        private fun changed() {
            Diagnostics.record("output changed")
            retried = false
            handler.removeCallbacks(reattach)
            handler.postDelayed(reattach, SETTLE_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            store.resume = false
            stopSelf()
            return START_NOT_STICKY
        }
        store.resume = true
        showNotification(store.settings.value.preset)
        if (!state.value.on) {
            Diagnostics.record("on")
            mutableState.value = EngineState(on = true)
            openLevel()
            attach()
            scope.launch {
                store.settings.drop(1).collect { settings ->
                    processor.update(plan())
                    if (settings.preset != shown) showNotification(settings.preset)
                }
            }
            scope.launch {
                state.map { it.side }.distinctUntilChanged().drop(1).collect { side ->
                    Diagnostics.record("compare $side")
                    processor.update(plan())
                }
            }
            audio.registerAudioDeviceCallback(outputs, handler)
            handler.post(poll)
            handler.post(analyze)
        } else if (openLevel()) {
            attach()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        audio.unregisterAudioDeviceCallback(outputs)
        handler.removeCallbacksAndMessages(null)
        processor.release()
        output?.release()
        Diagnostics.record("off")
        mutableState.value = EngineState()
    }

    /** What the effect should do now, in normal use or on one side of a comparison. */
    private fun plan(): EffectPlan {
        val side = state.value.side
        val settings = store.settings.value.let { if (side == null) it else it.on(side) }
        if (side == null) return settings.plan(matchDb)
        val fair = settings.fairComparison(compareLevelDb + mixDb)
        val normal = settings.plan(matchDb).loudnessChangeDb(compareLevelDb + mixDb)
        mutableState.update { it.copy(louderByDb = normal) }
        return if (side == Side.ORIGINAL) fair.original else fair.audily
    }

    private fun onHealth(problem: EffectProblem?) {
        if (problem != state.value.problem) Diagnostics.record("health ${problem ?: "ok"}")
        val controlReturned = problem == null && state.value.problem?.kind == EffectProblem.Kind.CONTROL_LOST
        mutableState.update { it.copy(problem = problem) }
        when {
            controlReturned -> handler.post { processor.update(plan()) }
            // Try once, then leave the reason on screen. Never fight another app for control.
            problem?.kind == EffectProblem.Kind.DISABLED && !retried -> {
                retried = true
                handler.postDelayed(reattach, SETTLE_MS)
            }
        }
    }

    private fun attach() {
        processor.attach(plan())
        if (Diagnostics.on) Diagnostics.record("effects ${processor.describe()}")
    }

    /**
     * Returns true when it has just started to listen. Android runs these effects in the order they were
     * created, so the sound effects must then be attached again, or this would hear the changed sound.
     */
    private fun openLevel(): Boolean {
        if (output != null) return false
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        output = OutputLevel.open()
        soundCheck = SoundCheck()
        mixVolume = MixVolume()
        mutableState.update { it.copy(hearing = if (output == null) Hearing.UNAVAILABLE else Hearing.QUIET) }
        return output != null
    }

    /** What Auto should use for the playing app, or null to go by the sound. */
    private fun appChoice(): Settings? {
        val app = state.value.app ?: return null
        return store.pins.value[app.packageName] ?: app.usual?.let { Settings(it) }
    }

    private fun checkApp() {
        val app = playingApp(state.value.app)
        if (app?.packageName != state.value.app?.packageName) Diagnostics.record("playing app changed")
        mutableState.update { it.copy(appAccess = app != null || hasMediaAccess(), app = app) }
        val settings = store.settings.value
        val choice = appChoice()
        if (settings.auto && state.value.side == null && choice != null && choice != settings.tone()) {
            store.set(settings.withTone(choice, auto = true))
        }
    }

    /** The volume of the phone's own speaker or a cable. Bluetooth and HDMI devices set their own. */
    @SuppressLint("WrongConstant") // Lint cannot see that softwareVolume holds output types only.
    private fun deviceVolumeDb(): Float? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val media = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        val type = audio.getAudioDevicesForAttributes(media).singleOrNull()?.type ?: return null
        if (type !in softwareVolume) return null
        val index = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        return audio.getStreamVolumeDb(AudioManager.STREAM_MUSIC, index, type)
    }

    private fun checkSound() {
        val (peak, rms) = output?.level() ?: return
        val volumeDb = deviceVolumeDb()
        val mix = mixVolume.add(volumeDb, peak)
        // With an unknown volume, a quiet app and a low volume look the same, so matching would fight the
        // volume buttons.
        val full = audio.isVolumeFixed ||
            audio.getStreamVolume(AudioManager.STREAM_MUSIC) == audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val canMatch = store.settings.value.matchLoudness && (volumeDb != null || full || mixVolume.appliedLater)
        val gain = when {
            state.value.side != null -> matchDb
            audio.isMusicActive -> match.add(rms - mix, state.value.app?.packageName, canMatch)
            else -> if (canMatch) matchDb else 0f
        }
        if (state.value.side == null) match.levelDb?.let { compareLevelDb = it }
        mutableState.update { it.copy(matchDb = gain.takeIf { canMatch }, canCompare = match.levelDb != null) }
        match.levelDb?.let { level ->
            val spent = store.settings.value.boostIsSpent(gain, level + mix)
            mutableState.update { it.copy(boostSpent = spent) }
        }
        if (mix != mixDb || gain != matchDb) {
            Diagnostics.record("mix volume $mix dB, peak $peak dB, rms $rms dB, match $gain dB")
            mixDb = mix
            matchDb = gain
            processor.update(plan())
        }
        val muted = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 ||
            store.settings.value.volumePercent == 0
        val hearing = soundCheck.add(SystemClock.elapsedRealtime(), peak, audio.isMusicActive && !muted)
        if (hearing != state.value.hearing) Diagnostics.record("hearing $hearing")
        mutableState.update { it.copy(hearing = hearing) }
    }

    private fun contentHint(): ContentHint {
        val playing = audio.activePlaybackConfigurations.map { it.audioAttributes }
        return when {
            playing.any { it.usage == AudioAttributes.USAGE_GAME } -> ContentHint.GAME
            playing.any { it.contentType == AudioAttributes.CONTENT_TYPE_MOVIE } -> ContentHint.MOVIE
            playing.any { it.usage == AudioAttributes.USAGE_MEDIA && it.contentType == AudioAttributes.CONTENT_TYPE_SPEECH } ->
                ContentHint.SPEECH
            else -> ContentHint.NONE
        }
    }

    private fun showNotification(preset: Preset) {
        shown = preset
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, QuickActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, EffectService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title, getString(preset.label)))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.turn_off), stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val CHANNEL = "effect"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "stop"
        private const val POLL_MS = 1_000L
        private const val SETTLE_MS = 1_000L
        private val softwareVolume = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
        )

        private val mutableState = MutableStateFlow(EngineState())
        val state: StateFlow<EngineState> = mutableState.asStateFlow()

        /** Also call this after the microphone permission is granted, to start the sound check. */
        fun turnOn(context: Context) {
            context.startForegroundService(Intent(context, EffectService::class.java))
        }

        /** Null goes back to normal use. */
        fun compare(side: Side?) = mutableState.update { it.copy(side = side.takeIf { _ -> it.canCompare }) }

        fun turnOff(context: Context) {
            SettingsStore.get(context).resume = false
            context.stopService(Intent(context, EffectService::class.java))
        }
    }
}

val Preset.label: Int
    get() = when (this) {
        Preset.TV_NEWS -> R.string.preset_tv
        Preset.MOVIES -> R.string.preset_movies
        Preset.MUSIC -> R.string.preset_music
        Preset.SPORTS -> R.string.preset_sports
        Preset.GAMING -> R.string.preset_gaming
        Preset.NIGHT -> R.string.preset_night
    }
