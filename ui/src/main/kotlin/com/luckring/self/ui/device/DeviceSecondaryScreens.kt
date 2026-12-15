package com.luckring.self.ui.device

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.ble.LiveMotionSample
import com.luckring.self.ble.ScannedRing
import com.luckring.self.data.DashboardSnapshot
import com.luckring.self.data.WearStatusSnapshot
import com.luckring.self.protocol.payload.AutoMonitorConfig
import com.luckring.self.protocol.payload.BatteryInfo
import com.luckring.self.protocol.payload.DevInfo
import com.luckring.self.ui.components.ExpressiveCard
import kotlinx.coroutines.flow.SharedFlow

@Composable
internal fun SecondaryScreenTopBar(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Exclusive entry point for scanning and binding a new SmartRing (opened from top-right '+'). */
@Composable
fun AddDeviceScreen(
    scannedRings: List<ScannedRing>,
    permissionMessage: String,
    onBack: () -> Unit,
    onRequestScan: () -> Unit,
    onStopScan: () -> Unit,
    onSelectRing: (ScannedRing) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "添加设备", onBack = {
            onStopScan()
            onBack()
        })

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("扫描附近智能戒指", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "请确保戒指处于唤醒状态且在手机附近，点击开始扫描后选择发现的设备即可绑定并连接。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (permissionMessage.isNotEmpty()) {
                            Text(permissionMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onRequestScan) { Text("开始扫描") }
                            OutlinedButton(onClick = onStopScan) { Text("停止扫描") }
                        }
                    }
                }
            }

            if (scannedRings.isNotEmpty()) {
                item {
                    Text(
                        text = "发现设备（${scannedRings.size}）— 点击绑定并连接",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(scannedRings, key = { it.address }) { ring ->
                    ExpressiveCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectRing(ring)
                                onBack()
                            },
                        cornerRadius = 20.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(ring.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("${ring.rssi} dBm", style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                text = "${ring.address} · 型号 ${ring.modelHex} · 固件 ${ring.firmwareHint}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Phase 6 Auto HR & SpO2 Monitoring Frequency screen (`HEART_AUTO_SWITCH = 128`).
 * Writes custom intervals (5/10/15/30/60 min) and displays the ring's read-back echo.
 */
internal fun parseCustomMonitorInterval(input: String, fallback: Int): Int =
    input.trim().toIntOrNull()?.takeIf { it > 0 }?.coerceIn(5, 240) ?: fallback.coerceIn(5, 240)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DeviceHealthSettingsScreen(
    connected: Boolean,
    autoMonitorConfig: AutoMonitorConfig?,
    onBack: () -> Unit,
    onApplyConfig: (AutoMonitorConfig) -> Unit,
    onRefreshFromRing: () -> Unit,
) {
    var hrEnabled by remember { mutableStateOf(autoMonitorConfig?.hrEnabled ?: true) }
    var spo2Enabled by remember { mutableStateOf(autoMonitorConfig?.spo2Enabled ?: false) }
    var intervalMin by remember { mutableIntStateOf(autoMonitorConfig?.intervalMinutes ?: 30) }
    var customIntervalInput by remember { mutableStateOf((autoMonitorConfig?.intervalMinutes ?: 30).toString()) }
    var pendingRequestedMin by remember { mutableStateOf<Int?>(null) }
    var feedback by remember { mutableStateOf("") }
    var feedbackIsWarning by remember { mutableStateOf(false) }

    LaunchedEffect(autoMonitorConfig) {
        if (autoMonitorConfig != null) {
            hrEnabled = autoMonitorConfig.hrEnabled
            spo2Enabled = autoMonitorConfig.spo2Enabled
            intervalMin = autoMonitorConfig.intervalMinutes
            customIntervalInput = autoMonitorConfig.intervalMinutes.toString()
            val req = pendingRequestedMin
            if (req != null) {
                pendingRequestedMin = null
                if (autoMonitorConfig.intervalMinutes == req) {
                    feedbackIsWarning = false
                    feedback = "戒指已回读确认：每 ${autoMonitorConfig.intervalMinutes} 分钟自动监测生效"
                } else {
                    feedbackIsWarning = true
                    feedback = "注意：你下发了 $req 分钟，但戒指固件自动生效为 ${autoMonitorConfig.intervalMinutes} 分钟（受硬件档位限制）"
                }
            }
        }
    }

    val intervalOptions = remember { listOf(5, 10, 15, 30, 60) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "运动健康设置", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text("自动健康监测频率", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "原厂软件把自动测心率锁在 30~60 分钟，这里既可以点快捷档位，也可以填 5~240 之间的任意分钟数（低于 5 分钟会被戒指固件拒绝并退回 30 分钟）。写入后会自动从戒指回读确认。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动心率监测", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                Text("按设定间隔定时自动采样心率", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = hrEnabled, onCheckedChange = { hrEnabled = it })
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动血氧监测", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                Text("开启后定时自动测量血氧（会略微增加耗电）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = spo2Enabled, onCheckedChange = { spo2Enabled = it })
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                        Text("监测间隔（分钟）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            intervalOptions.forEach { mins ->
                                FilterChip(
                                    selected = intervalMin == mins,
                                    onClick = {
                                        intervalMin = mins
                                        customIntervalInput = mins.toString()
                                    },
                                    label = { Text("$mins 分钟") },
                                )
                            }
                        }

                        OutlinedTextField(
                            value = customIntervalInput,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(3)
                                customIntervalInput = digits
                                digits.toIntOrNull()?.takeIf { it in 5..240 }?.let { intervalMin = it }
                            },
                            label = { Text("自定义时间（5~240 分钟）") },
                            supportingText = { Text("戒指固件最低支持 5 分钟（如 5、10、20、45）；间隔越短采样越密、耗电越高") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    val finalMin = parseCustomMonitorInterval(customIntervalInput, intervalMin)
                                    intervalMin = finalMin
                                    customIntervalInput = finalMin.toString()
                                    pendingRequestedMin = finalMin
                                    feedbackIsWarning = false
                                    onApplyConfig(
                                        AutoMonitorConfig(
                                            hrEnabled = hrEnabled,
                                            hr24hEnabled = false,
                                            intervalMinutes = finalMin,
                                            spo2Enabled = spo2Enabled,
                                        ),
                                    )
                                    feedback = "已下发配置（间隔 $finalMin 分钟），正在回读戒指实际生效值…"
                                },
                                enabled = connected,
                            ) {
                                Text("写入并回读确认")
                            }
                            OutlinedButton(
                                onClick = {
                                    pendingRequestedMin = null
                                    feedbackIsWarning = false
                                    onRefreshFromRing()
                                    feedback = "已向戒指请求回读当前配置"
                                },
                                enabled = connected,
                            ) {
                                Text("回读")
                            }
                        }

                        if (feedback.isNotEmpty()) {
                            Text(
                                text = feedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (feedbackIsWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("戒指当前实际生效状态", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (autoMonitorConfig != null) {
                            Text("自动心率：${if (autoMonitorConfig.hrEnabled) "已开启" else "已关闭"}", style = MaterialTheme.typography.bodySmall)
                            Text("自动血氧：${if (autoMonitorConfig.spo2Enabled) "已开启" else "已关闭"}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "固件回报间隔：${autoMonitorConfig.intervalMinutes} 分钟",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Text(
                                text = if (connected) "尚未收到戒指回报，点击上方「回读」获取。" else "连接戒指后自动读取当前监测频率。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Secondary screen housing WearVerificationCard + MotionSensorCard. */
@Composable
fun DeviceSensorsScreen(
    connected: Boolean,
    wearStatus: WearStatusSnapshot,
    tempStatus: String,
    motionStreaming: Boolean,
    motionPacketCount: Int,
    motionSamples: SharedFlow<LiveMotionSample>,
    onBack: () -> Unit,
    onStartRealTemp: () -> Unit,
    onStopRealTemp: () -> Unit,
    onRunShortOpticalProbe: () -> Unit,
    onStartMotion: () -> Unit,
    onStopMotion: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "佩戴与传感检测", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                WearVerificationCard(
                    connected = connected,
                    wearStatus = wearStatus,
                    tempStatus = tempStatus,
                    onStartRealTemp = onStartRealTemp,
                    onStopRealTemp = onStopRealTemp,
                    onRunShortOpticalProbe = onRunShortOpticalProbe,
                )
            }
            item {
                MotionSensorCard(
                    connected = connected,
                    streaming = motionStreaming,
                    packetCount = motionPacketCount,
                    motionSamples = motionSamples,
                    onStartMotion = onStartMotion,
                    onStopMotion = onStopMotion,
                )
            }
        }
    }
}

/** Secondary screen housing foreground keep-alive & battery optimization guide. */
@Composable
fun DeviceKeepAliveScreen(
    keepAliveEnabled: Boolean,
    keepAliveRunning: Boolean,
    lastBackgroundSync: String,
    batteryOptimizationIgnored: Boolean,
    onBack: () -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "后台保活设置", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("后台常驻保活", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (keepAliveRunning) "运行中" else "未开启",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (keepAliveRunning) Color(0xFF137333) else Color(0xFF5F6368),
                                    modifier = Modifier
                                        .background(
                                            if (keepAliveRunning) Color(0xFFE6F4EA) else Color(0xFFF1F3F4),
                                            RoundedCornerShape(10.dp),
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Switch(checked = keepAliveEnabled, onCheckedChange = onToggleKeepAlive)
                        }
                        Text(
                            text = "开启后在通知栏常驻显示电量与佩戴状态，锁屏下每 15 分钟自动后台同步一次历史数据。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("最近后台同步：$lastBackgroundSync", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (batteryOptimizationIgnored) "系统省电限制：已放行" else "系统省电限制：未放行（锁屏可能被杀）",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (batteryOptimizationIgnored) Color(0xFF137333) else MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            if (!batteryOptimizationIgnored) {
                                OutlinedButton(onClick = onOpenBatterySettings) { Text("去放行") }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Secondary screen housing firmware/MAC details, battery refresh, disconnect, and unbind. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceInfoManageScreen(
    connectionState: BleConnectionState,
    reconnectStatus: String,
    devInfo: DevInfo?,
    battery: BatteryInfo?,
    snapshot: DashboardSnapshot,
    wearStatus: WearStatusSnapshot,
    onBack: () -> Unit,
    onSyncHistory: () -> Unit,
    onRefreshBattery: () -> Unit,
    onReconnect: () -> Unit,
    onDisconnect: () -> Unit,
    onUnbind: () -> Unit,
) {
    var showUnbindConfirm by remember { mutableStateOf(false) }
    val connected = connectionState == BleConnectionState.CONNECTED
    val bound = snapshot.boundDevice

    if (showUnbindConfirm) {
        AlertDialog(
            onDismissRequest = { showUnbindConfirm = false },
            title = { Text("确认解绑戒指") },
            text = { Text("解绑后会断开连接并清除绑定记录，已入库的健康历史数据仍会保留在本地。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnbindConfirm = false
                        onUnbind()
                        onBack()
                    },
                ) { Text("确认解绑") }
            },
            dismissButton = {
                TextButton(onClick = { showUnbindConfirm = false }) { Text("取消") }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "设备信息与管理", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(bound?.name ?: "尚未绑定戒指", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        val stateLabel = when (connectionState) {
                            BleConnectionState.CONNECTED -> "已连接"
                            BleConnectionState.CONNECTING, BleConnectionState.FAKE_CONNECTING -> "连接中…"
                            BleConnectionState.DISCONNECTED -> "未连接"
                        }
                        Text("连接状态：$stateLabel${if (reconnectStatus.isNotEmpty()) "（$reconnectStatus）" else ""}", style = MaterialTheme.typography.bodySmall)
                        if (bound != null) {
                            Text("设备地址：${bound.mac}", style = MaterialTheme.typography.bodySmall)
                            val fw = devInfo?.softwareVersion ?: bound.firmwareVersion.ifEmpty { "未读取" }
                            val cid = devInfo?.customerId ?: bound.customerId
                            Text("固件版本：$fw（客户号 $cid）", style = MaterialTheme.typography.bodySmall)
                            val batLabel = battery?.let { "${it.level}%（${if (it.chargerStatus == 1) "充电中" else "未充电"}）" } ?: "未读取"
                            Text("当前电量：$batLabel", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("最近同步：${snapshot.syncStatus.message}", style = MaterialTheme.typography.bodySmall)

                        wearStatus.capabilities?.let { caps ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            Text(
                                text = "硬件能力：血氧(${if (caps.hasO2) "支持" else "无"}) · HRV(${if (caps.hasHrv) "支持" else "无"}) · 皮肤温度(${if (caps.hasTemperature) "支持" else "无"}) · 震动/通知(无)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        FlowRow(
                            modifier = Modifier.padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Button(onClick = onSyncHistory, enabled = connected) { Text("同步历史") }
                            OutlinedButton(onClick = onRefreshBattery, enabled = connected) { Text("刷新电量") }
                            if (connected || connectionState == BleConnectionState.CONNECTING || connectionState == BleConnectionState.FAKE_CONNECTING) {
                                OutlinedButton(onClick = onDisconnect) { Text("断开连接") }
                            } else if (bound != null) {
                                OutlinedButton(onClick = onReconnect) { Text("重新连接") }
                            }
                            if (bound != null) {
                                OutlinedButton(onClick = { showUnbindConfirm = true }) { Text("解绑设备") }
                            }
                        }
                    }
                }
            }
        }
    }
}
