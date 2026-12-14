package com.luckring.self.service

import android.content.Context
import android.content.Intent
import com.luckring.self.ble.BleLogger
import com.luckring.self.ble.DeviceSession
import com.luckring.self.data.RingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight composition bridge populated once by `RingApp.onCreate()`.
 * Keeps `:service` decoupled from `:app` and `:ui`.
 */
object RingServiceBridge {
    @Volatile
    private var _session: DeviceSession? = null

    @Volatile
    private var _repository: RingRepository? = null

    @Volatile
    private var _logger: BleLogger = BleLogger.NO_OP

    @Volatile
    private var _createLaunchIntent: ((Context) -> Intent)? = null

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _lastBackgroundSyncText = MutableStateFlow("尚未执行")
    val lastBackgroundSyncText: StateFlow<String> = _lastBackgroundSyncText.asStateFlow()

    fun register(
        session: DeviceSession,
        repository: RingRepository,
        logger: BleLogger,
        createLaunchIntent: (Context) -> Intent,
    ) {
        _session = session
        _repository = repository
        _logger = logger
        _createLaunchIntent = createLaunchIntent
    }

    internal fun isRegistered(): Boolean = _session != null && _repository != null

    internal fun session(): DeviceSession? = _session

    internal fun repository(): RingRepository? = _repository

    internal fun logger(): BleLogger = _logger

    internal fun createLaunchIntent(context: Context): Intent? = _createLaunchIntent?.invoke(context)

    internal fun setRunning(running: Boolean) {
        _serviceRunning.value = running
    }

    internal fun setLastBackgroundSyncText(text: String) {
        _lastBackgroundSyncText.value = text
    }
}
