package com.luckring.self.ble

import com.luckring.self.protocol.SendPriority
import java.util.PriorityQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val MIN_WRITE_INTERVAL_MS: Long = 30L

/**
 * Serial priority write queue enforcing at most one in-flight BLE write and a minimum
 * inter-packet interval (>= 30ms) so the ring firmware does not drop packets (spec 3.3.1).
 */
class PriorityWriteQueue(
    private val scope: CoroutineScope,
    private val writer: suspend (ByteArray) -> Boolean,
    private val minIntervalMs: Long = MIN_WRITE_INTERVAL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
) {
    private data class Item(
        val priority: Int,
        val sequence: Long,
        val packet: ByteArray,
    ) : Comparable<Item> {
        override fun compareTo(other: Item): Int {
            val byPriority = other.priority.compareTo(this.priority)
            return if (byPriority != 0) byPriority else this.sequence.compareTo(other.sequence)
        }
    }

    private val mutex = Mutex()
    private val queue = PriorityQueue<Item>()
    private var nextSeq = 0L
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)
    private var lastWriteFinishedMs = Long.MIN_VALUE
    private var workerJob: Job? = null

    fun start() {
        if (workerJob?.isActive == true) return
        workerJob = scope.launch { drainLoop() }
    }

    fun stop() {
        workerJob?.cancel()
        workerJob = null
    }

    suspend fun clear() {
        mutex.withLock { queue.clear() }
    }

    suspend fun enqueue(packets: List<ByteArray>, priority: Int = SendPriority.NORMAL) {
        if (packets.isEmpty()) return
        mutex.withLock {
            for (pkt in packets) {
                queue.add(Item(priority = priority, sequence = nextSeq++, packet = pkt))
            }
        }
        wakeSignal.trySend(Unit)
    }

    suspend fun enqueueOne(packet: ByteArray, priority: Int = SendPriority.NORMAL) {
        enqueue(listOf(packet), priority)
    }

    private suspend fun drainLoop() {
        while (true) {
            val item = mutex.withLock { queue.poll() }
            if (item == null) {
                wakeSignal.receive()
                continue
            }
            if (lastWriteFinishedMs != Long.MIN_VALUE) {
                val elapsed = clockMs() - lastWriteFinishedMs
                val remaining = minIntervalMs - elapsed
                if (remaining > 0L) {
                    sleeper(remaining)
                }
            }
            writer(item.packet)
            lastWriteFinishedMs = clockMs()
        }
    }
}
