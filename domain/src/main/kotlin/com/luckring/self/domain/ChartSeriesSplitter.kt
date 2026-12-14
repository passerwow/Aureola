package com.luckring.self.domain

/** Single time-of-day measurement point for daily trend charts (`minuteOfDay` in `0f..1440f`). */
data class TimeValuePoint(
    val minuteOfDay: Float,
    val value: Float,
)

/**
 * Splits daily time-series samples into contiguous segments so charts render missing intervals
 * as visual breaks (gaps) instead of bridging across off-finger periods or filling zeros (Spec 08).
 */
object ChartSeriesSplitter {
    const val DEFAULT_MAX_GAP_MINUTES: Float = 45f

    fun splitByGap(
        points: List<TimeValuePoint>,
        maxGapMinutes: Float = DEFAULT_MAX_GAP_MINUTES,
    ): List<List<TimeValuePoint>> {
        if (points.isEmpty()) return emptyList()
        val sorted = points
            .filter { it.minuteOfDay.isFinite() && it.value.isFinite() && it.minuteOfDay in 0f..1440f }
            .sortedBy { it.minuteOfDay }
        if (sorted.isEmpty()) return emptyList()

        // Deduplicate identical minuteOfDay keeping the latest reading so X is strictly increasing.
        val deduped = ArrayList<TimeValuePoint>(sorted.size)
        for (p in sorted) {
            if (deduped.isNotEmpty() && deduped.last().minuteOfDay == p.minuteOfDay) {
                deduped[deduped.lastIndex] = p
            } else {
                deduped.add(p)
            }
        }

        val segments = ArrayList<MutableList<TimeValuePoint>>()
        var current = mutableListOf(deduped.first())
        for (i in 1 until deduped.size) {
            val prev = deduped[i - 1]
            val next = deduped[i]
            if (next.minuteOfDay - prev.minuteOfDay > maxGapMinutes) {
                segments.add(current)
                current = mutableListOf(next)
            } else {
                current.add(next)
            }
        }
        segments.add(current)
        return segments
    }
}
