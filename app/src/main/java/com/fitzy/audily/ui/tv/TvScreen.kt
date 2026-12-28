package com.fitzy.audily.ui.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import com.fitzy.audily.R
import com.fitzy.audily.ui.CurveCard
import com.fitzy.audily.ui.Extras
import com.fitzy.audily.ui.LocalCompact
import com.fitzy.audily.ui.Pill
import com.fitzy.audily.ui.Presets
import com.fitzy.audily.ui.ScreenModel
import com.fitzy.audily.ui.Title
import com.fitzy.audily.ui.Tuning
import com.fitzy.audily.ui.theme.Contour
import com.fitzy.audily.ui.theme.Type

@Composable
fun TvScreen(model: ScreenModel) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    CompositionLocalProvider(LocalCompact provides true) {
        Row(
            Modifier.fillMaxSize().background(Contour.canvas).padding(horizontal = 24.dp),
            Arrangement.spacedBy(0.dp),
        ) {
            // The scroll areas are wider than their content so a focused item can grow without being cut.
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 27.dp),
                Arrangement.spacedBy(16.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Title(model, Modifier.weight(1f))
                    val power = if (model.engine.on) R.string.turn_off else R.string.turn_on
                    pill(stringResource(power), null, Modifier.focusRequester(first)) { model.onPower(!model.engine.on) }
                }
                CurveCard(model, 140.dp)
                Extras(model, pill)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 27.dp),
                Arrangement.spacedBy(16.dp),
            ) {
                // Without this, Left goes to a slider, which keeps Left for itself.
                Presets(model, pill, Modifier.focusProperties { left = first })
                Tuning(model)
            }
        }
    }
}

private val pill: Pill = { text, selected, modifier, onClick ->
    val chosen = selected == true
    val fill = if (chosen) Contour.gold else Contour.surface
    val ink = if (chosen) Contour.canvas else Contour.text
    // On the gold fill a gold border would vanish, so the focus border turns light.
    val focus = Border(BorderStroke(3.dp, if (chosen) Contour.text else Contour.gold), shape = CircleShape)
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { if (selected != null) this.selected = selected },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(fill, ink, fill, ink, fill, ink),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Contour.line), shape = CircleShape),
            focusedBorder = focus,
            pressedBorder = focus,
        ),
    ) {
        Box(Modifier.align(Alignment.Center).heightIn(min = 48.dp).padding(horizontal = 16.dp), Alignment.Center) {
            BasicText(text, style = Type.label.copy(color = ink, textAlign = TextAlign.Center))
        }
    }
}
