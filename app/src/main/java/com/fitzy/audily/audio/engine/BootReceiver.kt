package com.fitzy.audily.audio.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Turns Audily back on after a restart or an update, if it was on before. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (SettingsStore.get(context).resume) EffectService.turnOn(context)
    }
}
