package com.luckring.self.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PeriodAggregatorTest {

    private val endDate: LocalDate = LocalDate.of(2026, 12, 14)

    @Test
    fun `localDayStart aligns instant to local midnight for explicit timezone`() {
        val shanghai = ZoneId.of("Asia/Shanghai")
        // 2026-12-14 01:30 CST = 2026-12-13 17:30 UTC
        val instant = Instant.parse("2026-12-13T17:30:00Z")
        val midnight = PeriodAggregator.localDayStart(instant, shanghai)
        assertEquals(Instant.parse("2026-12-13T16:00:00Z"), midnight)
        assertEquals(midnight, PeriodAggregator.localDayStart(LocalDate.of(2026, 12, 14), shanghai))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `dateRange rejects non-positive days`() {
        PeriodAggregator.dateRange(endDate, 0)
    }

    @Test
    fun `aggregateActivity fills missing days with -1 and excludes out-of-window records`() {
        val records = listOf(
            DailyActivityRecord(endDate.minusDays(10), steps = 9999, distanceMeters = 9999, caloriesCal = 999_000),
            DailyActivityRecord(endDate.minusDays(2), steps = 5000, distanceMeters = 3500, caloriesCal = 150_000),
            DailyActivityRecord(endDate, steps = 3000, distanceMeters = 2100, caloriesCal = 90_000)
        )
        val summary = PeriodAggregator.aggregateActivity(records, endDate, days = 4)
        assertEquals(4, summary.dates.size)
        assertEquals(listOf(-1, 5000, -1, 3000), summary.stepsSeries)
        assertEquals(listOf(-1, 3500, -1, 2100), summary.distanceSeries)
        assertEquals(listOf(-1, 150_000, -1, 90_000), summary.caloriesCalSeries)
        assertEquals(8000, summary.totalSteps)
        assertEquals(5600, summary.totalDistanceMeters)
        assertEquals(240_000, summary.totalCaloriesCal)
    }

    @Test
    fun `aggregateHeartRate and aggregateSpo2 fill missing with -1 and return null stats when empty`() {
        val emptyHr = PeriodAggregator.aggregateHeartRate(emptyList(), endDate, days = 3)
        assertEquals(listOf(-1, -1, -1), emptyHr.avgSeries)
        assertNull(emptyHr.overallAvgBpm)
        assertNull(emptyHr.overallMinBpm)
        assertNull(emptyHr.overallMaxBpm)

        val hr = PeriodAggregator.aggregateHeartRate(
            listOf(
                DailyHeartRecord(endDate.minusDays(2), avgBpm = 70, minBpm = 52, maxBpm = 110, restingBpm = 55),
                DailyHeartRecord(endDate, avgBpm = 80, minBpm = 58, maxBpm = 130, restingBpm = 60)
            ),
            endDate,
            days = 3
        )
        assertEquals(listOf(70, -1, 80), hr.avgSeries)
        assertEquals(listOf(52, -1, 58), hr.minSeries)
        assertEquals(listOf(110, -1, 130), hr.maxSeries)
        assertEquals(75, hr.overallAvgBpm)
        assertEquals(52, hr.overallMinBpm)
        assertEquals(130, hr.overallMaxBpm)

        val spo2 = PeriodAggregator.aggregateSpo2(
            listOf(
                DailySpo2Record(endDate.minusDays(1), avgPercent = 96, minPercent = 92),
                DailySpo2Record(endDate, avgPercent = 98, minPercent = 95)
            ),
            endDate,
            days = 3
        )
        assertEquals(listOf(-1, 96, 98), spo2.avgSeries)
        assertEquals(listOf(-1, 92, 95), spo2.minSeries)
        assertEquals(97, spo2.overallAvgPercent)
        assertEquals(92, spo2.overallMinPercent)
    }

    @Test
    fun `aggregateSleep excludes L1 null scores from avgScore while keeping their duration`() {
        val records = listOf(
            // L2 valid
            DailySleepRecord(endDate.minusDays(2), totalMinutes = 420, deepMinutes = 90, lightMinutes = 250, remMinutes = 80, sleepScore = 80),
            // L1 insufficient (sleepScore == null)
            DailySleepRecord(endDate.minusDays(1), totalMinutes = 120, deepMinutes = 30, lightMinutes = 60, remMinutes = 10, sleepScore = null),
            // L2 valid
            DailySleepRecord(endDate, totalMinutes = 480, deepMinutes = 120, lightMinutes = 260, remMinutes = 100, sleepScore = 90)
        )
        val summary = PeriodAggregator.aggregateSleep(records, endDate, days = 4)
        assertEquals(listOf(-1, 420, 120, 480), summary.totalMinutesSeries)
        assertEquals(listOf(-1, 80, -1, 90), summary.scoreSeries)
        // avgTotalMinutes = (420 + 120 + 480) / 3 = 340
        assertEquals(340, summary.avgTotalMinutes)
        // avgScore excludes the null L1 day -> (80 + 90) / 2 = 85
        assertEquals(85, summary.avgScore)
    }
}
