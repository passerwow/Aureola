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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.domain.DomainConstants
import com.luckring.self.domain.PeriodAggregator
import com.luckring.self.domain.UnitFormatter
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

@Composable
fun VitalityDetailScreen(
    snapshot: DashboardSnapshot,
    onBack: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val userAge = UnitFormatter.calculateAgeYears(snapshot.userProfile.birthYear, todayDate.year)
    val maxHr = 220 - userAge

    var period by remember { mutableStateOf(DetailPeriod.DAY) }
    var selectedDate by remember { mutableStateOf(todayDate) }
    var scrubbedIndex by remember { mutableStateOf<Int?>(null) }

    val sportsByDate = remember(snapshot.recentSports) {
        snapshot.recentSports.associateBy { Instant.ofEpochSecond(it.date).atZone(zone).toLocalDate() }
    }
    val chartDays = if (period == DetailPeriod.MONTH) 30 else 7
    val chartDates = remember(selectedDate, chartDays) {
        PeriodAggregator.dateRange(selectedDate, chartDays)
    }
    val scoreSeries = remember(chartDates, sportsByDate) {
        chartDates.map { d -> sportsByDate[d]?.activityScore ?: -1 }
    }
    val validIndices = remember(scoreSeries) { scoreSeries.indices.filter { scoreSeries[it] >= 0 } }
    val cardio = snapshot.cardioLoad
    val selectedScore = sportsByDate[selectedDate]?.activityScore ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ExpressiveDetailTopBar(
            title = "运动活力",
            selectedDate = selectedDate,
            todayDate = todayDate,
            onBack = onBack,
            onSelectDate = {
                selectedDate = it
                scrubbedIndex = null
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
                        scrubbedIndex = null
                    },
                )
            }

            // Headline + Interactive Activity Score Bar Chart
            item {
                val scrubDate = scrubbedIndex?.let { chartDates.getOrNull(it) }
                val scrubVal = scrubbedIndex?.let { scoreSeries.getOrNull(it) }?.takeIf { it >= 0 }
                val avgScore = scoreSeries.filter { it >= 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()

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
                            if (scrubDate != null && scrubVal != null) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                text = "$scrubVal",
                                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = "活动分",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(bottom = 3.dp),
                                            )
                                        }
                                        Text(
                                            text = "${scrubDate.monthValue}月${scrubDate.dayOfMonth}日",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                Column {
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            text = if (period == DetailPeriod.DAY) "$selectedScore" else (avgScore?.toString() ?: "--"),
                                            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "分",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 6.dp),
                                        )
                                    }
                                    Text(
                                        text = when (period) {
                                            DetailPeriod.DAY -> "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 · 活动评分"
                                            DetailPeriod.WEEK -> "近7日日均活动评分"
                                            DetailPeriod.MONTH -> "近30日日均活动评分"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = HealthPalette.Vitality.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = "PAI ${cardio.pai7Day}/${DomainConstants.PAI_WEEKLY_TARGET}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = HealthPalette.Vitality,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }

                        // Activity Score Bar Chart (0..100)
                        val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
                        val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        val barColor = HealthPalette.Vitality
                        val crosshairColor = HealthPalette.Crosshair

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(scoreSeries, validIndices) {
                                                detectTapGestures { offset ->
                                                    if (validIndices.isEmpty()) return@detectTapGestures
                                                    val slotW = size.width / scoreSeries.size
                                                    val xs = validIndices.map { (it + 0.5f) * slotW }
                                                    scrubbedIndex = findNearestPointIndex(xs, offset.x)?.let { validIndices[it] }
                                                }
                                            }
                                            .pointerInput(scoreSeries, validIndices) {
                                                detectHorizontalDragGestures(
                                                    onDragEnd = { scrubbedIndex = null },
                                                    onDragCancel = { scrubbedIndex = null },
                                                    onHorizontalDrag = { change, _ ->
                                                        if (validIndices.isEmpty()) return@detectHorizontalDragGestures
                                                        val slotW = size.width / scoreSeries.size
                                                        val xs = validIndices.map { (it + 0.5f) * slotW }
                                                        scrubbedIndex = findNearestPointIndex(xs, change.position.x)?.let { validIndices[it] }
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
                                        // 60-score baseline
                                        val y60 = topPad + plotH * 0.40f
                                        drawLine(
                                            color = barColor.copy(alpha = 0.45f),
                                            start = Offset(0f, y60),
                                            end = Offset(size.width, y60),
                                            strokeWidth = 1.1.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                                        )
                                        val slotW = size.width / scoreSeries.size.coerceAtLeast(1)
                                        val barW = (slotW * 0.48f).coerceIn(4.dp.toPx(), 18.dp.toPx())
                                        validIndices.forEach { i ->
                                            val v = scoreSeries[i].coerceIn(0, 100)
                                            if (v == 0) return@forEach
                                            val cx = (i + 0.5f) * slotW
                                            val h = ((v / 100f) * plotH).coerceAtLeast(4.dp.toPx())
                                            val isSel = scrubbedIndex == i
                                            if (isSel) {
                                                drawLine(crosshairColor, Offset(cx, topPad), Offset(cx, baseY), strokeWidth = 1.2.dp.toPx())
                                            }
                                            drawRoundRect(
                                                color = if (isSel) barColor else barColor.copy(alpha = 0.82f),
                                                topLeft = Offset(cx - barW / 2f, (baseY - h).coerceAtLeast(topPad)),
                                                size = Size(barW, h),
                                                cornerRadius = CornerRadius(barW / 2.5f, barW / 2.5f),
                                            )
                                        }
                                    }
                                    if (validIndices.isEmpty()) {
                                        Text(
                                            text = "暂无活动评分记录",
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
                                    listOf("100", "75", "50", "25", "0").forEach { t ->
                                        Text(t, style = MaterialTheme.typography.labelSmall, color = labelColor)
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(end = 34.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(chartDates.firstOrNull()?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: "", style = MaterialTheme.typography.labelSmall, color = labelColor)
                            Text(chartDates.getOrNull(chartDates.size / 2)?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: "", style = MaterialTheme.typography.labelSmall, color = labelColor)
                            Text(chartDates.lastOrNull()?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: "", style = MaterialTheme.typography.labelSmall, color = labelColor)
                        }
                    }
                }
            }

            // Overview 2x2 Card
            item {
                ExpressiveOverviewCard(
                    accentColor = HealthPalette.Vitality,
                    glyph = MetricGlyph.EYE,
                    title = "心肺与活力概览",
                    items = listOf(
                        OverviewMetric("${cardio.pai7Day}", "/${DomainConstants.PAI_WEEKLY_TARGET}", "7日滚动 PAI"),
                        OverviewMetric("+${cardio.todayPai}", "", "今日新增 PAI"),
                        OverviewMetric("${cardio.whoEquivalentMinutes7Day}", "分钟", "世卫等效中高强度"),
                        OverviewMetric("$selectedScore", "分", "当日活动评分"),
                    ),
                )
            }

            // WHO Intensity Breakdown Card
            item {
                val whoRatio = (cardio.whoEquivalentMinutes7Day.toFloat() / DomainConstants.WHO_WEEKLY_TARGET_MINUTES).coerceIn(0f, 1f)
                ExpressiveCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TonalMetricBadge(color = HealthPalette.Vitality, glyph = MetricGlyph.PIE, size = 30.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("世卫运动强度分布", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("本周达标进度", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "${cardio.whoEquivalentMinutes7Day} / ${DomainConstants.WHO_WEEKLY_TARGET_MINUTES} 分钟",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = HealthPalette.Vitality,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { whoRatio },
                            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                            color = HealthPalette.Vitality,
                            trackColor = HealthPalette.Vitality.copy(alpha = 0.16f),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(HealthPalette.ZoneFatBurn))
                                Spacer(Modifier.width(6.dp))
                                Text("中等强度：${cardio.moderateMinutes7Day} 分钟", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(HealthPalette.ZoneAnaerobic))
                                Spacer(Modifier.width(6.dp))
                                Text("高强度：${cardio.vigorousMinutes7Day} 分钟 (×2)", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(
                            text = "按 $userAge 岁（估算最大心率 $maxHr 次/分）计算，每 1 分钟高强度折算 2 分钟中等强度。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
