package com.luckring.self.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.data.prefs.UserGoalPrefs
import com.luckring.self.data.prefs.UserProfilePrefs
import com.luckring.self.ui.AppIconStyle
import com.luckring.self.ui.BackupPort
import com.luckring.self.ui.LogViewerPort
import com.luckring.self.ui.SystemPermissionSnapshot
import com.luckring.self.ui.SystemPermissionsPort
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.device.SecondaryScreenTopBar

@Composable
fun MeProfileScreen(
    connected: Boolean,
    profile: UserProfilePrefs,
    onBack: () -> Unit,
    onSaveProfile: (UserProfilePrefs) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "个人资料", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ProfileSection(
                    profile = profile,
                    connected = connected,
                    onSaveProfile = onSaveProfile,
                )
            }
        }
    }
}

@Composable
fun MeAppSettingsScreen(
    connected: Boolean,
    goals: UserGoalPrefs,
    profile: UserProfilePrefs,
    currentAppIcon: AppIconStyle,
    onSelectAppIcon: (AppIconStyle) -> Unit,
    onBack: () -> Unit,
    onSaveGoals: (UserGoalPrefs) -> Unit,
    onSaveProfile: (UserProfilePrefs) -> Unit,
) {
    var stepsInput by remember { mutableStateOf(goals.targetSteps.toString()) }
    var distanceInput by remember { mutableStateOf(goals.targetDistanceMeters.toString()) }
    var caloriesInput by remember { mutableStateOf(goals.targetCaloriesKcal.toString()) }
    var sleepInput by remember { mutableStateOf(goals.targetSleepMinutes.toString()) }
    var saveMessage by remember { mutableStateOf("") }
    var iconMessage by remember { mutableStateOf("") }

    LaunchedEffect(goals) {
        stepsInput = goals.targetSteps.toString()
        distanceInput = goals.targetDistanceMeters.toString()
        caloriesInput = goals.targetCaloriesKcal.toString()
        sleepInput = goals.targetSleepMinutes.toString()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "App 设置", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                AppIconPickerCard(
                    currentIcon = currentAppIcon,
                    statusMessage = iconMessage,
                    onSelect = { style ->
                        onSelectAppIcon(style)
                        iconMessage = "已切换为「${style.title}」，返回手机桌面后约 1~3 秒刷新生效"
                    },
                )
            }
            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("每日目标", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoalField("步数目标", stepsInput, { stepsInput = it.filter(Char::isDigit) }, Modifier.weight(1f))
                            GoalField("距离(米)", distanceInput, { distanceInput = it.filter(Char::isDigit) }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoalField("消耗(千卡)", caloriesInput, { caloriesInput = it.filter(Char::isDigit) }, Modifier.weight(1f))
                            GoalField("睡眠(分钟)", sleepInput, { sleepInput = it.filter(Char::isDigit) }, Modifier.weight(1f))
                        }
                        if (saveMessage.isNotEmpty()) {
                            Text(saveMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Button(
                            onClick = {
                                val newSteps = stepsInput.toIntOrNull()?.coerceAtLeast(100) ?: goals.targetSteps
                                val newDist = distanceInput.toIntOrNull()?.coerceAtLeast(100) ?: goals.targetDistanceMeters
                                val newCal = caloriesInput.toIntOrNull()?.coerceAtLeast(50) ?: goals.targetCaloriesKcal
                                val newSleep = sleepInput.toIntOrNull()?.coerceIn(180, 720) ?: goals.targetSleepMinutes
                                onSaveGoals(
                                    UserGoalPrefs(
                                        targetSteps = newSteps,
                                        targetDistanceMeters = newDist,
                                        targetCaloriesKcal = newCal,
                                        targetSleepMinutes = newSleep,
                                    ),
                                )
                                saveMessage = "目标已保存，首页活动环与评分已实时更新"
                            },
                        ) {
                            Text("保存目标")
                        }
                    }
                }
            }
            item {
                ProfileSection(
                    profile = profile,
                    connected = connected,
                    onSaveProfile = onSaveProfile,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeDataBackupScreen(
    backupStatus: String,
    backupBusy: Boolean,
    backupPort: BackupPort,
    onBack: () -> Unit,
) {
    var showRestoreWarning by remember { mutableStateOf(false) }
    var rangeMode by remember { mutableStateOf("ALL") } // ALL, 7D, 30D, CUSTOM
    val today = remember { java.time.LocalDate.now() }
    var startDateInput by remember { mutableStateOf(today.minusDays(6).toString()) }
    var endDateInput by remember { mutableStateOf(today.toString()) }
    var dateError by remember { mutableStateOf("") }
    val localSummary by backupPort.localSummaryText.collectAsState()

    LaunchedEffect(Unit) {
        backupPort.onRefreshLocalSummary()
    }

    fun resolveBounds(): Triple<Long?, Long?, String>? {
        val zone = java.time.ZoneId.systemDefault()
        dateError = ""
        return when (rangeMode) {
            "ALL" -> Triple(null, null, "all")
            "7D" -> {
                val s = today.minusDays(6).atStartOfDay(zone).toEpochSecond()
                val e = today.plusDays(1).atStartOfDay(zone).toEpochSecond()
                Triple(s, e, "7d")
            }
            "30D" -> {
                val s = today.minusDays(29).atStartOfDay(zone).toEpochSecond()
                val e = today.plusDays(1).atStartOfDay(zone).toEpochSecond()
                Triple(s, e, "30d")
            }
            else -> {
                val startD = runCatching { java.time.LocalDate.parse(startDateInput.trim()) }.getOrNull()
                val endD = runCatching { java.time.LocalDate.parse(endDateInput.trim()) }.getOrNull()
                if (startD == null || endD == null || endD.isBefore(startD)) {
                    dateError = "日期格式应为 YYYY-MM-DD，且结束日期不能早于开始日期"
                    null
                } else {
                    val s = startD.atStartOfDay(zone).toEpochSecond()
                    val e = endD.plusDays(1).atStartOfDay(zone).toEpochSecond()
                    Triple(s, e, "${startD}_${endD}")
                }
            }
        }
    }

    if (showRestoreWarning) {
        AlertDialog(
            onDismissRequest = { showRestoreWarning = false },
            title = { Text("确认全量覆盖恢复") },
            text = { Text("全量覆盖会清空本机现有记录并整体替换为备份文件，完成后将自动重启应用。若只想补回某个时间段而不覆盖今天的新数据，建议改用「按所选时间合并导入」。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreWarning = false
                        backupPort.onImportDatabase()
                    },
                ) { Text("选择备份文件") }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreWarning = false }) { Text("取消") }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "数据备份与导出", onBack = onBack)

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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("本机数据时间范围", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = backupPort::onRefreshLocalSummary) { Text("刷新") }
                        }
                        Text(
                            text = localSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("备份 / 合并 / 导出时间范围", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf("ALL" to "全部历史", "7D" to "近 7 天", "30D" to "近 30 天", "CUSTOM" to "自定义日期").forEach { (key, label) ->
                                FilterChip(
                                    selected = rangeMode == key,
                                    onClick = {
                                        rangeMode = key
                                        dateError = ""
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                        if (rangeMode == "CUSTOM") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = startDateInput,
                                    onValueChange = { startDateInput = it },
                                    label = { Text("开始日期", fontSize = 12.sp) },
                                    placeholder = { Text("2026-12-08") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = endDateInput,
                                    onValueChange = { endDateInput = it },
                                    label = { Text("结束日期", fontSize = 12.sp) },
                                    placeholder = { Text("2026-12-15") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (dateError.isNotEmpty()) {
                                Text(dateError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("本地数据库备份与导入", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "按上方所选时间范围导出 `.db` 备份；导入时推荐用「合并导入」，只把所选时间段的记录合入本机，不会盖掉今天或其他日期的新数据。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    resolveBounds()?.let { (s, e, tag) -> backupPort.onExportDatabase(s, e, tag) }
                                },
                                enabled = !backupBusy,
                            ) {
                                Text("备份数据库 (.db)")
                            }
                            Button(
                                onClick = {
                                    resolveBounds()?.let { (s, e, tag) -> backupPort.onMergeDatabase(s, e, tag) }
                                },
                                enabled = !backupBusy,
                            ) {
                                Text("按所选时间合并导入")
                            }
                            OutlinedButton(onClick = { showRestoreWarning = true }, enabled = !backupBusy) {
                                Text("全量覆盖恢复")
                            }
                        }
                    }
                }
            }

            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("导出表格数据 (CSV 压缩包)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "把上方所选时间范围的健康记录导出为带 UTF-8 编码的 CSV 打包文件（.zip），可直接用 Excel 打开分析。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                resolveBounds()?.let { (s, e, tag) -> backupPort.onExportCsvZip(s, e, tag) }
                            },
                            enabled = !backupBusy,
                        ) {
                            Text("导出 CSV (.zip)")
                        }
                    }
                }
            }

            if (backupStatus.isNotEmpty()) {
                item {
                    ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = backupStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = backupPort::onClearStatus) { Text("清除") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MePermissionsScreen(
    permState: SystemPermissionSnapshot,
    permissionsPort: SystemPermissionsPort,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "系统权限", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PermissionRow(
                            title = "蓝牙扫描与连接",
                            desc = "用于发现、连接智能戒指与同步健康数据",
                            granted = permState.bluetoothGranted,
                            actionLabel = "去授权",
                            onAction = permissionsPort::onRequestBluetooth,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        PermissionRow(
                            title = "通知栏权限",
                            desc = "用于后台常驻保活服务显示电量与佩戴状态",
                            granted = permState.notificationsGranted,
                            actionLabel = "去开启",
                            onAction = permissionsPort::onRequestNotifications,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        PermissionRow(
                            title = "忽略电池优化",
                            desc = "防止锁屏时系统终止后台定时同步",
                            granted = permState.batteryOptimizationIgnored,
                            actionLabel = "去放行",
                            onAction = permissionsPort::onOpenBatterySettings,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        OutlinedButton(onClick = permissionsPort::onOpenAppSettings) {
                            Text("打开系统应用详情页")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    desc: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = if (granted) "已授予" else "未授予",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) Color(0xFF137333) else MaterialTheme.colorScheme.error,
            )
        }
        if (!granted) {
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeDiagnosticsScreen(
    logLines: List<String>,
    logPort: LogViewerPort,
    onBack: () -> Unit,
) {
    var showLogPreview by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "诊断与日志", onBack = onBack)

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
                        Text("通信诊断日志（${logLines.size} 条）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Button(onClick = logPort::onExport) { Text("导出日志") }
                            OutlinedButton(onClick = logPort::onCopy) { Text("复制日志") }
                            OutlinedButton(onClick = logPort::onClear) { Text("清空日志") }
                            OutlinedButton(onClick = { showLogPreview = !showLogPreview }) {
                                Text(if (showLogPreview) "收起预览" else "展开预览")
                            }
                        }
                        if (showLogPreview) {
                            val tail = remember(logLines) { logLines.takeLast(100) }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                items(tail) { line ->
                                    Text(
                                        text = line,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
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

@Composable
fun MeAboutScreen(
    appVersion: String,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SecondaryScreenTopBar(title = "关于", onBack = onBack)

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
                        Text("Aureola", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("版本：v$appVersion", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "自用离线版智能指环客户端，无云端账号，零联网权限。所有健康记录仅保存在您的手机本地，并支持随时离线备份与表格导出。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Text("开源组件与字体致谢", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("• Nordic Android BLE Library (BSD-3-Clause)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("• Vico Compose Charts (Apache-2.0)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("• Jetpack Compose / Room / DataStore (Apache-2.0)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("• 方正可变兰亭黑 GBK（内嵌开源可变字体）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun AppIconPickerCard(
    currentIcon: AppIconStyle,
    statusMessage: String,
    onSelect: (AppIconStyle) -> Unit,
) {
    ExpressiveCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("桌面图标", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "当前：${currentIcon.title}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppIconStyle.entries.forEach { style ->
                    val selected = style == currentIcon
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.6.dp else 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelect(style) },
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                AppIconPreviewCanvas(
                                    style = style,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(14.dp)),
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "已选中",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(3.dp)
                                            .size(16.dp),
                                    )
                                }
                            }
                            Text(
                                text = style.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                            Text(
                                text = style.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Text(
                text = statusMessage.ifEmpty { "点击即可切换桌面图标，返回手机桌面后约 1~3 秒刷新生效" },
                style = MaterialTheme.typography.bodySmall,
                color = if (statusMessage.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppIconPreviewCanvas(
    style: AppIconStyle,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Map Android's visible 72dp adaptive-icon crop window 1:1 onto the preview square.
        val s = size.minDimension / 72f
        val center = Offset(w / 2f, h / 2f)

        // Background
        when (style) {
            AppIconStyle.V1 -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF252A35), Color(0xFF14171E), Color(0xFF0B0D11)),
                        start = Offset(w * 0.12f, h * 0.08f),
                        end = Offset(w * 0.88f, h * 0.94f),
                    ),
                )
            }
            AppIconStyle.V2 -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF222731), Color(0xFF11141A), Color(0xFF090B0E)),
                        center = Offset(w * 0.35f, h * 0.25f),
                        radius = w * 0.82f,
                    ),
                )
            }
            AppIconStyle.V3 -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF35466B), Color(0xFF222E4A), Color(0xFF151D31)),
                        start = Offset(w * 0.15f, h * 0.06f),
                        end = Offset(w * 0.85f, h * 0.95f),
                    ),
                )
            }
        }

        // Foreground tilted minimalist ring preview (exact 1:1 with Android 72dp visible crop)
        val rot = if (style == AppIconStyle.V3) -28f else -30f
        rotate(degrees = rot, pivot = center) {
            val rx = 19.2f * s
            val ry = 11.2f * s
            val d = 4.1f * s
            val topOvalTL = Offset(center.x - rx, center.y - d - ry)
            val botOvalTL = Offset(center.x - rx, center.y + d - ry)
            val ovalSz = Size(rx * 2f, ry * 2f)

            when (style) {
                AppIconStyle.V1 -> {
                    val silver = Brush.linearGradient(
                        colors = listOf(Color.White, Color(0xFFDCE2EC), Color(0xFFAEB8C7)),
                        start = Offset(w * 0.15f, h * 0.15f),
                        end = Offset(w * 0.85f, h * 0.85f),
                    )
                    val dimStroke = Stroke(width = 1.55f * s, cap = StrokeCap.Round)
                    drawArc(
                        color = Color(0x88CFD7E3),
                        startAngle = 214f,
                        sweepAngle = 112f,
                        useCenter = false,
                        topLeft = Offset(center.x - 14.8f * s, center.y - d - 7.6f * s),
                        size = Size(29.6f * s, 15.2f * s),
                        style = dimStroke,
                    )
                    drawArc(
                        color = Color(0x88CFD7E3),
                        startAngle = 34f,
                        sweepAngle = 112f,
                        useCenter = false,
                        topLeft = Offset(center.x - 14.8f * s, center.y + d - 7.6f * s),
                        size = Size(29.6f * s, 15.2f * s),
                        style = dimStroke,
                    )
                    val mainStroke = Stroke(width = 3.4f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    drawArc(brush = silver, startAngle = 178f, sweepAngle = 320f, useCenter = false, topLeft = topOvalTL, size = ovalSz, style = mainStroke)
                    drawArc(brush = silver, startAngle = 358f, sweepAngle = 320f, useCenter = false, topLeft = botOvalTL, size = ovalSz, style = mainStroke)
                }
                AppIconStyle.V2 -> {
                    val backBrush = Brush.linearGradient(listOf(Color(0xFF8B96A8), Color(0xFF555F70)))
                    val frontBrush = Brush.linearGradient(listOf(Color.White, Color(0xFFDCE3EE), Color(0xFF9BA6B8)))
                    drawArc(
                        brush = backBrush,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = topOvalTL,
                        size = ovalSz,
                        style = Stroke(width = 3.4f * s, cap = StrokeCap.Round),
                    )
                    drawLine(brush = backBrush, start = Offset(center.x - rx, center.y - d), end = Offset(center.x - rx, center.y + d), strokeWidth = 3.4f * s, cap = StrokeCap.Round)
                    drawLine(brush = backBrush, start = Offset(center.x + rx, center.y - d), end = Offset(center.x + rx, center.y + d), strokeWidth = 3.4f * s, cap = StrokeCap.Round)
                    drawOval(color = Color(0xFF0E1015), topLeft = botOvalTL, size = ovalSz, style = Stroke(width = 6.6f * s))
                    drawOval(brush = frontBrush, topLeft = botOvalTL, size = ovalSz, style = Stroke(width = 3.9f * s))
                }
                AppIconStyle.V3 -> {
                    val innerStroke = Stroke(width = 1.5f * s, cap = StrokeCap.Round)
                    drawArc(
                        color = Color(0x73E6EEFF),
                        startAngle = 34f,
                        sweepAngle = 112f,
                        useCenter = false,
                        topLeft = Offset(center.x - 14.9f * s, center.y + d - 7.5f * s),
                        size = Size(29.8f * s, 15.0f * s),
                        style = innerStroke,
                    )
                    val mainStroke = Stroke(width = 3.3f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    drawArc(color = Color(0xFFF6F8FC), startAngle = 178f, sweepAngle = 321f, useCenter = false, topLeft = topOvalTL, size = ovalSz, style = mainStroke)
                    drawArc(color = Color(0xFFF6F8FC), startAngle = 358f, sweepAngle = 321f, useCenter = false, topLeft = botOvalTL, size = ovalSz, style = mainStroke)
                    val dotCenter = Offset(center.x, center.y - d - 7.5f * s)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xC74ADE80), Color(0x004ADE80)),
                            center = dotCenter,
                            radius = 4.8f * s,
                        ),
                        radius = 4.8f * s,
                        center = dotCenter,
                    )
                    drawCircle(color = Color(0xFF5CEB95), radius = 1.85f * s, center = dotCenter)
                }
            }
        }
    }
}
