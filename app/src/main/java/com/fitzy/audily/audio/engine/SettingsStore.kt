package com.fitzy.audily.audio.engine

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.fitzy.audily.audio.dsp.DeEsser
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.dsp.SoundDelay
import com.fitzy.audily.audio.dsp.isNight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's settings, shared by the screen and the service and kept between launches. */
class SettingsStore private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("settings-0.5", Context.MODE_PRIVATE).also(::dropOldTuning)
    private val mutable = MutableStateFlow(read())
    val settings: StateFlow<Settings> = mutable.asStateFlow()

    /** After presets are retuned, old slider values would hide the new ones. The chosen presets stay. */
    private fun dropOldTuning(prefs: SharedPreferences) {
        if (prefs.getInt("tuning", 0) == TUNING) return
        prefs.edit {
            prefs.all.forEach { (key, value) ->
                if (key.startsWith(PIN)) putString(key, value.toString().substringBefore(";"))
            }
            remove("speechLift")
            remove("warmth")
            remove("deEsser")
            putInt("tuning", TUNING)
        }
    }

    /** The sound the user chose for each app, by package name. Volume is not part of it. */
    private val mutablePins = MutableStateFlow(readPins())
    val pins: StateFlow<Map<String, Settings>> = mutablePins.asStateFlow()

    /** Null forgets the app. */
    fun pin(packageName: String, value: Settings?) {
        mutablePins.value = if (value == null) pins.value - packageName else pins.value + (packageName to value.tone())
        prefs.edit {
            if (value == null) {
                remove(PIN + packageName)
            } else {
                putString(PIN + packageName, with(value) { "$preset;$speechLiftDb;$warmthDb;$deEsser" })
            }
        }
    }

    private fun readPins() = prefs.all.filterKeys { it.startsWith(PIN) }.mapNotNull { (key, value) ->
        val pinned = tone((value as? String).orEmpty()) ?: return@mapNotNull null
        key.removePrefix(PIN) to pinned
    }.toMap()

    fun set(value: Settings) {
        mutable.value = value
        prefs.edit {
            putString("preset", value.preset.name)
            putFloat("speechLift", value.speechLiftDb)
            putFloat("warmth", value.warmthDb)
            putString("deEsser", value.deEsser.name)
            putInt("volume", value.volumePercent)
            putBoolean("auto", value.auto)
            putBoolean("match", value.matchLoudness)
            putString("delay", value.delay.name)
            putBoolean("night", value.nightHours)
        }
    }

    /** True while Audily is on, so that it can come back after a restart. */
    var resume: Boolean
        get() = prefs.getBoolean("resume", false)
        set(value) = prefs.edit { putBoolean("resume", value) }

    /**
     * Turns Night on when the night hours start and puts the earlier sound back when they end. It acts
     * only on those two moments, so a choice made during the night stays.
     */
    fun followNight(hour: Int) {
        val now = settings.value
        val night = now.nightHours && isNight(hour)
        val before = prefs.getString("beforeNight", null)
        if (night && before == null) {
            prefs.edit { putString("beforeNight", with(now) { "$preset;$speechLiftDb;$warmthDb;$deEsser;$auto" }) }
            set(now.with(Preset.NIGHT))
        } else if (!night && before != null) {
            prefs.edit { remove("beforeNight") }
            val old = tone(before) ?: return
            if (now.preset == Preset.NIGHT && !now.auto) set(now.withTone(old, auto = before.endsWith("true")))
        }
    }

    private fun tone(saved: String): Settings? {
        val parts = saved.split(";")
        val preset = Preset.entries.find { it.name == parts[0] } ?: return null
        return Settings(
            preset,
            parts.getOrNull(1)?.toFloatOrNull() ?: preset.speechLiftDb,
            parts.getOrNull(2)?.toFloatOrNull() ?: preset.warmthDb,
            DeEsser.entries.find { it.name == parts.getOrNull(3) } ?: preset.deEsser,
        )
    }

    private fun read(): Settings {
        val preset = Preset.entries.find { it.name == prefs.getString("preset", null) } ?: return Settings()
        return Settings(
            preset,
            prefs.getFloat("speechLift", preset.speechLiftDb),
            prefs.getFloat("warmth", preset.warmthDb),
            DeEsser.entries.find { it.name == prefs.getString("deEsser", null) } ?: preset.deEsser,
            prefs.getInt("volume", 100),
            prefs.getBoolean("auto", false),
            prefs.getBoolean("match", true),
            SoundDelay.entries.find { it.name == prefs.getString("delay", null) } ?: SoundDelay.NONE,
            prefs.getBoolean("night", false),
        )
    }

    companion object {
        private const val PIN = "app:"

        /** Raise this whenever the preset table changes. */
        private const val TUNING = 10

        @Volatile private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore = instance ?: synchronized(this) {
            instance ?: SettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
