package com.fitzy.audily.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fitzy.audily.R
import com.fitzy.audily.audio.dsp.DeEsser
import com.fitzy.audily.audio.dsp.EffectProblem
import com.fitzy.audily.audio.dsp.NIGHT_FROM
import com.fitzy.audily.audio.dsp.NIGHT_TO
import com.fitzy.audily.audio.dsp.Preset
import com.fitzy.audily.audio.dsp.Settings
import com.fitzy.audily.audio.dsp.eqBands
import com.fitzy.audily.audio.engine.EngineState
import com.fitzy.audily.audio.engine.Hearing
import com.fitzy.audily.audio.engine.Side
import com.fitzy.audily.audio.engine.label
import com.fitzy.audily.audio.engine.on
import com.fitzy.audily.ui.theme.Contour
import com.fitzy.audily.ui.theme.Type

/** True on TV, where nothing is touched and rows can sit closer together. */
val LocalCompact = compositionLocalOf { false }

/** Everything the screens show, and everything they can ask for. */
data class ScreenModel(
    val engine: EngineState,
    val settings: Settings,
    val logging: Boolean,
    val message: String?,
    val onPower: (Boolean) -> Unit,
    val onSettings: (Settings) -> Unit,
    val onCheckSound: () -> Unit,
    val onAuto: (Boolean) -> Unit,
    val onLogging: (Boolean) -> Unit,
    val onExport: () -> Unit,
    /** The sound kept for the playing app. */
    val pinned: Settings? = null,
    val onPin: (Settings?) -> Unit = {},
    val onAppAccess: () -> Unit = {},
    val onCompare: (Side?) -> Unit = {},
    /** Null where the device has no quick settings panel to add to. */
    val onAddTile: (() -> Unit)? = null,
    val onSync: () -> Unit = {},
    /** Null on a TV, which has no camera to measure with. */
    val onMeasure: (() -> Unit)? = null,
)

/** A button drawn by the phone or the TV screen in its own way. [selected] is null for plain actions. */
typealias Pill = @Composable (text: String, selected: Boolean?, modifier: Modifier, onClick: () -> Unit) -> Unit

@Composable
fun Title(model: ScreenModel, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        BasicText(stringResource(R.string.app_name), style = Type.title)
        val (text, color) = status(model.engine)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.padding(top = 8.dp).size(8.dp).background(color, CircleShape))
            BasicText(
                text,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = Type.body.copy(color = if (color == Contour.muted) Contour.muted else Contour.text),
            )
        }
    }
}

@Composable
private fun status(engine: EngineState): Pair<String, Color> {
    val problem = engine.problem
        ?: EffectProblem(EffectProblem.Kind.SKIPPED).takeIf { engine.hearing == Hearing.SKIPPED }
    return when {
        !engine.on -> stringResource(R.string.status_off) to Contour.muted
        problem != null -> stringResource(R.string.status_problem, problemText(problem)) to Contour.gold
        engine.hearing == Hearing.SOUND -> stringResource(R.string.status_processing) to Contour.active
        engine.hearing == Hearing.QUIET -> stringResource(R.string.status_on) to Contour.active
        else -> stringResource(R.string.status_on_unchecked) to Contour.active
    }
}

@Composable
private fun problemText(problem: EffectProblem) = when (problem.kind) {
    EffectProblem.Kind.CREATE_FAILED -> stringResource(R.string.problem_create, problem.detail)
    EffectProblem.Kind.ENABLE_FAILED -> stringResource(R.string.problem_enable, problem.detail)
    EffectProblem.Kind.UPDATE_FAILED -> stringResource(R.string.problem_update, problem.detail)
    EffectProblem.Kind.CONTROL_LOST -> stringResource(R.string.problem_control)
    EffectProblem.Kind.DISABLED -> stringResource(R.string.problem_disabled)
    EffectProblem.Kind.SKIPPED -> stringResource(R.string.problem_skipped)
}

@Composable
private fun decibels(value: Float) =
    if (value == 0f) stringResource(R.string.db_zero) else stringResource(R.string.db, value)

@Composable
fun CurveCard(model: ScreenModel, curveHeight: Dp) {
    val settings = model.settings
    val lift = decibels(settings.speechLiftDb)
    val description = stringResource(R.string.curve_description, lift)
    val note = when (settings.preset) {
        Preset.MOVIES -> R.string.curve_movies
        Preset.SPORTS -> R.string.curve_sports
        else -> R.string.curve_caption
    }
    Column(
        Modifier.background(Contour.surface, RoundedCornerShape(Contour.corner)).padding(16.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        GainCurve(
            bands = { settings.eqBands() },
            peakLabel = { lift.takeIf { settings.speechLiftDb > 0f } },
            active = { model.engine.on && model.engine.problem == null },
            modifier = Modifier.fillMaxWidth().height(curveHeight).semantics { contentDescription = description },
        )
        BasicText(stringResource(note), style = Type.body)
    }
}

@Composable
fun Presets(model: ScreenModel, pill: Pill, autoModifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val auto = model.settings.auto
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            BasicText(stringResource(R.string.presets), style = Type.label)
            pill(stringResource(R.string.auto), auto, autoModifier) { model.onAuto(!auto) }
        }
        if (auto) BasicText(stringResource(R.string.auto_detail), style = Type.body)
        for (pair in Preset.entries.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (preset in pair) {
                    pill(stringResource(preset.label), preset == model.settings.preset, Modifier.weight(1f)) {
                        model.onSettings(model.settings.with(preset))
                    }
                }
            }
        }
        model.engine.app?.let { app ->
            val kept = model.pinned == model.settings.tone()
            val text = if (kept) R.string.pin_kept else R.string.pin
            pill(stringResource(text, stringResource(model.settings.preset.label), app.name), kept, Modifier.fillMaxWidth()) {
                model.onPin(if (kept) null else model.settings)
            }
        }
        if (model.engine.canCompare) Compare(model, pill)
    }
}

/** Louder nearly always sounds better, so the only fair test is at the same loudness. */
@Composable
private fun Compare(model: ScreenModel, pill: Pill) {
    val side = model.engine.side
    pill(stringResource(R.string.compare), side != null, Modifier.fillMaxWidth()) {
        model.onCompare(if (side == null) Side.ORIGINAL else null)
    }
    if (side == null) return
    // Music and games have no single voice to shape, so they are only compared as they are.
    val voices = model.settings.preset != Preset.MUSIC && model.settings.preset != Preset.GAMING
    val sides = Side.entries.filter { it == Side.ORIGINAL || (it.voice != null) == voices }
    for (pair in sides.chunked(2)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (choice in pair) {
                pill(stringResource(choice.label), side == choice, Modifier.weight(1f)) { model.onCompare(choice) }
            }
        }
    }
    if (side.voice != null) {
        pill(stringResource(R.string.keep_voice, stringResource(side.label)), null, Modifier.fillMaxWidth()) {
            model.onSettings(model.settings.on(side).copy(auto = false))
            model.onCompare(null)
        }
    }
    model.engine.louderByDb?.let { BasicText(stringResource(R.string.compare_detail, decibels(it)), style = Type.body) }
}

@Composable
fun Tuning(model: ScreenModel) {
    val settings = model.settings
    val deEsserLabels = listOf(R.string.de_esser_off, R.string.de_esser_light, R.string.de_esser_on)
    Column(Modifier.background(Contour.surface, RoundedCornerShape(Contour.corner)).padding(8.dp)) {
        TuneSlider(
            stringResource(R.string.volume),
            stringResource(R.string.percent, settings.volumePercent),
            settings.volumePercent.toFloat(), 0f..200f, 5f,
        ) {
            // A comparison plays everything equally loud, so the slider could not be heard during one.
            model.onCompare(null)
            model.onSettings(settings.copy(volumePercent = it.toInt()))
        }
        if (model.engine.boostSpent && settings.volumePercent > 100) {
            BasicText(stringResource(R.string.boost_spent), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = Type.body)
        }
        TuneSlider(
            stringResource(R.string.speech_lift), decibels(settings.speechLiftDb),
            settings.speechLiftDb, 0f..12f, 1f,
        ) { model.onSettings(settings.copy(speechLiftDb = it, auto = false)) }
        TuneSlider(
            stringResource(R.string.warmth), decibels(settings.warmthDb),
            settings.warmthDb, 0f..6f, 0.5f,
        ) { model.onSettings(settings.copy(warmthDb = it, auto = false)) }
        TuneSlider(
            stringResource(R.string.de_esser), stringResource(deEsserLabels[settings.deEsser.ordinal]),
            settings.deEsser.ordinal.toFloat(), 0f..2f, 1f,
        ) { model.onSettings(settings.copy(deEsser = DeEsser.entries[it.toInt()], auto = false)) }
    }
}

@Composable
fun Extras(model: ScreenModel, pill: Pill) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // First, because a remote cannot scroll to text below the last button.
        model.message?.let { BasicText(it, style = Type.body.copy(color = Contour.text)) }
        if (model.engine.on && model.engine.hearing == Hearing.NOT_ALLOWED) {
            pill(stringResource(R.string.check_sound), null, Modifier.fillMaxWidth(), model.onCheckSound)
            BasicText(stringResource(R.string.check_sound_detail), style = Type.body)
        }
        if (model.engine.on && model.engine.hearing !in listOf(Hearing.NOT_ALLOWED, Hearing.UNAVAILABLE)) {
            val on = model.settings.matchLoudness
            val change = model.engine.matchDb
            pill(stringResource(R.string.match), on, Modifier.fillMaxWidth()) {
                model.onSettings(model.settings.copy(matchLoudness = !on))
            }
            if (on) {
                val detail = if (change == null) {
                    stringResource(R.string.match_blocked)
                } else {
                    stringResource(R.string.match_detail, decibels(change))
                }
                BasicText(detail, style = Type.body)
            }
        }
        if (model.engine.on && !model.engine.appAccess) {
            pill(stringResource(R.string.app_access), null, Modifier.fillMaxWidth(), model.onAppAccess)
            BasicText(stringResource(R.string.app_access_detail), style = Type.body)
        }
        val night = model.settings.nightHours
        pill(stringResource(R.string.night_hours, NIGHT_FROM, NIGHT_TO), night, Modifier.fillMaxWidth()) {
            model.onSettings(model.settings.copy(nightHours = !night))
        }
        model.onAddTile?.let { pill(stringResource(R.string.add_tile), null, Modifier.fillMaxWidth(), it) }
        pill(stringResource(R.string.sync), null, Modifier.fillMaxWidth(), model.onSync)
        model.onMeasure?.let { pill(stringResource(R.string.measure), null, Modifier.fillMaxWidth(), it) }
        val log = if (model.logging) R.string.log_stop else R.string.log_start
        pill(stringResource(log), null, Modifier.fillMaxWidth()) { model.onLogging(!model.logging) }
        pill(stringResource(R.string.export), null, Modifier.fillMaxWidth(), model.onExport)
    }
}

private val Side.label
    get() = when (this) {
        Side.ORIGINAL -> R.string.original
        Side.ENHANCED -> R.string.enhanced
        Side.WARM -> R.string.voice_warm
        Side.BALANCED -> R.string.voice_balanced
        Side.CLEAR -> R.string.voice_clear
    }
