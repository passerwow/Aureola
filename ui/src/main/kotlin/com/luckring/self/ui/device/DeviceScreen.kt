package com.luckring.self.ui.device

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.WearStatusSnapshot
import com.luckring.self.domain.WearState
import com.luckring.self.protocol.payload.AutoMonitorConfig
import com.luckring.self.protocol.payload.BatteryInfo
import com.luckring.self.protocol.payload.DevInfo
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.device.ring3d.Ring3DHeroView
import com.luckring.self.ui.theme.HealthPalette

@Composable
fun DeviceScreen(
    connectionState: BleConnectionState,
    reconnectStatus: String,
    devInfo: DevInfo?,
    battery: BatteryInfo?,
    autoMonitorConfig: AutoMonitorConfig?,
    snapshot: DashboardSnapshot,
    wearStatus: WearStatusSnapshot,
    keepAliveRunning: Boolean,
    onOpenAddDevice: () -> Unit,
    onSyncHistory: () -> Unit,
    onReconnect: () -> Unit,
    onOpenHealthSettings: () -> Unit,
    onOpenSensors: () -> Unit,
    onOpenKeepAlive: () -> Unit,
    onOpenDeviceInfo: () -> Unit,
) {
    val connected = connectionState == BleConnectionState.CONNECTED
    val bound = snapshot.boundDevice

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top header: title + top-right '+' (exclusive entry point for adding a new device)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "穿戴设备",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                FilledTonalIconButton(
                    onClick = onOpenAddDevice,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "添加设备",
                    )
                }
            }
        }

        // Hero section: High-precision 3D SmartRing with gyroscope rotation (left) + status & action pill (right)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.50f)
                        .height(192.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Ring3DHeroView(
                        connected = connected,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Column(
                    modifier = Modifier.weight(0.50f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = bound?.name ?: "未绑定戒指",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val stateLabel = when (connectionState) {
                        BleConnectionState.CONNECTED -> "已连接"
                        BleConnectionState.CONNECTING, BleConnectionState.FAKE_CONNECTING -> "连接中…"
                        BleConnectionState.DISCONNECTED -> if (bound != null) "未连接" else "点击右上角 + 添加"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (connected) HealthPalette.Connected else HealthPalette.Disconnected),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stateLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (bound != null) {
                        val wearTag = when (wearStatus.evaluation.state) {
                            WearState.WORN -> "已佩戴"
                            WearState.OFF_WRIST -> "已摘下"
                            WearState.OFF_CHARGING -> "充电中"
                            WearState.UNKNOWN -> ""
                        }
                        val batText = battery?.let { b ->
                            buildString {
                                append("电量 ${b.level}%")
                                if (b.chargerStatus == 1) append(" · 充电中")
                                else if (wearTag.isNotEmpty()) append(" · $wearTag")
                            }
                        } ?: if (wearTag.isNotEmpty()) wearTag else "电量待读取"
                        Text(
                            text = batText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    if (reconnectStatus.isNotEmpty() && !connected) {
                        Text(
                            text = reconnectStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = when {
                            connected -> onSyncHistory
                            bound != null -> onReconnect
                            else -> onOpenAddDevice
                        },
                        enabled = !snapshot.syncStatus.isSyncing,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = when {
                                snapshot.syncStatus.isSyncing -> "同步中…"
                                connected -> "同步"
                                bound != null -> "重连"
                                else -> "添加设备"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Grouped device settings list (all detailed device tools organized into dedicated secondary screens)
        item {
            val autoSubtitle = autoMonitorConfig?.let { cfg ->
                val hrStr = if (cfg.hrEnabled) "心率 ${cfg.intervalMinutes} 分钟" else "心率已关"
                val o2Str = if (cfg.spo2Enabled) "血氧开" else "血氧关"
                "$hrStr · $o2Str"
            } ?: "自动心率与血氧监测频率"

            val wearSubtitle = when (wearStatus.evaluation.state) {
                WearState.WORN -> "已佩戴 · 皮肤温度与三轴传感"
                WearState.OFF_WRIST -> "已摘下 · 皮肤温度与三轴传感"
                WearState.OFF_CHARGING -> "充电中 · 皮肤温度与三轴传感"
                WearState.UNKNOWN -> "无感佩戴 · 皮肤温度 · 三轴波形"
            }

            val fwSubtitle = devInfo?.softwareVersion ?: bound?.firmwareVersion?.takeIf { it.isNotEmpty() } ?: "固件、地址与连接管理"

            ExpressiveCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 28.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DeviceSettingsRow(
                        icon = Icons.Filled.Favorite,
                        badgeColor = HealthPalette.Heart,
                        title = "运动健康设置",
                        subtitle = autoSubtitle,
                        onClick = onOpenHealthSettings,
                    )
                    RowDivider()
                    DeviceSettingsRow(
                        icon = Icons.Filled.Settings,
                        badgeColor = HealthPalette.Distance,
                        title = "佩戴与传感检测",
                        subtitle = wearSubtitle,
                        onClick = onOpenSensors,
                    )
                    RowDivider()
                    DeviceSettingsRow(
                        icon = Icons.Filled.Notifications,
                        badgeColor = HealthPalette.Steps,
                        title = "后台保活设置",
                        subtitle = if (keepAliveRunning) "常驻运行中 · 每 15 分钟自动同步" else "未开启 · 锁屏保持连接与同步",
                        onClick = onOpenKeepAlive,
                    )
                    RowDivider()
                    DeviceSettingsRow(
                        icon = Icons.Filled.Info,
                        badgeColor = HealthPalette.SleepDeep,
                        title = "设备信息与管理",
                        subtitle = fwSubtitle,
                        onClick = onOpenDeviceInfo,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceSettingsRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(badgeColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 70.dp, end = 18.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    )
}
