package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    accentBorder: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalStudioPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, accentBorder ?: palette.hairline),
        tonalElevation = if (palette.isDark) 0.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            content = content
        )
    }
}

/**
 * Tactile precision rotary volume booster dial with tick marks, glowing arc,
 * hearing-safety color shift, drag gesture, and center power button.
 */
@Composable
fun RotaryBoostKnob(
    boostPercent: Int,
    maxAllowedBoost: Int,
    isEnabled: Boolean,
    extraGainDb: Float,
    onBoostChange: (Int) -> Unit,
    onTogglePower: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val animatedFraction by animateFloatAsState(
        targetValue = (boostPercent / maxAllowedBoost.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "knobFraction"
    )

    val activeColor = when {
        !isEnabled -> palette.hairline
        boostPercent >= 145 -> palette.clipRed
        boostPercent > 100 -> palette.accentAmber
        else -> palette.accentTeal
    }

    Box(
        modifier = modifier
            .size(258.dp)
            .semantics {
                contentDescription = "Volume boost dial at $boostPercent percent"
            }
            .testTag("boost_rotary_knob")
            .pointerInput(maxAllowedBoost) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val dx = change.position.x - center.x
                    val dy = change.position.y - center.y
                    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                    // Sweep starts at 135 deg (bottom-left) and travels 270 deg clockwise to 45 deg
                    if (deg < 135f) deg += 360f
                    val swept = (deg - 135f).coerceIn(0f, 270f)
                    val fraction = (swept / 270f).coerceIn(0f, 1f)
                    val target = ((fraction * maxAllowedBoost) / 5f).roundToInt() * 5
                    onBoostChange(target.coerceIn(0, maxAllowedBoost))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 14.dp.toPx()
            val inset = 22.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val center = Offset(size.width / 2f, size.height / 2f)
            val tickOuter = size.minDimension / 2f - 4.dp.toPx()
            val tickInner = tickOuter - 9.dp.toPx()

            // Outer precision tick ring
            val totalTicks = 28
            for (i in 0..totalTicks) {
                val angleDeg = 135f + (i / totalTicks.toFloat()) * 270f
                val rad = angleDeg * (PI / 180.0)
                val lit = isEnabled && (i / totalTicks.toFloat()) <= animatedFraction + 0.005f
                val tickColor = when {
                    !lit -> palette.hairline.copy(alpha = 0.7f)
                    (i / totalTicks.toFloat()) * maxAllowedBoost >= 145f -> palette.clipRed
                    (i / totalTicks.toFloat()) * maxAllowedBoost > 100f -> palette.accentAmber
                    else -> palette.accentTeal
                }
                drawLine(
                    color = tickColor,
                    start = Offset(
                        center.x + (tickInner * cos(rad)).toFloat(),
                        center.y + (tickInner * sin(rad)).toFloat()
                    ),
                    end = Offset(
                        center.x + (tickOuter * cos(rad)).toFloat(),
                        center.y + (tickOuter * sin(rad)).toFloat()
                    ),
                    strokeWidth = if (i % 7 == 0) 2.5.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Track well
            drawArc(
                color = palette.trackWell,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Active glowing sweep arc
            if (animatedFraction > 0.01f) {
                drawArc(
                    color = activeColor.copy(alpha = if (isEnabled) 0.22f else 0.0f),
                    startAngle = 135f,
                    sweepAngle = 270f * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth + 10.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to palette.accentTeal,
                        0.45f to activeColor,
                        1f to activeColor
                    ),
                    startAngle = 135f,
                    sweepAngle = 270f * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            // Dial thumb indicator dot
            val thumbAngle = (135f + 270f * animatedFraction) * (PI / 180.0)
            val arcRadius = arcSize.width / 2f
            val thumbPos = Offset(
                center.x + (arcRadius * cos(thumbAngle)).toFloat(),
                center.y + (arcRadius * sin(thumbAngle)).toFloat()
            )
            drawCircle(
                color = if (isEnabled) palette.surface else palette.trackWell,
                radius = 7.dp.toPx(),
                center = thumbPos
            )
            drawCircle(
                color = activeColor,
                radius = 4.dp.toPx(),
                center = thumbPos
            )
        }

        // Inner tactile power cap
        Surface(
            modifier = Modifier
                .size(164.dp)
                .clip(CircleShape)
                .clickable(onClick = onTogglePower)
                .testTag("boost_power_button"),
            shape = CircleShape,
            color = palette.surface,
            border = BorderStroke(
                width = if (isEnabled) 2.dp else 1.dp,
                color = if (isEnabled) activeColor else palette.hairline
            ),
            shadowElevation = if (isEnabled) 6.dp else 1.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = if (isEnabled) "Turn boost off" else "Turn boost on",
                    tint = if (isEnabled) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "$boostPercent%",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isEnabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (isEnabled) {
                        if (extraGainDb > 0.05f) "+%.1f dB GAIN".format(extraGainDb) else "UNITY 0.0 dB"
                    } else {
                        "STANDBY"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isEnabled) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Compact reactive spectrum bar reflecting active audio playback, boost gain, and bass intensity.
 */
@Composable
fun SpectrumBarVisualizer(
    isEnabled: Boolean,
    isMusicPlaying: Boolean,
    boostPercent: Int,
    bassPercent: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val transition = rememberInfiniteTransition(label = "spectrum")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isMusicPlaying) 900 else 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spectrumPhase"
    )

    val energy = when {
        !isEnabled -> 0.08f
        isMusicPlaying -> (0.52f + (boostPercent / 200f) * 0.44f).coerceIn(0.35f, 1f)
        else -> (0.18f + (boostPercent / 200f) * 0.24f).coerceIn(0.14f, 0.48f)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics { contentDescription = "Audio output level preview" }
    ) {
        val barCount = 26
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val bassWeight = bassPercent / 100f

        for (i in 0 until barCount) {
            val norm = i / (barCount - 1).toFloat()
            val waveA = (sin(phase + i * 0.55f) * 0.5f + 0.5f)
            val waveB = (cos(phase * 1.4f - i * 0.35f) * 0.5f + 0.5f)
            val lowShelfBoost = if (norm < 0.35f) 1f + bassWeight * 0.45f else 1f
            val hFrac = ((waveA * 0.6f + waveB * 0.4f) * energy * lowShelfBoost).coerceIn(0.08f, 1f)
            val barH = size.height * hFrac
            val x = i * (barWidth + gap)
            val color = when {
                !isEnabled -> palette.hairline
                hFrac > 0.85f -> palette.clipRed
                norm < 0.32f && bassPercent > 20 -> palette.accentAmber
                else -> palette.accentTeal
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - barH),
                size = Size(barWidth, barH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }
    }
}

/**
 * Draws a smooth bezier frequency response curve for the 5 equalizer bands.
 */
@Composable
fun EqualizerCurveCanvas(
    bandsDb: List<Float>,
    isEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
            .padding(horizontal = 4.dp)
            .semantics { contentDescription = "Equalizer frequency response curve" }
    ) {
        val midY = size.height / 2f
        // Horizontal reference grid lines (+15, 0, -15 dB)
        listOf(0.12f, 0.5f, 0.88f).forEach { yFrac ->
            val y = size.height * yFrac
            drawLine(
                color = palette.hairline.copy(alpha = if (yFrac == 0.5f) 0.9f else 0.45f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = if (yFrac == 0.5f) 1.5.dp.toPx() else 1.dp.toPx()
            )
        }

        if (bandsDb.isEmpty()) return@Canvas

        val pts = bandsDb.mapIndexed { idx, db ->
            val x = if (bandsDb.size == 1) size.width / 2f else {
                (idx.toFloat() / (bandsDb.size - 1)) * size.width
            }
            val norm = ((db + 15f) / 30f).coerceIn(0f, 1f)
            val y = size.height * (0.88f - norm * 0.76f)
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 0 until pts.lastIndex) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val cx = (p0.x + p1.x) / 2f
                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(pts.last().x, midY)
            lineTo(pts.first().x, midY)
            close()
        }

        val curveColor = if (isEnabled) palette.accentAmber else palette.hairline

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(curveColor.copy(alpha = 0.25f), curveColor.copy(alpha = 0.02f))
            )
        )
        drawPath(
            path = linePath,
            color = curveColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
        pts.forEach { p ->
            drawCircle(color = palette.surface, radius = 6.dp.toPx(), center = p)
            drawCircle(color = curveColor, radius = 3.5.dp.toPx(), center = p)
        }
    }
}
