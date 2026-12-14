package com.luckring.self.ui.detail

import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.db.SleepDataTb
import com.luckring.self.domain.DailySleepRecord
import com.luckring.self.domain.PeriodAggregator
import com.luckring.self.ui.charts.SleepStackedPeriodChart
import com.luckring.self.ui.charts.SleepStageTimelineBar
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
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val SLEEP_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val SLEEP_DEEP_BLUE = Color(0xFF2638D9)
private val SLEEP_LIGHT_BLUE = Color(0xFF3B82F6)
private val SLEEP_REM_CYAN = Color(0xFF5CC8FF)
private val SLEEP_AWAKE_AMBER = Color(0xFFF59E0B)

@Composable
fun SleepDetailScreen(
    snapshot: DashboardSnapshot,
    onBack: () -> Unit,
    onLoadSleepSegments: suspend (Long) -> List<SleepDataTb>,
) {
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val sleepsByDate = remember(snapshot.recentSleeps) {
        snapshot.recentSleeps.associateBy { Instant.ofEpochSecond(it.date).atZone(zone).toLocalDate() }
    }
    val initialDate = remember(snapshot.latestSleep?.date) {
        snapshot.latestSleep?.let { Instant.ofEpochSecond(it.date).atZone(zone).toLocalDate() } ?: todayDate
    }

    var period by remember { mutableStateOf(DetailPeriod.DAY) }
    var selectedDate by remember { mutableStateOf(initialDate) }
    val selectedSleep = sleepsByDate[selectedDate]

    var segments by remember(selectedSleep?.date, snapshot.latestSleepSegments) {
        mutableStateOf(
            if (selectedSleep != null && selectedSleep.date == snapshot.latestSleep?.date) {
                snapshot.latestSleepSegments
            } else {
                emptyList()
            },
        )
    }
    LaunchedEffect(selectedSleep?.date) {
        val dateSec = selectedSleep?.date
        segments = if (dateSec == null) {
            emptyList()
        } else if (dateSec == snapshot.latestSleep?.date) {
            snapshot.latestSleepSegments
        } else {
            onLoadSleepSegments(dateSec)
        }
    }

    val periodDays = period.days.coerceAtLeast(7)
    val sleepSummary = remember(snapshot.recentSleeps, selectedDate, periodDays) {
        val records = snapshot.recentSleeps.map { row ->
            DailySleepRecord(
                date = Instant.ofEpochSecond(row.date).atZone(zone).toLocalDate(),
                totalMinutes = row.totalDuration,
                deepMinutes = row.deepDuration,
                lightMinutes = row.lightDuration,
                remMinutes = row.remDuration,
                sleepScore = row.sleepScore,
            )
        }
        PeriodAggregator.aggregateSleep(records, endDate = selectedDate, days = periodDays)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ExpressiveDetailTopBar(
            title = "睡眠",
            selectedDate = selectedDate,
            todayDate = todayDate,
            onBack = onBack,
            onSelectDate = { selectedDate = it },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ExpressivePeriodSegmentedRow(
                    selected = period,
                    onSelect = { period = it },
                )
            }

            // Hero Card: 全天睡眠 + Xiaomi-style stepped hypnogram
            item {
                val headlineMin = if (period == DetailPeriod.DAY) selectedSleep?.totalDuration else sleepSummary.avgTotalMinutes
                val subtitleText = when (period) {
                    DetailPeriod.DAY -> "数据来源：${snapshot.boundDevice?.name ?: "SmartRing"}"
                    DetailPeriod.WEEK -> "近7日日均睡眠"
                    DetailPeriod.MONTH -> "近30日日均睡眠"
                }
                val scoreValue = if (period == DetailPeriod.DAY) selectedSleep?.sleepScore else sleepSummary.avgScore

                ExpressiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 28.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TonalMetricBadge(
                                    color = HealthPalette.SleepDeep,
                                    glyph = MetricGlyph.SLEEP,
                                    size = 30.dp,
                                    solidBackground = true,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (period == DetailPeriod.DAY) "全天睡眠" else "睡眠趋势",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            if (scoreValue != null) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = HealthPalette.SleepDeep.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = "评分 $scoreValue",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        color = HealthPalette.SleepLight,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (headlineMin != null) {
                                val hrs = headlineMin / 60
                                val mins = headlineMin % 60
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold)) {
                                            append("$hrs")
                                        }
                                        withStyle(SpanStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                            append(" 小时 ")
                                        }
                                        withStyle(SpanStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold)) {
                                            append("$mins")
                                        }
                                        withStyle(SpanStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                            append(" 分钟")
                                        }
                                    },
                                    style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                                )
                            } else {
                                Text(
                                    text = "--",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (period == DetailPeriod.DAY) {
                            if (selectedSleep != null && segments.isNotEmpty()) {
                                SleepStageTimelineBar(
                                    segments = segments,
                                    startTimeSec = selectedSleep.startTime,
                                    endTimeSec = selectedSleep.endTime,
                                )
                            } else {
                                Text(
                                    text = "当日暂无睡眠分期记录。佩戴戒指入睡一晚后，次日同步即可自动生成分期波形与评分。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            SleepStackedPeriodChart(
                                dates = sleepSummary.dates,
                                sleepsByDate = sleepsByDate,
                                emptyMessage = "该周期暂无睡眠入库记录。",
                            )
                        }
                    }
                }
            }

            // Detail Card: 睡眠详情 + 结构分布 (Xiaomi bottom card rhythm)
            item {
                val windowPill = if (period == DetailPeriod.DAY && selectedSleep != null && selectedSleep.startTime > 0 && selectedSleep.endTime > 0) {
                    val s = Instant.ofEpochSecond(selectedSleep.startTime).atZone(zone).format(SLEEP_CLOCK_FMT)
                    val e = Instant.ofEpochSecond(selectedSleep.endTime).atZone(zone).format(SLEEP_CLOCK_FMT)
                    "$s-$e"
                } else {
                    null
                }
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 26.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TonalMetricBadge(
                                    color = HealthPalette.SleepDeep,
                                    glyph = MetricGlyph.PIE,
                                    size = 30.dp,
                                    solidBackground = true,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("睡眠详情", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            if (windowPill != null) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = windowPill,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        if (selectedSleep != null && selectedSleep.totalDuration > 0) {
                            val total = (selectedSleep.deepDuration + selectedSleep.lightDuration + selectedSleep.remDuration + selectedSleep.awakeDuration).coerceAtLeast(1)
                            val stages = buildList {
                                add(Triple("深睡", selectedSleep.deepDuration, SLEEP_DEEP_BLUE))
                                add(Triple("浅睡", selectedSleep.lightDuration, SLEEP_LIGHT_BLUE))
                                if (selectedSleep.remDuration > 0) {
                                    add(Triple("快速眼动 REM", selectedSleep.remDuration, SLEEP_REM_CYAN))
                                }
                                add(Triple("清醒", selectedSleep.awakeDuration, SLEEP_AWAKE_AMBER))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp)),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                stages.filter { it.second > 0 }.forEach { (_, mins, color) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(mins.toFloat() / total.toFloat())
                                            .fillMaxHeight()
                                            .background(color),
                                    )
                                }
                            }
                            stages.forEach { (label, mins, color) ->
                                val pct = ((mins * 100.0) / total).roundToInt()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
                                        Spacer(Modifier.width(8.dp))
                                        Text(label, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(
                                        text = "${mins} 分钟 · $pct%",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "暂无该日睡眠结构数据。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
                    listOf(
                        OverviewMetric(selectedSleep?.let { "${it.totalDuration / 60}h${it.totalDuration % 60}m" } ?: "--", "", "睡眠总时长"),
                        OverviewMetric(selectedSleep?.sleepScore?.toString() ?: "--", "分", "睡眠评分"),
                        OverviewMetric(selectedSleep?.deepDuration?.toString() ?: "--", "分钟", "深睡时长"),
                        OverviewMetric(selectedSleep?.awakeCount?.toString() ?: "--", "次", "清醒次数"),
                    )
                } else {
                    val validNights = sleepSummary.totalMinutesSeries.count { it >= 0 }
                    listOf(
                        OverviewMetric(sleepSummary.avgTotalMinutes?.let { "${it / 60}h${it % 60}m" } ?: "--", "", "日均时长"),
                        OverviewMetric(sleepSummary.avgScore?.toString() ?: "--", "分", "平均评分"),
                        OverviewMetric("$validNights", "晚", "记录天数"),
                        OverviewMetric("${snapshot.goals.targetSleepMinutes / 60}h", "", "睡眠目标"),
                    )
                }
                ExpressiveOverviewCard(
                    accentColor = HealthPalette.SleepDeep,
                    glyph = MetricGlyph.EYE,
                    title = overviewTitle,
                    items = metrics,
                )
            }
        }
    }
}
