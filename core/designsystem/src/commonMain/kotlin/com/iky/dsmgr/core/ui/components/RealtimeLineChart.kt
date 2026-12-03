package com.iky.dsmgr.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class ChartSeries(
    val values: List<Float>,
    val color: Color,
)

@Composable
fun RealtimeLineChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    maxValue: Float? = null,
    maxPoints: Int = 30,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Horizontal reference grid lines (0%, 25%, 50%, 75%, 100%)
        for (i in 0..4) {
            val y = h * (i / 4f)
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f,
            )
        }

        val effectiveMax = (maxValue ?: series.flatMap { it.values }.maxOrNull() ?: 1f)
            .coerceAtLeast(1f)

        val stepX = if (maxPoints > 1) w / (maxPoints - 1) else w

        series.forEach { s ->
            val pts = s.values.takeLast(maxPoints)
            if (pts.size < 2) return@forEach

            val startIndex = maxPoints - pts.size
            val linePath = Path()
            val fillPath = Path()

            pts.forEachIndexed { idx, value ->
                val x = (startIndex + idx) * stepX
                val clamped = (value / effectiveMax).coerceIn(0f, 1f)
                val y = h - (clamped * h)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }

            val lastX = (startIndex + pts.lastIndex) * stepX
            fillPath.lineTo(lastX, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(s.color.copy(alpha = 0.28f), s.color.copy(alpha = 0.02f)),
                ),
            )
            drawPath(
                path = linePath,
                color = s.color,
                style = Stroke(
                    width = 3f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}
