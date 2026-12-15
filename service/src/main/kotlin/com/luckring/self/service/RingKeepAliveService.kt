package com.luckring.self.service

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import com.luckring.self.ble.BleConnectionState
import com.luckring.self.domain.WearState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground keep-alive service (`connectedDevice`) that maintains BLE link stability in the
 * background, displays live battery/wear status in a silent ongoing notification, and performs
 * wake-locked periodic history synchronization every 15 minutes.
 */
class RingKeepAliveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observeJob: Job? = null
    private var periodicSyncJob: Job? = null
    private var lastNotificationContent: KeepAliveNotificationContent? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val logger = RingServiceBridge.logger()
        if (!RingServiceBridge.isRegistered()) {
            logger.log("SVC", "bridge not registered, stopping keep-alive service")
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_STOP) {
            logger.log("SVC", "stop requested from notification")
            RingServiceBridge.repository()?.setKeepAliveEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!hasBluetoothConnectPermission(this)) {
            logger.log("SVC", "missing BLUETOOTH_CONNECT permission, stopping keep-alive service")
            stopSelf()
            return START_NOT_STICKY
        }

        val initialContent = currentNotificationContent()
        val promoted = promoteToForeground(initialContent)
        if (!promoted) {
            stopSelf()
            return START_NOT_STICKY
        }

        RingServiceBridge.setRunning(true)
        startStateObserver()
        startPeriodicSyncLoop()
        scheduleNextDozeAlarm()

        when (intent?.action) {
            ACTION_SYNC_NOW -> {
                serviceScope.launch {
                    triggerWakeLockedSync("通知栏手动同步")
                }
            }
            ACTION_PERIODIC_ALARM -> {
                serviceScope.launch {
                    triggerWakeLockedSync("休眠定时唤醒同步")
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        RingServiceBridge.logger().log("SVC", "RingKeepAliveService destroyed")
        cancelDozeAlarm()
        RingServiceBridge.setRunning(false)
        observeJob?.cancel()
        periodicSyncJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(content: KeepAliveNotificationContent): Boolean {
        val notification = buildNotification(content)
        lastNotificationContent = content
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            RingServiceBridge.logger().log("SVC", "foreground keep-alive promoted")
            true
        }.getOrElse { err ->
            RingServiceBridge.logger().log("SVC", "startForeground failed: ${err.javaClass.simpleName}: ${err.message}")
            false
        }
    }

    private fun startStateObserver() {
        if (observeJob?.isActive == true) return
        val session = RingServiceBridge.session() ?: return
        val repo = RingServiceBridge.repository() ?: return
        observeJob = serviceScope.launch {
            combine(
                session.connectionState,
                session.battery,
                repo.wearStatus,
                repo.dashboardSnapshot,
                RingServiceBridge.lastBackgroundSyncText,
            ) { connState, battery, wear, snapshot, bgSync ->
                val syncTime = snapshot.syncStatus.lastSyncInstant?.let {
                    it.atZone(ZoneId.systemDefault()).format(TIME_FMT)
                } ?: bgSync.takeIf { it != "尚未执行" }
                KeepAliveNotificationFormatter.format(
                    connectionState = connState,
                    batteryLevel = battery?.level,
                    chargingStatus = battery?.chargerStatus,
                    wearState = wear.evaluation.state,
                    todaySteps = snapshot.todaySport?.steps ?: 0,
                    lastSyncTimeText = syncTime,
                )
            }.distinctUntilChanged().collect { content ->
                if (content != lastNotificationContent) {
                    lastNotificationContent = content
                    val manager = getSystemService(NotificationManager::class.java)
                    manager?.notify(NOTIFICATION_ID, buildNotification(content))
                }
            }
        }
    }

    private fun startPeriodicSyncLoop() {
        if (periodicSyncJob?.isActive == true) return
        periodicSyncJob = serviceScope.launch {
            while (isActive) {
                delay(PERIODIC_SYNC_INTERVAL_MS)
                triggerWakeLockedSync("定时后台同步")
            }
        }
    }

    private suspend fun triggerWakeLockedSync(reason: String) {
        val session = RingServiceBridge.session() ?: return
        val repo = RingServiceBridge.repository() ?: return
        val logger = RingServiceBridge.logger()

        repo.refreshCurrentDate()
        if (session.motionStreaming.value || session.opticalProbe.value.running) {
            logger.log("SVC", "skip $reason: active sensor measurement in progress")
            return
        }

        val pm = getSystemService(PowerManager::class.java)
        val wakeLock = runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG)?.apply {
                setReferenceCounted(false)
                acquire(SYNC_WAKELOCK_TIMEOUT_MS)
            }
        }.getOrNull()

        try {
            val nowText = Instant.now().atZone(ZoneId.systemDefault()).format(TIME_FMT)
            if (session.connectionState.value == BleConnectionState.CONNECTED) {
                logger.log("SVC", "$reason: connected -> requestHistorySync + devSync (holding wakeLock ${SYNC_HOLD_MS}ms)")
                repo.requestHistorySync()
                session.requestDevSync()
                RingServiceBridge.setLastBackgroundSyncText("$nowText（$reason）")
            } else if (hasBluetoothConnectPermission(this)) {
                logger.log("SVC", "$reason: disconnected -> autoConnectIfBound (holding wakeLock ${SYNC_HOLD_MS}ms)")
                repo.autoConnectIfBound()
                RingServiceBridge.setLastBackgroundSyncText("$nowText（尝试重连）")
            }
            // Hold CPU awake long enough for queued BLE history frames & ACKs to finish transferring.
            delay(SYNC_HOLD_MS)
        } finally {
            runCatching {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            }
        }
    }

    private fun scheduleNextDozeAlarm() {
        val alarmManager = getSystemService(AlarmManager::class.java) ?: return
        val pending = createPeriodicAlarmPendingIntent()
        val triggerAt = SystemClock.elapsedRealtime() + PERIODIC_SYNC_INTERVAL_MS
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
        }
    }

    private fun cancelDozeAlarm() {
        val alarmManager = getSystemService(AlarmManager::class.java) ?: return
        runCatching {
            alarmManager.cancel(createPeriodicAlarmPendingIntent())
        }
    }

    private fun createPeriodicAlarmPendingIntent(): PendingIntent {
        val intent = Intent(this, RingKeepAliveService::class.java).setAction(ACTION_PERIODIC_ALARM)
        return PendingIntent.getForegroundService(
            this,
            REQ_PERIODIC_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun currentNotificationContent(): KeepAliveNotificationContent {
        val session = RingServiceBridge.session()
        val repo = RingServiceBridge.repository()
        val conn = session?.connectionState?.value ?: BleConnectionState.DISCONNECTED
        val bat = session?.battery?.value
        val wear = repo?.wearStatus?.value?.evaluation?.state ?: WearState.UNKNOWN
        val steps = repo?.dashboardSnapshot?.value?.todaySport?.steps ?: 0
        val syncTime = repo?.dashboardSnapshot?.value?.syncStatus?.lastSyncInstant?.let {
            it.atZone(ZoneId.systemDefault()).format(TIME_FMT)
        }
        return KeepAliveNotificationFormatter.format(
            connectionState = conn,
            batteryLevel = bat?.level,
            chargingStatus = bat?.chargerStatus,
            wearState = wear,
            todaySteps = steps,
            lastSyncTimeText = syncTime,
        )
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Aureola 后台连接保活",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "保持智能戒指后台稳定连接，并在通知栏显示电量与佩戴状态"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(content: KeepAliveNotificationContent): Notification {
        val launchIntent = RingServiceBridge.createLaunchIntent(this)
        val contentPending = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                REQ_OPEN_APP,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val syncPending = PendingIntent.getService(
            this,
            REQ_SYNC_NOW,
            Intent(this, RingKeepAliveService::class.java).setAction(ACTION_SYNC_NOW),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopPending = PendingIntent.getService(
            this,
            REQ_STOP_SERVICE,
            Intent(this, RingKeepAliveService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "立即同步", syncPending).build())
            .addAction(Notification.Action.Builder(null, "停止保活", stopPending).build())

        if (contentPending != null) {
            builder.setContentIntent(contentPending)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "luckring_keep_alive"
        private const val NOTIFICATION_ID = 1001
        private const val WAKELOCK_TAG = "Aureola:PeriodicSync"
        private const val PERIODIC_SYNC_INTERVAL_MS = 15L * 60L * 1000L
        private const val SYNC_HOLD_MS = 8_000L
        private const val SYNC_WAKELOCK_TIMEOUT_MS = 15_000L
        private const val REQ_OPEN_APP = 10
        private const val REQ_SYNC_NOW = 11
        private const val REQ_STOP_SERVICE = 12
        private const val REQ_PERIODIC_ALARM = 13

        const val ACTION_START = "com.luckring.self.service.ACTION_START"
        const val ACTION_SYNC_NOW = "com.luckring.self.service.ACTION_SYNC_NOW"
        const val ACTION_STOP = "com.luckring.self.service.ACTION_STOP"
        const val ACTION_PERIODIC_ALARM = "com.luckring.self.service.ACTION_PERIODIC_ALARM"

        private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun hasBluetoothConnectPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            return context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        }

        fun start(context: Context): Boolean {
            val appCtx = context.applicationContext
            if (!hasBluetoothConnectPermission(appCtx)) {
                RingServiceBridge.logger().log("SVC", "start skipped: BLUETOOTH_CONNECT not granted")
                return false
            }
            val intent = Intent(appCtx, RingKeepAliveService::class.java).setAction(ACTION_START)
            return runCatching {
                appCtx.startForegroundService(intent)
                true
            }.getOrElse { err ->
                RingServiceBridge.logger().log("SVC", "startForegroundService failed: ${err.javaClass.simpleName}: ${err.message}")
                false
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            appCtx.stopService(Intent(appCtx, RingKeepAliveService::class.java))
        }
    }
}
