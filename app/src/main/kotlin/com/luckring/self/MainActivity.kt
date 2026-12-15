package com.luckring.self

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.luckring.self.data.backup.LocalBackupManager
import com.luckring.self.service.RingKeepAliveService
import com.luckring.self.service.RingServiceBridge
import com.luckring.self.ui.AppIconPort
import com.luckring.self.ui.AppIconStyle
import com.luckring.self.ui.BackupPort
import com.luckring.self.ui.KeepAlivePort
import com.luckring.self.ui.LogViewerPort
import com.luckring.self.ui.RingAppRoot
import com.luckring.self.ui.SystemPermissionSnapshot
import com.luckring.self.ui.SystemPermissionsPort
import com.luckring.self.ui.theme.LuckRingTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val container: AppContainer
        get() = (application as RingApp).container

    private val _batteryOptimizationIgnored = MutableStateFlow(false)
    private val _permissionSnapshot = MutableStateFlow(SystemPermissionSnapshot())
    private val _backupStatus = MutableStateFlow("")
    private val _backupBusy = MutableStateFlow(false)
    private val _currentAppIcon = MutableStateFlow(AppIconStyle.V1)
    private val _localBackupSummary = MutableStateFlow("正在统计本机数据时间范围…")
    private var pendingBackupStartSec: Long? = null
    private var pendingBackupEndSec: Long? = null
    private var pendingBackupRangeTag: String = "all"

    private val timestampFmt = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        container.logStore.log("PERM", "POST_NOTIFICATIONS granted=$granted")
        refreshPermissionsState()
        if (container.ringRepository.keepAliveEnabled.value) {
            RingKeepAliveService.start(this)
        }
    }

    private val bluetoothPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        container.logStore.log("PERM", "BLE permissions=$results")
        refreshPermissionsState()
    }

    private val exportDbLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val startSec = pendingBackupStartSec
        val endSec = pendingBackupEndSec
        runBackupTask("正在备份本地数据库…") {
            val out = contentResolver.openOutputStream(uri) ?: error("无法打开目标写入流")
            out.use { stream ->
                val bytes = LocalBackupManager.exportDatabaseToStream(
                    context = this@MainActivity,
                    database = container.database,
                    out = stream,
                    startEpochSec = startSec,
                    endEpochSec = endSec,
                ).getOrThrow()
                "数据库备份完成（${bytes / 1024} KB）"
            }
        }
    }

    private val exportCsvLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val startSec = pendingBackupStartSec
        val endSec = pendingBackupEndSec
        runBackupTask("正在导出健康数据 CSV…") {
            val out = contentResolver.openOutputStream(uri) ?: error("无法打开目标写入流")
            out.use { stream ->
                val rows = LocalBackupManager.exportCsvZipToStream(
                    database = container.database,
                    out = stream,
                    startEpochSec = startSec,
                    endEpochSec = endSec,
                ).getOrThrow()
                "CSV 导出完成（共 $rows 条健康记录）"
            }
        }
    }

    private val mergeDbLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val startSec = pendingBackupStartSec
        val endSec = pendingBackupEndSec
        runBackupTask("正在校验并按所选时间合并导入…") {
            val input = contentResolver.openInputStream(uri) ?: error("无法读取所选备份文件")
            input.use { stream ->
                val (mergedCount, summary) = LocalBackupManager.mergeDatabaseFromStream(
                    context = this@MainActivity,
                    database = container.database,
                    input = stream,
                    startEpochSec = startSec,
                    endEpochSec = endSec,
                ).getOrThrow()
                refreshLocalBackupSummary()
                val spanText = LocalBackupManager.formatSummaryText(summary)
                "合并导入完成（导入 $mergedCount 条记录，未覆盖其他日期）。\n备份内容：$spanText"
            }
        }
    }

    private val importDbLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        _backupBusy.value = true
        _backupStatus.value = "正在校验并恢复数据库备份…"
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val input = contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure<Unit>(IllegalStateException("无法读取所选备份文件"))
                input.use { stream ->
                    LocalBackupManager.restoreDatabaseFromStream(this@MainActivity, container.database, stream)
                }
            }
            _backupBusy.value = false
            result.onSuccess {
                Toast.makeText(this@MainActivity, "数据库已恢复，正在重启应用…", Toast.LENGTH_LONG).show()
                restartAppCleanly()
            }.onFailure { err ->
                _backupStatus.value = "恢复失败：${err.message}"
                container.logStore.log("BACKUP", "restore failed: ${err.message}")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        val logPort = object : LogViewerPort {
            override val lines: StateFlow<List<String>> = container.logStore.lines
            override fun onExport() = shareLogFile(this@MainActivity, container.logStore)
            override fun onCopy() = copyLogs(this@MainActivity, container.logStore)
            override fun onClear() = container.logStore.clear()
        }

        val keepAlivePort = object : KeepAlivePort {
            override val running: StateFlow<Boolean> = RingServiceBridge.serviceRunning
            override val lastBackgroundSync: StateFlow<String> = RingServiceBridge.lastBackgroundSyncText
            override val batteryOptimizationIgnored: StateFlow<Boolean> = _batteryOptimizationIgnored.asStateFlow()
            override fun onToggleKeepAlive(enabled: Boolean) {
                container.ringRepository.setKeepAliveEnabled(enabled)
                if (enabled) {
                    enableKeepAliveService()
                } else {
                    RingKeepAliveService.stop(this@MainActivity)
                }
            }
            override fun onOpenBatterySettings() = openBatteryOptimizationSettings()
        }

        val backupPort = object : BackupPort {
            override val statusMessage: StateFlow<String> = _backupStatus.asStateFlow()
            override val busy: StateFlow<Boolean> = _backupBusy.asStateFlow()
            override val localSummaryText: StateFlow<String> = _localBackupSummary.asStateFlow()
            override fun onRefreshLocalSummary() = refreshLocalBackupSummary()
            override fun onExportDatabase(startEpochSec: Long?, endEpochSec: Long?, rangeTag: String) {
                pendingBackupStartSec = startEpochSec
                pendingBackupEndSec = endEpochSec
                pendingBackupRangeTag = rangeTag
                val stamp = LocalDateTime.now().format(timestampFmt)
                exportDbLauncher.launch("aureola_backup_${rangeTag}_$stamp.db")
            }
            override fun onMergeDatabase(startEpochSec: Long?, endEpochSec: Long?, rangeTag: String) {
                pendingBackupStartSec = startEpochSec
                pendingBackupEndSec = endEpochSec
                pendingBackupRangeTag = rangeTag
                mergeDbLauncher.launch(arrayOf("application/octet-stream", "*/*"))
            }
            override fun onImportDatabase() {
                importDbLauncher.launch(arrayOf("application/octet-stream", "*/*"))
            }
            override fun onExportCsvZip(startEpochSec: Long?, endEpochSec: Long?, rangeTag: String) {
                pendingBackupStartSec = startEpochSec
                pendingBackupEndSec = endEpochSec
                pendingBackupRangeTag = rangeTag
                val stamp = LocalDateTime.now().format(timestampFmt)
                exportCsvLauncher.launch("aureola_health_csv_${rangeTag}_$stamp.zip")
            }
            override fun onClearStatus() {
                _backupStatus.value = ""
            }
        }

        val permissionsPort = object : SystemPermissionsPort {
            override val state: StateFlow<SystemPermissionSnapshot> = _permissionSnapshot.asStateFlow()
            override fun onRequestBluetooth() {
                bluetoothPermissionLauncher.launch(requiredBlePermissions())
            }
            override fun onRequestNotifications() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            override fun onOpenBatterySettings() = openBatteryOptimizationSettings()
            override fun onOpenAppSettings() = openAppDetailsSettings()
        }

        _currentAppIcon.value = detectCurrentAppIcon()
        val appIconPort = object : AppIconPort {
            override val currentIcon: StateFlow<AppIconStyle> = _currentAppIcon.asStateFlow()
            override fun onSelectIcon(style: AppIconStyle) {
                switchLauncherIcon(style)
            }
        }

        setContent {
            var permissionMessage by remember { mutableStateOf("") }
            val requiredPermissions = remember { requiredBlePermissions() }
            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions(),
            ) { results ->
                refreshPermissionsState()
                if (results.values.all { it }) {
                    permissionMessage = ""
                    container.deviceSession.startScan()
                } else {
                    permissionMessage = "需要蓝牙权限才能扫描和连接戒指"
                    container.logStore.log("PERM", "denied=$results")
                }
            }

            LuckRingTheme {
                RingAppRoot(
                    session = container.deviceSession,
                    repository = container.ringRepository,
                    logPort = logPort,
                    keepAlivePort = keepAlivePort,
                    backupPort = backupPort,
                    permissionsPort = permissionsPort,
                    appIconPort = appIconPort,
                    appVersion = BuildConfig.VERSION_NAME,
                    permissionMessage = permissionMessage,
                    onRequestScan = { permissionLauncher.launch(requiredPermissions) },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.ringRepository.refreshCurrentDate()
        container.deviceSession.setForeground(true)
        if (hasConnectPermission()) {
            container.ringRepository.autoConnectIfBound()
            if (container.ringRepository.keepAliveEnabled.value) {
                RingKeepAliveService.start(this)
            }
        }
    }

    private fun refreshLocalBackupSummary() {
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    LocalBackupManager.formatSummaryText(LocalBackupManager.inspectDatabase(container.database))
                }.getOrElse { "读取失败：${it.message}" }
            }
            _localBackupSummary.value = text
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionsState()
        _currentAppIcon.value = detectCurrentAppIcon()
    }

    private fun detectCurrentAppIcon(): AppIconStyle {
        val pm = packageManager
        for (style in listOf(AppIconStyle.V2, AppIconStyle.V3)) {
            val state = pm.getComponentEnabledSetting(ComponentName(this, "$packageName${style.aliasSuffix}"))
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return style
            }
        }
        return AppIconStyle.V1
    }

    private fun switchLauncherIcon(target: AppIconStyle) {
        if (_currentAppIcon.value == target) return
        val pm = packageManager
        // Enable target alias first so launcher always has a valid active entry.
        pm.setComponentEnabledSetting(
            ComponentName(this, "$packageName${target.aliasSuffix}"),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        AppIconStyle.entries
            .filter { it != target }
            .forEach { other ->
                pm.setComponentEnabledSetting(
                    ComponentName(this, "$packageName${other.aliasSuffix}"),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        _currentAppIcon.value = target
        container.logStore.log("ICON", "switched launcher icon to ${target.name} (${target.aliasSuffix})")
    }

    override fun onStop() {
        container.deviceSession.setForeground(false)
        super.onStop()
    }

    private fun runBackupTask(loadingMsg: String, block: () -> String) {
        _backupBusy.value = true
        _backupStatus.value = loadingMsg
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching(block) }
            _backupBusy.value = false
            result.onSuccess { msg ->
                _backupStatus.value = msg
                container.logStore.log("BACKUP", msg)
            }.onFailure { err ->
                _backupStatus.value = "操作失败：${err.message}"
                container.logStore.log("BACKUP", "failed: ${err.message}")
            }
        }
    }

    private fun restartAppCleanly() {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        val restartIntent = Intent.makeRestartActivityTask(launchIntent.component)
        startActivity(restartIntent)
        exitProcess(0)
    }

    private fun requiredBlePermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun enableKeepAliveService() {
        if (!hasConnectPermission()) {
            Toast.makeText(this, "请先授予蓝牙连接权限后再开启保活", Toast.LENGTH_SHORT).show()
            container.ringRepository.setKeepAliveEnabled(false)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        RingKeepAliveService.start(this)
    }

    private fun refreshPermissionsState() {
        val pm = getSystemService(PowerManager::class.java)
        val batteryIgnored = pm?.isIgnoringBatteryOptimizations(packageName) == true
        _batteryOptimizationIgnored.value = batteryIgnored

        val bleGranted = requiredBlePermissions().all { perm ->
            ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
        }
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        _permissionSnapshot.value = SystemPermissionSnapshot(
            bluetoothGranted = bleGranted,
            notificationsGranted = notifGranted,
            batteryOptimizationIgnored = batteryIgnored,
        )
    }

    private fun openBatteryOptimizationSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.onFailure {
            openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                },
            )
        }
    }

    private fun hasConnectPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Manifest.permission.BLUETOOTH_CONNECT
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }
        return ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
    }
}

private fun shareLogFile(context: Context, logStore: DiagnosticLogStore) {
    runCatching {
        val file = logStore.exportToShareFile()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "导出诊断日志"))
    }.onFailure { err ->
        Toast.makeText(context, "导出失败: ${err.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun copyLogs(context: Context, logStore: DiagnosticLogStore) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("AureolaLog", logStore.copyText()))
    Toast.makeText(context, "已复制日志到剪贴板", Toast.LENGTH_SHORT).show()
}
