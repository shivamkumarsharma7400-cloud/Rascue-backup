package com.rescuebackup.app.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rescuebackup.app.R
import com.rescuebackup.app.backup.AccessPinHelper
import com.rescuebackup.app.ui.theme.CoderColors
import kotlin.math.roundToInt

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
            animation = tween(durationMillis = 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanline"
    )
    val rainPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "matrix_rain"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF05080B))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle dot matrix grid
            val step = 30.dp.toPx()
            val dotColor = Color(0xFF14242C)
            var y = step / 2f
            while (y < size.height) {
                var x = step / 2f
                while (x < size.width) {
                    drawCircle(
                        color = dotColor,
                        radius = 1.2.dp.toPx(),
                        center = Offset(x, y)
                    )
                    x += step
                }
                y += step
            }

            // Subtle falling Matrix-style emerald telemetry columns
            val columnCount = 12
            val colWidth = size.width / columnCount
            for (c in 0 until columnCount) {
                val speedFactor = 0.6f + ((c * 37) % 10) * 0.1f
                val headY = ((rainPhase * speedFactor + (c * 0.19f)) % 1f) * (size.height + 240.dp.toPx()) - 120.dp.toPx()
                val streakLen = (90 + ((c * 29) % 70)).dp.toPx()
                val x = c * colWidth + colWidth * 0.45f
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            CoderColors.TerminalGreen.copy(alpha = 0.08f),
                            CoderColors.Cyan.copy(alpha = 0.16f)
                        ),
                        startY = headY - streakLen,
                        endY = headY
                    ),
                    topLeft = Offset(x, headY - streakLen),
                    size = Size(2.dp.toPx(), streakLen)
                )
            }

            // Ambient top emerald glow
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        CoderColors.TerminalGreen.copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.30f
                )
            )

            // Sweeping scanline band
            val scanY = size.height * scanProgress
            val bandHeight = 110.dp.toPx()
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        CoderColors.TerminalGreen.copy(alpha = 0.06f),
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
    containerColor: Color = CoderColors.Surface.copy(alpha = 0.94f),
    trailingBadge: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (headerTitle != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CoderColors.SurfaceElevated.copy(alpha = 0.95f))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF5E73).copy(alpha = 0.85f))
                        )
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(CoderColors.Amber.copy(alpha = 0.85f))
                        )
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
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
                            text = "[$trailingBadge]",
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
        initialValue = 0.30f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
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
    text: String = "█"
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
        fontSize = 18.sp,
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
            animation = tween(durationMillis = 1100, easing = LinearEasing),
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
                .background(Color(0xFF030507))
                .border(1.dp, CoderColors.Border, RoundedCornerShape(8.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val segments = 24
                val gap = 3.dp.toPx()
                val pad = 4.dp.toPx()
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
                        Color(0xFF13202A)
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
                text = if (indeterminate) "[IO :: STREAMING]" else "[PROGRESS :: $pct%]",
                style = MaterialTheme.typography.labelMedium,
                color = if (indeterminate) CoderColors.Cyan else CoderColors.TerminalGreen
            )
            Text(
                text = "BUF=1MB // FSYNC",
                style = MaterialTheme.typography.labelMedium,
                color = CoderColors.TextMuted
            )
        }
    }
}

/**
 * 7-digit OTP-style numeric PIN gate dialog shown before launching the backup sequence.
 */
@Composable
fun OtpPinGateDialog(
    pinError: Boolean,
    onClearError: () -> Unit,
    onSubmitPin: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    val pinLength = AccessPinHelper.REQUIRED_PIN_LENGTH
    var pinValue by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(pinError) {
        if (pinError) {
            val pattern = listOf(-18f, 18f, -14f, 14f, -8f, 8f, 0f)
            for (target in pattern) {
                shakeOffset.animateTo(target, animationSpec = tween(42))
            }
            pinValue = ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        TerminalCard(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            headerTitle = stringResource(R.string.pin_gate_title),
            borderColor = if (pinError) CoderColors.Danger else CoderColors.TerminalGreen,
            containerColor = Color(0xFF0A1016),
            trailingBadge = if (pinError) "DENIED" else "LOCKED"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.pin_gate_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoderColors.TextSecondary,
                    textAlign = TextAlign.Center
                )

                BasicTextField(
                    value = pinValue,
                    onValueChange = { incoming ->
                        val digits = incoming.filter { it.isDigit() }.take(pinLength)
                        pinValue = digits
                        onClearError()
                        if (digits.length == pinLength) {
                            onSubmitPin(digits)
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.focusRequester(focusRequester),
                    decorationBox = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (i in 0 until pinLength) {
                                val filled = i < pinValue.length
                                val active = i == pinValue.length
                                Box(
                                    modifier = Modifier
                                        .size(width = 38.dp, height = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF05080B))
                                        .border(
                                            width = if (active || filled) 1.5.dp else 1.dp,
                                            color = when {
                                                pinError -> CoderColors.Danger
                                                filled -> CoderColors.TerminalGreen
                                                active -> CoderColors.Cyan
                                                else -> CoderColors.Border
                                            },
                                            shape = RoundedCornerShape(8.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (filled) {
                                        Text(
                                            text = "●",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 18.sp,
                                            color = CoderColors.TerminalGreen
                                        )
                                    } else if (active) {
                                        Text(
                                            text = "_",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 18.sp,
                                            color = CoderColors.Cyan
                                        )
                                    }
                                }
                            }
                        }
                    }
                )

                if (pinError) {
                    Text(
                        text = stringResource(R.string.pin_gate_invalid),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CoderColors.Danger,
                        textAlign = TextAlign.Center
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = stringResource(R.string.pin_gate_cancel),
                            fontFamily = FontFamily.Monospace,
                            color = CoderColors.TextSecondary
                        )
                    }
                    Button(
                        onClick = { onSubmitPin(pinValue) },
                        enabled = pinValue.length == pinLength,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoderColors.TerminalGreen,
                            contentColor = Color(0xFF041A13)
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.pin_gate_unlock),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
