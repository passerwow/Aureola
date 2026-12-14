package com.luckring.self.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.domain.ChartSeriesSplitter
import com.luckring.self.domain.TimeValuePoint
import com.luckring.self.ui.theme.HealthPalette
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Shared 24-hour (00:00..24:00) MD3E interactive chart supporting gap-split gradient line
 * or dot mode, optional dashed reference threshold, and golden crosshair scrubbing.
 */
@Composable
fun ExpressiveDayMetricChart(
    points: List<TimeValuePoint>,
    accentColor: Color,
    minY: Float,
    maxY: Float,
    yTickFormatter: (Float) -> String = { "${it.roundToInt()}" },
    thresholdY: Float? = null,
    asDotsOnly: Boolean = false,
    emptyMessage: String = "当日暂无记录",
    onScrub: (TimeValuePoint?) -> Unit,
) {
    val segments = remember(points) { ChartSeriesSplitter.splitByGap(points) }
    val allPoints = remember(segments) { segments.flatten() }
    var selectedIdx by remember(allPoints) { mutableStateOf<Int?>(null) }

    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val crosshairColor = HealthPalette.Crosshair
    val spanY = (maxY - minY).coerceAtLeast(1f)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(206.dp),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(allPoints) {
                                detectTapGestures { offset ->
                                    if (allPoints.isEmpty()) return@detectTapGestures
                                    val xs = allPoints.map { (it.minuteOfDay / 1440f) * size.width }
                                    val idx = findNearestPointIndex(xs, offset.x)
                                    selectedIdx = idx
                                    onScrub(idx?.let { allPoints[it] })
                                }
                            }
                            .pointerInput(allPoints) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        selectedIdx = null
                                        onScrub(null)
                                    },
                                    onDragCancel = {
                                        selectedIdx = null
                                        onScrub(null)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        if (allPoints.isEmpty()) return@detectHorizontalDragGestures
                                        val xs = allPoints.map { (it.minuteOfDay / 1440f) * size.width }
                                        val idx = findNearestPointIndex(xs, change.position.x)
                                        selectedIdx = idx
                                        onScrub(idx?.let { allPoints[it] })
                                    },
                                )
                            },
                    ) {
                        val topPad = 8.dp.toPx()
                        val bottomPad = 6.dp.toPx()
                        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        val baseY = topPad + plotH

                        for (i in 0..4) {
                            val y = topPad + plotH * (i / 4f)
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        for (i in 0..4) {
                            val x = size.width * (i / 4f)
                            drawLine(gridColor.copy(alpha = 0.25f), Offset(x, topPad), Offset(x, baseY), strokeWidth = 1.dp.toPx())
                        }

                        if (thresholdY != null && thresholdY in minY..maxY) {
                            val ty = topPad + (1f - (thresholdY - minY) / spanY) * plotH
                            drawLine(
                                color = accentColor.copy(alpha = 0.45f),
                                start = Offset(0f, ty),
                                end = Offset(size.width, ty),
                                strokeWidth = 1.1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                            )
                        }

                        fun toOffset(p: TimeValuePoint): Offset {
                            val x = (p.minuteOfDay / 1440f).coerceIn(0f, 1f) * size.width
                            val y = topPad + (1f - ((p.value - minY) / spanY).coerceIn(0f, 1f)) * plotH
                            return Offset(x, y)
                        }

                        if (asDotsOnly) {
                            allPoints.forEach { pt ->
                                val o = toOffset(pt)
                                drawCircle(color = accentColor.copy(alpha = 0.22f), radius = 6.dp.toPx(), center = o)
                                drawCircle(color = accentColor, radius = 3.5.dp.toPx(), center = o)
                            }
                        } else {
                            segments.forEach { seg ->
                                if (seg.size == 1) {
                                    val o = toOffset(seg.first())
                                    drawCircle(color = accentColor.copy(alpha = 0.22f), radius = 6.dp.toPx(), center = o)
                                    drawCircle(color = accentColor, radius = 3.5.dp.toPx(), center = o)
                                } else {
                                    val linePath = Path()
                                    val areaPath = Path()
                                    seg.forEachIndexed { idx, pt ->
                                        val o = toOffset(pt)
                                        if (idx == 0) {
                                            linePath.moveTo(o.x, o.y)
                                            areaPath.moveTo(o.x, baseY)
                                            areaPath.lineTo(o.x, o.y)
                                        } else {
                                            linePath.lineTo(o.x, o.y)
                                            areaPath.lineTo(o.x, o.y)
                                        }
                                        if (idx == seg.lastIndex) {
                                            areaPath.lineTo(o.x, baseY)
                                            areaPath.close()
                                        }
                                    }
                                    drawPath(
                                        path = areaPath,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(accentColor.copy(alpha = 0.24f), accentColor.copy(alpha = 0.0f)),
                                            startY = topPad,
                                            endY = baseY,
                                        ),
                                    )
                                    drawPath(
                                        path = linePath,
                                        color = accentColor,
                                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                    )
                                }
                            }
                        }

                        selectedIdx?.let { idx ->
                            val pt = allPoints.getOrNull(idx) ?: return@let
                            val o = toOffset(pt)
                            drawLine(crosshairColor, Offset(o.x, topPad), Offset(o.x, baseY), strokeWidth = 1.2.dp.toPx())
                            drawLine(crosshairColor, Offset(0f, o.y), Offset(size.width, o.y), strokeWidth = 1.2.dp.toPx())
                            drawCircle(color = Color.White, radius = 5.2.dp.toPx(), center = o)
                            drawCircle(color = accentColor, radius = 3.4.dp.toPx(), center = o)
                        }
                    }

                    if (allPoints.isEmpty()) {
                        Text(
                            text = emptyMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = labelColor,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .width(38.dp)
                        .fillMaxHeight()
                        .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    for (i in 4 downTo 0) {
                        val v = minY + spanY * (i / 4f)
                        Text(yTickFormatter(v), style = MaterialTheme.typography.labelSmall, color = labelColor)
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 38.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }
    }
}

/**
 * Shared 7-day / 30-day min–max range capsule chart with avg dot and touch scrubbing.
 */
@Composable
fun ExpressiveRangePeriodChart(
    dates: List<LocalDate>,
    minValues: List<Float?>,
    maxValues: List<Float?>,
    avgValues: List<Float?>,
    accentColor: Color,
    minY: Float,
    maxY: Float,
    yTickFormatter: (Float) -> String = { "${it.roundToInt()}" },
    emptyMessage: String = "该周期暂无记录",
    onScrub: (Int?) -> Unit,
) {
    val validIndices = remember(avgValues) { avgValues.indices.filter { avgValues[it] != null } }
    var selectedSlot by remember(dates) { mutableStateOf<Int?>(null) }

    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val crosshairColor = HealthPalette.Crosshair
    val spanY = (maxY - minY).coerceAtLeast(1f)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(206.dp),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(dates, validIndices) {
                                detectTapGestures { offset ->
                                    if (validIndices.isEmpty() || dates.isEmpty()) return@detectTapGestures
                                    val slotW = size.width / dates.size
                                    val xs = validIndices.map { (it + 0.5f) * slotW }
                                    val hit = findNearestPointIndex(xs, offset.x)?.let { validIndices[it] }
                                    selectedSlot = hit
                                    onScrub(hit)
                                }
                            }
                            .pointerInput(dates, validIndices) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        selectedSlot = null
                                        onScrub(null)
                                    },
                                    onDragCancel = {
                                        selectedSlot = null
                                        onScrub(null)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        if (validIndices.isEmpty() || dates.isEmpty()) return@detectHorizontalDragGestures
                                        val slotW = size.width / dates.size
                                        val xs = validIndices.map { (it + 0.5f) * slotW }
                                        val hit = findNearestPointIndex(xs, change.position.x)?.let { validIndices[it] }
                                        selectedSlot = hit
                                        onScrub(hit)
                                    },
                                )
                            },
                    ) {
                        val topPad = 8.dp.toPx()
                        val bottomPad = 6.dp.toPx()
                        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        for (i in 0..4) {
                            val y = topPad + plotH * (i / 4f)
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        val count = dates.size.coerceAtLeast(1)
                        val slotW = size.width / count
                        val pillW = (slotW * 0.44f).coerceIn(4.dp.toPx(), 12.dp.toPx())
                        validIndices.forEach { i ->
                            val avg = avgValues[i] ?: return@forEach
                            val lo = minValues[i] ?: avg
                            val hi = maxValues[i] ?: avg
                            val cx = (i + 0.5f) * slotW
                            val topY = topPad + (1f - ((hi - minY) / spanY).coerceIn(0f, 1f)) * plotH
                            val botY = topPad + (1f - ((lo - minY) / spanY).coerceIn(0f, 1f)) * plotH
                            val avgY = topPad + (1f - ((avg - minY) / spanY).coerceIn(0f, 1f)) * plotH
                            val isSelected = selectedSlot == i
                            if (isSelected) {
                                drawLine(crosshairColor, Offset(cx, topPad), Offset(cx, topPad + plotH), strokeWidth = 1.2.dp.toPx())
                            }
                            drawRoundRect(
                                color = accentColor.copy(alpha = if (isSelected) 0.95f else 0.45f),
                                topLeft = Offset(cx - pillW / 2f, topY),
                                size = Size(pillW, (botY - topY).coerceAtLeast(pillW)),
                                cornerRadius = CornerRadius(pillW / 2f, pillW / 2f),
                            )
                            drawCircle(color = Color.White, radius = (pillW * 0.42f).coerceAtLeast(2.5.dp.toPx()), center = Offset(cx, avgY))
                            drawCircle(color = accentColor, radius = (pillW * 0.28f).coerceAtLeast(1.8.dp.toPx()), center = Offset(cx, avgY))
                        }
                    }
                    if (validIndices.isEmpty()) {
                        Text(
                            text = emptyMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = labelColor,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .width(38.dp)
                        .fillMaxHeight()
                        .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    for (i in 4 downTo 0) {
                        val v = minY + spanY * (i / 4f)
                        Text(yTickFormatter(v), style = MaterialTheme.typography.labelSmall, color = labelColor)
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 38.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val startLabel = dates.firstOrNull()?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: ""
            val midLabel = dates.getOrNull(dates.size / 2)?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: ""
            val endLabel = dates.lastOrNull()?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: ""
            Text(startLabel, style = MaterialTheme.typography.labelSmall, color = labelColor)
            Text(midLabel, style = MaterialTheme.typography.labelSmall, color = labelColor)
            Text(endLabel, style = MaterialTheme.typography.labelSmall, color = labelColor)
        }
    }
}

/**
 * 7-day bar chart with dashed goal line + bottom circular goal-progress date badges
 * (filled circle with checkmark when goal met, matching ActivityRingsDetailScreen).
 */
@Composable
fun ExpressiveGoalWeekBarChart(
    dates: List<LocalDate>,
    values: List<Double>,
    targetValue: Double,
    selectedDate: LocalDate,
    accentColor: Color,
    yTickFormatter: (Double) -> String = { v ->
        if (v >= 1000.0) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.0f", v)
    },
    onSelectDate: (LocalDate) -> Unit,
) {
    val maxVal = remember(values, targetValue) {
        val peak = maxOf(values.maxOrNull() ?: 0.0, targetValue, 1.0)
        peak * 1.20
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(dates) {
                            detectTapGestures { offset ->
                                if (dates.isEmpty()) return@detectTapGestures
                                val idx = ((offset.x / size.width) * dates.size).toInt().coerceIn(0, dates.lastIndex)
                                onSelectDate(dates[idx])
                            }
                        },
                ) {
                    val topPad = 6.dp.toPx()
                    val bottomPad = 4.dp.toPx()
                    val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val baseY = topPad + plotH

                    for (i in 0..3) {
                        val y = topPad + plotH * (i / 3f)
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }

                    if (targetValue > 0.0) {
                        val ty = topPad + (1f - (targetValue / maxVal).toFloat().coerceIn(0f, 1f)) * plotH
                        drawLine(
                            color = accentColor.copy(alpha = 0.55f),
                            start = Offset(0f, ty),
                            end = Offset(size.width, ty),
                            strokeWidth = 1.1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                        )
                    }

                    val count = dates.size.coerceAtLeast(1)
                    val slotW = size.width / count
                    val barW = (slotW * 0.34f).coerceIn(8.dp.toPx(), 16.dp.toPx())

                    dates.forEachIndexed { idx, d ->
                        val v = values.getOrElse(idx) { 0.0 }
                        if (v <= 0.0) return@forEachIndexed
                        val cx = (idx + 0.5f) * slotW
                        val h = ((v / maxVal).toFloat().coerceIn(0f, 1f) * plotH).coerceAtLeast(4.dp.toPx())
                        val isSel = d == selectedDate
                        drawRoundRect(
                            color = if (isSel) accentColor else accentColor.copy(alpha = 0.65f),
                            topLeft = Offset(cx - barW / 2f, (baseY - h).coerceAtLeast(topPad)),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2.5f, barW / 2.5f),
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .width(42.dp)
                        .fillMaxHeight()
                        .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    for (i in 3 downTo 0) {
                        Text(yTickFormatter(maxVal * i / 3.0), style = MaterialTheme.typography.labelSmall, color = labelColor)
                    }
                }
            }
        }

        // Bottom 7-day circular goal-progress badges
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 42.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            dates.forEachIndexed { idx, d ->
                val v = values.getOrElse(idx) { 0.0 }
                val ratio = if (targetValue > 0.0) (v / targetValue).toFloat().coerceIn(0f, 1f) else 0f
                val met = targetValue > 0.0 && v >= targetValue
                val isSel = d == selectedDate
                val weekday = when (d.dayOfWeek.value) {
                    1 -> "一"
                    2 -> "二"
                    3 -> "三"
                    4 -> "四"
                    5 -> "五"
                    6 -> "六"
                    else -> "日"
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable { onSelectDate(d) }
                        .padding(vertical = 2.dp),
                ) {
                    Text(
                        text = weekday,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSel) accentColor else labelColor,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                    )
                    Box(
                        modifier = Modifier.size(26.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val sw = 2.2.dp.toPx()
                            val inset = sw / 2f
                            val sz = Size(size.width - sw, size.height - sw)
                            if (met) {
                                drawCircle(color = accentColor)
                            } else {
                                drawArc(
                                    color = labelColor.copy(alpha = 0.22f),
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = sz,
                                    style = Stroke(width = sw),
                                )
                                if (ratio > 0f) {
                                    drawArc(
                                        color = accentColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f * ratio,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = sz,
                                        style = Stroke(width = sw, cap = StrokeCap.Round),
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (met) "✓" else "${d.dayOfMonth}",
                            fontSize = 10.sp,
                            fontWeight = if (isSel || met) FontWeight.Bold else FontWeight.Medium,
                            color = if (met) Color.White else if (isSel) accentColor else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
