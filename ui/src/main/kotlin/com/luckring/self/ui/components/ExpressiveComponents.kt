package com.luckring.self.ui.components

import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.PathMeasure as AndroidPathMeasure
import android.graphics.RectF as AndroidRectF
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.atan2
import kotlin.math.min
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.domain.RingProgress
import com.luckring.self.ui.detail.DetailPeriod
import com.luckring.self.ui.theme.HealthPalette
import com.luckring.self.ui.theme.LantingFontFamily
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

enum class MetricGlyph {
    FLAME,
    STEPS,
    DISTANCE,
    SLEEP,
    HEART,
    VITALITY,
    SPO2,
    WEIGHT,
    TEMP,
    HRV,
    EYE,
    PIE,
    LINE_CHART,
    BAR_CHART,
}

data class OverviewMetric(
    val value: String,
    val unit: String,
    val label: String,
)

/**
 * MD3E tonal container card with crisp dark-mode surface separation & subtle hairline border.
 */
@Composable
fun ExpressiveCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val resolvedColor = containerColor ?: if (isDark) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val border = if (isDark) {
        BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
    } else {
        null
    }
    val shape = RoundedCornerShape(cornerRadius)
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = resolvedColor),
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            content = content,
        )
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = resolvedColor),
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            content = content,
        )
    }
}

enum class NavTabGlyph {
    HEALTH_RING,
    DEVICE_RING,
    ME_PERSON,
}

/**
 * Bespoke minimalist icons for the 3-tab bottom bar (健康 / 设备 / 我的).
 */
@Composable
fun NavTabIcon(
    glyph: NavTabGlyph,
    selected: Boolean,
    modifier: Modifier = Modifier.size(22.dp),
) {
    val tint = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.13f).coerceAtLeast(2.2f)
        when (glyph) {
            NavTabGlyph.HEALTH_RING -> {
                // Iconic thick ring emblem
                drawCircle(
                    color = tint,
                    radius = w * 0.36f,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = w * 0.19f),
                )
            }
            NavTabGlyph.DEVICE_RING -> {
                // Sleek smart-ring / wearable band silhouette
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.22f, h * 0.14f),
                    size = Size(w * 0.56f, h * 0.72f),
                    cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
                    style = Stroke(width = sw),
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.34f),
                    end = Offset(w * 0.50f, h * 0.52f),
                    strokeWidth = sw * 0.85f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.52f),
                    end = Offset(w * 0.62f, h * 0.58f),
                    strokeWidth = sw * 0.85f,
                    cap = StrokeCap.Round,
                )
            }
            NavTabGlyph.ME_PERSON -> {
                drawCircle(
                    color = tint,
                    radius = w * 0.19f,
                    center = Offset(w * 0.50f, h * 0.30f),
                    style = if (selected) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = sw),
                )
                val body = Path().apply {
                    moveTo(w * 0.16f, h * 0.86f)
                    cubicTo(w * 0.18f, h * 0.58f, w * 0.82f, h * 0.58f, w * 0.84f, h * 0.86f)
                }
                if (selected) {
                    body.close()
                    drawPath(body, color = tint)
                } else {
                    drawPath(body, color = tint, style = Stroke(width = sw, cap = StrokeCap.Round))
                }
            }
        }
    }
}

internal fun overflowLapFraction(ratio: Float): Float? {
    if (ratio < 1.015f) return null
    val rem = (ratio - 1f) % 1f
    return if (rem < 0.045f) 0.045f else rem
}

private data class StadiumRingSpec(
    val ratio: Float,
    val color: Color,
    val darkTint: Color,
    val glyph: MetricGlyph,
)

/**
 * Xiaomi Health-inspired plump -45° tilted 3-ring stadium dial:
 * - Unfilled tracks show strictly vertical hairline stripes clipped to each oval ring band.
 * - Active arcs embed dark-tinted start icons cleanly inside the band; 0% shows a solid badge.
 * - Ratios > 100% wrap around with a band-clipped drop shadow and forward chevron arrow at the tip.
 */
@Composable
fun ExpressiveStadiumRings(
    progress: RingProgress,
    modifier: Modifier = Modifier,
    haloColor: Color = MaterialTheme.colorScheme.background,
) {
    val isDark = haloColor.luminance() < 0.5f
    val animCal by animateFloatAsState(
        targetValue = progress.calorieProgress.toFloat().coerceIn(0f, 3.95f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "calRing",
    )
    val animSteps by animateFloatAsState(
        targetValue = progress.stepProgress.toFloat().coerceIn(0f, 3.95f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "stepsRing",
    )
    val animDist by animateFloatAsState(
        targetValue = progress.distanceProgress.toFloat().coerceIn(0f, 3.95f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "distRing",
    )

    val rings = listOf(
        StadiumRingSpec(animCal, HealthPalette.RingCalories, HealthPalette.RingCaloriesDark, MetricGlyph.FLAME),
        StadiumRingSpec(animSteps, HealthPalette.RingSteps, HealthPalette.RingStepsDark, MetricGlyph.STEPS),
        StadiumRingSpec(animDist, HealthPalette.RingDistance, HealthPalette.RingDistanceDark, MetricGlyph.DISTANCE),
    )

    Canvas(modifier = modifier) {
        val minDim = min(size.width, size.height)
        val strokeWidth = minDim * 0.114f
        val ringGap = minDim * 0.015f
        val outerH = minDim * 0.775f
        val outerW = outerH * 1.15f
        val center = Offset(size.width / 2f, size.height / 2f)
        val rotMatrix = AndroidMatrix().apply { setRotate(-45f, center.x, center.y) }
        val stripeStep = (minDim * 0.0225f).coerceAtLeast(3.8.dp.toPx())
        val stripeWidth = (stripeStep * 0.36f).coerceAtLeast(1.3.dp.toPx())

        val bandPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeJoin = AndroidPaint.Join.ROUND
            strokeCap = AndroidPaint.Cap.ROUND
        }
        val stripePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            this.strokeWidth = stripeWidth
            strokeCap = AndroidPaint.Cap.BUTT
        }
        val baseFillPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.FILL
        }
        val activePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
        }
        val shadowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
        }

        val pos = FloatArray(2)
        val tan = FloatArray(2)
        val startPos = FloatArray(2)
        val startTan = FloatArray(2)

        rings.forEachIndexed { idx, spec ->
            val inset = idx * (strokeWidth + ringGap)
            val w = (outerW - inset * 2f).coerceAtLeast(strokeWidth * 1.6f)
            val h = (outerH - inset * 2f).coerceAtLeast(strokeWidth * 1.4f)
            val left = center.x - w / 2f
            val top = center.y - h / 2f
            val straightHalf = ((w - h) / 2f).coerceAtLeast(0f)

            val rawPath = AndroidPath().apply {
                moveTo(center.x, top)
                lineTo(center.x + straightHalf, top)
                arcTo(AndroidRectF(left + w - h, top, left + w, top + h), -90f, 180f, false)
                lineTo(center.x - straightHalf, top + h)
                arcTo(AndroidRectF(left, top, left + h, top + h), 90f, 180f, false)
                close()
            }
            val rotatedPath = AndroidPath().apply { rawPath.transform(rotMatrix, this) }
            val bandClipPath = AndroidPath()
            bandPaint.getFillPath(rotatedPath, bandClipPath)

            val bounds = AndroidRectF()
            bandClipPath.computeBounds(bounds, true)

            // 1. Unfilled vertical-stripe texture clipped cleanly inside the tilted oval ring band
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                nc.save()
                nc.clipPath(bandClipPath)
                baseFillPaint.color = spec.color.copy(alpha = if (isDark) 0.055f else 0.08f).toArgb()
                nc.drawRect(bounds, baseFillPaint)
                stripePaint.color = spec.color.copy(alpha = if (isDark) 0.36f else 0.25f).toArgb()
                var x = bounds.left - stripeStep
                while (x <= bounds.right + stripeStep) {
                    nc.drawLine(x, bounds.top - 2f, x, bounds.bottom + 2f, stripePaint)
                    x += stripeStep
                }
                nc.restore()
            }

            val pm = AndroidPathMeasure(rotatedPath, false)
            val totalLen = pm.length
            pm.getPosTan(0f, startPos, startTan)
            val startCenter = Offset(startPos[0], startPos[1])
            val overFrac = overflowLapFraction(spec.ratio)

            // 2. Active progress sweep (normal <=100% or overflow wrap-around >100%)
            if (spec.ratio > 0.001f && totalLen > 0f) {
                activePaint.color = spec.color.toArgb()
                if (overFrac == null) {
                    drawIntoCanvas { canvas ->
                        val nc = canvas.nativeCanvas
                        if (spec.ratio >= 0.995f) {
                            nc.drawPath(rotatedPath, activePaint)
                        } else {
                            val seg = AndroidPath()
                            pm.getSegment(0f, totalLen * spec.ratio.coerceAtLeast(0.035f), seg, true)
                            nc.drawPath(seg, activePaint)
                        }
                    }
                    // Embedded dark start icon directly on active band (no outer border halo)
                    drawEmbeddedRingGlyph(
                        glyph = spec.glyph,
                        center = startCenter,
                        glyphSize = strokeWidth * 0.56f,
                        tint = spec.darkTint,
                    )
                } else {
                    // Base 100% closed ring
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawPath(rotatedPath, activePaint)
                    }
                    val tipCoversStart = overFrac < 0.08f || overFrac > 0.92f
                    if (tipCoversStart) {
                        drawEmbeddedRingGlyph(
                            glyph = spec.glyph,
                            center = startCenter,
                            glyphSize = strokeWidth * 0.56f,
                            tint = spec.darkTint,
                        )
                    }

                    val endDist = totalLen * overFrac
                    pm.getPosTan(endDist, pos, tan)
                    val tipCenter = Offset(pos[0], pos[1])
                    val tipAngleDeg = Math.toDegrees(atan2(tan[1].toDouble(), tan[0].toDouble())).toFloat()

                    val shadowSegStart = (endDist - totalLen * 0.12f).coerceAtLeast(0f)
                    val shadowSeg = AndroidPath()
                    pm.getSegment(shadowSegStart, endDist, shadowSeg, true)

                    val overSeg = AndroidPath()
                    pm.getSegment(0f, endDist, overSeg, true)

                    // Ring-clipped directional drop shadow + elevated overflow lap
                    drawIntoCanvas { canvas ->
                        val nc = canvas.nativeCanvas
                        nc.save()
                        nc.clipPath(bandClipPath)
                        shadowPaint.color = spec.color.toArgb()
                        shadowPaint.setShadowLayer(
                            strokeWidth * 0.42f,
                            tan[0] * strokeWidth * 0.22f,
                            tan[1] * strokeWidth * 0.22f,
                            0x8A000000.toInt(),
                        )
                        nc.drawPath(shadowSeg, shadowPaint)
                        shadowPaint.clearShadowLayer()
                        nc.restore()

                        nc.drawPath(overSeg, activePaint)
                    }

                    // Forward directional chevron arrow inside the rounded overflow tip
                    rotate(degrees = tipAngleDeg, pivot = tipCenter) {
                        val arm = strokeWidth * 0.17f
                        val arrowPath = Path().apply {
                            moveTo(tipCenter.x - arm * 0.65f, tipCenter.y - arm)
                            lineTo(tipCenter.x + arm * 0.55f, tipCenter.y)
                            lineTo(tipCenter.x - arm * 0.65f, tipCenter.y + arm)
                        }
                        drawPath(
                            path = arrowPath,
                            color = spec.darkTint,
                            style = Stroke(
                                width = (strokeWidth * 0.11f).coerceAtLeast(1.8.dp.toPx()),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }

                    if (!tipCoversStart) {
                        drawEmbeddedRingGlyph(
                            glyph = spec.glyph,
                            center = startCenter,
                            glyphSize = strokeWidth * 0.56f,
                            tint = spec.darkTint,
                        )
                    }
                }
            } else {
                // Empty state (0%): solid vivid start dot with dark cutout glyph
                val badgeRadius = strokeWidth * 0.54f
                drawCircle(color = spec.color, radius = badgeRadius, center = startCenter)
                drawEmbeddedRingGlyph(
                    glyph = spec.glyph,
                    center = startCenter,
                    glyphSize = badgeRadius * 1.15f,
                    tint = if (isDark) Color(0xFF15181F) else spec.darkTint,
                )
            }
        }
    }
}

private fun DrawScope.drawEmbeddedRingGlyph(
    glyph: MetricGlyph,
    center: Offset,
    glyphSize: Float,
    tint: Color,
) {
    translate(left = center.x - glyphSize / 2f, top = center.y - glyphSize / 2f) {
        drawStadiumHeadGlyph(glyph, Size(glyphSize, glyphSize), tint)
    }
}

private fun DrawScope.drawStadiumHeadGlyph(glyph: MetricGlyph, bounds: Size, tint: Color) {
    val w = bounds.width
    val h = bounds.height
    val stroke = Stroke(width = (w * 0.16f).coerceAtLeast(1.4f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (glyph) {
        MetricGlyph.FLAME -> {
            val p = Path().apply {
                moveTo(w * 0.50f, h * 0.10f)
                cubicTo(w * 0.84f, h * 0.36f, w * 0.86f, h * 0.72f, w * 0.50f, h * 0.90f)
                cubicTo(w * 0.14f, h * 0.72f, w * 0.20f, h * 0.42f, w * 0.38f, h * 0.28f)
                cubicTo(w * 0.38f, h * 0.42f, w * 0.48f, h * 0.44f, w * 0.50f, h * 0.10f)
                close()
            }
            drawPath(p, color = tint)
        }
        MetricGlyph.STEPS -> {
            drawOval(color = tint, topLeft = Offset(w * 0.14f, h * 0.12f), size = Size(w * 0.30f, h * 0.44f))
            drawOval(color = tint, topLeft = Offset(w * 0.54f, h * 0.36f), size = Size(w * 0.30f, h * 0.44f))
            drawCircle(color = tint, radius = w * 0.10f, center = Offset(w * 0.29f, h * 0.74f))
            drawCircle(color = tint, radius = w * 0.10f, center = Offset(w * 0.69f, h * 0.92f))
        }
        MetricGlyph.DISTANCE -> {
            val pin = Path().apply {
                moveTo(w * 0.50f, h * 0.90f)
                cubicTo(w * 0.20f, h * 0.62f, w * 0.18f, h * 0.22f, w * 0.50f, h * 0.14f)
                cubicTo(w * 0.82f, h * 0.22f, w * 0.80f, h * 0.62f, w * 0.50f, h * 0.90f)
                close()
            }
            drawPath(pin, color = tint, style = stroke)
            drawCircle(color = tint, radius = w * 0.12f, center = Offset(w * 0.50f, h * 0.40f))
        }
        else -> Unit
    }
}

/**
 * Compact -45° tilted 3-ring mini stadium oval for the 7-day calendar strip in ActivityRingsDetailScreen.
 */
@Composable
fun MiniConcentricRings(
    progress: RingProgress,
    modifier: Modifier = Modifier.size(32.dp),
) {
    Canvas(modifier = modifier) {
        val minDim = min(size.width, size.height)
        val sw = (minDim * 0.105f).coerceAtLeast(2.2.dp.toPx())
        val gap = (minDim * 0.025f).coerceAtLeast(0.8.dp.toPx())
        val outerH = minDim * 0.78f
        val outerW = outerH * 1.15f
        val center = Offset(size.width / 2f, size.height / 2f)
        val rings = listOf(
            progress.calorieProgress.toFloat() to HealthPalette.RingCalories,
            progress.stepProgress.toFloat() to HealthPalette.RingSteps,
            progress.distanceProgress.toFloat() to HealthPalette.RingDistance,
        )
        rotate(degrees = -45f, pivot = center) {
            rings.forEachIndexed { idx, (ratio, color) ->
                val inset = idx * (sw + gap)
                val w = (outerW - inset * 2f).coerceAtLeast(sw * 1.5f)
                val h = (outerH - inset * 2f).coerceAtLeast(sw * 1.3f)
                val left = center.x - w / 2f
                val top = center.y - h / 2f
                val straightHalf = ((w - h) / 2f).coerceAtLeast(0f)

                val stadium = Path().apply {
                    moveTo(center.x, top)
                    lineTo(center.x + straightHalf, top)
                    arcTo(Rect(left + w - h, top, left + w, top + h), -90f, 180f, false)
                    lineTo(center.x - straightHalf, top + h)
                    arcTo(Rect(left, top, left + h, top + h), 90f, 180f, false)
                    close()
                }
                drawPath(
                    path = stadium,
                    color = color.copy(alpha = 0.22f),
                    style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                val clamped = ratio.coerceIn(0f, 1f)
                if (clamped >= 0.995f) {
                    drawPath(
                        path = stadium,
                        color = color,
                        style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                } else if (clamped > 0.001f) {
                    val pm = PathMeasure().apply { setPath(stadium, false) }
                    val seg = Path()
                    pm.getSegment(0f, pm.length * clamped.coerceAtLeast(0.06f), seg, true)
                    drawPath(
                        path = seg,
                        color = color,
                        style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                } else {
                    // Subtle start-point dot matching Xiaomi empty mini-ring look
                    drawCircle(color = color.copy(alpha = 0.72f), radius = sw * 0.45f, center = Offset(center.x, top))
                }
            }
        }
    }
}

/**
 * Soft-tinted MD3E tonal badge containing a crisp minimalist Canvas glyph.
 */
@Composable
fun TonalMetricBadge(
    color: Color,
    glyph: MetricGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    solidBackground: Boolean = false,
) {
    val bgColor = if (solidBackground) color else color.copy(alpha = 0.14f)
    val fgColor = if (solidBackground) Color.White else color
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = bgColor,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(size * 0.24f),
        ) {
            drawMetricGlyph(glyph, fgColor)
        }
    }
}

internal fun DrawScope.drawMetricGlyph(glyph: MetricGlyph, color: Color) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = (w * 0.14f).coerceAtLeast(1.8f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (glyph) {
        MetricGlyph.FLAME -> {
            val path = Path().apply {
                moveTo(w * 0.50f, h * 0.08f)
                cubicTo(w * 0.84f, h * 0.36f, w * 0.88f, h * 0.72f, w * 0.50f, h * 0.92f)
                cubicTo(w * 0.12f, h * 0.72f, w * 0.18f, h * 0.42f, w * 0.38f, h * 0.26f)
                cubicTo(w * 0.38f, h * 0.40f, w * 0.48f, h * 0.44f, w * 0.50f, h * 0.08f)
                close()
            }
            drawPath(path, color = color)
        }
        MetricGlyph.STEPS -> {
            drawOval(color = color, topLeft = Offset(w * 0.14f, h * 0.12f), size = Size(w * 0.30f, h * 0.44f))
            drawOval(color = color, topLeft = Offset(w * 0.54f, h * 0.36f), size = Size(w * 0.30f, h * 0.44f))
            drawCircle(color = color, radius = w * 0.11f, center = Offset(w * 0.29f, h * 0.74f))
            drawCircle(color = color, radius = w * 0.11f, center = Offset(w * 0.69f, h * 0.92f))
        }
        MetricGlyph.DISTANCE -> {
            val pin = Path().apply {
                moveTo(w * 0.50f, h * 0.92f)
                cubicTo(w * 0.18f, h * 0.62f, w * 0.16f, h * 0.20f, w * 0.50f, h * 0.12f)
                cubicTo(w * 0.84f, h * 0.20f, w * 0.82f, h * 0.62f, w * 0.50f, h * 0.92f)
                close()
            }
            drawPath(pin, color = color, style = stroke)
            drawCircle(color = color, radius = w * 0.13f, center = Offset(w * 0.50f, h * 0.40f))
        }
        MetricGlyph.SLEEP -> {
            val moon = Path().apply {
                moveTo(w * 0.66f, h * 0.14f)
                cubicTo(w * 0.26f, h * 0.18f, w * 0.14f, h * 0.58f, w * 0.40f, h * 0.82f)
                cubicTo(w * 0.62f, h * 0.94f, w * 0.86f, h * 0.80f, w * 0.88f, h * 0.62f)
                cubicTo(w * 0.60f, h * 0.68f, w * 0.48f, h * 0.40f, w * 0.66f, h * 0.14f)
                close()
            }
            drawPath(moon, color = color)
        }
        MetricGlyph.HEART -> {
            val heart = Path().apply {
                moveTo(w * 0.50f, h * 0.88f)
                cubicTo(w * 0.12f, h * 0.62f, w * 0.08f, h * 0.24f, w * 0.30f, h * 0.18f)
                cubicTo(w * 0.42f, h * 0.15f, w * 0.48f, h * 0.24f, w * 0.50f, h * 0.32f)
                cubicTo(w * 0.52f, h * 0.24f, w * 0.58f, h * 0.15f, w * 0.70f, h * 0.18f)
                cubicTo(w * 0.92f, h * 0.24f, w * 0.88f, h * 0.62f, w * 0.50f, h * 0.88f)
                close()
            }
            drawPath(heart, color = color)
        }
        MetricGlyph.VITALITY -> {
            val pulse = Path().apply {
                moveTo(w * 0.06f, h * 0.56f)
                lineTo(w * 0.28f, h * 0.56f)
                lineTo(w * 0.42f, h * 0.20f)
                lineTo(w * 0.58f, h * 0.82f)
                lineTo(w * 0.72f, h * 0.44f)
                lineTo(w * 0.94f, h * 0.44f)
            }
            drawPath(pulse, color = color, style = stroke)
        }
        MetricGlyph.SPO2 -> {
            val drop = Path().apply {
                moveTo(w * 0.50f, h * 0.10f)
                cubicTo(w * 0.84f, h * 0.46f, w * 0.86f, h * 0.88f, w * 0.50f, h * 0.90f)
                cubicTo(w * 0.14f, h * 0.88f, w * 0.16f, h * 0.46f, w * 0.50f, h * 0.10f)
                close()
            }
            drawPath(drop, color = color, style = stroke)
            drawCircle(color = color, radius = w * 0.12f, center = Offset(w * 0.50f, h * 0.62f))
        }
        MetricGlyph.WEIGHT -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.12f, h * 0.16f),
                size = Size(w * 0.76f, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                style = stroke,
            )
            drawArc(
                color = color,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.26f, h * 0.30f),
                size = Size(w * 0.48f, h * 0.36f),
                style = stroke,
            )
            drawLine(color = color, start = Offset(w * 0.50f, h * 0.52f), end = Offset(w * 0.62f, h * 0.36f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        MetricGlyph.TEMP -> {
            drawLine(color = color, start = Offset(w * 0.50f, h * 0.14f), end = Offset(w * 0.50f, h * 0.64f), strokeWidth = w * 0.20f, cap = StrokeCap.Round)
            drawCircle(color = color, radius = w * 0.22f, center = Offset(w * 0.50f, h * 0.72f))
        }
        MetricGlyph.HRV -> {
            val wave = Path().apply {
                moveTo(w * 0.08f, h * 0.52f)
                cubicTo(w * 0.22f, h * 0.14f, w * 0.34f, h * 0.14f, w * 0.44f, h * 0.52f)
                cubicTo(w * 0.54f, h * 0.88f, w * 0.68f, h * 0.88f, w * 0.78f, h * 0.46f)
                lineTo(w * 0.92f, h * 0.46f)
            }
            drawPath(wave, color = color, style = stroke)
        }
        MetricGlyph.EYE -> {
            val eye = Path().apply {
                moveTo(w * 0.08f, h * 0.50f)
                cubicTo(w * 0.28f, h * 0.18f, w * 0.72f, h * 0.18f, w * 0.92f, h * 0.50f)
                cubicTo(w * 0.72f, h * 0.82f, w * 0.28f, h * 0.82f, w * 0.08f, h * 0.50f)
                close()
            }
            drawPath(eye, color = color, style = stroke)
            drawCircle(color = color, radius = w * 0.14f, center = Offset(w * 0.50f, h * 0.50f))
        }
        MetricGlyph.PIE -> {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 270f,
                useCenter = true,
                topLeft = Offset(w * 0.10f, h * 0.10f),
                size = Size(w * 0.80f, h * 0.80f),
            )
            drawArc(
                color = color.copy(alpha = 0.45f),
                startAngle = 180f,
                sweepAngle = 90f,
                useCenter = true,
                topLeft = Offset(w * 0.16f, h * 0.04f),
                size = Size(w * 0.80f, h * 0.80f),
            )
        }
        MetricGlyph.LINE_CHART -> {
            val line = Path().apply {
                moveTo(w * 0.10f, h * 0.72f)
                lineTo(w * 0.36f, h * 0.44f)
                lineTo(w * 0.58f, h * 0.64f)
                lineTo(w * 0.90f, h * 0.24f)
            }
            drawPath(line, color = color, style = stroke)
        }
        MetricGlyph.BAR_CHART -> {
            val bw = w * 0.18f
            drawRoundRect(color = color, topLeft = Offset(w * 0.14f, h * 0.52f), size = Size(bw, h * 0.38f), cornerRadius = CornerRadius(bw / 2f, bw / 2f))
            drawRoundRect(color = color, topLeft = Offset(w * 0.41f, h * 0.22f), size = Size(bw, h * 0.68f), cornerRadius = CornerRadius(bw / 2f, bw / 2f))
            drawRoundRect(color = color, topLeft = Offset(w * 0.68f, h * 0.38f), size = Size(bw, h * 0.52f), cornerRadius = CornerRadius(bw / 2f, bw / 2f))
        }
    }
}

/**
 * Official Material 3 Expressive connected segmented button row for Day / Week / Month.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressivePeriodSegmentedRow(
    selected: DetailPeriod,
    onSelect: (DetailPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = DetailPeriod.entries
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        entries.forEachIndexed { index, period ->
            SegmentedButton(
                selected = selected == period,
                onClick = { onSelect(period) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = entries.size),
                label = {
                    Text(
                        text = period.label,
                        fontWeight = if (selected == period) FontWeight.SemiBold else FontWeight.Medium,
                    )
                },
            )
        }
    }
}

/**
 * Official Material 3 CenterAlignedTopAppBar with `<` / date picker / `>` selector below.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveDetailTopBar(
    title: String,
    selectedDate: LocalDate,
    todayDate: LocalDate,
    onBack: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    trailingAction: @Composable RowScope.() -> Unit = {},
) {
    var showDatePicker by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            navigationIcon = {
                FilledTonalIconButton(
                    onClick = onBack,
                    modifier = Modifier.padding(start = 8.dp).size(38.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            actions = trailingAction,
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onSelectDate(selectedDate.minusDays(1)) },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "前一天",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.clickable { showDatePicker = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "选择日期",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = {
                    if (selectedDate.isBefore(todayDate)) {
                        onSelectDate(selectedDate.plusDays(1))
                    }
                },
                enabled = selectedDate.isBefore(todayDate),
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "后一天",
                    tint = if (selectedDate.isBefore(todayDate)) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    },
                )
            }
        }
    }

    if (showDatePicker) {
        val maxMillis = remember(todayDate) {
            todayDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val initialMillis = remember(selectedDate) {
            selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= maxMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            onSelectDate(if (picked.isAfter(todayDate)) todayDate else picked)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消")
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/**
 * Synchronously measures and picks the largest font size that fits [value] + [unit] on a single
 * line inside available width — zero `...` truncation, zero wrapping, zero multi-frame flicker.
 */
@Composable
fun AutoFitValueWithUnit(
    value: String,
    unit: String = "",
    style: TextStyle = MaterialTheme.typography.headlineSmall,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    unitColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    minFontSizeSp: Float = 11f,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseSp = if (style.fontSize.isSp) style.fontSize.value else 22f

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val (fittedSp, fittedText) = remember(value, unit, baseSp, minFontSizeSp, maxWidthPx, valueColor, unitColor, density) {
            fun buildText(sp: Float) = buildAnnotatedString {
                val unitSp = (sp * 0.56f).coerceIn(9.5f, 14f)
                withStyle(
                    SpanStyle(
                        fontFamily = LantingFontFamily,
                        fontSize = sp.sp,
                        fontWeight = FontWeight.Bold,
                        color = valueColor,
                    ),
                ) {
                    append(value)
                }
                if (unit.isNotEmpty()) {
                    val sep = if (unit.startsWith("/")) "" else " "
                    withStyle(
                        SpanStyle(
                            fontFamily = LantingFontFamily,
                            fontSize = unitSp.sp,
                            fontWeight = FontWeight.Medium,
                            color = unitColor,
                        ),
                    ) {
                        append(sep)
                        append(unit)
                    }
                }
            }

            var chosenSp = baseSp
            var chosenText = buildText(baseSp)
            if (maxWidthPx > 0 && maxWidthPx != Constraints.Infinity) {
                var sp = baseSp
                while (sp >= minFontSizeSp) {
                    val candidate = buildText(sp)
                    val measured = textMeasurer.measure(
                        text = candidate,
                        style = style.copy(fontFamily = LantingFontFamily, fontSize = sp.sp),
                        maxLines = 1,
                        softWrap = false,
                        constraints = Constraints(maxWidth = Int.MAX_VALUE),
                    )
                    chosenSp = sp
                    chosenText = candidate
                    if (measured.size.width <= maxWidthPx) break
                    sp -= 1f
                }
            }
            chosenSp to chosenText
        }

        Text(
            text = fittedText,
            style = style.copy(
                fontFamily = LantingFontFamily,
                fontSize = fittedSp.sp,
                lineHeight = (fittedSp * 1.24f).sp,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Synchronously fits a single-line label or caption inside available width without ellipsis.
 */
@Composable
fun AutoFitSingleLineText(
    text: String,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    minFontSizeSp: Float = 9.5f,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseSp = if (style.fontSize.isSp) style.fontSize.value else 12f

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val fittedSp = remember(text, baseSp, minFontSizeSp, maxWidthPx, style.fontWeight, density) {
            var chosen = baseSp
            if (maxWidthPx > 0 && maxWidthPx != Constraints.Infinity) {
                var sp = baseSp
                while (sp >= minFontSizeSp) {
                    val measured = textMeasurer.measure(
                        text = text,
                        style = style.copy(fontFamily = LantingFontFamily, fontSize = sp.sp),
                        maxLines = 1,
                        softWrap = false,
                        constraints = Constraints(maxWidth = Int.MAX_VALUE),
                    )
                    chosen = sp
                    if (measured.size.width <= maxWidthPx) break
                    sp -= 0.75f
                }
            }
            chosen
        }

        Text(
            text = text,
            style = style.copy(
                fontFamily = LantingFontFamily,
                fontSize = fittedSp.sp,
                lineHeight = (fittedSp * 1.32f).sp,
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 2x2 MD3E overview card (e.g., 今日概览) with tonal icon header and synchronously auto-fit values.
 */
@Composable
fun ExpressiveOverviewCard(
    accentColor: Color,
    glyph: MetricGlyph,
    title: String,
    items: List<OverviewMetric>,
    modifier: Modifier = Modifier,
) {
    ExpressiveCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonalMetricBadge(color = accentColor, glyph = glyph, size = 30.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            items.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    rowItems.forEach { metric ->
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            AutoFitValueWithUnit(
                                value = metric.value,
                                unit = metric.unit,
                                style = MaterialTheme.typography.headlineSmall,
                                minFontSizeSp = 11f,
                            )
                            AutoFitSingleLineText(
                                text = metric.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                minFontSizeSp = 10f,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
