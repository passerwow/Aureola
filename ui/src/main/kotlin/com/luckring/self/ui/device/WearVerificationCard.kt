package com.luckring.self.ui.device

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.luckring.self.data.WearStatusSnapshot
import com.luckring.self.domain.WearConfidence
import com.luckring.self.domain.WearState
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.theme.HealthPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val WEAR_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WearVerificationCard(
    connected: Boolean,
    wearStatus: WearStatusSnapshot,
    tempStatus: String,
    onStartRealTemp: () -> Unit,
    onStopRealTemp: () -> Unit,
    onRunShortOpticalProbe: () -> Unit,
) {
    val eval = wearStatus.evaluation
    val (verdictLabel, badgeColor) = when (eval.state) {
        WearState.WORN -> "佩戴中" to HealthPalette.Steps
        WearState.OFF_CHARGING -> "充电中（未佩戴）" to HealthPalette.Distance
        WearState.OFF_WRIST -> "疑似已摘下" to HealthPalette.Heart
        WearState.UNKNOWN -> "待确认" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val badgeBg = badgeColor.copy(alpha = 0.16f)
    val badgeFg = badgeColor
    val confidenceLabel = when (eval.confidence) {
        WearConfidence.HIGH -> "高可信"
        WearConfidence.MEDIUM -> "中可信"
        WearConfidence.LOW -> "待探测"
    }

    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "低功耗佩戴检测验证",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "$verdictLabel · $confidenceLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeFg,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(badgeBg, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            Text(
                text = eval.reason,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )

            val hwWearText = wearStatus.latestHardwareWear?.let { ev ->
                val t = Instant.ofEpochMilli(ev.timestampMs).atZone(ZoneId.systemDefault()).format(WEAR_TIME_FMT)
                "${if (ev.worn) "已佩戴" else "已摘下"}（$t）"
            } ?: "等待戴上/摘下动作自动触发"
            Text(
                text = "固件原生佩戴事件（零耗电推送）：$hwWearText",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )

            if (wearStatus.wearEventHistory.isNotEmpty()) {
                val recentLog = wearStatus.wearEventHistory.takeLast(5).joinToString(" → ") { ev ->
                    val t = Instant.ofEpochMilli(ev.timestampMs).atZone(ZoneId.systemDefault()).format(WEAR_TIME_FMT)
                    "$t ${if (ev.worn) "戴上" else "摘下"}"
                }
                Text(
                    text = "最近切换：$recentLog",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = "被动信号汇总：${eval.passiveSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val tempReadout = wearStatus.latestTempCelsius?.let { String.format("%.1f℃", it) } ?: "--"
            Text(
                text = "皮肤温度：$tempReadout（状态：$tempStatus）",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "短时光学探测：${wearStatus.opticalProbe.message}",
                style = MaterialTheme.typography.bodySmall,
            )

            wearStatus.capabilities?.let { caps ->
                val capParts = buildList {
                    if (caps.hasTemperature) add("皮肤温度")
                    if (caps.hasHrv) add("HRV")
                    if (caps.hasO2) add("血氧")
                    if (caps.hasGesture) add("手势")
                    if (!caps.hasNotify && !caps.hasIncomingCall) add("无提醒震动/屏幕")
                }
                Text(
                    text = "戒指硬件能力：${capParts.joinToString(" · ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FlowRow(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = onStartRealTemp,
                    enabled = connected,
                ) {
                    Text("单次测温(自动停)")
                }
                OutlinedButton(
                    onClick = onStopRealTemp,
                    enabled = connected,
                ) {
                    Text("停测温度")
                }
                Button(
                    onClick = onRunShortOpticalProbe,
                    enabled = connected && !wearStatus.opticalProbe.running,
                ) {
                    Text(if (wearStatus.opticalProbe.running) "探测中..." else "短时光学探测(28秒)")
                }
            }

            Text(
                text = "实测建议：无需点任何按钮，直接戴上或摘下戒指观察上方「固件原生佩戴事件」是否 1~3 秒自动切换；也可点「短时光学探测」对比戴手(约22秒出心率)与摘下(约1秒自动停)。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
