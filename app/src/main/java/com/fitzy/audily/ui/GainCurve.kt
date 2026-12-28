package com.fitzy.audily.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.fitzy.audily.audio.dsp.Band
import com.fitzy.audily.ui.theme.Contour
import com.fitzy.audily.ui.theme.Type
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

private const val MIN_HZ = 20f
private const val MAX_HZ = 20_000f
private const val TOP_DB = 18f
private const val BOTTOM_DB = -5f
private const val STEPS = 160
private val labels = listOf(60f to "60 Hz", 250f to "250", 2_500f to "2.5 kHz", 12_000f to "12")

/** Gain at [hz], as a smooth curve through the band centres that never overshoots them. */
internal fun gainAt(bands: List<Band>, hz: Float): Float {
    if (bands.isEmpty()) return 0f
    var lower = MIN_HZ
    val x = bands.map { band -> ln(sqrt(lower * band.upperHz)).also { lower = band.upperHz } }
    val y = bands.map { it.gainDb }
    val at = ln(hz)
    val next = x.indexOfFirst { it >= at }
    if (next == 0) return y.first()
    if (next == -1) return y.last()

    fun rise(i: Int) = (y[i + 1] - y[i]) / (x[i + 1] - x[i])
    // Flat at peaks and ends, otherwise the harmonic mean of the slopes on each side.
    fun slope(i: Int): Float {
        if (i == 0 || i == x.lastIndex || rise(i - 1) * rise(i) <= 0f) return 0f
        return 2 / (1 / rise(i - 1) + 1 / rise(i))
    }
    val i = next - 1
    val width = x[next] - x[i]
    val t = (at - x[i]) / width
    val s = 1 - t
    return y[i] * (1 + 2 * t) * s * s + slope(i) * width * t * s * s +
        y[next] * t * t * (3 - 2 * t) - slope(next) * width * t * t * s
}

/** [bands] and [peakLabel] are read while drawing, so moving a slider redraws without recomposing. */
@Composable
fun GainCurve(bands: () -> List<Band>, peakHz: () -> Float, peakLabel: () -> String?, active: () -> Boolean, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val axis = remember { Type.metric.copy(color = Contour.muted, fontSize = Type.metric.fontSize * 0.8f) }
    Canvas(modifier) {
        val shown = bands()
        val color = if (active()) Contour.gold else Contour.muted
        val plot = size.height - 28.dp.toPx()
        fun x(hz: Float) = size.width * ln(hz / MIN_HZ) / ln(MAX_HZ / MIN_HZ)
        fun y(db: Float) = plot * (TOP_DB - db) / (TOP_DB - BOTTOM_DB)

        for (db in listOf(0f, 4f, 8f, 12f)) {
            drawLine(Contour.line, Offset(0f, y(db)), Offset(size.width, y(db)), 1.dp.toPx())
        }
        val path = Path()
        for (i in 0..STEPS) {
            val hz = MIN_HZ * (MAX_HZ / MIN_HZ).pow(i / STEPS.toFloat())
            val point = Offset(x(hz), y(gainAt(shown, hz)))
            if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(size.width, y(0f))
            lineTo(0f, y(0f))
            close()
        }
        drawPath(fill, color.copy(alpha = 0.14f))
        drawPath(path, color, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))

        peakLabel()?.let { label ->
            val point = Offset(x(peakHz()), y(gainAt(shown, peakHz())))
            drawCircle(Contour.surface, 7.dp.toPx(), point)
            drawCircle(color, 7.dp.toPx(), point, style = Stroke(3.dp.toPx()))
            val text = measurer.measure(label, Type.metric)
            // Above the marker, where the curve cannot reach.
            val place = Offset(point.x - text.size.width / 2, point.y - text.size.height - 12.dp.toPx())
            drawRect(Contour.surface, place, Size(text.size.width.toFloat(), text.size.height.toFloat()))
            drawText(text, topLeft = place)
        }
        for ((hz, label) in labels) {
            val text = measurer.measure(label, axis)
            drawText(text, topLeft = Offset(x(hz) - text.size.width / 2, size.height - text.size.height))
        }
    }
}
