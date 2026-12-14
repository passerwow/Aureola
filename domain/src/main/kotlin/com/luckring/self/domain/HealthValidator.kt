package com.luckring.self.domain

import java.time.Instant
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Single heart-rate zone bucket in a day/period breakdown. */
data class HeartZoneSlice(
    val zone: HeartRateZone,
    val sampleCount: Int,
    val ratio: Double,
)

/**
 * Health sample validation, daily heart/SpO2/temperature summarization, and classification
 * (Spec 6.4, 6.5, 8.3, 8.4, 8.7.1, 8.8.2).
 */
object HealthValidator {

    fun isValidHeartRate(bpm: Int): Boolean =
        bpm in DomainConstants.HR_MIN_VALID..DomainConstants.HR_MAX_VALID

    fun isValidHrv(hrvMs: Int): Boolean =
        hrvMs in DomainConstants.HRV_MIN_VALID..DomainConstants.HRV_MAX_VALID

    fun summarizeHrv(samples: List<HrvSampleDomain>): HrvDaySummary? {
        val valid = samples.map { it.hrvMs }.filter(::isValidHrv)
        if (valid.isEmpty()) return null
        val avg = valid.average().roundToInt()
        val stress = stressFromRmssd(avg.toDouble())
        return HrvDaySummary(
            avgHrv = avg,
            minHrv = valid.min(),
            maxHrv = valid.max(),
            stressScore = stress,
            stressLevel = classifyStress(stress),
            sampleCount = valid.size,
        )
    }

    fun isValidSpo2(spo2Percent: Int): Boolean =
        spo2Percent in DomainConstants.SPO2_MIN_VALID..DomainConstants.SPO2_MAX_VALID

    fun isValidWristTemp(tempCelsius: Double): Boolean =
        tempCelsius in DomainConstants.TEMP_MIN_VALID_C..DomainConstants.TEMP_MAX_VALID_C

    fun isValidHourlySteps(steps: Int): Boolean =
        steps in 0..DomainConstants.HOURLY_STEPS_MAX_VALID

    fun isValidGpsAccuracy(accuracyMeters: Double): Boolean =
        accuracyMeters >= 0.0 && accuracyMeters <= DomainConstants.GPS_MAX_ACCURACY_METERS

    /** Spec 6.4.1: mean of the lowest 10% valid heart rate samples (at least 1 sample). */
    fun restingHeartRate(bpms: List<Int>): Int? {
        val sorted = bpms.filter(::isValidHeartRate).sorted()
        if (sorted.isEmpty()) return null
        val k = max(1, (sorted.size * DomainConstants.RESTING_HR_QUANTILE).toInt())
        return sorted.take(k).average().roundToInt()
    }

    fun summarizeHeartRate(samples: List<HeartRateSample>): HeartRateDaySummary? {
        val validBpms = samples.map { it.bpm }.filter(::isValidHeartRate)
        if (validBpms.isEmpty()) return null
        return HeartRateDaySummary(
            avgBpm = validBpms.average().roundToInt(),
            minBpm = validBpms.min(),
            maxBpm = validBpms.max(),
            restingBpm = restingHeartRate(validBpms) ?: validBpms.min(),
            sampleCount = validBpms.size
        )
    }

    /** Spec 6.4.2 heart rate training zones based on HRmax = 220 - age. */
    fun heartRateZone(bpm: Int, ageYears: Int): HeartRateZone? {
        val hrMax = DomainConstants.HR_MAX_BASE - ageYears
        if (hrMax <= 0 || !isValidHeartRate(bpm)) return null
        val ratio = bpm.toDouble() / hrMax
        return when {
            ratio < DomainConstants.HR_ZONE_WARMUP_MIN -> HeartRateZone.BELOW_WARMUP
            ratio < DomainConstants.HR_ZONE_FAT_BURN_MIN -> HeartRateZone.WARMUP
            ratio < DomainConstants.HR_ZONE_AEROBIC_MIN -> HeartRateZone.FAT_BURN
            ratio < DomainConstants.HR_ZONE_ANAEROBIC_MIN -> HeartRateZone.AEROBIC
            ratio < DomainConstants.HR_ZONE_PEAK_MIN -> HeartRateZone.ANAEROBIC
            else -> HeartRateZone.PEAK
        }
    }

    /** Spec 6.4.3 HRV RMSSD (ms) to stress score [0, 100]. */
    fun stressFromRmssd(rmssdMs: Double): Int =
        (DomainConstants.SCORE_PERCENT_SCALE - rmssdMs)
            .roundToInt()
            .coerceIn(DomainConstants.SCORE_MIN, DomainConstants.SCORE_MAX)

    /** Spec 6.4.3 fallback stress estimation when HRV is unavailable. */
    fun stressFromHeartRate(bpm: Int, restingBpm: Int): Int =
        ((bpm - restingBpm) * DomainConstants.STRESS_HR_MULTIPLIER + DomainConstants.STRESS_HR_OFFSET)
            .coerceIn(DomainConstants.SCORE_MIN, DomainConstants.SCORE_MAX)

    fun classifyStress(stress: Int): StressLevel = when {
        stress <= DomainConstants.STRESS_RELAXED_MAX -> StressLevel.RELAXED
        stress <= DomainConstants.STRESS_NORMAL_MAX -> StressLevel.NORMAL
        stress <= DomainConstants.STRESS_ELEVATED_MAX -> StressLevel.ELEVATED
        else -> StressLevel.HIGH
    }

    /** Spec 6.5.1 / 8.3.2 SpO2 clinical bucket. */
    fun classifySpo2(spo2Percent: Int): Spo2Level = when {
        spo2Percent >= DomainConstants.SPO2_NORMAL_MIN -> Spo2Level.NORMAL
        spo2Percent >= DomainConstants.SPO2_LOW_MIN -> Spo2Level.LOW
        else -> Spo2Level.CRITICAL
    }

    fun summarizeSpo2(samples: List<Spo2Sample>): Spo2DaySummary? {
        val valid = samples.map { it.spo2Percent }.filter(::isValidSpo2)
        if (valid.isEmpty()) return null
        val minVal = valid.min()
        return Spo2DaySummary(
            avgPercent = valid.average().roundToInt(),
            minPercent = minVal,
            maxPercent = valid.max(),
            sampleCount = valid.size,
            minLevel = classifySpo2(minVal)
        )
    }

    /** Spec 6.5.2: wrist sensor reads ~0.5C below core body temperature. */
    fun wristToCoreTemp(wristTempCelsius: Double): Double =
        wristTempCelsius + DomainConstants.TEMP_WRIST_TO_CORE_OFFSET_C

    /**
     * Spec 6.5.2 & 8.4.3: splits valid wrist temperatures into sleep-window baseline vs daytime,
     * and flags abnormal fluctuation when |todayMean - baseline7Day| >= 0.5C.
     */
    fun summarizeTemperature(
        samples: List<TemperatureSample>,
        sleepStart: Instant?,
        sleepEnd: Instant?,
        baseline7DayCelsius: Double?
    ): TemperatureDaySummary? {
        val valid = samples.filter { isValidWristTemp(it.wristTempCelsius) }
        if (valid.isEmpty()) return null

        val hasSleepWindow = sleepStart != null && sleepEnd != null && !sleepEnd.isBefore(sleepStart)
        val (sleepSamples, daySamples) = if (hasSleepWindow) {
            valid.partition { !it.timestamp.isBefore(sleepStart) && !it.timestamp.isAfter(sleepEnd) }
        } else {
            emptyList<TemperatureSample>() to valid
        }

        val todayMean = valid.map { it.wristTempCelsius }.average()
        val isAbnormal = baseline7DayCelsius != null &&
            abs(todayMean - baseline7DayCelsius) >= DomainConstants.TEMP_ABNORMAL_FLUCTUATION_C

        return TemperatureDaySummary(
            sleepAvgCelsius = sleepSamples.takeIf { it.isNotEmpty() }?.map { it.wristTempCelsius }?.average(),
            daytimeAvgCelsius = daySamples.takeIf { it.isNotEmpty() }?.map { it.wristTempCelsius }?.average(),
            isAbnormalFluctuation = isAbnormal
        )
    }

    /**
     * Groups valid heart rate samples into the 6 training zones ordered from resting to peak.
     * Returns an empty list when no valid samples exist or HRmax is invalid.
     */
    fun summarizeHeartZones(bpms: List<Int>, ageYears: Int): List<HeartZoneSlice> {
        val counts = LinkedHashMap<HeartRateZone, Int>(HeartRateZone.entries.size).apply {
            for (zone in HeartRateZone.entries) put(zone, 0)
        }
        var total = 0
        for (bpm in bpms) {
            val zone = heartRateZone(bpm, ageYears) ?: continue
            counts[zone] = (counts[zone] ?: 0) + 1
            total++
        }
        if (total == 0) return emptyList()
        return HeartRateZone.entries.map { zone ->
            val count = counts[zone] ?: 0
            HeartZoneSlice(
                zone = zone,
                sampleCount = count,
                ratio = count.toDouble() / total.toDouble(),
            )
        }
    }

    /**
     * Computes average valid BPM during a sleep window `[sleepStart, sleepEnd]` (inclusive).
     * Returns null when the sleep window is absent/invalid or no valid HR samples overlap.
     */
    fun sleepAverageHeartRate(
        samples: List<HeartRateSample>,
        sleepStart: Instant?,
        sleepEnd: Instant?,
    ): Int? {
        if (sleepStart == null || sleepEnd == null || sleepEnd.isBefore(sleepStart)) return null
        val inSleep = samples
            .asSequence()
            .filter { isValidHeartRate(it.bpm) && !it.timestamp.isBefore(sleepStart) && !it.timestamp.isAfter(sleepEnd) }
            .map { it.bpm }
            .toList()
        if (inSleep.isEmpty()) return null
        return inSleep.average().roundToInt()
    }
}
