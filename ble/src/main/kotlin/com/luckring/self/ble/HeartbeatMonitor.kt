package com.luckring.self.ble

import com.luckring.self.protocol.DataType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

const val HEARTBEAT_INTERVAL_MS: Long = 3_000L
const val HEARTBEAT_TIMEOUT_MS: Long = 10_000L
const val DATA_RECEIVE_GRACE_MS: Long = 5_000L
const val MAX_CONSECUTIVE_TIMEOUTS: Int = 2

/**
 * Foreground-only heartbeat monitor matching `BleHeartbeatManage.java` and Q3 ruling:
 * - Checks every 3s while in foreground; stops sending in background.
 * - Skips sending if any data arrived within the last 5s.
 * - Any incoming packet with `dataType != SLEEP (6)` refreshes liveness (`CEDevQueue:146-152`).
 * - Triggers [onReconnectRequired] on the 3rd consecutive timeout (`timeoutCount > 2`).
 */
class HeartbeatMonitor(
    private val scope: CoroutineScope,
    private val onSendHeartbeat: suspend () -> Unit,
    private val onReconnectRequired: suspend () -> Unit,
    private val intervalMs: Long = HEARTBEAT_INTERVAL_MS,
    private val timeoutMs: Long = HEARTBEAT_TIMEOUT_MS,
    private val receiveGraceMs: Long = DATA_RECEIVE_GRACE_MS,
    private val maxTimeoutsBeforeReconnect: Int = MAX_CONSECUTIVE_TIMEOUTS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
) {
    @Volatile
    private var isForeground: Boolean = true

    @Volatile
    private var isPaused: Boolean = false

    @Volatile
    private var lastAckTimeMs: Long = Long.MIN_VALUE

    @Volatile
    private var lastDataTimeMs: Long = Long.MIN_VALUE

    @Volatile
    private var timeoutCount: Int = 0

    private var job: Job? = null

    fun setForeground(foreground: Boolean) {
        isForeground = foreground
    }

    /** Pauses heartbeat ticks without disconnecting (used during active HR/SpO2 optical measurement). */
    fun setPaused(paused: Boolean) {
        isPaused = paused
        if (!paused) {
            lastAckTimeMs = clockMs()
            timeoutCount = 0
        }
    }

    fun start() {
        stop()
        lastAckTimeMs = clockMs()
        lastDataTimeMs = Long.MIN_VALUE
        timeoutCount = 0
        job = scope.launch {
            while (isActive) {
                sleeper(intervalMs)
                tick()
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        timeoutCount = 0
    }

    fun onHeartbeatAck() {
        lastAckTimeMs = clockMs()
        timeoutCount = 0
    }

    /** Any packet from the ring refreshes receive time; non-sleep packets also refresh heartbeat liveness. */
    fun onDataReceived(dataType: Int) {
        val now = clockMs()
        lastDataTimeMs = now
        if (dataType != DataType.SLEEP) {
            lastAckTimeMs = now
            timeoutCount = 0
        }
    }

    private suspend fun tick() {
        if (!isForeground || isPaused) return
        val now = clockMs()
        val sinceAck = if (lastAckTimeMs == Long.MIN_VALUE) 0L else now - lastAckTimeMs
        val sinceData = if (lastDataTimeMs == Long.MIN_VALUE) Long.MAX_VALUE else now - lastDataTimeMs

        val withinHealthyWindow = lastAckTimeMs == Long.MIN_VALUE || sinceAck <= timeoutMs || sinceData <= receiveGraceMs
        if (withinHealthyWindow) {
            if (sinceData > receiveGraceMs) {
                onSendHeartbeat()
            }
        } else {
            timeoutCount++
            if (timeoutCount > maxTimeoutsBeforeReconnect) {
                timeoutCount = 0
                onReconnectRequired()
            }
        }
    }
}
