package com.nithinyelamati.zentra.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A 270° ring gauge. [fraction] null draws only the track (no data yet). */
@Composable
fun RingGauge(
    fraction: Float?,
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    stroke: Dp = size * 0.09f,
    content: @Composable BoxScope.() -> Unit,
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val animated by animateFloatAsState((fraction ?: 0f).coerceIn(0f, 1f), tween(500), label = "gauge")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val sw = stroke.toPx()
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            val topLeft = Offset(sw / 2, sw / 2)
            drawArc(track, 135f, 270f, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
            if (fraction != null && animated > 0.001f) {
                drawArc(color, 135f, 270f * animated, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/**
 * A minimal line chart of recent samples, scaled to the largest value in [series].
 * Each series is drawn in its own colour; the first one also gets a soft fill.
 */
@Composable
fun Sparkline(series: List<Pair<List<Float>, Color>>, modifier: Modifier = Modifier, minMax: Float = 0f) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        val max = maxOf(minMax, series.maxOfOrNull { s -> s.first.maxOrNull() ?: 0f } ?: 0f).coerceAtLeast(1e-6f)
        series.forEachIndexed { index, (values, color) ->
            if (values.size < 2) return@forEachIndexed
            val step = size.width / (60 - 1).coerceAtLeast(values.size - 1)
            val startX = size.width - step * (values.size - 1)
            val line = Path()
            values.forEachIndexed { i, v ->
                val x = startX + i * step
                val y = size.height - (v / max).coerceIn(0f, 1f) * size.height * 0.92f
                if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
            }
            if (index == 0) {
                val fill = Path().apply {
                    addPath(line)
                    lineTo(size.width, size.height)
                    lineTo(startX, size.height)
                    close()
                }
                drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f))))
            }
            drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
