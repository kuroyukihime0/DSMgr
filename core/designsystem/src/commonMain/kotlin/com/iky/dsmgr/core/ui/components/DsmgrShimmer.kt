package com.iky.dsmgr.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun rememberDsmgrShimmerBrush(): Brush {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlightColor = if (isDark) {
        lerp(baseColor, Color.White, 0.18f)
    } else {
        lerp(baseColor, Color.White, 0.72f)
    }
    val density = LocalDensity.current
    val travelPx = with(density) { 520.dp.toPx() }
    val bandWidthPx = with(density) { 180.dp.toPx() }
    val bandHeightPx = with(density) { 120.dp.toPx() }
    val transition = rememberInfiniteTransition(label = "dsmgrShimmer")
    val translate by transition.animateFloat(
        initialValue = 0f,
        targetValue = travelPx,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerOffset",
    )
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(translate - bandWidthPx, 0f),
        end = Offset(translate, bandHeightPx),
    )
}

@Composable
fun DsmgrShimmerBlock(
    modifier: Modifier = Modifier,
    brush: Brush = rememberDsmgrShimmerBrush(),
    cornerRadius: Dp = 8.dp,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush),
    )
}
