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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.prefs.WeightEntry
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

private val WEIGHT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM月dd日 HH:mm")

@Composable
fun WeightDetailScreen(
    snapshot: DashboardSnapshot,
    onBack: () -> Unit,
    onRecordWeight: (Float) -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val profile = snapshot.userProfile
    val imperial = profile.unitWeight == 1
    val unitStr = if (imperial) "lb" else "kg"

    fun toDisplay(kg: Float): Float = if (imperial) kg * 2.20462f else kg
    fun fromDisplay(value: Float): Float = if (imperial) value / 2.20462f else value

    var period by remember { mutableStateOf(DetailPeriod.MONTH) }
    var selectedDate by remember { mutableStateOf(todayDate) }
    var scrubbedIdx by remember { mutableStateOf<Int?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val allEntries = remember(snapshot.weightHistory, profile.weightKg) {
        if (snapshot.weightHistory.isNotEmpty()) {
            snapshot.weightHistory
        } else {
            listOf(WeightEntry(Instant.now().epochSecond, profile.weightKg.toFloat()))
        }
    }
    val filteredEntries = remember(allEntries, period, selectedDate) {
        val cutoff = when (period) {
            DetailPeriod.DAY -> selectedDate.minusDays(6)
            DetailPeriod.WEEK -> selectedDate.minusDays(29)
            DetailPeriod.MONTH -> selectedDate.minusDays(364)
        }.atStartOfDay(zone).toEpochSecond()
        allEntries.filter { it.epochSec >= cutoff }.ifEmpty { allEntries.takeLast(1) }
    }

    val currentKg = allEntries.last().weightKg
    val hMeters = (profile.heightCm / 100.0).coerceAtLeast(0.5)
    val bmi = currentKg / (hMeters * hMeters)
    val bmiCategory = when {
        bmi < 18.5 -> "偏轻"
        bmi < 24.0 -> "正常"
        bmi < 28.0 -> "偏胖"
        else -> "超重"
    }
    val idealLowKg = (18.5 * hMeters * hMeters).toFloat()
    val idealHighKg = (23.9 * hMeters * hMeters).toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        ExpressiveDetailTopBar(
            title = "体重",
            selectedDate = selectedDate,
            todayDate = todayDate,
            onBack = onBack,
            onSelectDate = {
                selectedDate = it
                scrubbedIdx = null
            },
            trailingAction = {
                FilledTonalButton(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Text("记体重", style = MaterialTheme.typography.labelMedium)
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
                        scrubbedIdx = null
                    },
                )
            }

            // Headline + Weight Trend Chart Card
            item {
                val scrubbedEntry = scrubbedIdx?.let { filteredEntries.getOrNull(it) }
                ExpressiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 28.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (scrubbedEntry != null) {
                            val dStr = Instant.ofEpochSecond(scrubbedEntry.epochSec).atZone(zone).format(WEIGHT_DATE_FMT)
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f %s", toDisplay(scrubbedEntry.weightKg), unitStr),
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = dStr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            Column {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f", toDisplay(currentKg)),
                                        style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = unitStr,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                                Text(
                                    text = "点击右上角「记体重」记录变化，自动同步到戒指",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        // Weight Trend Line Chart
                        val displayVals = remember(filteredEntries, imperial) {
                            filteredEntries.map { toDisplay(it.weightKg) }
                        }
                        val minV = remember(displayVals) { ((displayVals.minOrNull() ?: 60f) - 4f).coerceAtLeast(15f) }
                        val maxV = remember(displayVals) { (displayVals.maxOrNull() ?: 80f) + 4f }
                        val spanY = (maxV - minV).coerceAtLeast(4f)
                        val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
                        val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        val accentColor = HealthPalette.Weight
                        val crosshairColor = HealthPalette.Crosshair

                        Box(modifier = Modifier.fillMaxWidth().height(190.dp)) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Canvas(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .pointerInput(displayVals) {
                                            detectTapGestures { offset ->
                                                if (displayVals.isEmpty()) return@detectTapGestures
                                                val xs = displayVals.indices.map { i ->
                                                    if (displayVals.size == 1) size.width / 2f
                                                    else (i.toFloat() / displayVals.lastIndex) * size.width
                                                }
                                                scrubbedIdx = findNearestPointIndex(xs, offset.x)
                                            }
                                        }
                                        .pointerInput(displayVals) {
                                            detectHorizontalDragGestures(
                                                onDragEnd = { scrubbedIdx = null },
                                                onDragCancel = { scrubbedIdx = null },
                                                onHorizontalDrag = { change, _ ->
                                                    if (displayVals.isEmpty()) return@detectHorizontalDragGestures
                                                    val xs = displayVals.indices.map { i ->
                                                        if (displayVals.size == 1) size.width / 2f
                                                        else (i.toFloat() / displayVals.lastIndex) * size.width
                                                    }
                                                    scrubbedIdx = findNearestPointIndex(xs, change.position.x)
                                                },
                                            )
                                        },
                                ) {
                                    val topPad = 10.dp.toPx()
                                    val bottomPad = 8.dp.toPx()
                                    val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                                    val baseY = topPad + plotH
                                    for (i in 0..4) {
                                        val y = topPad + plotH * (i / 4f)
                                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                                    }

                                    val pts = displayVals.mapIndexed { i, v ->
                                        val x = if (displayVals.size == 1) size.width / 2f else (i.toFloat() / displayVals.lastIndex) * size.width
                                        val y = topPad + (1f - ((v - minV) / spanY).coerceIn(0f, 1f)) * plotH
                                        Offset(x, y)
                                    }
                                    if (pts.size >= 2) {
                                        val line = Path()
                                        val area = Path()
                                        pts.forEachIndexed { idx, o ->
                                            if (idx == 0) {
                                                line.moveTo(o.x, o.y)
                                                area.moveTo(o.x, baseY)
                                                area.lineTo(o.x, o.y)
                                            } else {
                                                line.lineTo(o.x, o.y)
                                                area.lineTo(o.x, o.y)
                                            }
                                            if (idx == pts.lastIndex) {
                                                area.lineTo(o.x, baseY)
                                                area.close()
                                            }
                                        }
                                        drawPath(
                                            path = area,
                                            brush = Brush.verticalGradient(
                                                colors = listOf(accentColor.copy(alpha = 0.26f), accentColor.copy(alpha = 0.0f)),
                                                startY = topPad,
                                                endY = baseY,
                                            ),
                                        )
                                        drawPath(
                                            path = line,
                                            color = accentColor,
                                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                        )
                                    }
                                    pts.forEach { o ->
                                        drawCircle(color = Color.White, radius = 4.2.dp.toPx(), center = o)
                                        drawCircle(color = accentColor, radius = 2.8.dp.toPx(), center = o)
                                    }
                                    scrubbedIdx?.let { idx ->
                                        val o = pts.getOrNull(idx) ?: return@let
                                        drawLine(crosshairColor, Offset(o.x, topPad), Offset(o.x, baseY), strokeWidth = 1.2.dp.toPx())
                                        drawLine(crosshairColor, Offset(0f, o.y), Offset(size.width, o.y), strokeWidth = 1.2.dp.toPx())
                                        drawCircle(color = Color.White, radius = 5.6.dp.toPx(), center = o)
                                        drawCircle(color = accentColor, radius = 3.8.dp.toPx(), center = o)
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .width(38.dp)
                                        .fillMaxHeight()
                                        .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    horizontalAlignment = Alignment.End,
                                ) {
                                    for (i in 4 downTo 0) {
                                        val v = minV + spanY * (i / 4f)
                                        Text(String.format(Locale.US, "%.0f", v), style = MaterialTheme.typography.labelSmall, color = labelColor)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Body Overview 2x2 Card
            item {
                ExpressiveOverviewCard(
                    accentColor = HealthPalette.Weight,
                    glyph = MetricGlyph.EYE,
                    title = "身体概览",
                    items = listOf(
                        OverviewMetric(String.format(Locale.US, "%.1f", toDisplay(currentKg)), unitStr, "当前体重"),
                        OverviewMetric(String.format(Locale.US, "%.1f", bmi), "", "BMI 指数"),
                        OverviewMetric(bmiCategory, "", "体型评估"),
                        OverviewMetric("${profile.heightCm}", "cm", "当前身高"),
                    ),
                )
            }

            // BMI Color Scale Card
            item {
                val bmiFrac = ((bmi - 15.0) / 20.0).toFloat().coerceIn(0.02f, 0.98f)
                ExpressiveCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TonalMetricBadge(color = HealthPalette.Weight, glyph = MetricGlyph.WEIGHT, size = 30.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("BMI 区间参考", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 4-band BMI scale with marker dot
                        Box(modifier = Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Box(Modifier.weight(3.5f).fillMaxHeight().background(HealthPalette.Distance))
                                Box(Modifier.weight(5.5f).fillMaxHeight().background(HealthPalette.Weight))
                                Box(Modifier.weight(4.0f).fillMaxHeight().background(HealthPalette.ZoneFatBurn))
                                Box(Modifier.weight(7.0f).fillMaxHeight().background(HealthPalette.Heart))
                            }
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = size.width * bmiFrac
                                drawCircle(color = Color.White, radius = 8.dp.toPx(), center = Offset(cx, size.height / 2f))
                                drawCircle(color = HealthPalette.Weight, radius = 5.dp.toPx(), center = Offset(cx, size.height / 2f))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("偏轻 <18.5", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("正常 18.5–23.9", style = MaterialTheme.typography.labelSmall, color = HealthPalette.Weight, fontWeight = FontWeight.SemiBold)
                            Text("偏胖 24–27.9", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("超重 ≥28", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Text(
                            text = String.format(
                                Locale.US,
                                "按身高 %d cm 计算，标准体重区间约为 %.1f – %.1f %s。",
                                profile.heightCm,
                                toDisplay(idealLowKg),
                                toDisplay(idealHighKg),
                                unitStr,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var input by remember { mutableStateOf(String.format(Locale.US, "%.1f", toDisplay(currentKg))) }
        var errorText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("记录今日体重") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            input = it
                            errorText = ""
                        },
                        label = { Text("体重（$unitStr）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = errorText.isNotEmpty(),
                    )
                    if (errorText.isNotEmpty()) {
                        Text(errorText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = input.trim().toFloatOrNull()
                        val kg = parsed?.let(::fromDisplay)
                        if (kg == null || kg !in 20f..300f) {
                            errorText = "请输入有效体重"
                        } else {
                            onRecordWeight(kg)
                            showAddDialog = false
                        }
                    },
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}
