package com.luckring.self.domain

import java.time.Duration
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Sleep stage merging, REM inference, three-tier validity (Ruling Q6), and scoring (Spec 6.3, 8.5).
 */
object SleepCalculator {

    /** Sorts by startTime, drops inverted segments, and merges contiguous identical stages. */
    fun mergeAdjacentSegments(rawSegments: List<SleepSegment>): List<SleepSegment> {
        val valid = rawSegments
            .filter { !it.endTime.isBefore(it.startTime) }
            .sortedWith(compareBy<SleepSegment> { it.startTime }.thenBy { it.endTime })

        if (valid.isEmpty()) return emptyList()

        val merged = ArrayList<SleepSegment>(valid.size)
        for (segment in valid) {
            val previous = merged.lastOrNull()
            if (previous != null && previous.stage == segment.stage && previous.endTime == segment.startTime) {
                merged[merged.lastIndex] = previous.copy(endTime = segment.endTime)
            } else {
                merged.add(segment)
            }
        }
        return merged
    }

    /** Ruling Q6: <60m DISCARD; >=180m or deep+light >=120m VALID; otherwise INSUFFICIENT. */
    fun classifyValidity(
        totalDuration: Duration,
        deepDuration: Duration,
        lightDuration: Duration
    ): SleepValidity {
        val discardThreshold = Duration.ofMinutes(DomainConstants.SLEEP_DISCARD_THRESHOLD_MINUTES)
        val validTotalThreshold = Duration.ofMinutes(DomainConstants.SLEEP_VALID_TOTAL_MINUTES)
        val validCoreThreshold = Duration.ofMinutes(DomainConstants.SLEEP_VALID_CORE_MINUTES)

        return when {
            totalDuration < discardThreshold -> SleepValidity.DISCARD
            totalDuration >= validTotalThreshold || deepDuration.plus(lightDuration) >= validCoreThreshold ->
                SleepValidity.VALID
            else -> SleepValidity.INSUFFICIENT
        }
    }

    /** Spec 6.3.2 sleep score (0..100). */
    fun calculateScore(
        totalDuration: Duration,
        deepDuration: Duration,
        awakeCount: Int,
        targetSleep: Duration = Duration.ofMinutes(DomainConstants.DEFAULT_TARGET_SLEEP_MINUTES),
        sleepLatency: Duration = Duration.ZERO,
        regularScore: Double = DomainConstants.SLEEP_REGULAR_MAX_SCORE
    ): Int {
        val totalMin = totalDuration.seconds.coerceAtLeast(0L) / DomainConstants.SECONDS_PER_MINUTE
        val deepMin = deepDuration.seconds.coerceAtLeast(0L) / DomainConstants.SECONDS_PER_MINUTE
        val targetMin = targetSleep.seconds.coerceAtLeast(0L) / DomainConstants.SECONDS_PER_MINUTE
        val latencyMin = sleepLatency.seconds.coerceAtLeast(0L) / DomainConstants.SECONDS_PER_MINUTE

        val deepScore = min(deepMin / DomainConstants.SLEEP_DEEP_FULL_MINUTES, 1.0) *
            DomainConstants.SLEEP_DEEP_WEIGHT
        val durationScore = if (targetMin <= 0.0) {
            0.0
        } else {
            min(totalMin / targetMin, 1.0) * DomainConstants.SLEEP_DURATION_WEIGHT
        }
        val awakeScore = max(0.0, 1.0 - awakeCount.coerceAtLeast(0) / DomainConstants.SLEEP_AWAKE_MAX_COUNT) *
            DomainConstants.SLEEP_AWAKE_WEIGHT
        val latencyScore = max(0.0, 1.0 - latencyMin / DomainConstants.SLEEP_LATENCY_MAX_MINUTES) *
            DomainConstants.SLEEP_LATENCY_WEIGHT
        val regular = regularScore.coerceIn(0.0, DomainConstants.SLEEP_REGULAR_MAX_SCORE)

        val total = deepScore + durationScore + awakeScore + latencyScore + regular + DomainConstants.SLEEP_BASE_SCORE
        return total.roundToInt().coerceIn(DomainConstants.SCORE_MIN, DomainConstants.SCORE_MAX)
    }

    /**
     * OEM SleepManagerFragment.java:299 simple score (0..100):
     * `min(deepMin / 120 * 60, 60) + min(totalMin / 480 * 40, 40)`.
     */
    fun calculateOemSimpleScore(deepMinutes: Int, totalMinutes: Int): Int {
        if (totalMinutes <= 0) return 0
        val deepPart = min(((deepMinutes.coerceAtLeast(0) / 120.0) * 60.0).toInt(), 60)
        val totalPart = min(((totalMinutes.coerceAtLeast(0) / 480.0) * 40.0).toInt(), 40)
        return (deepPart + totalPart).coerceIn(DomainConstants.SCORE_MIN, DomainConstants.SCORE_MAX)
    }

    /**
     * Summarizes a night's sleep segments.
     * Returns null only when there are no valid segments at all.
     * Callers check summary.validity: DISCARD must not be persisted; INSUFFICIENT stores sleepScore = null.
     */
    fun summarize(
        rawSegments: List<SleepSegment>,
        targetSleep: Duration = Duration.ofMinutes(DomainConstants.DEFAULT_TARGET_SLEEP_MINUTES),
        sleepLatency: Duration = Duration.ZERO,
        regularScore: Double = DomainConstants.SLEEP_REGULAR_MAX_SCORE
    ): SleepDaySummary? {
        val merged = mergeAdjacentSegments(rawSegments)
        if (merged.isEmpty()) return null

        val startTime = merged.firstOrNull { it.stage == SleepStageType.START }?.startTime
            ?: merged.first().startTime
        val endTime = merged.maxOf { it.endTime }
        val inBedSpan = Duration.between(startTime, endTime).let {
            if (it.isNegative) Duration.ZERO else it
        }

        var deepDuration = Duration.ZERO
        var lightDuration = Duration.ZERO
        var awakeDuration = Duration.ZERO
        var awakeCount = 0
        var movementCount = 0

        for (segment in merged) {
            val segDuration = Duration.between(segment.startTime, segment.endTime)
            when (segment.stage) {
                SleepStageType.DEEP -> deepDuration = deepDuration.plus(segDuration)
                SleepStageType.LIGHT -> lightDuration = lightDuration.plus(segDuration)
                SleepStageType.WAKEUP -> {
                    awakeDuration = awakeDuration.plus(segDuration)
                    awakeCount++
                }
                // Spec 6.3.1: MOVEMENT counts toss/turn events and does NOT count as awake.
                SleepStageType.MOVEMENT -> movementCount++
                SleepStageType.START, SleepStageType.NONE -> Unit
            }
        }

        // Spec 6.3.1: firmware often omits REM, so infer remaining time clamped at >= 0.
        val inferredRem = inBedSpan.minus(deepDuration).minus(lightDuration).minus(awakeDuration)
        val remDuration = if (inferredRem.isNegative) Duration.ZERO else inferredRem
        // Actual asleep duration excludes mid-night awake gaps (matches Xiaomi Health convention).
        val totalDuration = deepDuration.plus(lightDuration).plus(remDuration)

        val validity = classifyValidity(totalDuration, deepDuration, lightDuration)
        val sleepScore = if (validity == SleepValidity.VALID) {
            calculateScore(
                totalDuration = totalDuration,
                deepDuration = deepDuration,
                awakeCount = awakeCount,
                targetSleep = targetSleep,
                sleepLatency = sleepLatency,
                regularScore = regularScore
            )
        } else {
            null
        }

        return SleepDaySummary(
            startTime = startTime,
            endTime = endTime,
            totalDuration = totalDuration,
            deepDuration = deepDuration,
            lightDuration = lightDuration,
            remDuration = remDuration,
            awakeDuration = awakeDuration,
            awakeCount = awakeCount,
            movementCount = movementCount,
            validity = validity,
            sleepScore = sleepScore
        )
    }
}
