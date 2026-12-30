package com.fitzy.audily.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fitzy.audily.R
import com.fitzy.audily.audio.dsp.SoundDelay
import com.fitzy.audily.sync.SyncResult
import com.fitzy.audily.sync.advanceMs
import com.fitzy.audily.sync.delayFor
import com.fitzy.audily.sync.marginMs
import com.fitzy.audily.ui.theme.Contour
import com.fitzy.audily.ui.theme.Type
import kotlin.math.abs
import kotlin.math.roundToInt

/** [progress] is null unless a measurement is running. */
data class MeasureModel(
    val allowed: Boolean,
    val refused: Boolean,
    val progress: Float?,
    val result: SyncResult?,
    val sharedClock: Boolean,
    /** The delay set on the TV while it was measured. */
    val tvDelay: SoundDelay,
    val onAllow: () -> Unit,
    val onMeasure: () -> Unit,
    val onTvDelay: (SoundDelay) -> Unit,
)

@Composable
private fun name(delay: SoundDelay) =
    if (delay == SoundDelay.NONE) stringResource(R.string.delay_none) else stringResource(R.string.delay_about, delay.aboutMs)

/** The phone watches and listens to the sync test on a TV. [camera] shows what it sees. */
@Composable
fun MeasureScreen(model: MeasureModel, pill: Pill, padding: PaddingValues, camera: @Composable (Modifier) -> Unit) {
    Box(Modifier.fillMaxSize().background(Contour.canvas), Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(padding),
            Arrangement.spacedBy(16.dp),
        ) {
            BasicText(stringResource(R.string.measure_title), style = Type.title)
            if (!model.allowed) {
                BasicText(stringResource(R.string.measure_permission), style = Type.body)
                if (model.refused) BasicText(stringResource(R.string.measure_refused), style = Type.body.copy(color = Contour.text))
                pill(stringResource(R.string.measure_allow), null, Modifier.fillMaxWidth(), model.onAllow)
                return@Column
            }
            model.result?.let { Result(it, model) }
            if (model.result !is SyncResult.Measured) BasicText(stringResource(R.string.measure_steps), style = Type.body)
            camera(Modifier.height(280.dp).align(Alignment.CenterHorizontally))
            if (model.progress != null) {
                BasicText(stringResource(R.string.measure_running), style = Type.body.copy(color = Contour.text))
                Box(Modifier.fillMaxWidth().height(8.dp).background(Contour.line, CircleShape)) {
                    Box(Modifier.fillMaxWidth(model.progress).fillMaxHeight().background(Contour.gold, CircleShape))
                }
            } else {
                TuneSlider(
                    stringResource(R.string.measure_tv_delay), name(model.tvDelay),
                    model.tvDelay.ordinal.toFloat(), 0f..SoundDelay.entries.lastIndex.toFloat(), 1f,
                ) { model.onTvDelay(SoundDelay.entries[it.toInt()]) }
                val label = if (model.result == null) R.string.measure_start else R.string.measure_again
                pill(stringResource(label), null, Modifier.fillMaxWidth(), model.onMeasure)
            }
        }
    }
}

@Composable
private fun Result(result: SyncResult, model: MeasureModel) {
    val failure = when (result) {
        SyncResult.Failed.NO_CAMERA -> R.string.measure_no_camera
        SyncResult.Failed.NO_FLASH -> R.string.measure_no_flash
        SyncResult.Failed.NO_BEEP -> R.string.measure_no_beep
        SyncResult.Failed.UNSTEADY -> R.string.measure_unsteady
        is SyncResult.Measured -> null
    }
    Column(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(8.dp),
    ) {
        if (failure != null) {
            BasicText(stringResource(failure), style = Type.body.copy(color = Contour.text))
            return@Column
        }
        result as SyncResult.Measured
        val offset = result.offsetMs.roundToInt()
        val margin = marginMs(result, model.sharedClock).roundToInt()
        val headline = when {
            offset < 0 -> stringResource(R.string.measure_early, -offset)
            offset > 0 -> stringResource(R.string.measure_late, offset)
            else -> stringResource(R.string.measure_exact)
        }
        BasicText(headline, style = Type.title.copy(color = Contour.metric))
        BasicText(stringResource(R.string.measure_margin, margin, result.pairs), style = Type.body)
        val delay = delayFor(result.offsetMs, model.tvDelay)
        val advance = advanceMs(result.offsetMs, model.tvDelay)
        val advice = when {
            abs(offset) <= margin -> stringResource(R.string.measure_in_sync)
            delay != model.tvDelay && advance <= margin -> stringResource(R.string.measure_set_delay, name(delay))
            advance > 0 -> stringResource(R.string.measure_advance, advance)
            else -> stringResource(R.string.measure_longest)
        }
        BasicText(advice, style = Type.body.copy(color = Contour.text))
    }
}
