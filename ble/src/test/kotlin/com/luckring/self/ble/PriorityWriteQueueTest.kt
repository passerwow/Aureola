package com.luckring.self.ble

import com.luckring.self.protocol.SendPriority
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PriorityWriteQueueTest {

    @Test
    fun `sends higher priority packets first and enforces at least 30ms spacing`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val written = ArrayList<Pair<Long, Byte>>()
        val queue = PriorityWriteQueue(
            scope = backgroundScope,
            writer = { pkt ->
                written.add(testScheduler.currentTime to pkt[0])
                true
            },
            minIntervalMs = MIN_WRITE_INTERVAL_MS,
            clockMs = { testScheduler.currentTime },
            sleeper = { ms -> delay(ms) },
        )

        // Enqueue before starting worker so priority order is deterministic
        queue.enqueueOne(byteArrayOf(1), priority = SendPriority.LOW)
        queue.enqueueOne(byteArrayOf(2), priority = SendPriority.NORMAL)
        queue.enqueueOne(byteArrayOf(3), priority = SendPriority.HIGH)
        queue.start()

        runCurrent()
        assertEquals(1, written.size)
        assertEquals(3.toByte(), written[0].second)

        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(2, written.size)
        assertEquals(2.toByte(), written[1].second)
        assertTrue(written[1].first - written[0].first >= MIN_WRITE_INTERVAL_MS)

        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(3, written.size)
        assertEquals(1.toByte(), written[2].second)
        assertTrue(written[2].first - written[1].first >= MIN_WRITE_INTERVAL_MS)

        queue.stop()
        assertTrue(dispatcher.toString().isNotEmpty())
    }
}
