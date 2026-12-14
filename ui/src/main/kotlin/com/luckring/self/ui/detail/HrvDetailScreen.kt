package com.luckring.self.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.HrvDayDetailData
import com.luckring.self.domain.HealthValidator
import com.luckring.self.domain.StressLevel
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
import kotlin.math.roundToInt

private data class HrvScrubReadout(
    val value: String,
    val subtitle: String,
)

@Composable
fun HrvDetailScreen(
    connectionState: BleConnectionState,
    liveHrvMs: Int?,
    measurementStatus: String,
    snapshot: DashboardSnapshot,
    onBack: () -> Unit,
    onStartHrv: () -> Unit,
    onStopHrv: () -> Unit,
    onLoadDayDetail: suspend (LocalDate) -> HrvDayDetailData,
) {
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val connected = connectionState == BleConnectionState.CONNECTED

    var period by remember { mutableStateOf(DetailPeriod.DAY) }
    var selectedDate by remember { mutableStateOf(todayDate) }
    var scrubReadout by remember { mutableStateOf<HrvScrubReadout?>(null) }
    var loadedDetail by remember { mutableStateOf<HrvDayDetailData?>(null) }

    LaunchedEffect(selectedDate, snapshot.todayHrvSamples.size, snapshot.todayHrv?.count) {
        scrubReadout = null
        loadedDetail = if (selectedDate == todayDate) {
            HrvDayDetailData(
                date = todayDate,
                samples = snapshot.todayHrvSamples,
                summary = snapshot.todayHrv,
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
            TimeValuePoint((lt.hour * 60 + lt.minute).toFloat(), row.hrv.toFloat())
        }
    }

    val periodDays = period.days.coerceAtLeast(7)
    val periodDates = remember(selectedDate, periodDays) {
        (periodDays - 1 downTo 0).map { selectedDate.minusDays(it.toLong()) }
    }
    val hrvByDate = remember(snapshot.recentHrvs) {
        snapshot.recentHrvs.associateBy { Instant.ofEpochSecond(it.date).atZone(zone).toLocalDate() }
    }
    val periodMins = remember(periodDates, hrvByDate) { periodDates.map { hrvByDate[it]?.minHrv?.toFloat() } }
    val periodMaxs = remember(periodDates, hrvByDate) { periodDates.map { hrvByDate[it]?.maxHrv?.toFloat() } }
    val periodAvgs = remember(periodDates, hrvByDate) { periodDates.map { hrvByDate[it]?.avgHrv?.toFloat() } }

    val isMeasuring = measurementStatus.contains("HRV")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ExpressiveDetailTopBar(
            title = "HRV 与压力",
            selectedDate = selectedDate,
            todayDate = todayDate,
            onBack = onBack,
            onSelectDate = {
                selectedDate = it
                scrubReadout = null
            },
            trailingAction = {
                FilledTonalButton(
                    onClick = if (isMeasuring) onStopHrv else onStartHrv,
                    enabled = connected,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Text(
                        text = if (isMeasuring) "停止" else "测 HRV",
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

            if (isMeasuring && connected) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = HealthPalette.Hrv.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = liveHrvMs?.let { "实时 HRV：$it ms · $measurementStatus" } ?: measurementStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = HealthPalette.Hrv,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            item {
                val periodValidAvgs = periodAvgs.filterNotNull()
                val headlineValue = scrubReadout?.value ?: if (period == DetailPeriod.DAY) {
                    daySummary?.avgHrv?.let { "$it ms" }
                        ?: liveHrvMs?.let { "$it ms" }
                        ?: "--"
                } else {
                    periodValidAvgs.takeIf { it.isNotEmpty() }?.average()?.roundToInt()?.let { "$it ms" } ?: "--"
                }
                val headlineSubtitle = scrubReadout?.subtitle ?: if (period == DetailPeriod.DAY) {
                    if (daySamples.isNotEmpty()) {
                        "当日均値 · 共 ${daySamples.size} 次采样"
                    } else {
                        "滑动或点击图表查看采样明细"
                    }
                } else {
                    "近${periodDays}日平均 HRV"
                }

                ExpressiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 28.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = headlineValue,
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = headlineSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (period == DetailPeriod.DAY) {
                            val maxVal = (dayPoints.maxOfOrNull { it.value } ?: 100f).coerceAtLeast(100f)
                            ExpressiveDayMetricChart(
                                points = dayPoints,
                                accentColor = HealthPalette.Hrv,
                                minY = 0f,
                                maxY = ((maxVal / 20f).toInt() + 1) * 20f,
                                emptyMessage = "当日暂无 HRV 历史采样，可点击右上角「测 HRV」或同步戒指历史",
                                onScrub = { pt ->
                                    scrubReadout = pt?.let {
                                        val mins = it.minuteOfDay.roundToInt().coerceIn(0, 1439)
                                        val stress = HealthValidator.stressFromRmssd(it.value.toDouble())
                                        HrvScrubReadout(
                                            value = "${it.value.roundToInt()} ms",
                                            subtitle = String.format("%02d:%02d · 推算压力 %d", mins / 60, mins % 60, stress),
                                        )
                                    }
                                },
                            )
                        } else {
                            val maxBar = (periodMaxs.filterNotNull().maxOrNull() ?: 100f).coerceAtLeast(100f)
                            ExpressiveRangePeriodChart(
                                dates = periodDates,
                                minValues = periodMins,
                                maxValues = periodMaxs,
                                avgValues = periodAvgs,
                                accentColor = HealthPalette.Hrv,
                                minY = 0f,
                                maxY = ((maxBar / 20f).toInt() + 1) * 20f,
                                emptyMessage = "该周期暂无 HRV 历史数据",
                                onScrub = { idx ->
                                    scrubReadout = idx?.let { i ->
                                        val avg = periodAvgs.getOrNull(i) ?: return@let null
                                        val date = periodDates[i]
                                        val minV = periodMins.getOrNull(i)?.roundToInt()
                                        val maxV = periodMaxs.getOrNull(i)?.roundToInt()
                                        HrvScrubReadout(
                                            value = "${avg.roundToInt()} ms",
                                            subtitle = "${date.monthValue}月${date.dayOfMonth}日 · 范围 ${minV}-${maxV} ms",
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            item {
                val avgHrv = daySummary?.avgHrv ?: liveHrvMs
                val stressScore = avgHrv?.let { HealthValidator.stressFromRmssd(it.toDouble()) }
                val stressLabel = stressScore?.let {
                    when (HealthValidator.classifyStress(it)) {
                        StressLevel.RELAXED -> "放松"
                        StressLevel.NORMAL -> "正常"
                        StressLevel.ELEVATED -> "偏高"
                        StressLevel.HIGH -> "高压"
                    }
                } ?: "--"
                val rangeText = daySummary?.let { "${it.minHrv}-${it.maxHrv}" } ?: "--"

                ExpressiveOverviewCard(
                    accentColor = HealthPalette.Hrv,
                    glyph = MetricGlyph.EYE,
                    title = "今日概览",
                    items = listOf(
                        OverviewMetric(value = avgHrv?.toString() ?: "--", unit = "ms", label = "平均 HRV"),
                        OverviewMetric(value = rangeText, unit = "ms", label = "HRV 范围"),
                        OverviewMetric(value = stressScore?.toString() ?: "--", unit = "分", label = "压力指数"),
                        OverviewMetric(value = stressLabel, unit = "", label = "压力等级"),
                    ),
                )
            }

            item {
                ExpressiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TonalMetricBadge(color = HealthPalette.Hrv, glyph = MetricGlyph.HRV, size = 24.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("HRV 与压力说明", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = "心率变异性（HRV）反映自主神经恢复状态：数值越高通常代表身心越放松、恢复越充分；持续偏低可能提示疲劳、熬夜或压力较大。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
