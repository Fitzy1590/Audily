package com.fitzy.audily.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.fitzy.audily.ui.theme.Contour
import com.fitzy.audily.ui.theme.Type
import kotlin.math.roundToInt

/** Drag or tap on a phone; Left and Right on a remote, while Up and Down move on. */
@Composable
fun TuneSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    fun set(raw: Float) {
        val snapped = ((raw - range.start) / step).roundToInt() * step + range.start
        val next = snapped.coerceIn(range)
        if (next != current) change(next)
    }

    val input = if (!enabled) Modifier else Modifier
        .onKeyEvent { event ->
            val direction = when (event.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                else -> return@onKeyEvent false
            }
            if (event.type == KeyEventType.KeyDown) set(current + direction * step)
            true
        }
        .focusable(interactionSource = source)
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .scale(if (focused) 1.05f else 1f)
            .border(3.dp, if (focused) Contour.gold else Color.Transparent, shape)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                stateDescription = valueLabel
                progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                if (enabled) setProgress { set(it); true } else disabled()
            }
            .then(input)
            .padding(horizontal = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 8.dp).clearAndSetSemantics {}, Arrangement.SpaceBetween) {
            BasicText(label, style = Type.body.copy(color = if (enabled) Contour.text else Contour.muted))
            BasicText(valueLabel, style = Type.metric.copy(color = if (enabled) Contour.text else Contour.muted))
        }
        val touch = if (!enabled) Modifier else Modifier
            .pointerInput(range) { detectTapGestures { set(valueAt(it.x, size.width, 16.dp.toPx(), range)) } }
            .pointerInput(range) {
                detectHorizontalDragGestures { pointer, _ ->
                    set(valueAt(pointer.position.x, size.width, 16.dp.toPx(), range))
                }
            }
        // The target is taller than the track so a finger can hit it.
        Canvas(Modifier.fillMaxWidth().height(if (LocalCompact.current) 28.dp else 48.dp).then(touch)) {
            val inset = 16.dp.toPx()
            val middle = size.height / 2
            val fraction = (value - range.start) / (range.endInclusive - range.start)
            val thumb = Offset(inset + (size.width - 2 * inset) * fraction, middle)
            drawLine(Contour.line, Offset(inset, middle), Offset(size.width - inset, middle), 6.dp.toPx(), StrokeCap.Round)
            if (enabled) {
                drawLine(Contour.gold, Offset(inset, middle), thumb, 6.dp.toPx(), StrokeCap.Round)
                drawCircle(Contour.text, 10.dp.toPx(), thumb)
            }
        }
    }
}

private fun valueAt(x: Float, width: Int, inset: Float, range: ClosedFloatingPointRange<Float>): Float {
    val fraction = ((x - inset) / (width - 2 * inset)).coerceIn(0f, 1f)
    return range.start + fraction * (range.endInclusive - range.start)
}
