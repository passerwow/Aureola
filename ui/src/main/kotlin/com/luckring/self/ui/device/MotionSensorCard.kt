package com.luckring.self.ui.device

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.ble.LiveMotionSample
import com.luckring.self.domain.HandDirection
import com.luckring.self.domain.MotionDirectionClassifier
import com.luckring.self.domain.MotionFrameState
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.theme.HealthPalette
import java.time.Instant
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.flow.SharedFlow

private const val MAX_WAVE_POINTS = 60

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MotionSensorCard(
    connected: Boolean,
    streaming: Boolean,
    packetCount: Int,
    motionSamples: SharedFlow<LiveMotionSample>,
    onStartMotion: () -> Unit,
    onStopMotion: () -> Unit,
) {
    val classifier = remember { MotionDirectionClassifier() }
    var frameState by remember { mutableStateOf(MotionFrameState()) }
    var showRawMode by remember { mutableStateOf(false) }
    var xHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var yHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var zHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var estimatedHz by remember { mutableDoubleStateOf(0.0) }

    LaunchedEffect(motionSamples, showRawMode) {
        var windowStartMs = 0L
        var windowCount = 0
        motionSamples.collect { sample ->
            val evaluated = classifier.update(
                rawX = sample.x,
                rawY = sample.y,
                rawZ = sample.z,
                timestamp = Instant.ofEpochMilli(sample.timestampMs),
            )
            frameState = evaluated

            val vx = if (showRawMode) sample.x.toFloat() else evaluated.linearX.toFloat()
            val vy = if (showRawMode) sample.y.toFloat() else evaluated.linearY.toFloat()
            val vz = if (showRawMode) sample.z.toFloat() else evaluated.linearZ.toFloat()
            xHistory = (xHistory + vx).takeLast(MAX_WAVE_POINTS)
            yHistory = (yHistory + vy).takeLast(MAX_WAVE_POINTS)
            zHistory = (zHistory + vz).takeLast(MAX_WAVE_POINTS)

            if (windowStartMs == 0L) {
                windowStartMs = sample.timestampMs
            }
            windowCount += 1
            val dtMs = sample.timestampMs - windowStartMs
            if (dtMs >= 1000L) {
                estimatedHz = windowCount * 1000.0 / dtMs
                windowStartMs = sample.timestampMs
                windowCount = 0
            }
        }
    }

    // Auto-stop G-sensor stream when user leaves the Device tab so ring battery is protected.
    DisposableEffect(Unit) {
        onDispose {
            onStopMotion()
        }
    }

    val dir = frameState.direction
    val dirColor = if (dir == HandDirection.STILL) MaterialTheme.colorScheme.onSurfaceVariant else HealthPalette.Steps
    val dirBg = dirColor.copy(alpha = 0.16f)
    val dirFg = dirColor

    val yLimit = remember(showRawMode, xHistory, yHistory, zHistory) {
        if (!showRawMode) {
            val peak = maxOf(
                xHistory.maxOfOrNull { abs(it) } ?: 0f,
                yHistory.maxOfOrNull { abs(it) } ?: 0f,
                zHistory.maxOfOrNull { abs(it) } ?: 0f,
                1.5f,
            )
            ceil(peak.toDouble()).toFloat().coerceIn(2f, 4f)
        } else {
            val peak = maxOf(
                xHistory.maxOfOrNull { abs(it) } ?: 0f,
                yHistory.maxOfOrNull { abs(it) } ?: 0f,
                zHistory.maxOfOrNull { abs(it) } ?: 0f,
                500f,
            )
            (ceil(peak / 500.0) * 500.0).toFloat().coerceAtLeast(1000f)
        }
    }

    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "三轴传感器实时波形与手部方向",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val statusLabel = if (streaming) {
                    String.format("采集中 · %.0fHz", estimatedHz)
                } else {
                    "未开启"
                }
                val stColor = if (streaming) HealthPalette.Steps else MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = stColor,
                    modifier = Modifier
                        .background(
                            stColor.copy(alpha = 0.16f),
                            RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            Text(
                text = "动感小游戏使用的是戒指内置的三轴重力加速度传感器（非陀螺仪），可实时感知倾斜与挥手方向。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Prominent live direction banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(dirBg, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dir.arrow,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = dirFg,
                    )
                    Column {
                        Text(
                            text = "手部移动方向：${dir.label}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = dirFg,
                        )
                        val strength = if (dir == HandDirection.STILL) {
                            "平稳待机"
                        } else {
                            String.format("峰值加速度 %.2fg", frameState.peakG)
                        }
                        Text(
                            text = strength,
                            style = MaterialTheme.typography.bodySmall,
                            color = dirFg.copy(alpha = 0.85f),
                        )
                    }
                }
                Text(
                    text = "#$packetCount",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelSmall,
                    color = dirFg.copy(alpha = 0.7f),
                )
            }

            if (frameState.recentEvents.isNotEmpty()) {
                val recentText = frameState.recentEvents.takeLast(5).joinToString(" → ") { it.direction.label }
                Text(
                    text = "最近动作：$recentText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            // Mode toggle chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showRawMode,
                    onClick = {
                        showRawMode = false
                        xHistory = emptyList()
                        yHistory = emptyList()
                        zHistory = emptyList()
                    },
                    label = { Text("去重力动态(g)", fontSize = 12.sp) },
                )
                FilterChip(
                    selected = showRawMode,
                    onClick = {
                        showRawMode = true
                        xHistory = emptyList()
                        yHistory = emptyList()
                        zHistory = emptyList()
                    },
                    label = { Text("原始三轴值", fontSize = 12.sp) },
                )
            }

            // 3 stacked real-time dot-wave charts (Red X, Green Y, Blue Z)
            AxisDotWaveChart(
                label = "X",
                color = Color(0xFFE53935),
                values = xHistory,
                yLimit = yLimit,
                showDecimal = !showRawMode,
            )
            AxisDotWaveChart(
                label = "Y",
                color = Color(0xFF43A047),
                values = yHistory,
                yLimit = yLimit,
                showDecimal = !showRawMode,
            )
            AxisDotWaveChart(
                label = "Z",
                color = Color(0xFF1E88E5),
                values = zHistory,
                yLimit = yLimit,
                showDecimal = !showRawMode,
            )

            Text(
                text = String.format(
                    "原始 X=%d  Y=%d  Z=%d  |  动态 X=%+.2fg  Y=%+.2fg  Z=%+.2fg",
                    frameState.rawX,
                    frameState.rawY,
                    frameState.rawZ,
                    frameState.linearX,
                    frameState.linearY,
                    frameState.linearZ,
                ),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = {
                        classifier.reset()
                        xHistory = emptyList()
                        yHistory = emptyList()
                        zHistory = emptyList()
                        onStartMotion()
                    },
                    enabled = connected && !streaming,
                ) {
                    Text("开启三轴实时流")
                }
                OutlinedButton(
                    onClick = onStopMotion,
                    enabled = connected && streaming,
                ) {
                    Text("停止")
                }
                OutlinedButton(
                    onClick = {
                        classifier.reset()
                        frameState = MotionFrameState()
                        xHistory = emptyList()
                        yHistory = emptyList()
                        zHistory = emptyList()
                    },
                    enabled = streaming,
                ) {
                    Text("归零校准")
                }
            }
        }
    }
}

@Composable
private fun AxisDotWaveChart(
    label: String,
    color: Color,
    values: List<Float>,
    yLimit: Float,
    showDecimal: Boolean,
) {
    val topLabel = formatTick(yLimit, showDecimal)
    val midPosLabel = formatTick(yLimit / 2f, showDecimal)
    val midNegLabel = formatTick(-yLimit / 2f, showDecimal)
    val botLabel = formatTick(-yLimit, showDecimal)

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(color),
            )
            Text(
                text = " $label",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .width(34.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(topLabel, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(midPosLabel, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("0", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(midNegLabel, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(botLabel, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 6.dp),
            ) {
                val w = size.width
                val h = size.height
                val gridColor = Color(0xFFE0E0E0)
                val zeroColor = Color(0xFFBDBDBD)

                // 5 horizontal gridlines (+max, +half, 0, -half, -max)
                for (row in 0..4) {
                    val y = h * row / 4f
                    drawLine(
                        color = if (row == 2) zeroColor else gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (row == 2) 1.5f else 1f,
                    )
                }

                if (values.isNotEmpty() && yLimit > 0f) {
                    val stepX = if (MAX_WAVE_POINTS > 1) w / (MAX_WAVE_POINTS - 1) else w
                    val startSlot = MAX_WAVE_POINTS - values.size
                    val dotRadius = 3.2f
                    values.forEachIndexed { idx, v ->
                        val clamped = v.coerceIn(-yLimit, yLimit)
                        val x = (startSlot + idx) * stepX
                        val y = h / 2f - (clamped / yLimit) * (h / 2f - dotRadius)
                        drawCircle(
                            color = color,
                            radius = dotRadius,
                            center = Offset(x, y),
                        )
                    }
                }
            }
        }
    }
}

private fun formatTick(value: Float, showDecimal: Boolean): String =
    if (showDecimal) {
        if (value == value.toInt().toFloat()) value.toInt().toString() else String.format("%.1f", value)
    } else {
        value.toInt().toString()
    }
