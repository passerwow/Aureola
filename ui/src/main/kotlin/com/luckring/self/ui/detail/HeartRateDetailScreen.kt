package com.luckring.self.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.HeartDayDetailData
import com.luckring.self.domain.ChartSeriesSplitter
import com.luckring.self.domain.DailyHeartRecord
import com.luckring.self.domain.HealthValidator
import com.luckring.self.domain.HeartRateSample
import com.luckring.self.domain.HeartRateZone
import com.luckring.self.domain.HeartZoneSlice
import com.luckring.self.domain.PeriodAggregator
import com.luckring.self.domain.TimeValuePoint
import com.luckring.self.domain.UnitFormatter
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.components.ExpressiveDetailTopBar
import com.luckring.self.ui.components.ExpressiveOverviewCard
import com.luckring.self.ui.components.ExpressivePeriodSegmentedRow
import com.luckring.self.ui.components.MetricGlyph
import com.luckring.self.ui.components.OverviewMetric
import com.luckring.self.ui.components.TonalMetricBadge
import com.luckring.self.ui.components.drawMetricGlyph
import com.luckring.self.ui.theme.HealthPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

private enum class HeartChartMode { LINE, BAR }

private data class HeartScrubReadout(
    val primaryText: String,
    val unit: String,
    val subtitle: String,
)

private data class HourlyHeartBucket(
    val hour: Int,
    val minBpm: Int,
    val maxBpm: Int,
    val avgBpm: Int,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeartRateDetailScreen(
    connectionState: BleConnectionState,
    liveHeartBpm: Int?,
    measurementStatus: String,
    snapshot: DashboardSnapshot,
    onBack: () -> Unit,
    onStartHeart: () -> Unit,
    onStopHeart: () -> Unit,
    onLoadDayDetail: suspend (LocalDate) -> HeartDayDetailData,
) {
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val connected = connectionState == BleConnectionState.CONNECTED
    val userAge = UnitFormatter.calculateAgeYears(snapshot.userProfile.birthYear, todayDate.year)

    var period by remember { mutableStateOf(DetailPeriod.DAY) }
    var selectedDate by remember { mutableStateOf(todayDate) }
    var chartMode by remember { mutableStateOf(HeartChartMode.LINE) }
    var scrubReadout by remember { mutableStateOf<HeartScrubReadout?>(null) }

    var loadedDetail by remember { mutableStateOf<HeartDayDetailData?>(null) }
    LaunchedEffect(selectedDate, snapshot.todayHeartSamples.size, snapshot.todayHeart?.count) {
        scrubReadout = null
        loadedDetail = if (selectedDate == todayDate) {
            val todaySec = PeriodAggregator.localDayStart(todayDate, zone).epochSecond
            HeartDayDetailData(
                date = todayDate,
                samples = snapshot.todayHeartSamples,
                summary = snapshot.todayHeart,
                sleepSummary = snapshot.recentSleeps.lastOrNull { it.date == todaySec },
            )
        } else {
            onLoadDayDetail(selectedDate)
        }
    }

    val daySamples = loadedDetail?.samples.orEmpty()
    val daySummary = loadedDetail?.summary
    val daySleep = loadedDetail?.sleepSummary

    val dayPoints = remember(daySamples) {
        daySamples.map { row ->
            val lt = Instant.ofEpochSecond(row.time).atZone(zone).toLocalTime()
            TimeValuePoint(
                minuteOfDay = (lt.hour * 60 + lt.minute).toFloat(),
                value = row.heart.toFloat(),
            )
        }
    }
    val hourlyBuckets = remember(daySamples) {
        daySamples
            .groupBy { Instant.ofEpochSecond(it.time).atZone(zone).hour }
            .entries
            .sortedBy { it.key }
            .map { (hour, rows) ->
                HourlyHeartBucket(
                    hour = hour,
                    minBpm = rows.minOf { it.heart },
                    maxBpm = rows.maxOf { it.heart },
                    avgBpm = rows.map { it.heart }.average().roundToInt(),
                )
            }
    }

    val periodDays = period.days.coerceAtLeast(7)
    val periodHeart = remember(snapshot.recentHearts, selectedDate, periodDays) {
        val records = snapshot.recentHearts.map { row ->
            DailyHeartRecord(
                date = Instant.ofEpochSecond(row.date).atZone(zone).toLocalDate(),
                avgBpm = row.avgHeart,
                minBpm = row.minHeart,
                maxBpm = row.maxHeart,
                restingBpm = row.restingHeart,
            )
        }
        PeriodAggregator.aggregateHeartRate(records, endDate = selectedDate, days = periodDays)
    }

    val sleepAvgHr = remember(daySamples, daySleep) {
        val s = daySleep ?: return@remember null
        HealthValidator.sleepAverageHeartRate(
            samples = daySamples.map { HeartRateSample(Instant.ofEpochSecond(it.time), it.heart) },
            sleepStart = Instant.ofEpochSecond(s.startTime),
            sleepEnd = Instant.ofEpochSecond(s.endTime),
        )
    }

    val zoneSlices = remember(daySamples, userAge) {
        HealthValidator.summarizeHeartZones(daySamples.map { it.heart }, ageYears = userAge)
    }

    val isMeasuring = liveHeartBpm != null || measurementStatus.contains("心率")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ExpressiveDetailTopBar(
            title = "心率",
            selectedDate = selectedDate,
            todayDate = todayDate,
            onBack = onBack,
            onSelectDate = {
                selectedDate = it
                scrubReadout = null
            },
            trailingAction = {
                FilledTonalButton(
                    onClick = if (isMeasuring && liveHeartBpm != null) onStopHeart else onStartHeart,
                    enabled = connected,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Text(
                        text = if (isMeasuring && liveHeartBpm != null) "停止" else "测心率",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ExpressivePeriodSegmentedRow(
                    selected = period,
                    onSelect = {
                        period = it
                        scrubReadout = null
                    },
                )
            }

            if (liveHeartBpm != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = HealthPalette.Heart.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "实时心率：$liveHeartBpm 次/分",
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = HealthPalette.Heart,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = measurementStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Readout header + Line/Bar segmented toggle + Interactive Chart Card
            item {
                val defaultValue = when (period) {
                    DetailPeriod.DAY -> daySummary?.avgHeart?.toString()
                        ?: daySamples.takeIf { it.isNotEmpty() }?.map { it.heart }?.average()?.roundToInt()?.toString()
                        ?: "--"
                    DetailPeriod.WEEK, DetailPeriod.MONTH -> periodHeart.overallAvgBpm?.toString() ?: "--"
                }
                val defaultSubtitle = when (period) {
                    DetailPeriod.DAY -> "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日"
                    DetailPeriod.WEEK -> "近7日平均心率"
                    DetailPeriod.MONTH -> "近30日平均心率"
                }

                ExpressiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 28.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val activeScrub = scrubReadout
                            if (activeScrub != null) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                text = activeScrub.primaryText,
                                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = activeScrub.unit,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(bottom = 3.dp),
                                            )
                                        }
                                        Text(
                                            text = activeScrub.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                Column {
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            text = defaultValue,
                                            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "次/分",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 6.dp),
                                        )
                                    }
                                    Text(
                                        text = defaultSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (period == DetailPeriod.DAY) {
                                SingleChoiceSegmentedButtonRow {
                                    HeartChartMode.entries.forEachIndexed { idx, mode ->
                                        val selected = chartMode == mode
                                        val glyph = if (mode == HeartChartMode.LINE) MetricGlyph.LINE_CHART else MetricGlyph.BAR_CHART
                                        SegmentedButton(
                                            selected = selected,
                                            onClick = {
                                                chartMode = mode
                                                scrubReadout = null
                                            },
                                            shape = SegmentedButtonDefaults.itemShape(idx, HeartChartMode.entries.size),
                                            icon = {},
                                            label = {
                                                val iconColor = if (selected) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                                Canvas(modifier = Modifier.size(18.dp)) {
                                                    drawMetricGlyph(glyph, iconColor)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        when {
                            period == DetailPeriod.DAY && chartMode == HeartChartMode.LINE -> {
                                ExpressiveDailyHeartLineChart(
                                    points = dayPoints,
                                    onScrub = { pt ->
                                        scrubReadout = pt?.let {
                                            val totalMin = it.minuteOfDay.roundToInt().coerceIn(0, 1439)
                                            HeartScrubReadout(
                                                primaryText = "${it.value.roundToInt()}",
                                                unit = "次/分",
                                                subtitle = String.format(Locale.US, "%02d:%02d", totalMin / 60, totalMin % 60),
                                            )
                                        }
                                    },
                                )
                            }
                            period == DetailPeriod.DAY && chartMode == HeartChartMode.BAR -> {
                                ExpressiveHourlyHeartBarChart(
                                    buckets = hourlyBuckets,
                                    onScrub = { bucket ->
                                        scrubReadout = bucket?.let {
                                            val range = if (it.minBpm == it.maxBpm) "${it.avgBpm}" else "${it.minBpm}-${it.maxBpm}"
                                            HeartScrubReadout(
                                                primaryText = range,
                                                unit = "次/分",
                                                subtitle = String.format(Locale.US, "%02d:00-%02d:59", it.hour, it.hour),
                                            )
                                        }
                                    },
                                )
                            }
                            else -> {
                                ExpressivePeriodHeartRangeChart(
                                    dates = periodHeart.dates,
                                    minSeries = periodHeart.minSeries,
                                    maxSeries = periodHeart.maxSeries,
                                    avgSeries = periodHeart.avgSeries,
                                    onScrub = { date, minBpm, maxBpm, avgBpm ->
                                        scrubReadout = if (date != null && avgBpm >= 0) {
                                            HeartScrubReadout(
                                                primaryText = if (minBpm == maxBpm) "$avgBpm" else "$minBpm-$maxBpm",
                                                unit = "次/分",
                                                subtitle = "${date.monthValue}月${date.dayOfMonth}日 · 均值 $avgBpm",
                                            )
                                        } else {
                                            null
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Overview 2x2 Card
            item {
                val overviewTitle = when (period) {
                    DetailPeriod.DAY -> if (selectedDate == todayDate) "今日概览" else "当日概览"
                    DetailPeriod.WEEK -> "近7日概览"
                    DetailPeriod.MONTH -> "近30日概览"
                }
                val metrics = if (period == DetailPeriod.DAY) {
                    val rangeText = daySummary?.let { "${it.minHeart}-${it.maxHeart}" } ?: "--"
                    val avgText = daySummary?.avgHeart?.toString() ?: "--"
                    val restText = daySummary?.restingHeart?.toString() ?: "--"
                    val sleepText = sleepAvgHr?.toString() ?: "--"
                    listOf(
                        OverviewMetric(rangeText, "次/分", "心率范围"),
                        OverviewMetric(avgText, "次/分", "平均心率"),
                        OverviewMetric(restText, "次/分", "静息心率"),
                        OverviewMetric(sleepText, "次/分", "睡眠平均心率"),
                    )
                } else {
                    val rangeText = if (periodHeart.overallMinBpm != null && periodHeart.overallMaxBpm != null) {
                        "${periodHeart.overallMinBpm}-${periodHeart.overallMaxBpm}"
                    } else {
                        "--"
                    }
                    val validDays = periodHeart.avgSeries.count { it >= 0 }
                    listOf(
                        OverviewMetric(rangeText, "次/分", "心率范围"),
                        OverviewMetric(periodHeart.overallAvgBpm?.toString() ?: "--", "次/分", "平均心率"),
                        OverviewMetric("$validDays", "天", "有效记录天数"),
                        OverviewMetric("${snapshot.cardioLoad.pai7Day}", "PAI", "7日心肺负荷"),
                    )
                }
                ExpressiveOverviewCard(
                    accentColor = HealthPalette.Heart,
                    glyph = MetricGlyph.EYE,
                    title = overviewTitle,
                    items = metrics,
                )
            }

            // Heart Rate Zones Card
            item {
                HeartZonesCard(
                    slices = zoneSlices,
                    ageYears = userAge,
                )
            }
        }
    }
}

@Composable
private fun ExpressiveDailyHeartLineChart(
    points: List<TimeValuePoint>,
    onScrub: (TimeValuePoint?) -> Unit,
) {
    val segments = remember(points) { ChartSeriesSplitter.splitByGap(points) }
    val allPoints = remember(segments) { segments.flatten() }
    val yMax = remember(allPoints) {
        val peak = allPoints.maxOfOrNull { it.value.roundToInt() } ?: 120
        niceYAxisCeiling(maxValue = peak + 10, minCeiling = 140, step = 20)
    }
    var selectedIdx by remember(allPoints) { mutableStateOf<Int?>(null) }

    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val lineColor = HealthPalette.Heart
    val crosshairColor = HealthPalette.Crosshair

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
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

                        // Horizontal gridlines (5 steps)
                        for (i in 0..5) {
                            val y = topPad + plotH * (i / 5f)
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        // Vertical time gridlines (00, 06, 12, 18, 24)
                        for (i in 0..4) {
                            val x = size.width * (i / 4f)
                            drawLine(gridColor.copy(alpha = 0.35f), Offset(x, topPad), Offset(x, topPad + plotH), strokeWidth = 1.dp.toPx())
                        }

                        fun toPoint(p: TimeValuePoint): Offset {
                            val x = (p.minuteOfDay / 1440f).coerceIn(0f, 1f) * size.width
                            val y = topPad + (1f - (p.value / yMax.toFloat()).coerceIn(0f, 1f)) * plotH
                            return Offset(x, y)
                        }

                        val baseLineY = topPad + plotH
                        segments.forEach { seg ->
                            if (seg.size == 1) {
                                drawCircle(color = lineColor, radius = 3.2.dp.toPx(), center = toPoint(seg.first()))
                            } else {
                                val linePath = Path()
                                val areaPath = Path()
                                seg.forEachIndexed { idx, pt ->
                                    val o = toPoint(pt)
                                    if (idx == 0) {
                                        linePath.moveTo(o.x, o.y)
                                        areaPath.moveTo(o.x, baseLineY)
                                        areaPath.lineTo(o.x, o.y)
                                    } else {
                                        linePath.lineTo(o.x, o.y)
                                        areaPath.lineTo(o.x, o.y)
                                    }
                                    if (idx == seg.lastIndex) {
                                        areaPath.lineTo(o.x, baseLineY)
                                        areaPath.close()
                                    }
                                }
                                drawPath(
                                    path = areaPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(lineColor.copy(alpha = 0.24f), lineColor.copy(alpha = 0.0f)),
                                        startY = topPad,
                                        endY = baseLineY,
                                    ),
                                )
                                drawPath(
                                    path = linePath,
                                    color = lineColor,
                                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                            }
                        }

                        // Interactive crosshair on scrubbed point
                        selectedIdx?.let { idx ->
                            val pt = allPoints.getOrNull(idx) ?: return@let
                            val o = toPoint(pt)
                            drawLine(crosshairColor, Offset(o.x, topPad), Offset(o.x, baseLineY), strokeWidth = 1.2.dp.toPx())
                            drawLine(crosshairColor, Offset(0f, o.y), Offset(size.width, o.y), strokeWidth = 1.2.dp.toPx())
                            drawCircle(color = Color.White, radius = 5.dp.toPx(), center = o)
                            drawCircle(color = lineColor, radius = 3.2.dp.toPx(), center = o)
                        }
                    }

                    if (allPoints.isEmpty()) {
                        Text(
                            text = "当日暂无心率数据",
                            style = MaterialTheme.typography.bodySmall,
                            color = labelColor,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }

                // Right-aligned Y-axis labels
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .fillMaxHeight()
                        .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    for (i in 5 downTo 0) {
                        val tick = (yMax * i / 5)
                        Text(
                            text = "$tick",
                            fontSize = 10.sp,
                            color = labelColor,
                        )
                    }
                }
            }
        }

        // Bottom X-axis labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 34.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }
    }
}

@Composable
private fun ExpressiveHourlyHeartBarChart(
    buckets: List<HourlyHeartBucket>,
    onScrub: (HourlyHeartBucket?) -> Unit,
) {
    val yMax = remember(buckets) {
        val peak = buckets.maxOfOrNull { it.maxBpm } ?: 120
        niceYAxisCeiling(maxValue = peak + 10, minCeiling = 140, step = 20)
    }
    var selectedHour by remember(buckets) { mutableStateOf<Int?>(null) }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val barColor = HealthPalette.Heart
    val crosshairColor = HealthPalette.Crosshair

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(buckets) {
                                detectTapGestures { offset ->
                                    if (buckets.isEmpty()) return@detectTapGestures
                                    val xs = buckets.map { ((it.hour + 0.5f) / 24f) * size.width }
                                    val idx = findNearestPointIndex(xs, offset.x)
                                    val hit = idx?.let { buckets[it] }
                                    selectedHour = hit?.hour
                                    onScrub(hit)
                                }
                            }
                            .pointerInput(buckets) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        selectedHour = null
                                        onScrub(null)
                                    },
                                    onDragCancel = {
                                        selectedHour = null
                                        onScrub(null)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        if (buckets.isEmpty()) return@detectHorizontalDragGestures
                                        val xs = buckets.map { ((it.hour + 0.5f) / 24f) * size.width }
                                        val idx = findNearestPointIndex(xs, change.position.x)
                                        val hit = idx?.let { buckets[it] }
                                        selectedHour = hit?.hour
                                        onScrub(hit)
                                    },
                                )
                            },
                    ) {
                        val topPad = 8.dp.toPx()
                        val bottomPad = 6.dp.toPx()
                        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        for (i in 0..5) {
                            val y = topPad + plotH * (i / 5f)
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        val slotW = size.width / 24f
                        val pillW = (slotW * 0.55f).coerceIn(4.dp.toPx(), 10.dp.toPx())
                        buckets.forEach { b ->
                            val cx = (b.hour + 0.5f) * slotW
                            val topY = topPad + (1f - (b.maxBpm / yMax.toFloat()).coerceIn(0f, 1f)) * plotH
                            val botY = topPad + (1f - (b.minBpm / yMax.toFloat()).coerceIn(0f, 1f)) * plotH
                            val isSelected = selectedHour == b.hour
                            if (isSelected) {
                                drawLine(crosshairColor, Offset(cx, topPad), Offset(cx, topPad + plotH), strokeWidth = 1.2.dp.toPx())
                            }
                            val h = (botY - topY).coerceAtLeast(pillW)
                            drawRoundRect(
                                color = if (isSelected) barColor else barColor.copy(alpha = 0.85f),
                                topLeft = Offset(cx - pillW / 2f, (topY - (if (botY - topY < pillW) pillW / 2f else 0f)).coerceAtLeast(topPad)),
                                size = Size(pillW, h),
                                cornerRadius = CornerRadius(pillW / 2f, pillW / 2f),
                            )
                        }
                    }
                    if (buckets.isEmpty()) {
                        Text(
                            text = "当日暂无心率数据",
                            style = MaterialTheme.typography.bodySmall,
                            color = labelColor,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .fillMaxHeight()
                        .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    for (i in 5 downTo 0) {
                        Text("${yMax * i / 5}", style = MaterialTheme.typography.labelSmall, color = labelColor)
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 34.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }
    }
}

@Composable
private fun ExpressivePeriodHeartRangeChart(
    dates: List<LocalDate>,
    minSeries: List<Int>,
    maxSeries: List<Int>,
    avgSeries: List<Int>,
    onScrub: (LocalDate?, Int, Int, Int) -> Unit,
) {
    val validIndices = remember(avgSeries) {
        avgSeries.indices.filter { avgSeries[it] >= 0 }
    }
    val yMax = remember(maxSeries) {
        val peak = maxSeries.filter { it >= 0 }.maxOrNull() ?: 120
        niceYAxisCeiling(maxValue = peak + 10, minCeiling = 140, step = 20)
    }
    var selectedSlot by remember(dates) { mutableStateOf<Int?>(null) }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val barColor = HealthPalette.Heart
    val crosshairColor = HealthPalette.Crosshair

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp),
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
                                    val hitIdx = findNearestPointIndex(xs, offset.x)?.let { validIndices[it] }
                                    selectedSlot = hitIdx
                                    if (hitIdx != null) {
                                        onScrub(dates[hitIdx], minSeries[hitIdx], maxSeries[hitIdx], avgSeries[hitIdx])
                                    } else {
                                        onScrub(null, -1, -1, -1)
                                    }
                                }
                            }
                            .pointerInput(dates, validIndices) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        selectedSlot = null
                                        onScrub(null, -1, -1, -1)
                                    },
                                    onDragCancel = {
                                        selectedSlot = null
                                        onScrub(null, -1, -1, -1)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        if (validIndices.isEmpty() || dates.isEmpty()) return@detectHorizontalDragGestures
                                        val slotW = size.width / dates.size
                                        val xs = validIndices.map { (it + 0.5f) * slotW }
                                        val hitIdx = findNearestPointIndex(xs, change.position.x)?.let { validIndices[it] }
                                        selectedSlot = hitIdx
                                        if (hitIdx != null) {
                                            onScrub(dates[hitIdx], minSeries[hitIdx], maxSeries[hitIdx], avgSeries[hitIdx])
                                        }
                                    },
                                )
                            },
                    ) {
                        val topPad = 8.dp.toPx()
                        val bottomPad = 6.dp.toPx()
                        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        for (i in 0..5) {
                            val y = topPad + plotH * (i / 5f)
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        val count = dates.size.coerceAtLeast(1)
                        val slotW = size.width / count
                        val pillW = (slotW * 0.45f).coerceIn(4.dp.toPx(), 12.dp.toPx())
                        validIndices.forEach { i ->
                            val cx = (i + 0.5f) * slotW
                            val topY = topPad + (1f - (maxSeries[i] / yMax.toFloat()).coerceIn(0f, 1f)) * plotH
                            val botY = topPad + (1f - (minSeries[i] / yMax.toFloat()).coerceIn(0f, 1f)) * plotH
                            val avgY = topPad + (1f - (avgSeries[i] / yMax.toFloat()).coerceIn(0f, 1f)) * plotH
                            val isSelected = selectedSlot == i
                            if (isSelected) {
                                drawLine(crosshairColor, Offset(cx, topPad), Offset(cx, topPad + plotH), strokeWidth = 1.2.dp.toPx())
                            }
                            drawRoundRect(
                                color = barColor.copy(alpha = if (isSelected) 0.95f else 0.45f),
                                topLeft = Offset(cx - pillW / 2f, topY),
                                size = Size(pillW, (botY - topY).coerceAtLeast(pillW)),
                                cornerRadius = CornerRadius(pillW / 2f, pillW / 2f),
                            )
                            drawCircle(color = Color.White, radius = (pillW * 0.42f).coerceAtLeast(2.5.dp.toPx()), center = Offset(cx, avgY))
                            drawCircle(color = barColor, radius = (pillW * 0.28f).coerceAtLeast(1.8.dp.toPx()), center = Offset(cx, avgY))
                        }
                    }
                    if (validIndices.isEmpty()) {
                        Text(
                            text = "该周期暂无心率汇总",
                            style = MaterialTheme.typography.bodySmall,
                            color = labelColor,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .fillMaxHeight()
                        .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    for (i in 5 downTo 0) {
                        Text("${yMax * i / 5}", style = MaterialTheme.typography.labelSmall, color = labelColor)
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 34.dp),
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

@Composable
private fun HeartZonesCard(
    slices: List<HeartZoneSlice>,
    ageYears: Int,
) {
    val hrMax = 220 - ageYears
    ExpressiveCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonalMetricBadge(color = HealthPalette.Heart, glyph = MetricGlyph.PIE, size = 30.dp)
                Spacer(Modifier.width(10.dp))
                Text("心率区间", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            if (slices.isEmpty()) {
                Text(
                    text = "当日暂无心率样本，同步或测量后将自动分布到各心率区间（按最大心率 $hrMax 次/分估算）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                // Stacked horizontal rounded bar
                val nonZero = slices.filter { it.sampleCount > 0 }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    nonZero.forEach { slice ->
                        Box(
                            modifier = Modifier
                                .weight(slice.ratio.toFloat().coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .background(zoneColor(slice.zone)),
                        )
                    }
                }

                // Zone breakdown rows
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slices.forEach { slice ->
                        val pct = (slice.ratio * 100.0).roundToInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(zoneColor(slice.zone)),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${zoneLabel(slice.zone)} (${zoneRangeLabel(slice.zone, hrMax)})",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Text(
                                text = "${slice.sampleCount} 次 · $pct%",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (slice.sampleCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun zoneColor(zone: HeartRateZone): Color = when (zone) {
    HeartRateZone.BELOW_WARMUP -> HealthPalette.ZoneRest
    HeartRateZone.WARMUP -> HealthPalette.ZoneWarmup
    HeartRateZone.FAT_BURN -> HealthPalette.ZoneFatBurn
    HeartRateZone.AEROBIC -> HealthPalette.ZoneAerobic
    HeartRateZone.ANAEROBIC -> HealthPalette.ZoneAnaerobic
    HeartRateZone.PEAK -> HealthPalette.ZonePeak
}

private fun zoneLabel(zone: HeartRateZone): String = when (zone) {
    HeartRateZone.BELOW_WARMUP -> "静息"
    HeartRateZone.WARMUP -> "热身"
    HeartRateZone.FAT_BURN -> "燃脂"
    HeartRateZone.AEROBIC -> "有氧"
    HeartRateZone.ANAEROBIC -> "无氧"
    HeartRateZone.PEAK -> "极限"
}

private fun zoneRangeLabel(zone: HeartRateZone, hrMax: Int): String = when (zone) {
    HeartRateZone.BELOW_WARMUP -> "<${(hrMax * 0.50).roundToInt()}"
    HeartRateZone.WARMUP -> "${(hrMax * 0.50).roundToInt()}-${(hrMax * 0.60).roundToInt()}"
    HeartRateZone.FAT_BURN -> "${(hrMax * 0.60).roundToInt()}-${(hrMax * 0.70).roundToInt()}"
    HeartRateZone.AEROBIC -> "${(hrMax * 0.70).roundToInt()}-${(hrMax * 0.80).roundToInt()}"
    HeartRateZone.ANAEROBIC -> "${(hrMax * 0.80).roundToInt()}-${(hrMax * 0.90).roundToInt()}"
    HeartRateZone.PEAK -> "≥${(hrMax * 0.90).roundToInt()}"
}
