package com.luckring.self.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.WearStatusSnapshot
import com.luckring.self.domain.ActivityCalculator
import com.luckring.self.domain.ChartSeriesSplitter
import com.luckring.self.domain.DomainConstants
import com.luckring.self.domain.HealthValidator
import com.luckring.self.domain.StressLevel
import com.luckring.self.domain.TimeValuePoint
import com.luckring.self.domain.WearState
import com.luckring.self.protocol.payload.BatteryInfo
import com.luckring.self.protocol.payload.DevInfo
import com.luckring.self.ui.components.AutoFitSingleLineText
import com.luckring.self.ui.components.AutoFitValueWithUnit
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.components.ExpressiveStadiumRings
import com.luckring.self.ui.components.MetricGlyph
import com.luckring.self.ui.components.TonalMetricBadge
import com.luckring.self.ui.theme.HealthPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val CARD_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun HomeScreen(
    connectionState: BleConnectionState,
    reconnectStatus: String,
    devInfo: DevInfo?,
    battery: BatteryInfo?,
    liveHeartBpm: Int?,
    liveSpo2: Int?,
    snapshot: DashboardSnapshot,
    wearStatus: WearStatusSnapshot,
    onSyncClick: () -> Unit,
    onOpenDevice: () -> Unit,
    onOpenActivityRings: () -> Unit,
    onOpenStepsDetail: () -> Unit,
    onOpenSleepDetail: () -> Unit,
    onOpenHeartDetail: () -> Unit,
    onOpenVitalityDetail: () -> Unit,
    onOpenSpo2Detail: () -> Unit,
    onOpenWeightDetail: () -> Unit,
    onOpenTempDetail: () -> Unit,
    onOpenHrvDetail: () -> Unit,
    onOpenCardEditor: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            HomeTopHeader(
                connectionState = connectionState,
                isSyncing = snapshot.syncStatus.isSyncing,
                onSyncClick = onSyncClick,
                onConnectClick = onOpenDevice,
            )
        }

        // Hero tilted 3-ring stadium dial (Calories / Steps / Distance) -> ActivityRingsDetailScreen
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(226.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .clickable(onClick = onOpenActivityRings),
                contentAlignment = Alignment.Center,
            ) {
                ExpressiveStadiumRings(
                    progress = snapshot.rawRingProgress,
                    haloColor = MaterialTheme.colorScheme.background,
                    modifier = Modifier.size(218.dp),
                )
            }
        }

        // 3-Column Summary Card (Calories / Steps / Distance) + compact ring status row
        item {
            ActivitySummaryCard(
                connectionState = connectionState,
                reconnectStatus = reconnectStatus,
                devInfo = devInfo,
                battery = battery,
                snapshot = snapshot,
                wearStatus = wearStatus,
                onOpenActivityRings = onOpenActivityRings,
                onOpenStepsDetail = onOpenStepsDetail,
                onOpenDevice = onOpenDevice,
            )
        }

        // Dynamic 2-column customizable health cards (default: Sleep, Heart, HRV, SpO2, Weight, Temp)
        val rows = snapshot.homeCardOrder.chunked(2)
        items(rows.size) { rowIdx ->
            val pair = rows[rowIdx]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { cardId ->
                    HomeMetricCardSlot(
                        cardId = cardId,
                        liveHeartBpm = liveHeartBpm,
                        liveSpo2 = liveSpo2,
                        snapshot = snapshot,
                        wearStatus = wearStatus,
                        zone = zone,
                        onOpenSleepDetail = onOpenSleepDetail,
                        onOpenHeartDetail = onOpenHeartDetail,
                        onOpenHrvDetail = onOpenHrvDetail,
                        onOpenSpo2Detail = onOpenSpo2Detail,
                        onOpenWeightDetail = onOpenWeightDetail,
                        onOpenTempDetail = onOpenTempDetail,
                        onOpenVitalityDetail = onOpenVitalityDetail,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // Compact bottom capsule pill to customize Home cards (drag reorder & show/hide)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    onClick = onOpenCardEditor,
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 1.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "编辑卡片",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "编辑卡片",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopHeader(
    connectionState: BleConnectionState,
    isSyncing: Boolean,
    onSyncClick: () -> Unit,
    onConnectClick: () -> Unit,
) {
    val connected = connectionState == BleConnectionState.CONNECTED
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "健康",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        FilledTonalButton(
            onClick = if (connected) onSyncClick else onConnectClick,
            enabled = !isSyncing,
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = when {
                    isSyncing -> "同步中…"
                    connected -> "同步"
                    else -> "连接戒指"
                },
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun ActivitySummaryCard(
    connectionState: BleConnectionState,
    reconnectStatus: String,
    devInfo: DevInfo?,
    battery: BatteryInfo?,
    snapshot: DashboardSnapshot,
    wearStatus: WearStatusSnapshot,
    onOpenActivityRings: () -> Unit,
    onOpenStepsDetail: () -> Unit,
    onOpenDevice: () -> Unit,
) {
    val sport = snapshot.todaySport
    val steps = sport?.steps ?: 0
    val distanceM = sport?.distance ?: 0
    val kcal = ActivityCalculator.caloriesToKcal(sport?.calories ?: 0).roundToInt()
    val goals = snapshot.goals
    val imperialDist = snapshot.userProfile.unitDistance == 1
    val distValueText = if (imperialDist) {
        String.format(Locale.US, "%.2f", distanceM / 1609.344)
    } else {
        String.format(Locale.US, "%.2f", distanceM / 1000.0)
    }
    val distTargetText = if (imperialDist) {
        String.format(Locale.US, "/%.1f英里", goals.targetDistanceMeters / 1609.344)
    } else {
        String.format(Locale.US, "/%.1f公里", goals.targetDistanceMeters / 1000.0)
    }

    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 28.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryStatColumn(
                    color = HealthPalette.Calories,
                    glyph = MetricGlyph.FLAME,
                    label = "卡路里",
                    value = "$kcal",
                    target = "/${goals.targetCaloriesKcal}千卡",
                    onClick = onOpenActivityRings,
                    modifier = Modifier.weight(1f),
                )
                SummaryStatColumn(
                    color = HealthPalette.Steps,
                    glyph = MetricGlyph.STEPS,
                    label = "步数",
                    value = "$steps",
                    target = "/${goals.targetSteps}步",
                    onClick = onOpenStepsDetail,
                    modifier = Modifier.weight(1f),
                )
                SummaryStatColumn(
                    color = HealthPalette.Distance,
                    glyph = MetricGlyph.DISTANCE,
                    label = "距离",
                    value = distValueText,
                    target = distTargetText,
                    onClick = onOpenActivityRings,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(Modifier.height(12.dp))

            val connected = connectionState == BleConnectionState.CONNECTED
            val dotColor = if (connected) HealthPalette.Connected else HealthPalette.Disconnected
            val wearText = when (wearStatus.evaluation.state) {
                WearState.WORN -> "已佩戴"
                WearState.OFF_WRIST -> "已摘下"
                WearState.OFF_CHARGING -> "充电中"
                WearState.UNKNOWN -> ""
            }
            val bound = snapshot.boundDevice
            val statusLine = when (connectionState) {
                BleConnectionState.CONNECTED -> buildString {
                    append(bound?.name ?: "SmartRing")
                    battery?.let { append(" · 电量 ${it.level}%") }
                    if (wearText.isNotEmpty()) append(" · $wearText")
                }
                BleConnectionState.CONNECTING, BleConnectionState.FAKE_CONNECTING -> {
                    reconnectStatus.ifEmpty { "正在连接戒指…" }
                }
                BleConnectionState.DISCONNECTED -> {
                    if (bound != null) "${bound.name} · 未连接" else "未绑定戒指 · 点击前往连接"
                }
            }
            val fwHint = devInfo?.softwareVersion ?: bound?.firmwareVersion.orEmpty()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenDevice)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (fwHint.isNotEmpty() && !connected) {
                        Text(
                            text = "设备",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "设备详情",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStatColumn(
    color: Color,
    glyph: MetricGlyph,
    label: String,
    value: String,
    target: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TonalMetricBadge(color = color, glyph = glyph, size = 20.dp)
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(14.dp),
            )
        }
        AutoFitValueWithUnit(
            value = value,
            style = MaterialTheme.typography.headlineSmall,
            minFontSizeSp = 13f,
        )
        AutoFitSingleLineText(
            text = target,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            minFontSizeSp = 9.5f,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SleepMetricCard(
    snapshot: DashboardSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sleep = snapshot.latestSleep
    ExpressiveCard(
        modifier = modifier.height(190.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricCardHeader(
                    color = HealthPalette.SleepDeep,
                    glyph = MetricGlyph.SLEEP,
                    title = "睡眠",
                )
                if (sleep != null && sleep.totalDuration > 0) {
                    AutoFitValueWithUnit(
                        value = "${sleep.totalDuration / 60}小时${sleep.totalDuration % 60}分",
                        style = MaterialTheme.typography.titleLarge,
                        minFontSizeSp = 15f,
                    )
                    Text(
                        text = sleep.sleepScore?.let { "睡眠评分 $it" } ?: "时长偏短",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "暂无睡眠记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (sleep != null && sleep.totalDuration > 0) {
                    val total = sleep.totalDuration.toFloat().coerceAtLeast(1f)
                    val deepW = (sleep.deepDuration / total).coerceAtLeast(0.02f)
                    val lightW = (sleep.lightDuration / total).coerceAtLeast(0.02f)
                    val remW = (sleep.remDuration / total).coerceAtLeast(0.02f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                    ) {
                        Box(Modifier.weight(deepW).fillMaxHeight().background(HealthPalette.SleepDeep))
                        Box(Modifier.weight(lightW).fillMaxHeight().background(HealthPalette.SleepLight))
                        Box(Modifier.weight(remW).fillMaxHeight().background(HealthPalette.SleepRem))
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                }
                AxisHintRow("有待提高", "优")
            }
        }
    }
}

@Composable
private fun HeartMetricCard(
    liveHeartBpm: Int?,
    snapshot: DashboardSnapshot,
    zone: ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val samples = snapshot.todayHeartSamples
    val latest = samples.lastOrNull()
    val displayBpm = liveHeartBpm ?: latest?.heart ?: snapshot.todayHeart?.avgHeart
    val timeText = when {
        liveHeartBpm != null -> "实时测量中"
        latest != null -> Instant.ofEpochSecond(latest.time).atZone(zone).format(CARD_TIME_FMT)
        snapshot.todayHeart != null -> "今日平均"
        else -> "点击查看与测量"
    }
    val miniPoints = remember(samples) {
        samples.map { row ->
            val lt = Instant.ofEpochSecond(row.time).atZone(zone).toLocalTime()
            TimeValuePoint(minuteOfDay = (lt.hour * 60 + lt.minute).toFloat(), value = row.heart.toFloat())
        }
    }

    ExpressiveCard(
        modifier = modifier.height(190.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MetricCardHeader(
                    color = HealthPalette.Heart,
                    glyph = MetricGlyph.HEART,
                    title = "心率",
                )
                AutoFitValueWithUnit(
                    value = displayBpm?.toString() ?: "--",
                    unit = "次/分",
                    style = MaterialTheme.typography.titleLarge,
                    minFontSizeSp = 15f,
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                MiniDaySparkline(
                    points = miniPoints,
                    color = HealthPalette.Heart,
                    minY = 45f,
                    maxY = 150f,
                    asDotsOnly = false,
                )
                AxisHintRow("00:00", "24:00")
            }
        }
    }
}

@Composable
private fun VitalityMetricCard(
    snapshot: DashboardSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardio = snapshot.cardioLoad
    val score = snapshot.todaySport?.activityScore ?: 0
    val ratio = (cardio.pai7Day.toFloat() / DomainConstants.PAI_WEEKLY_TARGET).coerceIn(0f, 1f)

    ExpressiveCard(
        modifier = modifier.height(190.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MetricCardHeader(
                    color = HealthPalette.Vitality,
                    glyph = MetricGlyph.VITALITY,
                    title = "运动活力",
                )
                AutoFitValueWithUnit(
                    value = "PAI ${cardio.pai7Day}",
                    unit = "/${DomainConstants.PAI_WEEKLY_TARGET}",
                    style = MaterialTheme.typography.titleLarge,
                    minFontSizeSp = 15f,
                )
                Text(
                    text = "今日活动分 $score",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(HealthPalette.Vitality.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio.coerceAtLeast(if (cardio.pai7Day > 0) 0.06f else 0f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(5.dp))
                            .background(HealthPalette.Vitality),
                    )
                }
                AxisHintRow("0", "${DomainConstants.PAI_WEEKLY_TARGET}")
            }
        }
    }
}

@Composable
private fun Spo2MetricCard(
    liveSpo2: Int?,
    snapshot: DashboardSnapshot,
    zone: ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val samples = snapshot.todaySpo2Samples
    val latest = samples.lastOrNull()
    val displaySpo2 = liveSpo2 ?: latest?.spo2 ?: snapshot.todaySpo2?.avgSpo2
    val timeText = when {
        liveSpo2 != null -> "实时测量中"
        latest != null -> Instant.ofEpochSecond(latest.time).atZone(zone).format(CARD_TIME_FMT)
        snapshot.todaySpo2 != null -> "今日平均"
        else -> "点击测血氧"
    }
    val miniPoints = remember(samples) {
        samples.map { row ->
            val lt = Instant.ofEpochSecond(row.time).atZone(zone).toLocalTime()
            TimeValuePoint(minuteOfDay = (lt.hour * 60 + lt.minute).toFloat(), value = row.spo2.toFloat())
        }
    }

    ExpressiveCard(
        modifier = modifier.height(190.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MetricCardHeader(
                    color = HealthPalette.Spo2,
                    glyph = MetricGlyph.SPO2,
                    title = "血氧饱和度",
                )
                AutoFitValueWithUnit(
                    value = displaySpo2?.let { "$it%" } ?: "--%",
                    style = MaterialTheme.typography.titleLarge,
                    minFontSizeSp = 15f,
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                MiniDaySparkline(
                    points = miniPoints,
                    color = HealthPalette.Spo2,
                    minY = 85f,
                    maxY = 100f,
                    asDotsOnly = true,
                )
                AxisHintRow("00:00", "24:00")
            }
        }
    }
}

@Composable
private fun WeightMetricCard(
    snapshot: DashboardSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = snapshot.userProfile
    val currentKg = snapshot.weightHistory.lastOrNull()?.weightKg ?: profile.weightKg.toFloat()
    val imperialWeight = profile.unitWeight == 1
    val weightText = if (imperialWeight) {
        String.format(Locale.US, "%.1f lb", currentKg * 2.20462f)
    } else {
        String.format(Locale.US, "%.1f kg", currentKg)
    }
    val hMeters = (profile.heightCm / 100.0).coerceAtLeast(0.5)
    val bmi = currentKg / (hMeters * hMeters)
    val bmiLabel = when {
        bmi < 18.5 -> "偏轻"
        bmi < 24.0 -> "正常"
        bmi < 28.0 -> "偏胖"
        else -> "超重"
    }
    val bmiFrac = ((bmi - 15.0) / 20.0).toFloat().coerceIn(0.05f, 0.95f)

    ExpressiveCard(
        modifier = modifier.height(190.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MetricCardHeader(
                    color = HealthPalette.Weight,
                    glyph = MetricGlyph.WEIGHT,
                    title = "体重",
                )
                AutoFitValueWithUnit(
                    value = weightText,
                    style = MaterialTheme.typography.titleLarge,
                    minFontSizeSp = 15f,
                )
                Text(
                    text = String.format(Locale.US, "BMI %.1f · %s", bmi, bmiLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                    ) {
                        Box(Modifier.weight(3.5f).fillMaxHeight().background(HealthPalette.Distance.copy(alpha = 0.75f)))
                        Box(Modifier.weight(5.5f).fillMaxHeight().background(HealthPalette.Weight))
                        Box(Modifier.weight(4.0f).fillMaxHeight().background(HealthPalette.ZoneFatBurn.copy(alpha = 0.85f)))
                        Box(Modifier.weight(7.0f).fillMaxHeight().background(HealthPalette.Heart.copy(alpha = 0.85f)))
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width * bmiFrac
                        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = Offset(cx, size.height / 2f))
                        drawCircle(color = HealthPalette.Weight, radius = 3.2.dp.toPx(), center = Offset(cx, size.height / 2f))
                    }
                }
                AxisHintRow("偏轻", "超重")
            }
        }
    }
}

@Composable
private fun SkinTempMetricCard(
    snapshot: DashboardSnapshot,
    wearStatus: WearStatusSnapshot,
    zone: ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tempC = wearStatus.latestTempCelsius ?: snapshot.latestTemp?.temperature
    val tempInstant = wearStatus.latestTempInstant ?: snapshot.latestTemp?.let { Instant.ofEpochSecond(it.time) }
    val fahrenheit = snapshot.userProfile.unitTemp == 1
    val valueText = tempC?.let { c ->
        if (fahrenheit) {
            String.format(Locale.US, "%.1f°F", c * 9.0 / 5.0 + 32.0)
        } else {
            String.format(Locale.US, "%.1f°C", c)
        }
    } ?: "--°C"
    val timeText = tempInstant?.atZone(zone)?.format(CARD_TIME_FMT) ?: "点击测皮温"
    val miniPoints = remember(snapshot.todayTempSamples) {
        snapshot.todayTempSamples.map { row ->
            val lt = Instant.ofEpochSecond(row.time).atZone(zone).toLocalTime()
            TimeValuePoint(minuteOfDay = (lt.hour * 60 + lt.minute).toFloat(), value = row.temperature)
        }
    }

    ExpressiveCard(
        modifier = modifier.height(190.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MetricCardHeader(
                    color = HealthPalette.SkinTemp,
                    glyph = MetricGlyph.TEMP,
                    title = "皮肤温度",
                )
                AutoFitValueWithUnit(
                    value = valueText,
                    style = MaterialTheme.typography.titleLarge,
                    minFontSizeSp = 15f,
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                MiniDaySparkline(
                    points = miniPoints,
                    color = HealthPalette.SkinTemp,
                    minY = 30f,
                    maxY = 38f,
                    asDotsOnly = true,
                )
                AxisHintRow("00:00", "24:00")
            }
        }
    }
}

@Composable
private fun MetricCardHeader(
    color: Color,
    glyph: MetricGlyph,
    title: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            TonalMetricBadge(color = color, glyph = glyph, size = 26.dp)
            Spacer(Modifier.width(6.dp))
            AutoFitSingleLineText(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                minFontSizeSp = 11f,
                modifier = Modifier.weight(1f),
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun AxisHintRow(start: String, end: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(start, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        Text(end, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
    }
}

/**
 * Compact 24-hour mini sparkline / dot-strip for Home metric cards.
 * Missing intervals remain blank (never filled with 0).
 */
@Composable
private fun MiniDaySparkline(
    points: List<TimeValuePoint>,
    color: Color,
    minY: Float,
    maxY: Float,
    asDotsOnly: Boolean,
) {
    val segments = remember(points) { ChartSeriesSplitter.splitByGap(points) }
    val tickColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.18f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp),
    ) {
        val cols = 12
        for (i in 0..cols) {
            val x = size.width * i / cols
            drawLine(
                color = tickColor,
                start = Offset(x, 2f),
                end = Offset(x, size.height - 2f),
                strokeWidth = 1.dp.toPx(),
            )
        }
        val spanY = (maxY - minY).coerceAtLeast(1f)
        fun toOffset(p: TimeValuePoint): Offset {
            val x = (p.minuteOfDay / 1440f).coerceIn(0f, 1f) * size.width
            val y = (1f - ((p.value - minY) / spanY).coerceIn(0f, 1f)) * (size.height - 8f) + 4f
            return Offset(x, y)
        }
        if (asDotsOnly) {
            segments.flatten().forEach { pt ->
                val o = toOffset(pt)
                drawCircle(color = color.copy(alpha = 0.25f), radius = 4.2.dp.toPx(), center = o)
                drawCircle(color = color, radius = 2.4.dp.toPx(), center = o)
            }
        } else {
            segments.forEach { seg ->
                if (seg.size == 1) {
                    val o = toOffset(seg.first())
                    drawCircle(color = color.copy(alpha = 0.25f), radius = 4.2.dp.toPx(), center = o)
                    drawCircle(color = color, radius = 2.4.dp.toPx(), center = o)
                } else {
                    val path = Path()
                    val area = Path()
                    seg.forEachIndexed { idx, pt ->
                        val o = toOffset(pt)
                        if (idx == 0) {
                            path.moveTo(o.x, o.y)
                            area.moveTo(o.x, size.height)
                            area.lineTo(o.x, o.y)
                        } else {
                            path.lineTo(o.x, o.y)
                            area.lineTo(o.x, o.y)
                        }
                        if (idx == seg.lastIndex) {
                            area.lineTo(o.x, size.height)
                            area.close()
                        }
                    }
                    drawPath(
                        path = area,
                        brush = Brush.verticalGradient(
                            colors = listOf(color.copy(alpha = 0.22f), Color.Transparent),
                            startY = 0f,
                            endY = size.height,
                        ),
                    )
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeMetricCardSlot(
    cardId: String,
    liveHeartBpm: Int?,
    liveSpo2: Int?,
    snapshot: DashboardSnapshot,
    wearStatus: WearStatusSnapshot,
    zone: ZoneId,
    onOpenSleepDetail: () -> Unit,
    onOpenHeartDetail: () -> Unit,
    onOpenHrvDetail: () -> Unit,
    onOpenSpo2Detail: () -> Unit,
    onOpenWeightDetail: () -> Unit,
    onOpenTempDetail: () -> Unit,
    onOpenVitalityDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (cardId) {
        "SLEEP" -> SleepMetricCard(snapshot = snapshot, onClick = onOpenSleepDetail, modifier = modifier)
        "HEART" -> HeartMetricCard(liveHeartBpm = liveHeartBpm, snapshot = snapshot, zone = zone, onClick = onOpenHeartDetail, modifier = modifier)
        "HRV" -> HrvMetricCard(snapshot = snapshot, zone = zone, onClick = onOpenHrvDetail, modifier = modifier)
        "SPO2" -> Spo2MetricCard(liveSpo2 = liveSpo2, snapshot = snapshot, zone = zone, onClick = onOpenSpo2Detail, modifier = modifier)
        "WEIGHT" -> WeightMetricCard(snapshot = snapshot, onClick = onOpenWeightDetail, modifier = modifier)
        "TEMP" -> SkinTempMetricCard(snapshot = snapshot, wearStatus = wearStatus, zone = zone, onClick = onOpenTempDetail, modifier = modifier)
        "VITALITY" -> VitalityMetricCard(snapshot = snapshot, onClick = onOpenVitalityDetail, modifier = modifier)
        else -> Spacer(modifier = modifier)
    }
}

@Composable
private fun HrvMetricCard(
    snapshot: DashboardSnapshot,
    zone: ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestSample = snapshot.todayHrvSamples.lastOrNull()
    val displayHrv = latestSample?.hrv ?: snapshot.todayHrv?.avgHrv
    val stressScore = displayHrv?.let { HealthValidator.stressFromRmssd(it.toDouble()) }
    val stressLabel = stressScore?.let {
        when (HealthValidator.classifyStress(it)) {
            StressLevel.RELAXED -> "放松"
            StressLevel.NORMAL -> "正常"
            StressLevel.ELEVATED -> "偏高"
            StressLevel.HIGH -> "高压"
        }
    }
    val timeLabel = latestSample?.let {
        Instant.ofEpochSecond(it.time).atZone(zone).toLocalTime().format(CARD_TIME_FMT)
    }.orEmpty()
    val subtitleText = when {
        stressLabel != null && timeLabel.isNotEmpty() -> "$timeLabel · $stressLabel ${stressScore}分"
        stressLabel != null -> "$stressLabel · ${stressScore}分"
        else -> "点击测 HRV"
    }
    val sparkPoints = remember(snapshot.todayHrvSamples) {
        snapshot.todayHrvSamples.map { row ->
            val lt = Instant.ofEpochSecond(row.time).atZone(zone).toLocalTime()
            TimeValuePoint((lt.hour * 60 + lt.minute).toFloat(), row.hrv.toFloat())
        }
    }

    ExpressiveCard(
        modifier = modifier.height(190.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MetricCardHeader(
                    color = HealthPalette.Hrv,
                    glyph = MetricGlyph.HRV,
                    title = "HRV · 压力",
                )
                AutoFitValueWithUnit(
                    value = displayHrv?.toString() ?: "--",
                    unit = "ms",
                    style = MaterialTheme.typography.titleLarge,
                    minFontSizeSp = 15f,
                )
                AutoFitSingleLineText(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minFontSizeSp = 9.5f,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                MiniDaySparkline(
                    points = sparkPoints,
                    color = HealthPalette.Hrv,
                    minY = 0f,
                    maxY = (sparkPoints.maxOfOrNull { it.value }?.times(1.15f) ?: 100f).coerceAtLeast(100f),
                    asDotsOnly = sparkPoints.size <= 2,
                )
                AxisHintRow("00:00", "24:00")
            }
        }
    }
}
