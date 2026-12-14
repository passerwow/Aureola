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
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.Spo2DayDetailData
import com.luckring.self.domain.DailySpo2Record
import com.luckring.self.domain.HealthValidator
import com.luckring.self.domain.PeriodAggregator
import com.luckring.self.domain.Spo2Level
import com.luckring.self.domain.TimeValuePoint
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

private data class Spo2ScrubReadout(
    val value: String,
    val subtitle: String,
)

@Composable
fun Spo2DetailScreen(
    connectionState: BleConnectionState,
    liveSpo2: Int?,
    measurementStatus: String,
    snapshot: DashboardSnapshot,
    onBack: () -> Unit,
    onStartSpo2: () -> Unit,
    onStopSpo2: () -> Unit,
    onLoadDayDetail: suspend (LocalDate) -> Spo2DayDetailData,
) {
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val connected = connectionState == BleConnectionState.CONNECTED

    var period by remember { mutableStateOf(DetailPeriod.DAY) }
    var selectedDate by remember { mutableStateOf(todayDate) }
    var scrubReadout by remember { mutableStateOf<Spo2ScrubReadout?>(null) }
    var loadedDetail by remember { mutableStateOf<Spo2DayDetailData?>(null) }

    LaunchedEffect(selectedDate, snapshot.todaySpo2Samples.size, snapshot.todaySpo2?.count) {
        scrubReadout = null
        loadedDetail = if (selectedDate == todayDate) {
            Spo2DayDetailData(
                date = todayDate,
                samples = snapshot.todaySpo2Samples,
                summary = snapshot.todaySpo2,
            )
        } else {
            onLoadDayDetail(selectedDate)
        }
    }

    val daySamples = loadedDetail?.samples.orEmpty()
    val daySummary = loadedDetail?.summary
    val dayPoints = remember(daySamples) {
        daySamples.map { row ->
            val lt = Instant.ofEpochSecond(row.time).atZone(zone).toLocalTime()
            TimeValuePoint((lt.hour * 60 + lt.minute).toFloat(), row.spo2.toFloat())
        }
    }

    val periodDays = period.days.coerceAtLeast(7)
    val periodSpo2 = remember(snapshot.recentSpo2s, selectedDate, periodDays) {
        val records = snapshot.recentSpo2s.map { row ->
            DailySpo2Record(
                date = Instant.ofEpochSecond(row.date).atZone(zone).toLocalDate(),
                avgPercent = row.avgSpo2,
                minPercent = row.minSpo2,
            )
        }
        PeriodAggregator.aggregateSpo2(records, endDate = selectedDate, days = periodDays)
    }
    val spo2ByDate = remember(snapshot.recentSpo2s) {
        snapshot.recentSpo2s.associateBy { Instant.ofEpochSecond(it.date).atZone(zone).toLocalDate() }
    }

    val isMeasuring = liveSpo2 != null || measurementStatus.contains("血氧")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ExpressiveDetailTopBar(
            title = "血氧饱和度",
            selectedDate = selectedDate,
            todayDate = todayDate,
            onBack = onBack,
            onSelectDate = {
                selectedDate = it
                scrubReadout = null
            },
            trailingAction = {
                FilledTonalButton(
                    onClick = if (isMeasuring && liveSpo2 != null) onStopSpo2 else onStartSpo2,
                    enabled = connected,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Text(
                        text = if (isMeasuring && liveSpo2 != null) "停止" else "测血氧",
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

            if (liveSpo2 != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = HealthPalette.Spo2.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "实时血氧：$liveSpo2%",
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = HealthPalette.Spo2,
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

            // Readout + Interactive Chart Card
            item {
                val defaultValue = when (period) {
                    DetailPeriod.DAY -> daySummary?.avgSpo2?.toString()
                        ?: daySamples.takeIf { it.isNotEmpty() }?.map { it.spo2 }?.average()?.roundToInt()?.toString()
                        ?: "--"
                    DetailPeriod.WEEK, DetailPeriod.MONTH -> periodSpo2.overallAvgPercent?.toString() ?: "--"
                }
                val defaultSubtitle = when (period) {
                    DetailPeriod.DAY -> "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日"
                    DetailPeriod.WEEK -> "近7日平均血氧"
                    DetailPeriod.MONTH -> "近30日平均血氧"
                }

                ExpressiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 28.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val activeScrub = scrubReadout
                        if (activeScrub != null) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    Text(
                                        text = activeScrub.value,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                    )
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
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "%",
                                        style = MaterialTheme.typography.titleMedium,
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
                            ExpressiveDayMetricChart(
                                points = dayPoints,
                                accentColor = HealthPalette.Spo2,
                                minY = 80f,
                                maxY = 100f,
                                yTickFormatter = { "${it.roundToInt()}%" },
                                thresholdY = 95f,
                                asDotsOnly = dayPoints.size <= 3,
                                emptyMessage = "当日暂无血氧记录",
                                onScrub = { pt ->
                                    scrubReadout = pt?.let {
                                        val m = it.minuteOfDay.roundToInt().coerceIn(0, 1439)
                                        Spo2ScrubReadout(
                                            value = "${it.value.roundToInt()}%",
                                            subtitle = String.format(Locale.US, "%02d:%02d", m / 60, m % 60),
                                        )
                                    }
                                },
                            )
                        } else {
                            val dates = periodSpo2.dates
                            val minV = dates.map { d -> spo2ByDate[d]?.minSpo2?.toFloat() }
                            val maxV = dates.map { d -> spo2ByDate[d]?.maxSpo2?.toFloat() }
                            val avgV = dates.map { d -> spo2ByDate[d]?.avgSpo2?.toFloat() }
                            ExpressiveRangePeriodChart(
                                dates = dates,
                                minValues = minV,
                                maxValues = maxV,
                                avgValues = avgV,
                                accentColor = HealthPalette.Spo2,
                                minY = 80f,
                                maxY = 100f,
                                yTickFormatter = { "${it.roundToInt()}%" },
                                emptyMessage = "该周期暂无血氧汇总",
                                onScrub = { idx ->
                                    val d = idx?.let { dates.getOrNull(it) }
                                    val row = d?.let { spo2ByDate[it] }
                                    scrubReadout = if (d != null && row != null) {
                                        Spo2ScrubReadout(
                                            value = "${row.minSpo2}-${row.maxSpo2}%",
                                            subtitle = "${d.monthValue}月${d.dayOfMonth}日 · 均值 ${row.avgSpo2}%",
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
                val overviewTitle = when (period) {
                    DetailPeriod.DAY -> if (selectedDate == todayDate) "今日概览" else "当日概览"
                    DetailPeriod.WEEK -> "近7日概览"
                    DetailPeriod.MONTH -> "近30日概览"
                }
                val metrics = if (period == DetailPeriod.DAY) {
                    val range = daySummary?.let { "${it.minSpo2}-${it.maxSpo2}" } ?: "--"
                    val status = daySummary?.let {
                        when (HealthValidator.classifySpo2(it.minSpo2)) {
                            Spo2Level.NORMAL -> "正常"
                            Spo2Level.LOW -> "偏低"
                            Spo2Level.CRITICAL -> "需关注"
                        }
                    } ?: "--"
                    listOf(
                        OverviewMetric(range, "%", "血氧范围"),
                        OverviewMetric(daySummary?.avgSpo2?.toString() ?: "--", "%", "平均血氧"),
                        OverviewMetric(daySummary?.minSpo2?.toString() ?: "--", "%", "最低血氧"),
                        OverviewMetric(status, "", "最低水平评估"),
                    )
                } else {
                    val validDays = periodSpo2.avgSeries.count { it >= 0 }
                    val status = periodSpo2.overallMinPercent?.let {
                        when (HealthValidator.classifySpo2(it)) {
                            Spo2Level.NORMAL -> "正常"
                            Spo2Level.LOW -> "偶发偏低"
                            Spo2Level.CRITICAL -> "需关注"
                        }
                    } ?: "--"
                    listOf(
                        OverviewMetric(periodSpo2.overallAvgPercent?.toString() ?: "--", "%", "周期平均"),
                        OverviewMetric(periodSpo2.overallMinPercent?.toString() ?: "--", "%", "周期最低"),
                        OverviewMetric("$validDays", "天", "记录天数"),
                        OverviewMetric(status, "", "综合评估"),
                    )
                }
                ExpressiveOverviewCard(
                    accentColor = HealthPalette.Spo2,
                    glyph = MetricGlyph.EYE,
                    title = overviewTitle,
                    items = metrics,
                )
            }

            // SpO2 Level Distribution Card
            item {
                val normalCount = daySamples.count { HealthValidator.classifySpo2(it.spo2) == Spo2Level.NORMAL }
                val lowCount = daySamples.count { HealthValidator.classifySpo2(it.spo2) == Spo2Level.LOW }
                val critCount = daySamples.count { HealthValidator.classifySpo2(it.spo2) == Spo2Level.CRITICAL }
                val total = daySamples.size
                ExpressiveCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TonalMetricBadge(color = HealthPalette.Spo2, glyph = MetricGlyph.PIE, size = 30.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("血氧水平分布", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        if (total == 0) {
                            Text(
                                text = "当日暂无血氧样本，点击右上角「测血氧」或同步历史后展示分布。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            val bands = listOf(
                                Triple("正常（≥95%）", normalCount, HealthPalette.Steps),
                                Triple("偏低（90%–94%）", lowCount, HealthPalette.ZoneFatBurn),
                                Triple("需关注（<90%）", critCount, HealthPalette.Heart),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                bands.filter { it.second > 0 }.forEach { (_, cnt, color) ->
                                    Box(Modifier.weight(cnt.toFloat() / total.toFloat()).fillMaxHeight().background(color))
                                }
                            }
                            bands.forEach { (label, cnt, color) ->
                                val pct = ((cnt * 100.0) / total).roundToInt()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                                        Spacer(Modifier.width(8.dp))
                                        Text(label, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(
                                        text = "$cnt 次 · $pct%",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
