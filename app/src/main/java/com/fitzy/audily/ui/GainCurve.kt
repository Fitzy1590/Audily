package com.fitzy.audily.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.fitzy.audily.audio.dsp.Band
import com.fitzy.audily.ui.theme.Contour
import com.fitzy.audily.ui.theme.Type
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

private const val MIN_HZ = 20f
private const val MAX_HZ = 20_000f
private const val TOP_DB = 12f
private const val BOTTOM_DB = -42f
private val labels = listOf(60f to "60 Hz", 250f to "250", 2_500f to "2.5 kHz", 12_000f to "12")

/** Gain at [hz], eased between band centres so steps read as one curve. */
internal fun gainAt(bands: List<Band>, hz: Float): Float {
    if (bands.isEmpty()) return 0f
    var lower = MIN_HZ
    val centres = bands.map { band -> sqrt(lower * band.upperHz).also { lower = band.upperHz } }
    val next = centres.indexOfFirst { it >= hz }
    if (next == 0) return bands.first().gainDb
    if (next == -1) return bands.last().gainDb
    val t = ln(hz / centres[next - 1]) / ln(centres[next] / centres[next - 1])
    val eased = (1 - cos(t * PI.toFloat())) / 2
    return bands[next - 1].gainDb + (bands[next].gainDb - bands[next - 1].gainDb) * eased
}

@Composable
fun GainCurve(bands: List<Band>, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = remember { Type.metric.copy(color = Contour.muted, fontSize = Type.metric.fontSize * 0.875f) }
    Canvas(modifier) {
        val textBand = 32.dp.toPx()
        val plot = size.height - textBand
        fun x(hz: Float) = size.width * ln(hz / MIN_HZ) / ln(MAX_HZ / MIN_HZ)
        fun y(db: Float) = plot * (TOP_DB - db) / (TOP_DB - BOTTOM_DB)

        for (db in listOf(0f, -12f, -24f, -36f)) {
            drawLine(Contour.line, Offset(0f, y(db)), Offset(size.width, y(db)), 1.dp.toPx())
        }
        val path = Path()
        for (i in 0..STEPS) {
            val hz = MIN_HZ * (MAX_HZ / MIN_HZ).pow(i / STEPS.toFloat())
            val point = Offset(x(hz), y(gainAt(bands, hz)))
            if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        drawPath(path, if (bands.isEmpty()) Contour.muted else Contour.gold, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
        for ((hz, label) in labels) {
            val text = measurer.measure(label, style)
            drawText(text, topLeft = Offset(x(hz) - text.size.width / 2, size.height - text.size.height))
        }
    }
}

private const val STEPS = 120
