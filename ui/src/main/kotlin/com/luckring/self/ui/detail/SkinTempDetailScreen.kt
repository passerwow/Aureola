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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.TempDayDetailData
import com.luckring.self.data.WearStatusSnapshot
import com.luckring.self.domain.HealthValidator
import com.luckring.self.domain.PeriodAggregator
import com.luckring.self.domain.TimeValuePoint
import com.luckring.self.ui.components.AutoFitValueWithUnit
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
import java.util.Locale
import kotlin.math.roundToInt

private val TEMP_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

private data class TempScrubReadout(
    val value: String,
    val subtitle: String,
)

@Composable
fun SkinTempDetailScreen(
    connectionState: BleConnectionState,
    tempStatus: String,
    snapshot: DashboardSnapshot,
    wearStatus: WearStatusSnapshot,
    onBack: () -> Unit,
    onStartRealTemp: () -> Unit,
    onStopRealTemp: () -> Unit,
    onLoadDayDetail: suspend (LocalDate) -> TempDayDetailData,
) {
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val connected = connectionState == BleConnectionState.CONNECTED
    val fahrenheit = snapshot.userProfile.unitTemp == 1
    val unitStr = if (fahrenheit) "°F" else "°C"

    fun toDisplay(c: Float): Float = if (fahrenheit) c * 9f / 5f + 32f else c
    fun fmtTemp(c: Float): String = String.format(Locale.US, "%.1f", toDisplay(c))

    var period by remember { mutableStateOf(DetailPeriod.DAY) }
    var selectedDate by remember { mutableStateOf(todayDate) }
    var scrubReadout by remember { mutableStateOf<TempScrubReadout?>(null) }
    var loadedDetail by remember { mutableStateOf<TempDayDetailData?>(null) }

    LaunchedEffect(selectedDate, snapshot.todayTempSamples.size, wearStatus.latestTempInstant) {
        scrubReadout = null
        loadedDetail = if (selectedDate == todayDate) {
            val todaySec = PeriodAggregator.localDayStart(todayDate, zone).epochSecond
            TempDayDetailData(
                date = todayDate,
                samples = snapshot.todayTempSamples,
                summary = snapshot.recentTemps.lastOrNull { it.date == todaySec },
            )
        } else {
            onLoadDayDetail(selectedDate)
        }
    }

    val daySamples = loadedDetail?.samples.orEmpty()
    val dayPoints = remember(daySamples, fahrenheit) {
        daySamples.map { row ->
            val lt = Instant.ofEpochSecond(row.time).atZone(zone).toLocalTime()
            TimeValuePoint((lt.hour * 60 + lt.minute).toFloat(), toDisplay(row.temperature))
        }
    }

    val periodDays = period.days.coerceAtLeast(7)
    val periodDates = remember(selectedDate, periodDays) { PeriodAggregator.dateRange(selectedDate, periodDays) }
    val tempsByDate = remember(snapshot.recentTemps) {
        snapshot.recentTemps.associateBy { Instant.ofEpochSecond(it.date).atZone(zone).toLocalDate() }
    }

    val isMeasuring = tempStatus.contains("测量中") || tempStatus.contains("等待")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ExpressiveDetailTopBar(
            title = "皮肤温度",
            selectedDate = selectedDate,
            todayDate = todayDate,
            onBack = onBack,
            onSelectDate = {
                selectedDate = it
                scrubReadout = null
            },
            trailingAction = {
                FilledTonalButton(
                    onClick = if (isMeasuring) onStopRealTemp else onStartRealTemp,
                    enabled = connected,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Text(
                        text = if (isMeasuring) "停止" else "测皮温",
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

            if (tempStatus.isNotBlank() && tempStatus != "未开始" && tempStatus != "空闲") {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = HealthPalette.SkinTemp.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "皮温探测：$tempStatus",
                            style = MaterialTheme.typography.bodySmall,
                            color = HealthPalette.SkinTemp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            // Readout + Interactive Chart Card
            item {
                val avgDayC = daySamples.takeIf { it.isNotEmpty() }?.map { it.temperature.toDouble() }?.average()?.toFloat()
                    ?: if (selectedDate == todayDate) wearStatus.latestTempCelsius else null
                val periodAvgC = periodDates.mapNotNull { tempsByDate[it]?.dayAvgTemp }
                    .takeIf { it.isNotEmpty() }?.map { it.toDouble() }?.average()?.toFloat()

                val defaultVal = when (period) {
                    DetailPeriod.DAY -> avgDayC?.let(::fmtTemp) ?: "--"
                    DetailPeriod.WEEK, DetailPeriod.MONTH -> periodAvgC?.let(::fmtTemp) ?: "--"
                }
                val defaultSubtitle = when (period) {
                    DetailPeriod.DAY -> "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日"
                    DetailPeriod.WEEK -> "近7日平均皮肤温度"
                    DetailPeriod.MONTH -> "近30日平均皮肤温度"
                }

                val chartMinY = if (fahrenheit) 84f else 28f
                val chartMaxY = if (fahrenheit) 104f else 40f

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
                                AutoFitValueWithUnit(
                                    value = defaultVal,
                                    unit = unitStr,
                                    style = MaterialTheme.typography.displaySmall,
                                    minFontSizeSp = 22f,
                                )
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
                                accentColor = HealthPalette.SkinTemp,
                                minY = chartMinY,
                                maxY = chartMaxY,
                                yTickFormatter = { String.format(Locale.US, "%.0f°", it) },
                                asDotsOnly = dayPoints.size <= 3,
                                emptyMessage = "当日暂无皮温记录，点击右上角「测皮温」采集",
                                onScrub = { pt ->
                                    scrubReadout = pt?.let {
                                        val m = it.minuteOfDay.roundToInt().coerceIn(0, 1439)
                                        TempScrubReadout(
                                            value = String.format(Locale.US, "%.1f%s", it.value, unitStr),
                                            subtitle = String.format(Locale.US, "%02d:%02d", m / 60, m % 60),
                                        )
                                    }
                                },
                            )
                        } else {
                            val minV = periodDates.map { d -> tempsByDate[d]?.minTemp?.let(::toDisplay) }
                            val maxV = periodDates.map { d -> tempsByDate[d]?.maxTemp?.let(::toDisplay) }
                            val avgV = periodDates.map { d -> tempsByDate[d]?.dayAvgTemp?.let(::toDisplay) }
                            ExpressiveRangePeriodChart(
                                dates = periodDates,
                                minValues = minV,
                                maxValues = maxV,
                                avgValues = avgV,
                                accentColor = HealthPalette.SkinTemp,
                                minY = chartMinY,
                                maxY = chartMaxY,
                                yTickFormatter = { String.format(Locale.US, "%.0f°", it) },
                                emptyMessage = "该周期暂无皮温汇总记录",
                                onScrub = { idx ->
                                    val d = idx?.let { periodDates.getOrNull(it) }
                                    val row = d?.let { tempsByDate[it] }
                                    scrubReadout = if (d != null && row != null) {
                                        TempScrubReadout(
                                            value = "${fmtTemp(row.minTemp)}–${fmtTemp(row.maxTemp)}$unitStr",
                                            subtitle = "${d.monthValue}月${d.dayOfMonth}日 · 均值 ${row.dayAvgTemp?.let(::fmtTemp) ?: "--"}$unitStr",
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
                val minC = daySamples.minOfOrNull { it.temperature }
                val maxC = daySamples.maxOfOrNull { it.temperature }
                val avgC = daySamples.takeIf { it.isNotEmpty() }?.map { it.temperature.toDouble() }?.average()?.toFloat()
                val estCoreC = avgC?.let { HealthValidator.wristToCoreTemp(it.toDouble()).toFloat() }
                ExpressiveOverviewCard(
                    accentColor = HealthPalette.SkinTemp,
                    glyph = MetricGlyph.EYE,
                    title = if (selectedDate == todayDate) "今日概览" else "当日概览",
                    items = listOf(
                        OverviewMetric(
                            if (minC != null && maxC != null) "${fmtTemp(minC)}-${fmtTemp(maxC)}" else "--",
                            unitStr,
                            "皮温范围",
                        ),
                        OverviewMetric(avgC?.let(::fmtTemp) ?: "--", unitStr, "平均皮温"),
                        OverviewMetric(estCoreC?.let(::fmtTemp) ?: "--", unitStr, "估算体表基准"),
                        OverviewMetric("${daySamples.size}", "次", "有效测温次数"),
                    ),
                )
            }

            // Timestamped readings card
            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TonalMetricBadge(color = HealthPalette.SkinTemp, glyph = MetricGlyph.TEMP, size = 30.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("当日测温明细", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        if (daySamples.isEmpty()) {
                            Text(
                                text = "佩戴手指皮肤温度通常在 31°C–34°C 左右（低于口腔体温）。点击右上角「测皮温」可快速采集 3 次并自动入库。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            daySamples.asReversed().take(12).forEach { sample ->
                                val tStr = Instant.ofEpochSecond(sample.time).atZone(zone).format(TEMP_TIME_FMT)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(tStr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "${fmtTemp(sample.temperature)}$unitStr",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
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
