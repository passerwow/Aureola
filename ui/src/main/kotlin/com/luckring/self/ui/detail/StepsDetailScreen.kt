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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.SportAggregator
import com.luckring.self.data.SportDayDetailData
import com.luckring.self.domain.ActivityCalculator
import com.luckring.self.domain.DailyActivityRecord
import com.luckring.self.domain.DomainConstants
import com.luckring.self.domain.PeriodAggregator
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.components.ExpressiveDetailTopBar
import com.luckring.self.ui.components.ExpressiveOverviewCard
import com.luckring.self.ui.components.ExpressivePeriodSegmentedRow
import com.luckring.self.ui.components.MetricGlyph
import com.luckring.self.ui.components.OverviewMetric
import com.luckring.self.ui.components.TonalMetricBadge
import com.luckring.self.ui.theme.HealthPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

private data class StepsScrubReadout(
    val steps: Int,
    val subtitle: String,
)

@Composable
fun StepsDetailScreen(
    connectionState: BleConnectionState,
    snapshot: DashboardSnapshot,
    onBack: () -> Unit,
    onSyncClick: () -> Unit,
    onLoadDayDetail: suspend (LocalDate) -> SportDayDetailData,
) {
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val connected = connectionState == BleConnectionState.CONNECTED
    val imperialDist = snapshot.userProfile.unitDistance == 1
    val goals = snapshot.goals

    var period by remember { mutableStateOf(DetailPeriod.DAY) }
    var selectedDate by remember { mutableStateOf(todayDate) }
    var scrubReadout by remember { mutableStateOf<StepsScrubReadout?>(null) }

    var loadedDetail by remember { mutableStateOf<SportDayDetailData?>(null) }
    LaunchedEffect(selectedDate, snapshot.todaySportRecords.size, snapshot.todaySport?.steps) {
        scrubReadout = null
        loadedDetail = if (selectedDate == todayDate) {
            SportDayDetailData(
                date = todayDate,
                records = snapshot.todaySportRecords,
                summary = snapshot.todaySport,
            )
        } else {
            onLoadDayDetail(selectedDate)
        }
    }

    val dayRecords = loadedDetail?.records.orEmpty()
    val daySummary = loadedDetail?.summary
    val hourlyDeltas = remember(dayRecords) {
        SportAggregator.hourlyStepDeltas(dayRecords, zone)
    }

    val periodDays = period.days.coerceAtLeast(7)
    val periodActivity = remember(snapshot.recentSports, selectedDate, periodDays) {
        val records = snapshot.recentSports.map { row ->
            DailyActivityRecord(
                date = Instant.ofEpochSecond(row.date).atZone(zone).toLocalDate(),
                steps = row.steps,
                distanceMeters = row.distance,
                caloriesCal = row.calories,
            )
        }
        PeriodAggregator.aggregateActivity(records, endDate = selectedDate, days = periodDays)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ExpressiveDetailTopBar(
            title = "步数",
            selectedDate = selectedDate,
            todayDate = todayDate,
            onBack = onBack,
            onSelectDate = {
                selectedDate = it
                scrubReadout = null
            },
            trailingAction = {
                FilledTonalButton(
                    onClick = onSyncClick,
                    enabled = connected && !snapshot.syncStatus.isSyncing,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Text(
                        text = if (snapshot.syncStatus.isSyncing) "同步中…" else "同步",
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

            // Readout + Interactive Bar Chart Card
            item {
                val validDays = periodActivity.stepsSeries.count { it >= 0 }
                val defaultValue = when (period) {
                    DetailPeriod.DAY -> "${daySummary?.steps ?: hourlyDeltas.sum()}"
                    DetailPeriod.WEEK, DetailPeriod.MONTH -> {
                        if (validDays > 0) "${(periodActivity.totalSteps.toDouble() / validDays).roundToInt()}" else "0"
                    }
                }
                val defaultSubtitle = when (period) {
                    DetailPeriod.DAY -> "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日"
                    DetailPeriod.WEEK -> "近7日日均步数"
                    DetailPeriod.MONTH -> "近30日日均步数"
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
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                text = "${activeScrub.steps}",
                                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = "步",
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
                                            text = "步",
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

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = HealthPalette.Steps.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = "目标 ${goals.targetSteps} 步",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = HealthPalette.Steps,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }

                        if (period == DetailPeriod.DAY) {
                            ExpressiveStepsBarChart(
                                values = hourlyDeltas.map { if (it > 0) it else -1 },
                                xLabels = listOf("00:00", "06:00", "12:00", "18:00", "24:00"),
                                targetLineValue = null,
                                emptyMessage = "当日暂无分时段步数记录",
                                onScrub = { idx, value ->
                                    scrubReadout = if (idx != null && value >= 0) {
                                        StepsScrubReadout(
                                            steps = value,
                                            subtitle = String.format(Locale.US, "%02d:00-%02d:59", idx, idx),
                                        )
                                    } else {
                                        null
                                    }
                                },
                            )
                        } else {
                            val dates = periodActivity.dates
                            val xLabels = listOf(
                                dates.firstOrNull()?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: "",
                                dates.getOrNull(dates.size / 2)?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: "",
                                dates.lastOrNull()?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: "",
                            )
                            ExpressiveStepsBarChart(
                                values = periodActivity.stepsSeries,
                                xLabels = xLabels,
                                targetLineValue = goals.targetSteps,
                                emptyMessage = "该周期暂无步数汇总记录",
                                onScrub = { idx, value ->
                                    val d = idx?.let { dates.getOrNull(it) }
                                    scrubReadout = if (d != null && value >= 0) {
                                        StepsScrubReadout(
                                            steps = value,
                                            subtitle = "${d.monthValue}月${d.dayOfMonth}日",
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

            // Overview 2x2 Card
            item {
                val distUnit = if (imperialDist) "英里" else "公里"
                val overviewTitle = when (period) {
                    DetailPeriod.DAY -> if (selectedDate == todayDate) "今日概览" else "当日概览"
                    DetailPeriod.WEEK -> "近7日概览"
                    DetailPeriod.MONTH -> "近30日概览"
                }
                val metrics = if (period == DetailPeriod.DAY) {
                    val steps = daySummary?.steps ?: hourlyDeltas.sum()
                    val distM = daySummary?.distance ?: 0
                    val distVal = if (imperialDist) {
                        String.format(Locale.US, "%.2f", distM / 1609.344)
                    } else {
                        String.format(Locale.US, "%.2f", distM / 1000.0)
                    }
                    val kcal = ActivityCalculator.caloriesToKcal(daySummary?.calories ?: 0).roundToInt()
                    val pct = if (goals.targetSteps > 0) ((steps * 100.0) / goals.targetSteps).roundToInt() else 0
                    listOf(
                        OverviewMetric("$steps", "步", "总步数"),
                        OverviewMetric(distVal, distUnit, "运动距离"),
                        OverviewMetric("$kcal", "千卡", "热量消耗"),
                        OverviewMetric("$pct%", "", "目标达成"),
                    )
                } else {
                    val validDays = periodActivity.stepsSeries.count { it >= 0 }
                    val metDays = periodActivity.stepsSeries.count { it >= goals.targetSteps }
                    val avgSteps = if (validDays > 0) (periodActivity.totalSteps.toDouble() / validDays).roundToInt() else 0
                    val totalDist = if (imperialDist) {
                        String.format(Locale.US, "%.2f", periodActivity.totalDistanceMeters / 1609.344)
                    } else {
                        String.format(Locale.US, "%.2f", periodActivity.totalDistanceMeters / 1000.0)
                    }
                    val totalKcal = (periodActivity.totalCaloriesCal / 1000.0).roundToInt()
                    listOf(
                        OverviewMetric("$avgSteps", "步", "日均步数"),
                        OverviewMetric(totalDist, distUnit, "累计距离"),
                        OverviewMetric("$totalKcal", "千卡", "累计消耗"),
                        OverviewMetric("$metDays", "天", "达标天数"),
                    )
                }
                ExpressiveOverviewCard(
                    accentColor = HealthPalette.Steps,
                    glyph = MetricGlyph.STEPS,
                    title = overviewTitle,
                    items = metrics,
                )
            }

            // Activity Score & 7-day Cardio Load Card
            item {
                val score = daySummary?.activityScore ?: snapshot.todaySport?.activityScore ?: 0
                val cardio = snapshot.cardioLoad
                ExpressiveCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TonalMetricBadge(color = HealthPalette.Vitality, glyph = MetricGlyph.VITALITY, size = 30.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("活动与心肺表现", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("综合活动评分", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "$score / 100",
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = HealthPalette.Steps,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (score / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = HealthPalette.Steps,
                            trackColor = HealthPalette.Steps.copy(alpha = 0.14f),
                        )
                        Text(
                            text = "7日 PAI 心肺负荷：${cardio.pai7Day} / ${DomainConstants.PAI_WEEKLY_TARGET}（今日 +${cardio.todayPai}）· 世卫中高强度 ${cardio.whoEquivalentMinutes7Day} / ${DomainConstants.WHO_WEEKLY_TARGET_MINUTES} 分钟",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveStepsBarChart(
    values: List<Int>,
    xLabels: List<String>,
    targetLineValue: Int?,
    emptyMessage: String,
    onScrub: (Int?, Int) -> Unit,
) {
    val validIndices = remember(values) { values.indices.filter { values[it] >= 0 } }
    val yMax = remember(values, targetLineValue) {
        val peak = maxOf(
            values.filter { it >= 0 }.maxOrNull() ?: 0,
            targetLineValue ?: 0,
        )
        val step = if (peak > 4_000) 2_000 else if (peak > 1_000) 500 else 200
        niceYAxisCeiling(maxValue = (peak * 1.15).roundToInt(), minCeiling = step * 5, step = step)
    }
    var selectedIdx by remember(values) { mutableStateOf<Int?>(null) }

    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val barColor = HealthPalette.Steps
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
                            .pointerInput(values, validIndices) {
                                detectTapGestures { offset ->
                                    if (validIndices.isEmpty() || values.isEmpty()) return@detectTapGestures
                                    val slotW = size.width / values.size
                                    val xs = validIndices.map { (it + 0.5f) * slotW }
                                    val hit = findNearestPointIndex(xs, offset.x)?.let { validIndices[it] }
                                    selectedIdx = hit
                                    onScrub(hit, hit?.let { values[it] } ?: -1)
                                }
                            }
                            .pointerInput(values, validIndices) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        selectedIdx = null
                                        onScrub(null, -1)
                                    },
                                    onDragCancel = {
                                        selectedIdx = null
                                        onScrub(null, -1)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        if (validIndices.isEmpty() || values.isEmpty()) return@detectHorizontalDragGestures
                                        val slotW = size.width / values.size
                                        val xs = validIndices.map { (it + 0.5f) * slotW }
                                        val hit = findNearestPointIndex(xs, change.position.x)?.let { validIndices[it] }
                                        selectedIdx = hit
                                        onScrub(hit, hit?.let { values[it] } ?: -1)
                                    },
                                )
                            },
                    ) {
                        val topPad = 8.dp.toPx()
                        val bottomPad = 6.dp.toPx()
                        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        val baseLineY = topPad + plotH

                        for (i in 0..5) {
                            val y = topPad + plotH * (i / 5f)
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }

                        // Dashed daily goal reference line in Week/Month view
                        if (targetLineValue != null && targetLineValue in 1..yMax) {
                            val ty = topPad + (1f - targetLineValue.toFloat() / yMax.toFloat()) * plotH
                            drawLine(
                                color = barColor.copy(alpha = 0.55f),
                                start = Offset(0f, ty),
                                end = Offset(size.width, ty),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                            )
                        }

                        val count = values.size.coerceAtLeast(1)
                        val slotW = size.width / count
                        val barW = (slotW * 0.56f).coerceIn(4.dp.toPx(), 18.dp.toPx())

                        validIndices.forEach { i ->
                            val v = values[i]
                            if (v <= 0) return@forEach
                            val cx = (i + 0.5f) * slotW
                            val h = ((v.toFloat() / yMax.toFloat()) * plotH).coerceAtLeast(4.dp.toPx())
                            val isSelected = selectedIdx == i
                            if (isSelected) {
                                drawLine(crosshairColor, Offset(cx, topPad), Offset(cx, baseLineY), strokeWidth = 1.2.dp.toPx())
                            }
                            drawRoundRect(
                                color = if (isSelected) barColor else barColor.copy(alpha = 0.85f),
                                topLeft = Offset(cx - barW / 2f, (baseLineY - h).coerceAtLeast(topPad)),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(barW / 2.5f, barW / 2.5f),
                            )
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
                        .width(40.dp)
                        .fillMaxHeight()
                        .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    for (i in 5 downTo 0) {
                        val tick = yMax * i / 5
                        val text = if (tick >= 10_000) String.format(Locale.US, "%.0fk", tick / 1000.0) else "$tick"
                        Text(text, style = MaterialTheme.typography.labelSmall, color = labelColor)
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 40.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            xLabels.forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }
    }
}
