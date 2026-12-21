package com.rescuebackup.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rescuebackup.app.ui.theme.CoderColors

@Composable
fun TerminalGridBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "terminal_bg")
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanline"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CoderColors.Background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 34.dp.toPx()
            val dotColor = Color(0xFF1A2936)
            var y = step / 2f
            while (y < size.height) {
                var x = step / 2f
                while (x < size.width) {
                    drawCircle(
                        color = dotColor,
                        radius = 1.4.dp.toPx(),
                        center = Offset(x, y)
                    )
                    x += step
                }
                y += step
            }

            // Subtle ambient top glow
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        CoderColors.TerminalGreen.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.35f
                )
            )

            // Soft sweeping scanline band
            val scanY = size.height * scanProgress
            val bandHeight = 120.dp.toPx()
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        CoderColors.TerminalGreen.copy(alpha = 0.045f),
                        Color.Transparent
                    ),
                    startY = scanY - bandHeight / 2f,
                    endY = scanY + bandHeight / 2f
                ),
                topLeft = Offset(0f, (scanY - bandHeight / 2f).coerceAtLeast(0f)),
                size = Size(size.width, bandHeight)
            )
        }
        content()
    }
}

@Composable
fun TerminalCard(
    modifier: Modifier = Modifier,
    headerTitle: String? = null,
    borderColor: Color = CoderColors.Border,
    containerColor: Color = CoderColors.Surface,
    trailingBadge: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (headerTitle != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CoderColors.SurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF5E73).copy(alpha = 0.85f))
                        )
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(CoderColors.Amber.copy(alpha = 0.85f))
                        )
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(CoderColors.TerminalGreen.copy(alpha = 0.85f))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = headerTitle,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = CoderColors.TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (trailingBadge != null) {
                        Text(
                            text = trailingBadge,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = CoderColors.TerminalGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = borderColor)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                content = content
            )
        }
    }
}

@Composable
fun StatusPulseDot(
    color: Color = CoderColors.TerminalGreen,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "pulse_dot")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )
    Box(
        modifier = modifier
            .size(8.dp)
            .alpha(alpha)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun BlinkingCursor(
    color: Color = CoderColors.TerminalGreen,
    text: String = "_"
) {
    val transition = rememberInfiniteTransition(label = "cursor")
    val alpha by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursor_alpha"
    )
    Text(
        text = text,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        color = color.copy(alpha = alpha)
    )
}

@Composable
fun SegmentedTerminalProgressBar(
    progress: Float,
    indeterminate: Boolean,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    val transition = rememberInfiniteTransition(label = "prog_bar")
    val shimmer by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF070B0F))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val segments = 24
                val gap = 3.dp.toPx()
                val pad = 3.dp.toPx()
                val totalW = size.width - pad * 2
                val segW = (totalW - gap * (segments - 1)) / segments
                val segH = size.height - pad * 2

                for (i in 0 until segments) {
                    val x = pad + i * (segW + gap)
                    val isFilled = if (indeterminate) {
                        val center = (shimmer * (segments + 6)) - 3
                        kotlin.math.abs(i - center) < 3.2f
                    } else {
                        (i.toFloat() / segments.toFloat()) < clamped
                    }
                    val color = if (isFilled) {
                        if (indeterminate) CoderColors.Cyan else CoderColors.TerminalGreen
                    } else {
                        Color(0xFF1A2632)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, pad),
                        size = Size(segW, segH),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val pct = (clamped * 100f).toInt()
            Text(
                text = if (indeterminate) "[STREAM :: SYNCING]" else "[PROGRESS :: $pct%]",
                style = MaterialTheme.typography.labelMedium,
                color = if (indeterminate) CoderColors.Cyan else CoderColors.TerminalGreen
            )
            Text(
                text = "ZIP64 // ZERO-STAGE",
                style = MaterialTheme.typography.labelMedium,
                color = CoderColors.TextMuted
            )
        }
    }
}
