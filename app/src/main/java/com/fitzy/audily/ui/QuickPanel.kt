package com.fitzy.audily.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fitzy.audily.R
import com.fitzy.audily.ui.theme.Contour

/** Stays open after a choice, so presets can be compared by ear. */
@Composable
fun QuickPanel(model: ScreenModel, pill: Pill, tv: Boolean, padding: PaddingValues, onClose: () -> Unit) {
    val first = remember { FocusRequester() }
    if (tv) LaunchedEffect(Unit) { first.requestFocus() }
    val outside = if (tv) Modifier else Modifier.clickable(null, null, onClick = onClose)
    Box(
        Modifier.fillMaxSize().then(outside).padding(padding),
        if (tv) Alignment.CenterEnd else Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .background(Contour.canvas, RoundedCornerShape(Contour.corner))
                // Keeps taps between the buttons from closing the panel.
                .then(if (tv) Modifier else Modifier.clickable(null, null) {})
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Title(model, Modifier.weight(1f))
                val power = if (model.engine.on) R.string.turn_off else R.string.turn_on
                pill(stringResource(power), null, Modifier.focusRequester(first)) { model.onPower(!model.engine.on) }
            }
            Presets(model, pill)
        }
    }
}
