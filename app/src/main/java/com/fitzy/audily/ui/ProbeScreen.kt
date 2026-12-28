package com.fitzy.audily.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fitzy.audily.R
import com.fitzy.audily.audio.dsp.EffectProblem
import com.fitzy.audily.audio.dsp.TestSound
import com.fitzy.audily.audio.engine.EngineState
import com.fitzy.audily.audio.engine.Level
import com.fitzy.audily.audio.engine.label
import com.fitzy.audily.ui.theme.Contour
import com.fitzy.audily.ui.theme.Type

@Composable
fun ProbeScreen(
    state: EngineState,
    device: String,
    padding: PaddingValues,
    onSelect: (TestSound?) -> Unit,
    onAllowLevel: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Contour.canvas)) {
        val scroll = Modifier.verticalScroll(rememberScrollState()).padding(padding)
        if (maxWidth >= 600.dp) {
            Row(scroll, Arrangement.spacedBy(32.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    Header(state)
                    Curve(state)
                    Footer(state, device, onAllowLevel)
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    Steps()
                    Sounds(state, onSelect)
                }
            }
        } else {
            Column(scroll, Arrangement.spacedBy(16.dp)) {
                Header(state)
                Steps()
                Sounds(state, onSelect)
                Curve(state)
                Footer(state, device, onAllowLevel)
            }
        }
    }
}

@Composable
private fun Header(state: EngineState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(stringResource(R.string.app_name), style = Type.title)
        val problem = state.problem
        val (text, color) = when {
            state.sound == null -> stringResource(R.string.status_off) to Contour.muted
            problem != null -> stringResource(R.string.status_problem, problemText(problem)) to Contour.text
            else -> stringResource(R.string.status_attached) to Contour.active
        }
        BasicText(text, style = Type.body.copy(color = color))
    }
}

@Composable
private fun problemText(problem: EffectProblem) = when (problem.kind) {
    EffectProblem.Kind.CREATE_FAILED -> stringResource(R.string.problem_create, problem.detail)
    EffectProblem.Kind.ENABLE_FAILED -> stringResource(R.string.problem_enable, problem.detail.toInt())
    EffectProblem.Kind.CONTROL_LOST -> stringResource(R.string.problem_control)
    EffectProblem.Kind.DISABLED -> stringResource(R.string.problem_disabled)
}

@Composable
private fun Steps() = BasicText(stringResource(R.string.steps), style = Type.body)

@Composable
private fun Sounds(state: EngineState, onSelect: (TestSound?) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Choice(R.string.sound_off, R.string.sound_off_detail, state.sound == null, Modifier.focusRequester(first)) {
            onSelect(null)
        }
        Choice(R.string.sound_muffled, R.string.sound_muffled_detail, state.sound == TestSound.MUFFLED) {
            onSelect(TestSound.MUFFLED)
        }
        Choice(R.string.sound_speech, R.string.sound_speech_detail, state.sound == TestSound.SPEECH_LIFT) {
            onSelect(TestSound.SPEECH_LIFT)
        }
    }
}

@Composable
private fun Choice(title: Int, detail: Int, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Panel(
        modifier.selectable(selected, source, null, role = Role.RadioButton, onClick = onClick),
        source,
        if (selected) Contour.gold else Contour.surface,
    ) {
        BasicText(stringResource(title), style = Type.label.copy(color = if (selected) Contour.canvas else Contour.text))
        BasicText(stringResource(detail), style = Type.body.copy(color = if (selected) Contour.canvas else Contour.muted))
    }
}

/** A surface that grows and gains a border when the remote focuses it. */
@Composable
private fun Panel(modifier: Modifier, source: MutableInteractionSource, fill: Color, content: @Composable () -> Unit) {
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(Contour.corner)
    // On the gold fill a gold border would vanish, so the focus border turns light.
    val border = if (fill == Contour.gold) Contour.text else Contour.gold
    Column(
        Modifier
            .scale(if (focused) 1.05f else 1f)
            .border(if (focused) 3.dp else 1.dp, if (focused) border else Contour.line, shape)
            .background(fill, shape)
            .then(modifier)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun Curve(state: EngineState) {
    val name = stringResource(state.sound?.label ?: R.string.sound_off)
    val description = stringResource(R.string.curve_description, name)
    Column(
        Modifier.background(Contour.surface, RoundedCornerShape(Contour.corner)).padding(24.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        GainCurve(
            state.sound?.bands.orEmpty(),
            Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = description },
        )
        BasicText(stringResource(R.string.curve_caption), style = Type.body)
    }
}

@Composable
private fun Footer(state: EngineState, device: String, onAllowLevel: () -> Unit) {
    if (state.sound != null) {
        when (val level = state.level) {
            Level.NotAllowed -> {
                val source = remember { MutableInteractionSource() }
                Panel(
                    Modifier.clickable(source, null, role = Role.Button, onClick = onAllowLevel),
                    source,
                    Contour.surface,
                ) {
                    BasicText(stringResource(R.string.level_ask), style = Type.label)
                    BasicText(stringResource(R.string.level_ask_detail), style = Type.body)
                }
            }
            Level.Unavailable -> Reading(stringResource(R.string.level_unavailable))
            is Level.Measured -> Reading(
                level.recentPeakDb?.let { stringResource(R.string.level_value, it) }
                    ?: stringResource(R.string.level_none),
            )
        }
    }
    BasicText(device, style = Type.body)
}

@Composable
private fun Reading(value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(stringResource(R.string.level_title), style = Type.body)
        BasicText(value, style = Type.metric)
    }
}
