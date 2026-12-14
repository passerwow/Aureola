package com.luckring.self.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Local-midnight alignment and weekly/monthly/N-day aggregation with -1 missing-day sentinels
 * (Spec 6.8, 8.8.1, 8.8.3, Ruling Q6).
 */
object PeriodAggregator {

    fun localDayStart(instant: Instant, zoneId: ZoneId): Instant =
        instant.atZone(zoneId).toLocalDate().atStartOfDay(zoneId).toInstant()

    fun localDayStart(date: LocalDate, zoneId: ZoneId): Instant =
        date.atStartOfDay(zoneId).toInstant()

    fun dateRange(endDate: LocalDate, days: Int): List<LocalDate> {
        require(days > 0) { "days must be positive, got $days" }
        val startDate = endDate.minusDays((days - 1).toLong())
        return List(days) { offset -> startDate.plusDays(offset.toLong()) }
    }

    fun aggregateActivity(
        records: List<DailyActivityRecord>,
        endDate: LocalDate,
        days: Int
    ): PeriodActivitySummary {
        val dates = dateRange(endDate, days)
        val byDate = records.associateBy { it.date }
        val inWindow = dates.mapNotNull { byDate[it] }

        return PeriodActivitySummary(
            dates = dates,
            stepsSeries = dates.map { byDate[it]?.steps ?: DomainConstants.MISSING_VALUE },
            distanceSeries = dates.map { byDate[it]?.distanceMeters ?: DomainConstants.MISSING_VALUE },
            caloriesCalSeries = dates.map { byDate[it]?.caloriesCal ?: DomainConstants.MISSING_VALUE },
            totalSteps = inWindow.sumOf { it.steps },
            totalDistanceMeters = inWindow.sumOf { it.distanceMeters },
            totalCaloriesCal = inWindow.sumOf { it.caloriesCal }
        )
    }

    fun aggregateHeartRate(
        records: List<DailyHeartRecord>,
        endDate: LocalDate,
        days: Int
    ): PeriodHeartSummary {
        val dates = dateRange(endDate, days)
        val byDate = records.associateBy { it.date }
        val inWindow = dates.mapNotNull { byDate[it] }

        return PeriodHeartSummary(
            dates = dates,
            avgSeries = dates.map { byDate[it]?.avgBpm ?: DomainConstants.MISSING_VALUE },
            minSeries = dates.map { byDate[it]?.minBpm ?: DomainConstants.MISSING_VALUE },
            maxSeries = dates.map { byDate[it]?.maxBpm ?: DomainConstants.MISSING_VALUE },
            overallAvgBpm = inWindow.takeIf { it.isNotEmpty() }?.map { it.avgBpm }?.average()?.roundToInt(),
            overallMinBpm = inWindow.minOfOrNull { it.minBpm },
            overallMaxBpm = inWindow.maxOfOrNull { it.maxBpm }
        )
    }

    /**
     * Ruling Q6: L1 INSUFFICIENT sleep days have sleepScore == null.
     * They keep their duration in totalMinutesSeries / avgTotalMinutes,
     * emit MISSING_VALUE (-1) in scoreSeries, and are excluded from avgScore.
     */
    fun aggregateSleep(
        records: List<DailySleepRecord>,
        endDate: LocalDate,
        days: Int
    ): PeriodSleepSummary {
        val dates = dateRange(endDate, days)
        val byDate = records.associateBy { it.date }
        val inWindow = dates.mapNotNull { byDate[it] }
        val validScores = inWindow.mapNotNull { it.sleepScore }

        return PeriodSleepSummary(
            dates = dates,
            totalMinutesSeries = dates.map { byDate[it]?.totalMinutes ?: DomainConstants.MISSING_VALUE },
            scoreSeries = dates.map { byDate[it]?.sleepScore ?: DomainConstants.MISSING_VALUE },
            avgTotalMinutes = inWindow.takeIf { it.isNotEmpty() }
                ?.map { it.totalMinutes }
                ?.average()
                ?.roundToInt(),
            avgScore = validScores.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        )
    }

    fun aggregateSpo2(
        records: List<DailySpo2Record>,
        endDate: LocalDate,
        days: Int
    ): PeriodSpo2Summary {
        val dates = dateRange(endDate, days)
        val byDate = records.associateBy { it.date }
        val inWindow = dates.mapNotNull { byDate[it] }

        return PeriodSpo2Summary(
            dates = dates,
            avgSeries = dates.map { byDate[it]?.avgPercent ?: DomainConstants.MISSING_VALUE },
            minSeries = dates.map { byDate[it]?.minPercent ?: DomainConstants.MISSING_VALUE },
            overallAvgPercent = inWindow.takeIf { it.isNotEmpty() }
                ?.map { it.avgPercent }
                ?.average()
                ?.roundToInt(),
            overallMinPercent = inWindow.minOfOrNull { it.minPercent }
        )
    }
}
