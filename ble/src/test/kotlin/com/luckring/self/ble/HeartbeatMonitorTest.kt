package com.luckring.self.ble

import com.luckring.self.protocol.DataType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HeartbeatMonitorTest {

    @Test
    fun `sends heartbeat every 3s in foreground and reconnects on 3rd consecutive timeout`() = runTest {
        var heartbeats = 0
        var reconnects = 0
        val monitor = HeartbeatMonitor(
            scope = backgroundScope,
            onSendHeartbeat = { heartbeats++ },
            onReconnectRequired = { reconnects++ },
            clockMs = { testScheduler.currentTime },
            sleeper = { delay(it) },
        )

        monitor.start()
        // At 3s, 6s, 9s: within 10s timeout -> sends 3 heartbeats
        advanceTimeBy(9_000L)
        runCurrent()
        assertEquals(3, heartbeats)
        assertEquals(0, reconnects)

        // At 12s (timeout #1), 15s (timeout #2), 18s (timeout #3 -> triggers reconnect)
        advanceTimeBy(9_000L)
        runCurrent()
        assertEquals(1, reconnects)
        monitor.stop()
    }

    @Test
    fun `skips heartbeat within 5s data grace and refreshes liveness on non-sleep data`() = runTest {
        var heartbeats = 0
        var reconnects = 0
        val monitor = HeartbeatMonitor(
            scope = backgroundScope,
            onSendHeartbeat = { heartbeats++ },
            onReconnectRequired = { reconnects++ },
            clockMs = { testScheduler.currentTime },
            sleeper = { delay(it) },
        )

        monitor.start()
        advanceTimeBy(2_000L)
        monitor.onDataReceived(DataType.REAL_HEART)

        // At 3s: only 1s since data -> skipped
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(0, heartbeats)

        // Advance to 9s (7s since data > 5s grace, still within 10s since non-sleep data refreshed liveness)
        advanceTimeBy(6_000L)
        runCurrent()
        assertEquals(1, heartbeats)
        assertEquals(0, reconnects)

        // Background stops sending heartbeats
        monitor.setForeground(false)
        advanceTimeBy(15_000L)
        runCurrent()
        assertEquals(1, heartbeats)
        assertEquals(0, reconnects)
        monitor.stop()
    }
}
