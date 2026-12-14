package com.luckring.self.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

enum class Gender {
    FEMALE,
    MALE,
    UNKNOWN
}

data class ActivityTargets(
    val targetSteps: Int,
    val targetDistanceMeters: Int,
    /** Daily calorie goal in kcal (Spec 5.2.10, 6.2). */
    val targetCaloriesKcal: Int
)

data class RingProgress(
    val stepProgress: Double,
    val distanceProgress: Double,
    val calorieProgress: Double
)

/** Rolling 7-day heart-rate cardio load combining PAI points and WHO moderate/vigorous minutes. */
data class CardioLoadSummary(
    val pai7Day: Int,
    val todayPai: Int,
    val moderateMinutes7Day: Int,
    val vigorousMinutes7Day: Int,
    /** Moderate + 2 * Vigorous minutes (WHO adult guideline target: 150 min/week). */
    val whoEquivalentMinutes7Day: Int,
    val whoTargetProgress: Double
)

/** Matches Chapter 10.6 sleep stage codes without coupling :domain to :protocol. */
enum class SleepStageType(val code: Int) {
    NONE(0),
    START(1),
    DEEP(2),
    LIGHT(3),
    WAKEUP(4),
    MOVEMENT(5);

    companion object {
        fun fromCode(code: Int): SleepStageType =
            entries.firstOrNull { it.code == code } ?: NONE
    }
}

/** Ruling Q6 three-tier sleep validity. */
enum class SleepValidity {
    /** L0: total < 60 min; discard completely. */
    DISCARD,

    /** L1: 60..179 min and deep + light < 120 min; store segments/day row with null score. */
    INSUFFICIENT,

    /** L2: total >= 180 min or deep + light >= 120 min; valid and scored. */
    VALID
}

data class SleepSegment(
    val startTime: Instant,
    val endTime: Instant,
    val stage: SleepStageType
)

data class SleepDaySummary(
    val startTime: Instant,
    val endTime: Instant,
    val totalDuration: Duration,
    val deepDuration: Duration,
    val lightDuration: Duration,
    val remDuration: Duration,
    val awakeDuration: Duration,
    val awakeCount: Int,
    val movementCount: Int,
    val validity: SleepValidity,
    /** Non-null only when validity == SleepValidity.VALID (Ruling Q6). */
    val sleepScore: Int?
)

data class HeartRateSample(
    val timestamp: Instant,
    val bpm: Int
)

data class HeartRateDaySummary(
    val avgBpm: Int,
    val minBpm: Int,
    val maxBpm: Int,
    val restingBpm: Int,
    val sampleCount: Int
)

enum class HeartRateZone {
    BELOW_WARMUP,
    WARMUP,
    FAT_BURN,
    AEROBIC,
    ANAEROBIC,
    PEAK
}

enum class StressLevel {
    RELAXED,
    NORMAL,
    ELEVATED,
    HIGH
}

data class HrvSampleDomain(
    val timestamp: Instant,
    val hrvMs: Int
)

data class HrvDaySummary(
    val avgHrv: Int,
    val minHrv: Int,
    val maxHrv: Int,
    val stressScore: Int,
    val stressLevel: StressLevel,
    val sampleCount: Int
)

data class Spo2Sample(
    val timestamp: Instant,
    val spo2Percent: Int
)

enum class Spo2Level {
    NORMAL,
    LOW,
    CRITICAL
}

data class Spo2DaySummary(
    val avgPercent: Int,
    val minPercent: Int,
    val maxPercent: Int,
    val sampleCount: Int,
    val minLevel: Spo2Level
)

data class TemperatureSample(
    val timestamp: Instant,
    val wristTempCelsius: Double
)

data class TemperatureDaySummary(
    val sleepAvgCelsius: Double?,
    val daytimeAvgCelsius: Double?,
    val isAbnormalFluctuation: Boolean
)

data class DailyActivityRecord(
    val date: LocalDate,
    val steps: Int,
    val distanceMeters: Int,
    /** Calories in cal (divide by 1000 for kcal). */
    val caloriesCal: Int
)

data class DailyHeartRecord(
    val date: LocalDate,
    val avgBpm: Int,
    val minBpm: Int,
    val maxBpm: Int,
    val restingBpm: Int
)

data class DailySleepRecord(
    val date: LocalDate,
    val totalMinutes: Int,
    val deepMinutes: Int,
    val lightMinutes: Int,
    val remMinutes: Int,
    /** Null for L1 INSUFFICIENT sleep; excluded from period score averages (Ruling Q6). */
    val sleepScore: Int?
)

data class DailySpo2Record(
    val date: LocalDate,
    val avgPercent: Int,
    val minPercent: Int
)

data class PeriodActivitySummary(
    val dates: List<LocalDate>,
    val stepsSeries: List<Int>,
    val distanceSeries: List<Int>,
    val caloriesCalSeries: List<Int>,
    val totalSteps: Int,
    val totalDistanceMeters: Int,
    val totalCaloriesCal: Int
)

data class PeriodHeartSummary(
    val dates: List<LocalDate>,
    val avgSeries: List<Int>,
    val minSeries: List<Int>,
    val maxSeries: List<Int>,
    val overallAvgBpm: Int?,
    val overallMinBpm: Int?,
    val overallMaxBpm: Int?
)

data class PeriodSleepSummary(
    val dates: List<LocalDate>,
    val totalMinutesSeries: List<Int>,
    val scoreSeries: List<Int>,
    val avgTotalMinutes: Int?,
    val avgScore: Int?
)

data class PeriodSpo2Summary(
    val dates: List<LocalDate>,
    val avgSeries: List<Int>,
    val minSeries: List<Int>,
    val overallAvgPercent: Int?,
    val overallMinPercent: Int?
)
