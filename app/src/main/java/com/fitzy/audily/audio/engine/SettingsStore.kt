package com.fitzy.audily.audio.engine

import android.content.Context
import androidx.core.content.edit
import com.fitzy.audily.audio.dsp.DeEsser
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's settings, shared by the screen and the service and kept between launches. */
class SettingsStore private constructor(context: Context) {

    // Renamed when the presets were retuned, so old slider values do not hide the new ones.
    private val prefs = context.getSharedPreferences("settings-0.5", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(read())
    val settings: StateFlow<Settings> = mutable.asStateFlow()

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
        val parts = (value as? String).orEmpty().split(";")
        val preset = Preset.entries.find { it.name == parts[0] } ?: return@mapNotNull null
        key.removePrefix(PIN) to Settings(
            preset,
            parts.getOrNull(1)?.toFloatOrNull() ?: preset.speechLiftDb,
            parts.getOrNull(2)?.toFloatOrNull() ?: preset.warmthDb,
            DeEsser.entries.find { it.name == parts.getOrNull(3) } ?: preset.deEsser,
        )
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
        }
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
        )
    }

    companion object {
        private const val PIN = "app:"

        @Volatile private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore = instance ?: synchronized(this) {
            instance ?: SettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
