package com.fitzy.audily.audio.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.fitzy.audily.MainActivity
import com.fitzy.audily.R
import com.fitzy.audily.audio.dsp.DynamicsProcessor
import com.fitzy.audily.audio.dsp.EffectProblem
import com.fitzy.audily.audio.dsp.TestSound
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface Level {
    data object NotAllowed : Level
    data object Unavailable : Level
    data class Measured(val recentPeakDb: Float?) : Level
}

/** What the engine has reported. [sound] is null when Audily is off. */
data class EngineState(
    val sound: TestSound? = null,
    val problem: EffectProblem? = null,
    val level: Level = Level.NotAllowed,
)

/** Keeps the effect attached while other apps are on screen. */
class EffectService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val processor = DynamicsProcessor { problem ->
        handler.post { mutableState.update { it.copy(problem = problem) } }
    }
    private val recentPeak = RecentPeak()
    private var output: OutputLevel? = null
    private val poll = object : Runnable {
        override fun run() {
            val peak = output?.peakDb()
            if (peak != null) {
                val recent = recentPeak.add(SystemClock.elapsedRealtime(), peak)
                mutableState.update { it.copy(level = Level.Measured(recent)) }
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val sound = intent?.getStringExtra(EXTRA_SOUND)?.let(TestSound::valueOf)
        if (sound == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        showNotification(sound)
        if (sound != state.value.sound || state.value.problem != null) {
            mutableState.update { it.copy(sound = sound, problem = null) }
            processor.start(sound)
        }
        startLevel()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        processor.release()
        output?.release()
        handler.removeCallbacksAndMessages(null)
        mutableState.value = EngineState()
    }

    private fun startLevel() {
        if (output != null) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        output = OutputLevel.open()
        if (output == null) {
            mutableState.update { it.copy(level = Level.Unavailable) }
        } else {
            handler.post(poll)
        }
    }

    private fun showNotification(sound: TestSound) {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, EffectService::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title, getString(sound.label)))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.notification_stop), stop).build())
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
        private const val EXTRA_SOUND = "sound"
        private const val POLL_MS = 500L

        private val mutableState = MutableStateFlow(EngineState())
        val state: StateFlow<EngineState> = mutableState.asStateFlow()

        /** Applies [sound], or turns Audily off when it is null. */
        fun select(context: Context, sound: TestSound?) {
            val intent = Intent(context, EffectService::class.java)
            if (sound == null) {
                context.stopService(intent)
            } else {
                context.startForegroundService(intent.putExtra(EXTRA_SOUND, sound.name))
            }
        }
    }
}

val TestSound.label: Int
    get() = when (this) {
        TestSound.MUFFLED -> R.string.sound_muffled
        TestSound.SPEECH_LIFT -> R.string.sound_speech
    }
