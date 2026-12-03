package com.iky.dsmgr.core.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * DSMgr modern vector brand mark (3-bay minimalist NAS monolith on deep ocean blue gradient).
 */
@Composable
fun DsmgrBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = CornerRadius(w * 0.24f, h * 0.24f)

        // Deep ocean blue gradient squircle
        drawRoundRect(
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF1E3A8A),
                    0.52f to Color(0xFF1D4ED8),
                    1.0f to Color(0xFF0284C7),
                ),
                start = Offset.Zero,
                end = Offset(w, h),
            ),
            cornerRadius = corner,
        )

        // Subtle ambient top-left glow
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF93C5FD).copy(alpha = 0.44f),
                    Color(0xFF60A5FA).copy(alpha = 0.10f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.26f, h * 0.16f),
                radius = w * 0.65f,
            ),
            cornerRadius = corner,
        )

        // Soft inner glass highlight border
        drawRoundRect(
            color = Color.White.copy(alpha = 0.18f),
            cornerRadius = corner,
            style = Stroke(width = (w * 0.014f).coerceAtLeast(1f)),
        )

        // 3 stacked NAS drive blades
        val bladeW = w * 0.62f
        val bladeH = h * 0.15f
        val bladeX = (w - bladeW) / 2f
        val bladeR = CornerRadius(bladeH * 0.32f, bladeH * 0.32f)
        val ys = floatArrayOf(h * 0.205f, h * 0.425f, h * 0.645f)
        val slotRatios = floatArrayOf(0.36f, 0.46f, 0.28f)
        val bladeTopColors = arrayOf(Color(0xFFFFFFFF), Color(0xFFF8FBFF), Color(0xFFEEF5FF))
        val bladeBottomColors = arrayOf(Color(0xFFE6F0FF), Color(0xFFDCE9FF), Color(0xFFCCE0FF))

        for (i in 0..2) {
            val y = ys[i]

            // Drop shadow
            drawRoundRect(
                color = Color(0xFF0B1536).copy(alpha = 0.20f),
                topLeft = Offset(bladeX, y + h * 0.018f),
                size = Size(bladeW, bladeH),
                cornerRadius = bladeR,
            )

            // Blade surface
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(bladeTopColors[i], bladeBottomColors[i]),
                    startY = y,
                    endY = y + bladeH,
                ),
                topLeft = Offset(bladeX, y),
                size = Size(bladeW, bladeH),
                cornerRadius = bladeR,
            )

            // Left vent/handle slot
            val slotH = bladeH * 0.26f
            val slotW = bladeW * slotRatios[i]
            drawRoundRect(
                color = Color(0xFF1D4ED8).copy(alpha = 0.17f),
                topLeft = Offset(bladeX + bladeW * 0.10f, y + (bladeH - slotH) / 2f),
                size = Size(slotW, slotH),
                cornerRadius = CornerRadius(slotH / 2f, slotH / 2f),
            )

            // Right status LEDs
            if (i < 2) {
                val ledR = bladeH * 0.17f
                val ledCx = bladeX + bladeW - bladeW * 0.145f
                val cy = y + bladeH / 2f
                drawCircle(
                    color = if (i == 0) Color(0xFF10B981) else Color(0xFF0EA5E9),
                    radius = ledR,
                    center = Offset(ledCx, cy),
                )
                drawCircle(
                    color = Color(0xFF1D4ED8).copy(alpha = 0.22f),
                    radius = bladeH * 0.095f,
                    center = Offset(ledCx - bladeW * 0.115f, cy),
                )
            } else {
                val pillH = bladeH * 0.26f
                val pillW = bladeW * 0.155f
                drawRoundRect(
                    color = Color(0xFF1D4ED8).copy(alpha = 0.88f),
                    topLeft = Offset(bladeX + bladeW - bladeW * 0.105f - pillW, y + (bladeH - pillH) / 2f),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                )
            }
        }
    }
}
