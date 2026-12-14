package com.luckring.self.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.domain.ActivityCalculator
import com.luckring.self.domain.DomainConstants
import com.luckring.self.domain.PeriodAggregator
import com.luckring.self.domain.RingProgress
import com.luckring.self.ui.components.AutoFitValueWithUnit
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.components.ExpressiveDetailTopBar
import com.luckring.self.ui.components.ExpressiveStadiumRings
import com.luckring.self.ui.components.MetricGlyph
import com.luckring.self.ui.components.MiniConcentricRings
import com.luckring.self.ui.components.TonalMetricBadge
import com.luckring.self.ui.theme.HealthPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ActivityRingsDetailScreen(
    connectionState: BleConnectionState,
    snapshot: DashboardSnapshot,
    onBack: () -> Unit,
    onSyncClick: () -> Unit,
    onOpenStepsDetail: () -> Unit,
    onOpenVitalityDetail: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val connected = connectionState == BleConnectionState.CONNECTED
    val goals = snapshot.goals
    val targets = remember(goals) { goals.toActivityTargets() }
    val imperialDist = snapshot.userProfile.unitDistance == 1
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardBgColor = if (isDark) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLowest

    var selectedDate by remember { mutableStateOf(todayDate) }

    val sportsByDate = remember(snapshot.recentSports) {
        snapshot.recentSports.associateBy { row ->
            Instant.ofEpochSecond(row.date).atZone(zone).toLocalDate()
        }
    }

    // 7-day window ending on today (or selectedDate if earlier than 6 days ago)
    val weekDates = remember(selectedDate, todayDate) {
        val windowEnd = if (selectedDate.isBefore(todayDate.minusDays(6))) selectedDate.plusDays(6).coerceAtMost(todayDate) else todayDate
        PeriodAggregator.dateRange(windowEnd, 7)
    }

    val selectedSport = sportsByDate[selectedDate]
    val selectedSteps = selectedSport?.steps ?: 0
    val selectedDistM = selectedSport?.distance ?: 0
    val selectedKcal = ActivityCalculator.caloriesToKcal(selectedSport?.calories ?: 0)
    val selectedProgress = remember(selectedSteps, selectedDistM, selectedSport?.calories, targets) {
        ActivityCalculator.ringProgressUnclamped(
            steps = selectedSteps,
            distanceMeters = selectedDistM,
            caloriesCal = selectedSport?.calories ?: 0,
            targets = targets,
        )
    }

    val weekCalories = remember(weekDates, sportsByDate) {
        weekDates.map { d -> ActivityCalculator.caloriesToKcal(sportsByDate[d]?.calories ?: 0) }
    }
    val weekSteps = remember(weekDates, sportsByDate) {
        weekDates.map { d -> (sportsByDate[d]?.steps ?: 0).toDouble() }
    }
    val weekDistDisplay = remember(weekDates, sportsByDate, imperialDist) {
        weekDates.map { d ->
            val m = sportsByDate[d]?.distance ?: 0
            if (imperialDist) m / 1609.344 else m / 1000.0
        }
    }
    val activeDayCount = weekDates.count { sportsByDate[it] != null }.coerceAtLeast(1)
    val avgWeekKcal = (weekCalories.sum() / activeDayCount).roundToInt()
    val avgWeekSteps = (weekSteps.sum() / activeDayCount).roundToInt()
    val avgWeekDist = weekDistDisplay.sum() / activeDayCount

    val distUnit = if (imperialDist) "英里" else "公里"
    val targetDistDisplay = if (imperialDist) goals.targetDistanceMeters / 1609.344 else goals.targetDistanceMeters / 1000.0
    val selectedDistDisplay = if (imperialDist) selectedDistM / 1609.344 else selectedDistM / 1000.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ExpressiveDetailTopBar(
            title = "活力指标",
            selectedDate = selectedDate,
            todayDate = todayDate,
            onBack = onBack,
            onSelectDate = { selectedDate = it },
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
            // 7-day mini concentric ring calendar strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    weekDates.forEach { d ->
                        val row = sportsByDate[d]
                        val prog = if (row != null) {
                            ActivityCalculator.ringProgressUnclamped(row.steps, row.distance, row.calories, targets)
                        } else {
                            RingProgress(0.0, 0.0, 0.0)
                        }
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
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedDate = d }
                                .padding(vertical = 4.dp),
                        ) {
                            Text(
                                text = weekday,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                            )
                            MiniConcentricRings(progress = prog, modifier = Modifier.size(32.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent,
                            ) {
                                Text(
                                    text = "${d.dayOfMonth}",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Hero Hatched Stadium 3-Ring Card + 3-column readout
            item {
                ExpressiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 28.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(242.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ExpressiveStadiumRings(
                                progress = selectedProgress,
                                haloColor = cardBgColor,
                                modifier = Modifier.size(236.dp),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RingHeroReadout(
                                color = HealthPalette.RingCalories,
                                glyph = MetricGlyph.FLAME,
                                label = "卡路里(千卡)",
                                value = "${selectedKcal.roundToInt()}",
                                target = "/${goals.targetCaloriesKcal}",
                                modifier = Modifier.weight(1f),
                            )
                            RingHeroReadout(
                                color = HealthPalette.RingSteps,
                                glyph = MetricGlyph.STEPS,
                                label = "步数(步)",
                                value = "$selectedSteps",
                                target = "/${goals.targetSteps}",
                                modifier = Modifier.weight(1f),
                            )
                            RingHeroReadout(
                                color = HealthPalette.RingDistance,
                                glyph = MetricGlyph.DISTANCE,
                                label = "距离($distUnit)",
                                value = String.format(Locale.US, "%.2f", selectedDistDisplay),
                                target = String.format(Locale.US, "/%.1f", targetDistDisplay),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Card 1: Calories 7-day goal bar chart
            item {
                WeeklyGoalMetricCard(
                    color = HealthPalette.Calories,
                    glyph = MetricGlyph.FLAME,
                    title = "卡路里（千卡）",
                    primaryValue = "${selectedKcal.roundToInt()}",
                    primaryLabel = "当日消耗",
                    secondaryValue = "$avgWeekKcal",
                    secondaryLabel = "近7日日均",
                    dates = weekDates,
                    values = weekCalories,
                    targetValue = goals.targetCaloriesKcal.toDouble(),
                    selectedDate = selectedDate,
                    onSelectDate = { selectedDate = it },
                    onHeaderClick = onOpenStepsDetail,
                )
            }

            // Card 2: Steps 7-day goal bar chart
            item {
                WeeklyGoalMetricCard(
                    color = HealthPalette.Steps,
                    glyph = MetricGlyph.STEPS,
                    title = "步数（步）",
                    primaryValue = "$selectedSteps",
                    primaryLabel = "当日步数",
                    secondaryValue = "$avgWeekSteps",
                    secondaryLabel = "近7日日均",
                    dates = weekDates,
                    values = weekSteps,
                    targetValue = goals.targetSteps.toDouble(),
                    selectedDate = selectedDate,
                    onSelectDate = { selectedDate = it },
                    onHeaderClick = onOpenStepsDetail,
                )
            }

            // Card 3: Distance 7-day goal bar chart (replacing 活动时长 with 距离)
            item {
                WeeklyGoalMetricCard(
                    color = HealthPalette.Distance,
                    glyph = MetricGlyph.DISTANCE,
                    title = "距离（$distUnit）",
                    primaryValue = String.format(Locale.US, "%.2f", selectedDistDisplay),
                    primaryLabel = "当日距离",
                    secondaryValue = String.format(Locale.US, "%.2f", avgWeekDist),
                    secondaryLabel = "近7日日均",
                    dates = weekDates,
                    values = weekDistDisplay,
                    targetValue = targetDistDisplay,
                    selectedDate = selectedDate,
                    yTickFormatter = { v -> String.format(Locale.US, "%.1f", v) },
                    onSelectDate = { selectedDate = it },
                    onHeaderClick = onOpenStepsDetail,
                )
            }

            // Card 4: Other metrics (Activity score & Cardio PAI)
            item {
                val score = selectedSport?.activityScore ?: 0
                val cardio = snapshot.cardioLoad
                ExpressiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenVitalityDetail,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TonalMetricBadge(color = HealthPalette.Vitality, glyph = MetricGlyph.VITALITY, size = 30.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("其他数据", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$score",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                )
                                Text("当日活动分（/100）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${cardio.pai7Day}",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                )
                                Text("7日 PAI（/${DomainConstants.PAI_WEEKLY_TARGET}）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RingHeroReadout(
    color: Color,
    glyph: MetricGlyph,
    label: String,
    value: String,
    target: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TonalMetricBadge(color = color, glyph = glyph, size = 18.dp)
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        AutoFitValueWithUnit(
            value = value,
            unit = target,
            style = MaterialTheme.typography.titleMedium,
            minFontSizeSp = 13f,
        )
    }
}

@Composable
private fun WeeklyGoalMetricCard(
    color: Color,
    glyph: MetricGlyph,
    title: String,
    primaryValue: String,
    primaryLabel: String,
    secondaryValue: String,
    secondaryLabel: String,
    dates: List<LocalDate>,
    values: List<Double>,
    targetValue: Double,
    selectedDate: LocalDate,
    yTickFormatter: (Double) -> String = { v -> String.format(Locale.US, "%.0f", v) },
    onSelectDate: (LocalDate) -> Unit,
    onHeaderClick: () -> Unit,
) {
    ExpressiveCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onHeaderClick),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TonalMetricBadge(color = color, glyph = glyph, size = 28.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AutoFitValueWithUnit(
                        value = primaryValue,
                        style = MaterialTheme.typography.headlineSmall,
                        minFontSizeSp = 16f,
                    )
                    Text(primaryLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(modifier = Modifier.weight(1f)) {
                    AutoFitValueWithUnit(
                        value = secondaryValue,
                        style = MaterialTheme.typography.headlineSmall,
                        minFontSizeSp = 16f,
                    )
                    Text(secondaryLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            ExpressiveGoalWeekBarChart(
                dates = dates,
                values = values,
                targetValue = targetValue,
                selectedDate = selectedDate,
                accentColor = color,
                yTickFormatter = yTickFormatter,
                onSelectDate = onSelectDate,
            )
        }
    }
}
