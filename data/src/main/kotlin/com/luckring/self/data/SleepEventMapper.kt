package com.luckring.self.data

import com.luckring.self.domain.PeriodAggregator
import com.luckring.self.domain.SleepSegment as DomainSleepSegment
import com.luckring.self.domain.SleepStageType
import com.luckring.self.protocol.SleepStage
import com.luckring.self.protocol.payload.SleepSegment as ProtocolSleepEvent
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

data class MappedSleepNight(
    /** Local-midnight epoch seconds for the attributed sleep date. */
    val dateEpochSec: Long,
    val segments: List<DomainSleepSegment>,
    /** Total duration in minutes of post-08:30 nap sessions that were kept separate from main sleep. */
    val napMinutes: Int = 0,
)

/**
 * Converts K6 sleep state-transition events `(stage, timestamp)` into contiguous domain sleep
 * nights matching `ProcessDATA_TYPE_SLEEP_NEW.java:94-98,244-269` & `SleepDataViewNew.java:142-227`:
 * - `START(1)` opens a raw sleep session; `WAKEUP(4)` closes it.
 * - Multiple sessions attributed to the same sleep day are overlap-filtered (`cur.start < prev.end`
 *   dropped) and merged into the main night when `cur.start <= 08:30 local` on the wake date OR
 *   `gap <= 30 min`, inserting an explicit `WAKEUP(4)` bridge segment so awakening duration is exact.
 * - Sessions after `08:30` with `gap > 30 min` are accumulated as `napMinutes` without clobbering
 *   the main night.
 */
object SleepEventMapper {
    private const val NEXT_DAY_CUTOFF_HOUR = 20
    private const val MAIN_SLEEP_MERGE_GAP_MINUTES = 30L
    private val MAIN_SLEEP_BOUNDARY_TIME: LocalTime = LocalTime.of(8, 30)

    private data class RawNightSession(
        val dateEpochSec: Long,
        val startTime: Instant,
        val endTime: Instant,
        val segments: List<DomainSleepSegment>,
    )

    fun toNightSegments(
        events: List<ProtocolSleepEvent>,
        zoneId: ZoneId,
    ): List<MappedSleepNight> {
        if (events.size < 2) return emptyList()

        val sorted = events.sortedBy { it.timestamp }
        val rawSessions = ArrayList<MutableList<ProtocolSleepEvent>>()
        var current = ArrayList<ProtocolSleepEvent>()

        for (event in sorted) {
            when (event.stage) {
                SleepStage.START -> {
                    if (current.size >= 2) {
                        rawSessions.add(current)
                    }
                    current = arrayListOf(event)
                }
                SleepStage.WAKEUP -> {
                    current.add(event)
                    if (current.size >= 2) {
                        rawSessions.add(current)
                    }
                    current = ArrayList()
                }
                else -> {
                    current.add(event)
                }
            }
        }
        if (current.size >= 2) {
            rawSessions.add(current)
        }

        val built = rawSessions.mapNotNull { buildRawSession(it, zoneId) }
        if (built.isEmpty()) return emptyList()

        return built
            .groupBy { it.dateEpochSec }
            .toSortedMap()
            .values
            .map { sameDay -> mergeSameDaySessions(sameDay, zoneId) }
    }

    /**
     * Merges already-persisted sleep segments for a sleep day with newly arrived segments from an
     * incremental BLE SLEEP(6) packet, preserving earlier sessions and inserting WAKEUP bridges.
     */
    fun mergeWithExisting(
        dateEpochSec: Long,
        existingSegments: List<DomainSleepSegment>,
        incomingSegments: List<DomainSleepSegment>,
        zoneId: ZoneId,
    ): MappedSleepNight {
        if (existingSegments.isEmpty()) {
            return MappedSleepNight(dateEpochSec = dateEpochSec, segments = incomingSegments)
        }
        if (incomingSegments.isEmpty()) {
            return MappedSleepNight(dateEpochSec = dateEpochSec, segments = existingSegments)
        }
        val existingSession = RawNightSession(
            dateEpochSec = dateEpochSec,
            startTime = existingSegments.minOf { it.startTime },
            endTime = existingSegments.maxOf { it.endTime },
            segments = existingSegments,
        )
        val incomingSession = RawNightSession(
            dateEpochSec = dateEpochSec,
            startTime = incomingSegments.minOf { it.startTime },
            endTime = incomingSegments.maxOf { it.endTime },
            segments = incomingSegments,
        )
        return mergeSameDaySessions(listOf(existingSession, incomingSession), zoneId)
    }

    private fun mergeSameDaySessions(
        sessions: List<RawNightSession>,
        zoneId: ZoneId,
    ): MappedSleepNight {
        val sorted = sessions.sortedWith(
            compareBy<RawNightSession> { it.startTime }.thenByDescending { it.endTime },
        )
        // SleepDataViewNew.java: drop overlapping sessions (cur.start < prev.end) to avoid negative gaps.
        val filtered = ArrayList<RawNightSession>(sorted.size)
        var prevEnd: Instant? = null
        for (s in sorted) {
            if (prevEnd == null || !s.startTime.isBefore(prevEnd)) {
                filtered.add(s)
                prevEnd = s.endTime
            }
        }
        if (filtered.size == 1) {
            val only = filtered[0]
            return MappedSleepNight(dateEpochSec = only.dateEpochSec, segments = only.segments)
        }

        val boundaryDate = filtered.last().endTime.atZone(zoneId).toLocalDate()
        val boundaryInstant = boundaryDate.atTime(MAIN_SLEEP_BOUNDARY_TIME).atZone(zoneId).toInstant()

        val mainSegments = ArrayList<DomainSleepSegment>(filtered[0].segments)
        var mainEnd = filtered[0].endTime
        var hasNap = false
        var napMinutes = 0

        for (i in 1 until filtered.size) {
            val cur = filtered[i]
            val gapMin = Duration.between(mainEnd, cur.startTime).toMinutes().coerceAtLeast(0L)
            val isMainSleep = !cur.startTime.isAfter(boundaryInstant) || gapMin <= MAIN_SLEEP_MERGE_GAP_MINUTES
            if (isMainSleep && !hasNap) {
                if (cur.startTime.isAfter(mainEnd)) {
                    mainSegments.add(DomainSleepSegment(mainEnd, cur.startTime, SleepStageType.WAKEUP))
                }
                mainSegments.addAll(cur.segments.filterNot { it.stage == SleepStageType.START })
                mainEnd = cur.endTime
            } else {
                hasNap = true
                napMinutes += Duration.between(cur.startTime, cur.endTime).toMinutes().coerceAtLeast(0L).toInt()
            }
        }

        return MappedSleepNight(
            dateEpochSec = filtered[0].dateEpochSec,
            segments = mainSegments,
            napMinutes = napMinutes,
        )
    }

    private fun buildRawSession(
        session: List<ProtocolSleepEvent>,
        zoneId: ZoneId,
    ): RawNightSession? {
        if (session.size < 2) return null

        val segments = ArrayList<DomainSleepSegment>(session.size)
        val first = session.first()
        if (first.stage == SleepStage.START) {
            segments.add(DomainSleepSegment(first.timestamp, first.timestamp, SleepStageType.START))
        }

        for (i in 0 until session.size - 1) {
            val from = session[i]
            val to = session[i + 1]
            if (to.timestamp.isBefore(from.timestamp)) continue
            val mappedStage = when (from.stage) {
                // ProcessDATA_TYPE_SLEEP_NEW.java:45-47 treats opening START span as LIGHT sleep
                SleepStage.START -> SleepStageType.LIGHT
                else -> SleepStageType.fromCode(from.stage)
            }
            segments.add(DomainSleepSegment(from.timestamp, to.timestamp, mappedStage))
        }

        if (segments.isEmpty()) return null
        val wakeTime = session.last().timestamp
        val dateEpochSec = attributeSleepDate(wakeTime, zoneId)
        return RawNightSession(
            dateEpochSec = dateEpochSec,
            startTime = first.timestamp,
            endTime = wakeTime,
            segments = segments,
        )
    }

    /** Matches `ProcessDATA_TYPE_SLEEP_NEW.java:94-98`: wake >= 20:00 local -> next day midnight. */
    fun attributeSleepDate(wakeTime: Instant, zoneId: ZoneId): Long {
        val localZoned = wakeTime.atZone(zoneId)
        val date = if (localZoned.hour >= NEXT_DAY_CUTOFF_HOUR) {
            localZoned.toLocalDate().plusDays(1)
        } else {
            localZoned.toLocalDate()
        }
        return PeriodAggregator.localDayStart(date, zoneId).epochSecond
    }
}
