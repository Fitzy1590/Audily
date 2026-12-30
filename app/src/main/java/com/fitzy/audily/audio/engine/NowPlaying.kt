package com.fitzy.audily.audio.engine

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import com.fitzy.audily.audio.dsp.Preset

/** Android shows which app is playing only to an app with notification access. This reads no notifications. */
class MediaAccess : NotificationListenerService()

/** [usual] is the preset that suits everything the app plays, or null when that depends on the sound. */
data class PlayingApp(val packageName: String, val name: String, val usual: Preset?)

fun Context.hasMediaAccess() = try {
    sessions()
    true
} catch (_: SecurityException) {
    false
}

/** Null without access, or when nothing that reports its state is playing. */
/** [last] is reused while the same app plays, so its name is not loaded every second. */
fun Context.playingApp(last: PlayingApp? = null): PlayingApp? {
    val session = try {
        // Android lists the most relevant session first.
        sessions().firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
    } catch (_: SecurityException) {
        null
    } ?: return null
    if (session.packageName == last?.packageName) return last
    val info = try {
        packageManager.getApplicationInfo(session.packageName, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        return PlayingApp(session.packageName, session.packageName, usualPreset(session.packageName))
    }
    return PlayingApp(
        session.packageName,
        packageManager.getApplicationLabel(info).toString(),
        usualPreset(session.packageName, info.category),
    )
}

private fun Context.sessions() = getSystemService(MediaSessionManager::class.java)
    .getActiveSessions(ComponentName(this, MediaAccess::class.java))

private val filmApps = setOf(
    "com.netflix.ninja",
    "com.netflix.mediaclient",
    "com.disney.disneyplus",
    "com.amazon.amazonvideo.livingroom",
    "com.amazon.avod.thirdpartyclient",
)

internal fun usualPreset(packageName: String, category: Int = ApplicationInfo.CATEGORY_UNDEFINED) = when {
    packageName in filmApps -> Preset.MOVIES
    category == ApplicationInfo.CATEGORY_GAME -> Preset.GAMING
    category == ApplicationInfo.CATEGORY_NEWS -> Preset.TV_NEWS
    // Music apps also play podcasts and video apps play anything, so those are left to the sound itself.
    else -> null
}
