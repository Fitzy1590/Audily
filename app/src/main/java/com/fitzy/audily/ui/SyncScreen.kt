package com.fitzy.audily.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fitzy.audily.R
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.dsp.SoundDelay
import com.fitzy.audily.ui.theme.Contour
import com.fitzy.audily.ui.theme.Type

/** The flash and beep [video], with the controls under it so nothing covers the picture. */
@Composable
fun SyncScreen(
    on: Boolean,
    settings: Settings,
    tv: Boolean,
    pill: Pill,
    padding: PaddingValues,
    onPower: (Boolean) -> Unit,
    onSettings: (Settings) -> Unit,
    video: @Composable (Modifier) -> Unit,
) {
    val first = remember { FocusRequester() }
    if (tv) LaunchedEffect(Unit) { first.requestFocus() }
    val help: @Composable () -> Unit = {
        BasicText(stringResource(if (tv) R.string.sync_help_tv else R.string.sync_help), style = Type.body)
    }
    val controls: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, Arrangement.spacedBy(8.dp)) {
            val label = if (on) R.string.sync_on else R.string.sync_off
            pill(stringResource(label), null, Modifier.fillMaxWidth().focusRequester(first)) { onPower(!on) }
            TuneSlider(
                stringResource(R.string.delay),
                if (settings.delay == SoundDelay.NONE) stringResource(R.string.delay_none)
                else stringResource(R.string.delay_about, settings.delay.aboutMs),
                settings.delay.ordinal.toFloat(), 0f..SoundDelay.entries.lastIndex.toFloat(), 1f,
            ) { onSettings(settings.copy(delay = SoundDelay.entries[it.toInt()])) }
        }
    }
    val size = LocalWindowInfo.current.containerSize
    val wide = size.width > size.height
    Column(Modifier.fillMaxSize().background(Contour.canvas).padding(padding), Arrangement.spacedBy(16.dp)) {
        video(Modifier.weight(1f).align(Alignment.CenterHorizontally).aspectRatio(16 / 9f, wide))
        if (wide) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(32.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { help() }
                controls(Modifier.weight(1f))
            }
        } else {
            help()
            controls(Modifier.fillMaxWidth())
        }
    }
}
