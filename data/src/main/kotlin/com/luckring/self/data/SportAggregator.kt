package com.luckring.self.data

import com.luckring.self.data.db.DevSportTb
import java.time.Instant
import java.time.ZoneId

/**
 * Matches original APK `DevSportDataManager.java:71-113`:
 * - Every K6_Sport packet from the ring is already the day's cumulative total (NOT a delta).
 * - Detail records are bucketed to local 30-minute boundaries (`HH:00:00` / `HH:30:00`).
 * - Daily summary uses the highest cumulative snapshot of the day (never summed across snapshots).
 */
object SportAggregator {
    private const val HALF_HOUR_MINUTE = 30

    fun floorToHalfHour(instant: Instant, zoneId: ZoneId): Instant {
        val zdt = instant.atZone(zoneId)
        val bucketMinute = if (zdt.minute >= HALF_HOUR_MINUTE) HALF_HOUR_MINUTE else 0
        return zdt.withMinute(bucketMinute).withSecond(0).withNano(0).toInstant()
    }

    fun selectDailyCumulative(dayRows: List<DevSportTb>): DevSportTb? =
        dayRows.maxWithOrNull(
            compareBy<DevSportTb> { it.steps }
                .thenBy { it.distance }
                .thenBy { it.calories }
                .thenBy { it.startTime },
        )

    /**
     * Converts a day's cumulative 30-minute ring sport snapshots into 24 non-negative hourly step
     * increments so `result.sum() == (selectDailyCumulative(dayRows)?.steps ?: 0)`.
     */
    fun hourlyStepDeltas(dayRows: List<DevSportTb>, zoneId: ZoneId): IntArray {
        val buckets = IntArray(24)
        if (dayRows.isEmpty()) return buckets
        val sorted = dayRows.sortedWith(compareBy<DevSportTb> { it.startTime }.thenBy { it.steps })
        var runningMax = 0
        for (row in sorted) {
            val steps = row.steps.coerceAtLeast(0)
            val delta = (steps - runningMax).coerceAtLeast(0)
            if (steps > runningMax) {
                runningMax = steps
            }
            if (delta > 0) {
                val hour = Instant.ofEpochSecond(row.startTime).atZone(zoneId).hour.coerceIn(0, 23)
                buckets[hour] += delta
            }
        }
        return buckets
    }
}
