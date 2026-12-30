package com.fitzy.audily.audio.engine

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.time.Instant
import com.fitzy.audily.audio.dsp.Settings

/**
 * Off until the user turns it on. It holds only fixed event names, error codes and settings, so there
 * is never an account, app name or sound in it to redact.
 */
object Diagnostics {
    private const val MAX_EVENTS = 200
    private val events = ArrayDeque<String>()

    @Volatile var on = false

    fun record(event: String) {
        if (!on) return
        synchronized(events) {
            if (events.size == MAX_EVENTS) events.removeFirst()
            events.addLast("${Instant.now()} $event")
        }
    }

    fun report(version: String, state: EngineState, settings: Settings): String = buildString {
        appendLine("Audily $version")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}")
        appendLine("Exported: ${Instant.now()}")
        // The playing app says what someone watches, so it stays out of the file.
        appendLine("State: ${state.copy(app = null)}")
        appendLine("Settings: $settings")
        appendLine(if (on) "Events:" else "Events: logging is off")
        synchronized(events) { events.forEach(::appendLine) }
    }

    /** Saves [text] to Downloads and returns the file name, or null if Android refused. */
    fun export(context: Context, text: String): String? = runCatching {
        val name = "audily-diagnostics-${Instant.now().epochSecond}.txt"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
            resolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name).writeText(text)
        }
        name
    }.getOrNull()
}
