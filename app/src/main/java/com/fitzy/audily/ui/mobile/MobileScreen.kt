package com.fitzy.audily.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fitzy.audily.R
import com.fitzy.audily.ui.CurveCard
import com.fitzy.audily.ui.Extras
import com.fitzy.audily.ui.Pill
import com.fitzy.audily.ui.Presets
import com.fitzy.audily.ui.ScreenModel
import com.fitzy.audily.ui.Title
import com.fitzy.audily.ui.Tuning
import com.fitzy.audily.ui.theme.Contour
import com.fitzy.audily.ui.theme.Type

/** [tabletop] means half folded with the hinge across the middle, like a small laptop. */
@Composable
fun MobileScreen(model: ScreenModel, tabletop: Boolean, padding: PaddingValues) {
    // Kept above the layouts so the position survives folding.
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize().background(Contour.canvas)) {
        when {
            tabletop -> Column(Modifier.fillMaxSize().padding(padding)) {
                Column(Modifier.weight(1f).padding(bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
                    Header(model)
                    CurveCard(model, 140.dp)
                }
                Column(Modifier.weight(1f).padding(top = 16.dp).verticalScroll(scroll), Arrangement.spacedBy(16.dp)) {
                    Controls(model)
                }
            }
            maxWidth >= 600.dp -> Row(Modifier.verticalScroll(scroll).padding(padding), Arrangement.spacedBy(32.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    Header(model)
                    CurveCard(model, 240.dp)
                    Extras(model, phonePill)
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    Presets(model, phonePill)
                    Tuning(model)
                }
            }
            else -> Column(Modifier.verticalScroll(scroll).padding(padding), Arrangement.spacedBy(16.dp)) {
                Header(model)
                CurveCard(model, 180.dp)
                Controls(model)
            }
        }
    }
}

@Composable
private fun Controls(model: ScreenModel) {
    Presets(model, phonePill)
    Tuning(model)
    Extras(model, phonePill)
}

@Composable
private fun Header(model: ScreenModel) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        Title(model, Modifier.weight(1f))
        PowerSwitch(model.engine.on, model.onPower)
    }
}

@Composable
private fun PowerSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    val name = stringResource(R.string.app_name)
    Box(
        Modifier
            .clip(CircleShape)
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = name }
            .size(72.dp, 48.dp)
            .padding(vertical = 4.dp)
            .background(if (on) Contour.active else Contour.line, CircleShape)
            .padding(4.dp),
        if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(32.dp).background(if (on) Contour.canvas else Contour.text, CircleShape))
    }
}

val phonePill: Pill = { text, selected, modifier, onClick ->
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val action = if (selected == null) {
        Modifier.clickable(source, null, role = Role.Button, onClick = onClick)
    } else {
        Modifier.selectable(selected, source, null, role = Role.RadioButton, onClick = onClick)
    }
    Box(
        modifier
            .border(if (focused) 3.dp else 1.dp, if (focused) Contour.text else Contour.line, CircleShape)
            .background(if (selected == true) Contour.gold else Contour.surface, CircleShape)
            .then(action)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Alignment.Center,
    ) {
        BasicText(
            text,
            style = Type.label.copy(
                color = if (selected == true) Contour.canvas else Contour.text,
                textAlign = TextAlign.Center,
            ),
        )
    }
}
