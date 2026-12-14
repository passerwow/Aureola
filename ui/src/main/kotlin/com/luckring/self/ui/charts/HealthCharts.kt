package com.luckring.self.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.data.db.SleepDataTb
import com.luckring.self.data.db.SleepDayDataTb
import com.luckring.self.domain.ChartSeriesSplitter
import com.luckring.self.domain.SleepStageType
import com.luckring.self.domain.TimeValuePoint
import com.luckring.self.ui.theme.HealthPalette
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.point
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val CLOCK_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Quantizes daily X coordinates to exact integer minutes (`0..1439`) before gap splitting.
 * Vico's `getXDeltaGcd()` rejects X deltas with >4 decimal places (which `second / 60f` produces).
 */
internal fun quantizeDailySegments(points: List<TimeValuePoint>): List<List<TimeValuePoint>> =
    ChartSeriesSplitter.splitByGap(
        points.map { p ->
            TimeValuePoint(
                minuteOfDay = p.minuteOfDay.roundToInt().coerceIn(0, 1439).toFloat(),
                value = p.value,
            )
        },
    )

/**
 * Daily Vico line chart that splits contiguous valid readings into separate `series`
 * so missing time intervals render as true visual breaks (never bridged or filled with 0, Spec 08).
 */
@Composable
fun DailyGapLineChart(
    points: List<TimeValuePoint>,
    lineColor: Color,
    minY: Double,
    maxY: Double,
    emptyMessage: String,
    modifier: Modifier = Modifier,
) {
    val segments = remember(points) { quantizeDailySegments(points) }
    if (segments.isEmpty()) {
        Text(
            text = emptyMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }

    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(segments) {
        modelProducer.runTransaction {
            lineSeries {
                segments.forEach { seg ->
                    series(
                        x = seg.map { it.minuteOfDay.roundToInt() },
                        y = seg.map { it.value.toDouble() },
                    )
                }
            }
        }
    }

    val pointComponent = rememberShapeComponent(
        fill = fill(lineColor),
        shape = CorneredShape.Pill,
    )
    val lineStyle = LineCartesianLayer.rememberLine(
        fill = LineCartesianLayer.LineFill.single(fill(lineColor)),
        areaFill = LineCartesianLayer.AreaFill.single(fill(lineColor.copy(alpha = 0.14f))),
        pointProvider = LineCartesianLayer.PointProvider.single(
            LineCartesianLayer.point(component = pointComponent, size = 5.dp),
        ),
    )
    val rangeProvider = remember(minY, maxY) {
        CartesianLayerRangeProvider.fixed(minX = 0.0, maxX = 1440.0, minY = minY, maxY = maxY)
    }
    val xFormatter = remember {
        CartesianValueFormatter { _, value, _ ->
            val totalMin = value.roundToInt().coerceIn(0, 1440)
            String.format(Locale.US, "%02d:%02d", totalMin / 60, totalMin % 60)
        }
    }

    val xItemPlacer = remember {
        HorizontalAxis.ItemPlacer.aligned(spacing = { 4 })
    }

    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberLineCartesianLayer(
                lineProvider = LineCartesianLayer.LineProvider.series(listOf(lineStyle)),
                rangeProvider = rangeProvider,
            ),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(
                valueFormatter = xFormatter,
                itemPlacer = xItemPlacer,
            ),
            getXStep = { 60.0 },
        ),
        modelProducer = modelProducer,
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp),
    )
}

/**
 * Weekly (7-day) or Monthly (30-day) Vico column chart.
 * Days with `value < 0` (`DomainConstants.MISSING_VALUE`) are omitted from the X/Y series
 * so missing days render as true empty slots rather than zero bars.
 */
@Composable
fun PeriodBarChart(
    labels: List<String>,
    values: List<Int>,
    barColor: Color,
    emptyMessage: String,
    modifier: Modifier = Modifier,
) {
    val validPairs = remember(values) {
        values.mapIndexedNotNull { index, v -> if (v >= 0) index to v else null }
    }
    if (validPairs.isEmpty()) {
        Text(
            text = emptyMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }

    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(validPairs) {
        modelProducer.runTransaction {
            columnSeries {
                series(
                    x = validPairs.map { it.first },
                    y = validPairs.map { it.second },
                )
            }
        }
    }

    val barThickness = if (labels.size > 14) 6.dp else 14.dp
    val columnComponent = rememberLineComponent(
        fill = fill(barColor),
        thickness = barThickness,
        shape = CorneredShape.rounded(topLeftPercent = 30, topRightPercent = 30),
    )
    val maxX = (labels.size - 1).coerceAtLeast(1).toDouble()
    val maxY = (validPairs.maxOf { it.second } * 1.15).coerceAtLeast(10.0)
    val rangeProvider = remember(maxX, maxY) {
        CartesianLayerRangeProvider.fixed(minX = 0.0, maxX = maxX, minY = 0.0, maxY = maxY)
    }
    val xFormatter = remember(labels) {
        CartesianValueFormatter { _, value, _ ->
            val idx = value.roundToInt()
            labels.getOrNull(idx) ?: ""
        }
    }

    val barItemPlacer = remember(labels.size) {
        val step = if (labels.size > 14) 5 else 1
        HorizontalAxis.ItemPlacer.aligned(spacing = { step })
    }

    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(
                columnProvider = ColumnCartesianLayer.ColumnProvider.series(columnComponent),
                rangeProvider = rangeProvider,
            ),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(
                valueFormatter = xFormatter,
                itemPlacer = barItemPlacer,
            ),
            getXStep = { 1.0 },
        ),
        modelProducer = modelProducer,
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp),
    )
}

/**
 * Horizontal color-coded sleep stage timeline bar (`DEEP`, `LIGHT`, `REM`, `WAKEUP`, `MOVEMENT`)
 * with bed/wake clock labels and stage legend.
 */
@OptIn(ExperimentalLayoutApi::class)
private val XiaomiDeepColor = Color(0xFF2638D9)
private val XiaomiLightColor = Color(0xFF3B82F6)
private val XiaomiRemColor = Color(0xFF5CC8FF)
private val XiaomiAwakeColor = Color(0xFFF59E0B)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepStageTimelineBar(
    segments: List<SleepDataTb>,
    startTimeSec: Long,
    endTimeSec: Long,
    modifier: Modifier = Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    val sortedSegments = remember(segments) { segments.sortedBy { it.startTime } }
    val spanSec = (endTimeSec - startTimeSec).coerceAtLeast(60L)
    val hasRem = remember(sortedSegments) { sortedSegments.any { it.sleepType == SleepStageType.MOVEMENT.code } }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
    val cursorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)

    var scrubFrac by remember(startTimeSec, endTimeSec) { mutableStateOf<Float?>(null) }
    val activeSeg = remember(scrubFrac, sortedSegments, startTimeSec, spanSec) {
        val frac = scrubFrac ?: return@remember null
        val targetSec = startTimeSec + (frac * spanSec).toLong()
        sortedSegments.firstOrNull { targetSec in it.startTime..it.endTime }
            ?: sortedSegments.minByOrNull { kotlin.math.abs((it.startTime + it.endTime) / 2L - targetSec) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Legend row (or live scrub readout when finger drags across hypnogram)
        if (activeSeg != null) {
            val segStart = Instant.ofEpochSecond(activeSeg.startTime).atZone(zone).format(CLOCK_FORMATTER)
            val segEnd = Instant.ofEpochSecond(activeSeg.endTime).atZone(zone).format(CLOCK_FORMATTER)
            val mins = ((activeSeg.endTime - activeSeg.startTime) / 60L).coerceAtLeast(1L)
            Surface(
                shape = RoundedCornerShape(50),
                color = sleepHypnoColor(activeSeg.sleepType).copy(alpha = 0.18f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(sleepHypnoColor(activeSeg.sleepType)),
                    )
                    Text(
                        text = "$segStart-$segEnd · ${sleepStageLabel(activeSeg.sleepType)} ${mins}分钟",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StageLegendDot(color = XiaomiDeepColor, label = "深睡")
                StageLegendDot(color = XiaomiLightColor, label = "浅睡")
                if (hasRem) {
                    StageLegendDot(color = XiaomiRemColor, label = "快速眼动")
                }
                StageLegendDot(color = XiaomiAwakeColor, label = "清醒")
            }
        }

        // Xiaomi Health-style 3-tier stepped hypnogram with vertical transition ribbons
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .pointerInput(startTimeSec, endTimeSec) {
                    detectTapGestures { offset ->
                        val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        scrubFrac = if (scrubFrac != null && kotlin.math.abs(scrubFrac!! - f) < 0.04f) null else f
                    }
                }
                .pointerInput(startTimeSec, endTimeSec) {
                    detectHorizontalDragGestures(
                        onDragEnd = { },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            scrubFrac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                    )
                },
        ) {
            val w = size.width
            val h = size.height
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)

            // Outer frame + 3 horizontal dashed reference lines separating 4 tiers (Awake / REM / Light / Deep)
            drawRect(
                color = gridColor,
                style = Stroke(width = 0.8.dp.toPx(), pathEffect = dashEffect),
            )
            listOf(0.26f, 0.50f, 0.74f).forEach { frac ->
                val y = h * frac
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 0.8.dp.toPx(),
                    pathEffect = dashEffect,
                )
            }

            fun tierBounds(stageCode: Int): Pair<Float, Float> = when (stageCode) {
                SleepStageType.WAKEUP.code -> h * 0.06f to h * 0.23f
                SleepStageType.MOVEMENT.code -> h * 0.29f to h * 0.47f
                SleepStageType.LIGHT.code -> h * 0.53f to h * 0.71f
                SleepStageType.DEEP.code -> h * 0.77f to h * 0.94f
                else -> h * 0.53f to h * 0.71f
            }

            val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            val connW = 2.4.dp.toPx()
            val minSegW = 3.dp.toPx()

            // First pass: vertical gradient connectors between adjacent segments on different tiers
            for (i in 0 until sortedSegments.size - 1) {
                val cur = sortedSegments[i]
                val next = sortedSegments[i + 1]
                val (curTop, curBot) = tierBounds(cur.sleepType)
                val (nextTop, nextBot) = tierBounds(next.sleepType)
                if (curTop != nextTop) {
                    val seamFrac = ((cur.endTime - startTimeSec).toFloat() / spanSec.toFloat()).coerceIn(0f, 1f)
                    val seamX = seamFrac * w
                    val yTop = minOf(curTop, nextTop) + 2.dp.toPx()
                    val yBot = maxOf(curBot, nextBot) - 2.dp.toPx()
                    val topColor = if (curTop < nextTop) sleepHypnoColor(cur.sleepType) else sleepHypnoColor(next.sleepType)
                    val botColor = if (curTop < nextTop) sleepHypnoColor(next.sleepType) else sleepHypnoColor(cur.sleepType)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(topColor, botColor),
                            startY = yTop,
                            endY = yBot,
                        ),
                        topLeft = Offset((seamX - connW / 2f).coerceIn(0f, (w - connW).coerceAtLeast(0f)), yTop),
                        size = Size(connW, (yBot - yTop).coerceAtLeast(1f)),
                    )
                }
            }

            // Second pass: crisp rounded stage blocks
            for (seg in sortedSegments) {
                val leftFrac = ((seg.startTime - startTimeSec).toFloat() / spanSec.toFloat()).coerceIn(0f, 1f)
                val rightFrac = ((seg.endTime - startTimeSec).toFloat() / spanSec.toFloat()).coerceIn(leftFrac, 1f)
                val leftX = leftFrac * w
                val segW = ((rightFrac - leftFrac) * w).coerceAtLeast(minSegW)
                val (topY, botY) = tierBounds(seg.sleepType)
                drawRoundRect(
                    color = sleepHypnoColor(seg.sleepType),
                    topLeft = Offset(leftX, topY),
                    size = Size(segW.coerceAtMost(w - leftX), botY - topY),
                    cornerRadius = corner,
                )
            }

            // Optional vertical scrub cursor
            scrubFrac?.let { frac ->
                val cx = frac * w
                drawLine(
                    color = cursorColor,
                    start = Offset(cx, 0f),
                    end = Offset(cx, h),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f),
                )
            }
        }

        // Two-line Xiaomi-style bedtime / wake-up footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val bedText = Instant.ofEpochSecond(startTimeSec).atZone(zone).format(CLOCK_FORMATTER)
            val wakeText = Instant.ofEpochSecond(endTimeSec).atZone(zone).format(CLOCK_FORMATTER)
            Column(horizontalAlignment = Alignment.Start) {
                Text(bedText, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("入睡", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(wakeText, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("醒来", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
            }
        }
    }
}

private fun sleepHypnoColor(stageCode: Int): Color = when (stageCode) {
    SleepStageType.DEEP.code -> XiaomiDeepColor
    SleepStageType.LIGHT.code -> XiaomiLightColor
    SleepStageType.WAKEUP.code -> XiaomiAwakeColor
    SleepStageType.MOVEMENT.code -> XiaomiRemColor
    else -> XiaomiLightColor
}

private fun sleepStageLabel(stageCode: Int): String = when (stageCode) {
    SleepStageType.DEEP.code -> "深睡"
    SleepStageType.LIGHT.code -> "浅睡"
    SleepStageType.WAKEUP.code -> "清醒"
    SleepStageType.MOVEMENT.code -> "快速眼动"
    else -> "浅睡"
}

/**
 * Stacked Deep / Light / REM sleep duration chart for 7-day or 30-day views.
 * Missing nights render as empty slots (never zero bars).
 */
@Composable
fun SleepStackedPeriodChart(
    dates: List<LocalDate>,
    sleepsByDate: Map<LocalDate, SleepDayDataTb>,
    emptyMessage: String,
    modifier: Modifier = Modifier,
) {
    val maxMinutes = remember(dates, sleepsByDate) {
        dates.mapNotNull { sleepsByDate[it]?.totalDuration }.maxOrNull()?.coerceAtLeast(360) ?: 0
    }
    if (maxMinutes == 0) {
        Text(
            text = emptyMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }

    val baselineColor = MaterialTheme.colorScheme.outlineVariant
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
        ) {
            val count = dates.size.coerceAtLeast(1)
            val slotW = size.width / count
            val barW = (slotW * 0.58f).coerceIn(4f, 28f)
            val maxH = size.height - 8f

            drawLine(
                color = baselineColor,
                start = Offset(0f, size.height - 1f),
                end = Offset(size.width, size.height - 1f),
                strokeWidth = 1.5f,
            )

            dates.forEachIndexed { idx, date ->
                val day = sleepsByDate[date] ?: return@forEachIndexed
                val x = idx * slotW + (slotW - barW) / 2f
                var bottomY = size.height - 2f

                fun drawStageBar(minutes: Int, color: Color) {
                    if (minutes <= 0) return
                    val h = (minutes.toFloat() / maxMinutes.toFloat()) * maxH
                    drawRect(
                        color = color,
                        topLeft = Offset(x, (bottomY - h).coerceAtLeast(0f)),
                        size = Size(barW, h),
                    )
                    bottomY -= h
                }

                drawStageBar(day.deepDuration, HealthPalette.SleepDeep)
                drawStageBar(day.lightDuration, HealthPalette.SleepLight)
                drawStageBar(day.remDuration, HealthPalette.SleepRem)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = dates.firstOrNull()?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: "",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "峰值 ${String.format(Locale.US, "%.1f", maxMinutes / 60.0)} 小时",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = dates.lastOrNull()?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: "",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun sleepStageColor(stageCode: Int): Color = when (stageCode) {
    SleepStageType.DEEP.code -> HealthPalette.SleepDeep
    SleepStageType.LIGHT.code -> HealthPalette.SleepLight
    SleepStageType.WAKEUP.code -> HealthPalette.SleepAwake
    SleepStageType.MOVEMENT.code -> HealthPalette.SleepRem
    else -> HealthPalette.SleepLight
}

@Composable
private fun StageLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
