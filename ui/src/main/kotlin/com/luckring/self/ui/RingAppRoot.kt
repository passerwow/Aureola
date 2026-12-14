package com.luckring.self.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.ble.DeviceSession
import com.luckring.self.data.RingRepository
import com.luckring.self.ui.components.NavTabGlyph
import com.luckring.self.ui.components.NavTabIcon
import com.luckring.self.ui.detail.ActivityRingsDetailScreen
import com.luckring.self.ui.detail.HeartRateDetailScreen
import com.luckring.self.ui.detail.HrvDetailScreen
import com.luckring.self.ui.detail.SkinTempDetailScreen
import com.luckring.self.ui.detail.SleepDetailScreen
import com.luckring.self.ui.detail.Spo2DetailScreen
import com.luckring.self.ui.detail.StepsDetailScreen
import com.luckring.self.ui.detail.VitalityDetailScreen
import com.luckring.self.ui.detail.WeightDetailScreen
import com.luckring.self.ui.device.AddDeviceScreen
import com.luckring.self.ui.device.DeviceHealthSettingsScreen
import com.luckring.self.ui.device.DeviceInfoManageScreen
import com.luckring.self.ui.device.DeviceKeepAliveScreen
import com.luckring.self.ui.device.DeviceScreen
import com.luckring.self.ui.device.DeviceSensorsScreen
import com.luckring.self.ui.home.HomeCardEditorScreen
import com.luckring.self.ui.home.HomeScreen
import com.luckring.self.ui.motion.DetailSheetSurface
import com.luckring.self.ui.motion.ExpressiveMotion
import com.luckring.self.ui.motion.OpaqueScreenSurface
import com.luckring.self.ui.motion.UnderlyingDepthScrim
import com.luckring.self.ui.settings.MeAboutScreen
import com.luckring.self.ui.settings.MeAppSettingsScreen
import com.luckring.self.ui.settings.MeDataBackupScreen
import com.luckring.self.ui.settings.MeDiagnosticsScreen
import com.luckring.self.ui.settings.MePermissionsScreen
import com.luckring.self.ui.settings.MeProfileScreen
import com.luckring.self.ui.settings.SettingsScreen

private const val ROUTE_TABS = "tabs"
private const val ROUTE_RINGS_DETAIL = "detail/rings"
private const val ROUTE_HEART_DETAIL = "detail/heart"
private const val ROUTE_STEPS_DETAIL = "detail/steps"
private const val ROUTE_SLEEP_DETAIL = "detail/sleep"
private const val ROUTE_VITALITY_DETAIL = "detail/vitality"
private const val ROUTE_SPO2_DETAIL = "detail/spo2"
private const val ROUTE_WEIGHT_DETAIL = "detail/weight"
private const val ROUTE_TEMP_DETAIL = "detail/temp"
private const val ROUTE_HRV_DETAIL = "detail/hrv"
private const val ROUTE_HOME_CARD_EDITOR = "detail/home_card_editor"

private const val ROUTE_DEVICE_ADD = "detail/device_add"
private const val ROUTE_DEVICE_HEALTH_SETTINGS = "detail/device_health_settings"
private const val ROUTE_DEVICE_SENSORS = "detail/device_sensors"
private const val ROUTE_DEVICE_KEEPALIVE = "detail/device_keepalive"
private const val ROUTE_DEVICE_INFO = "detail/device_info"

private const val ROUTE_ME_PROFILE = "detail/me_profile"
private const val ROUTE_ME_APP_SETTINGS = "detail/me_app_settings"
private const val ROUTE_ME_DATA_BACKUP = "detail/me_data_backup"
private const val ROUTE_ME_PERMISSIONS = "detail/me_permissions"
private const val ROUTE_ME_DIAGNOSTICS = "detail/me_diagnostics"
private const val ROUTE_ME_ABOUT = "detail/me_about"

private enum class RingTab(
    val label: String,
    val glyph: NavTabGlyph,
) {
    HEALTH("健康", NavTabGlyph.HEALTH_RING),
    DEVICE("设备", NavTabGlyph.DEVICE_RING),
    ME("我的", NavTabGlyph.ME_PERSON),
}

@Composable
fun RingAppRoot(
    session: DeviceSession,
    repository: RingRepository,
    logPort: LogViewerPort,
    keepAlivePort: KeepAlivePort,
    backupPort: BackupPort,
    permissionsPort: SystemPermissionsPort,
    appIconPort: AppIconPort,
    appVersion: String,
    permissionMessage: String,
    onRequestScan: () -> Unit,
) {
    val navController = rememberNavController()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val isDetailOnTop = currentBackStackEntry?.destination?.route?.startsWith("detail/") == true
    var activeTab by rememberSaveable { mutableStateOf(RingTab.HEALTH) }

    val connectionState by session.connectionState.collectAsStateWithLifecycle()
    val reconnectStatus by session.reconnectStatus.collectAsStateWithLifecycle()
    val scannedRings by session.scannedDevices.collectAsStateWithLifecycle()
    val devInfo by session.devInfo.collectAsStateWithLifecycle()
    val battery by session.battery.collectAsStateWithLifecycle()
    val autoMonitorConfig by session.autoMonitorConfig.collectAsStateWithLifecycle()
    val currentAppIcon by appIconPort.currentIcon.collectAsStateWithLifecycle()
    val liveHeartBpm by session.latestHeartBpm.collectAsStateWithLifecycle()
    val liveSpo2 by session.latestSpo2.collectAsStateWithLifecycle()
    val liveHrvMs by session.latestHrvMs.collectAsStateWithLifecycle()
    val measurementStatus by session.measurementStatus.collectAsStateWithLifecycle()
    val tempStatus by session.tempStatus.collectAsStateWithLifecycle()
    val motionStreaming by session.motionStreaming.collectAsStateWithLifecycle()
    val motionPacketCount by session.motionPacketCount.collectAsStateWithLifecycle()
    val snapshot by repository.dashboardSnapshot.collectAsStateWithLifecycle()
    val wearStatus by repository.wearStatus.collectAsStateWithLifecycle()
    val keepAliveEnabled by repository.keepAliveEnabled.collectAsStateWithLifecycle()
    val keepAliveRunning by keepAlivePort.running.collectAsStateWithLifecycle()
    val lastBackgroundSync by keepAlivePort.lastBackgroundSync.collectAsStateWithLifecycle()
    val batteryOptimizationIgnored by keepAlivePort.batteryOptimizationIgnored.collectAsStateWithLifecycle()
    val logLines by logPort.lines.collectAsStateWithLifecycle()
    val backupStatus by backupPort.statusMessage.collectAsStateWithLifecycle()
    val backupBusy by backupPort.busy.collectAsStateWithLifecycle()
    val permSnapshot by permissionsPort.state.collectAsStateWithLifecycle()

    val connected = connectionState == BleConnectionState.CONNECTED

    NavHost(
        navController = navController,
        startDestination = ROUTE_TABS,
        modifier = Modifier.fillMaxSize(),
        enterTransition = { ExpressiveMotion.detailEnter() },
        exitTransition = { ExpressiveMotion.rootExitOnPush() },
        popEnterTransition = { ExpressiveMotion.rootPopEnter() },
        popExitTransition = { ExpressiveMotion.detailPopExit() },
    ) {
        composable(ROUTE_TABS) {
            Box(modifier = Modifier.fillMaxSize()) {
                OpaqueScreenSurface {
                    Scaffold(
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                RingTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = { NavTabIcon(glyph = tab.glyph, selected = selected) },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                        },
                                    )
                                }
                            }
                        },
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            AnimatedContent(
                                targetState = activeTab,
                                transitionSpec = { ExpressiveMotion.tabContentTransform() },
                                label = "rootTabContent",
                            ) { tab ->
                                OpaqueScreenSurface {
                                    when (tab) {
                                        RingTab.HEALTH -> HomeScreen(
                                            connectionState = connectionState,
                                            reconnectStatus = reconnectStatus,
                                            devInfo = devInfo,
                                            battery = battery,
                                            liveHeartBpm = liveHeartBpm,
                                            liveSpo2 = liveSpo2,
                                            snapshot = snapshot,
                                            wearStatus = wearStatus,
                                            onSyncClick = { repository.requestHistorySync() },
                                            onOpenDevice = { activeTab = RingTab.DEVICE },
                                            onOpenActivityRings = { navController.navigate(ROUTE_RINGS_DETAIL) },
                                            onOpenStepsDetail = { navController.navigate(ROUTE_STEPS_DETAIL) },
                                            onOpenSleepDetail = { navController.navigate(ROUTE_SLEEP_DETAIL) },
                                            onOpenHeartDetail = { navController.navigate(ROUTE_HEART_DETAIL) },
                                            onOpenVitalityDetail = { navController.navigate(ROUTE_VITALITY_DETAIL) },
                                            onOpenSpo2Detail = { navController.navigate(ROUTE_SPO2_DETAIL) },
                                            onOpenWeightDetail = { navController.navigate(ROUTE_WEIGHT_DETAIL) },
                                            onOpenTempDetail = { navController.navigate(ROUTE_TEMP_DETAIL) },
                                            onOpenHrvDetail = { navController.navigate(ROUTE_HRV_DETAIL) },
                                            onOpenCardEditor = { navController.navigate(ROUTE_HOME_CARD_EDITOR) },
                                        )
                                        RingTab.DEVICE -> DeviceScreen(
                                            connectionState = connectionState,
                                            reconnectStatus = reconnectStatus,
                                            devInfo = devInfo,
                                            battery = battery,
                                            autoMonitorConfig = autoMonitorConfig,
                                            snapshot = snapshot,
                                            wearStatus = wearStatus,
                                            keepAliveRunning = keepAliveRunning,
                                            onOpenAddDevice = { navController.navigate(ROUTE_DEVICE_ADD) },
                                            onSyncHistory = { repository.requestHistorySync() },
                                            onReconnect = { repository.reconnectBound() },
                                            onOpenHealthSettings = { navController.navigate(ROUTE_DEVICE_HEALTH_SETTINGS) },
                                            onOpenSensors = { navController.navigate(ROUTE_DEVICE_SENSORS) },
                                            onOpenKeepAlive = { navController.navigate(ROUTE_DEVICE_KEEPALIVE) },
                                            onOpenDeviceInfo = { navController.navigate(ROUTE_DEVICE_INFO) },
                                        )
                                        RingTab.ME -> SettingsScreen(
                                            profile = snapshot.userProfile,
                                            appVersion = appVersion,
                                            onOpenAddDevice = { navController.navigate(ROUTE_DEVICE_ADD) },
                                            onOpenProfile = { navController.navigate(ROUTE_ME_PROFILE) },
                                            onOpenAppSettings = { navController.navigate(ROUTE_ME_APP_SETTINGS) },
                                            onOpenDataBackup = { navController.navigate(ROUTE_ME_DATA_BACKUP) },
                                            onOpenDeviceAuth = { navController.navigate(ROUTE_DEVICE_INFO) },
                                            onOpenPermissions = { navController.navigate(ROUTE_ME_PERMISSIONS) },
                                            onOpenDiagnostics = { navController.navigate(ROUTE_ME_DIAGNOSTICS) },
                                            onOpenAbout = { navController.navigate(ROUTE_ME_ABOUT) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                UnderlyingDepthScrim(dimmed = isDetailOnTop)
            }
        }
        composable(ROUTE_RINGS_DETAIL) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                ActivityRingsDetailScreen(
                    connectionState = connectionState,
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onSyncClick = { repository.requestHistorySync() },
                    onOpenStepsDetail = { navController.navigate(ROUTE_STEPS_DETAIL) },
                    onOpenVitalityDetail = { navController.navigate(ROUTE_VITALITY_DETAIL) },
                )
            }
        }
        composable(ROUTE_HEART_DETAIL) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                HeartRateDetailScreen(
                    connectionState = connectionState,
                    liveHeartBpm = liveHeartBpm,
                    measurementStatus = measurementStatus,
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onStartHeart = { session.startRealHeart() },
                    onStopHeart = { session.stopRealHeart() },
                    onLoadDayDetail = { date -> repository.getHeartDayDetail(date) },
                )
            }
        }
        composable(ROUTE_STEPS_DETAIL) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                StepsDetailScreen(
                    connectionState = connectionState,
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onSyncClick = { repository.requestHistorySync() },
                    onLoadDayDetail = { date -> repository.getSportDayDetail(date) },
                )
            }
        }
        composable(ROUTE_SLEEP_DETAIL) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                SleepDetailScreen(
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onLoadSleepSegments = { dateSec -> repository.getSleepSegmentsForDate(dateSec) },
                )
            }
        }
        composable(ROUTE_VITALITY_DETAIL) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                VitalityDetailScreen(
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable(ROUTE_SPO2_DETAIL) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                Spo2DetailScreen(
                    connectionState = connectionState,
                    liveSpo2 = liveSpo2,
                    measurementStatus = measurementStatus,
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onStartSpo2 = { session.startRealSpo2() },
                    onStopSpo2 = { session.stopRealSpo2() },
                    onLoadDayDetail = { date -> repository.getSpo2DayDetail(date) },
                )
            }
        }
        composable(ROUTE_WEIGHT_DETAIL) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                WeightDetailScreen(
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onRecordWeight = { kg -> repository.recordWeight(kg) },
                )
            }
        }
        composable(ROUTE_TEMP_DETAIL) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                SkinTempDetailScreen(
                    connectionState = connectionState,
                    tempStatus = tempStatus,
                    snapshot = snapshot,
                    wearStatus = wearStatus,
                    onBack = { navController.popBackStack() },
                    onStartRealTemp = { session.startRealTemp() },
                    onStopRealTemp = { session.stopRealTemp() },
                    onLoadDayDetail = { date -> repository.getTempDayDetail(date) },
                )
            }
        }
        composable(ROUTE_HRV_DETAIL) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                HrvDetailScreen(
                    connectionState = connectionState,
                    liveHrvMs = liveHrvMs,
                    measurementStatus = measurementStatus,
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onStartHrv = { session.startRealHrv() },
                    onStopHrv = { session.stopRealHrv() },
                    onLoadDayDetail = { date -> repository.getHrvDayDetail(date) },
                )
            }
        }
        composable(ROUTE_HOME_CARD_EDITOR) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                HomeCardEditorScreen(
                    currentOrder = snapshot.homeCardOrder,
                    onBack = { navController.popBackStack() },
                    onSaveOrder = { order -> repository.updateHomeCardOrder(order) },
                )
            }
        }
        composable(ROUTE_DEVICE_ADD) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                AddDeviceScreen(
                    scannedRings = scannedRings,
                    permissionMessage = permissionMessage,
                    onBack = { navController.popBackStack() },
                    onRequestScan = onRequestScan,
                    onStopScan = { session.stopScan() },
                    onSelectRing = { ring ->
                        repository.bindAndConnect(ring.address, ring.name, ring.devType.coerceAtLeast(1))
                    },
                )
            }
        }
        composable(ROUTE_DEVICE_HEALTH_SETTINGS) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                DeviceHealthSettingsScreen(
                    connected = connected,
                    autoMonitorConfig = autoMonitorConfig,
                    onBack = { navController.popBackStack() },
                    onApplyConfig = { cfg -> session.setAutoMonitorConfig(cfg) },
                    onRefreshFromRing = { session.requestDevSync() },
                )
            }
        }
        composable(ROUTE_DEVICE_SENSORS) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                DeviceSensorsScreen(
                    connected = connected,
                    wearStatus = wearStatus,
                    tempStatus = tempStatus,
                    motionStreaming = motionStreaming,
                    motionPacketCount = motionPacketCount,
                    motionSamples = session.motionSamples,
                    onBack = { navController.popBackStack() },
                    onStartRealTemp = { session.startRealTemp() },
                    onStopRealTemp = { session.stopRealTemp() },
                    onRunShortOpticalProbe = { session.runShortOpticalWearProbe() },
                    onStartMotion = { session.startMotionStream() },
                    onStopMotion = { session.stopMotionStream() },
                )
            }
        }
        composable(ROUTE_DEVICE_KEEPALIVE) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                DeviceKeepAliveScreen(
                    keepAliveEnabled = keepAliveEnabled,
                    keepAliveRunning = keepAliveRunning,
                    lastBackgroundSync = lastBackgroundSync,
                    batteryOptimizationIgnored = batteryOptimizationIgnored,
                    onBack = { navController.popBackStack() },
                    onToggleKeepAlive = keepAlivePort::onToggleKeepAlive,
                    onOpenBatterySettings = keepAlivePort::onOpenBatterySettings,
                )
            }
        }
        composable(ROUTE_DEVICE_INFO) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                DeviceInfoManageScreen(
                    connectionState = connectionState,
                    reconnectStatus = reconnectStatus,
                    devInfo = devInfo,
                    battery = battery,
                    snapshot = snapshot,
                    wearStatus = wearStatus,
                    onBack = { navController.popBackStack() },
                    onSyncHistory = { repository.requestHistorySync() },
                    onRefreshBattery = { repository.requestBatteryRefresh() },
                    onReconnect = { repository.reconnectBound() },
                    onDisconnect = { session.disconnect() },
                    onUnbind = { repository.unbind() },
                )
            }
        }
        composable(ROUTE_ME_PROFILE) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                MeProfileScreen(
                    connected = connected,
                    profile = snapshot.userProfile,
                    onBack = { navController.popBackStack() },
                    onSaveProfile = { repository.saveUserProfileAndSync(it) },
                )
            }
        }
        composable(ROUTE_ME_APP_SETTINGS) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                MeAppSettingsScreen(
                    connected = connected,
                    goals = snapshot.goals,
                    profile = snapshot.userProfile,
                    currentAppIcon = currentAppIcon,
                    onSelectAppIcon = appIconPort::onSelectIcon,
                    onBack = { navController.popBackStack() },
                    onSaveGoals = { repository.updateGoals(it) },
                    onSaveProfile = { repository.saveUserProfileAndSync(it) },
                )
            }
        }
        composable(ROUTE_ME_DATA_BACKUP) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                MeDataBackupScreen(
                    backupStatus = backupStatus,
                    backupBusy = backupBusy,
                    backupPort = backupPort,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable(ROUTE_ME_PERMISSIONS) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                MePermissionsScreen(
                    permState = permSnapshot,
                    permissionsPort = permissionsPort,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable(ROUTE_ME_DIAGNOSTICS) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                MeDiagnosticsScreen(
                    logLines = logLines,
                    logPort = logPort,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable(ROUTE_ME_ABOUT) {
            DetailSheetSurface(isTransitioning = transition.isRunning) {
                MeAboutScreen(
                    appVersion = appVersion,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
