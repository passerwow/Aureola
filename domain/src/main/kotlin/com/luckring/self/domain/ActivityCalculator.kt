package com.luckring.self.domain

import java.time.Duration
import kotlin.math.roundToInt

/**
 * Activity metrics, unit conversions, score, and ring progress (Spec 6.1, 6.2, 6.6, 6.7).
 */
object ActivityCalculator {

    fun strideLengthMeters(heightCm: Int?, gender: Gender): Double {
        if (heightCm == null || heightCm <= 0) return DomainConstants.DEFAULT_STRIDE_METERS
        val factor = when (gender) {
            Gender.MALE -> DomainConstants.STRIDE_FACTOR_MALE
            Gender.FEMALE -> DomainConstants.STRIDE_FACTOR_FEMALE
            Gender.UNKNOWN -> return DomainConstants.DEFAULT_STRIDE_METERS
        }
        // Spec 6.1.1 gives height(cm) * factor (which is in cm); convert to meters.
        return (heightCm * factor) / DomainConstants.CM_PER_METER
    }

    fun resolveDistanceMeters(
        steps: Int,
        strideLengthMeters: Double,
        deviceDistanceMeters: Int? = null
    ): Int {
        if (deviceDistanceMeters != null && deviceDistanceMeters > 0) {
            return deviceDistanceMeters
        }
        val safeSteps = steps.coerceAtLeast(0)
        val safeStride = strideLengthMeters.coerceAtLeast(0.0)
        return (safeSteps * safeStride).roundToInt()
    }

    fun estimateCaloriesKcal(
        steps: Int,
        weightKg: Double,
        isRunning: Boolean = false
    ): Double {
        val safeSteps = steps.coerceAtLeast(0)
        val safeWeight = weightKg.coerceAtLeast(0.0)
        val factor = if (isRunning) DomainConstants.RUN_KCAL_FACTOR else DomainConstants.WALK_KCAL_FACTOR
        return safeSteps * safeWeight * factor
    }

    fun resolveCaloriesCal(
        steps: Int,
        weightKg: Double,
        isRunning: Boolean = false,
        deviceCaloriesCal: Int? = null
    ): Int {
        if (deviceCaloriesCal != null && deviceCaloriesCal > 0) {
            return deviceCaloriesCal
        }
        return (estimateCaloriesKcal(steps, weightKg, isRunning) * DomainConstants.CALORIES_PER_KCAL).roundToInt()
    }

    fun caloriesToKcal(caloriesCal: Int): Double =
        caloriesCal / DomainConstants.CALORIES_PER_KCAL

    fun metersToKm(meters: Int): Double =
        meters / DomainConstants.METERS_PER_KM

    fun metersToMiles(meters: Int): Double =
        meters / DomainConstants.METERS_PER_MILE

    fun kgToLb(kg: Double): Double =
        kg * DomainConstants.LB_PER_KG

    fun celsiusToFahrenheit(celsius: Double): Double =
        celsius * DomainConstants.FAHRENHEIT_SCALE + DomainConstants.FAHRENHEIT_OFFSET

    /**
     * Spec 6.2 activity score (0..100).
     * Uses +0.5 on each denominator to prevent division by zero when targets are 0.
     * Note: caloriesCal is in cal while targets.targetCaloriesKcal is in kcal.
     */
    fun activityScore(
        steps: Int,
        distanceMeters: Int,
        caloriesCal: Int,
        targets: ActivityTargets
    ): Int {
        val safeSteps = steps.coerceAtLeast(0).toDouble()
        val safeDistance = distanceMeters.coerceAtLeast(0).toDouble()
        val safeCalories = caloriesCal.coerceAtLeast(0).toDouble()

        val targetStepsDenom = targets.targetSteps.coerceAtLeast(0) + DomainConstants.ACTIVITY_TARGET_EPSILON
        val targetDistanceDenom = targets.targetDistanceMeters.coerceAtLeast(0) + DomainConstants.ACTIVITY_TARGET_EPSILON
        val targetCaloriesDenom =
            targets.targetCaloriesKcal.coerceAtLeast(0) * DomainConstants.CALORIES_PER_KCAL +
                DomainConstants.ACTIVITY_TARGET_EPSILON

        val avgRatio = (
            safeSteps / targetStepsDenom +
                safeDistance / targetDistanceDenom +
                safeCalories / targetCaloriesDenom
            ) / DomainConstants.ACTIVITY_COMPONENTS_COUNT

        return (avgRatio * DomainConstants.SCORE_PERCENT_SCALE)
            .roundToInt()
            .coerceIn(DomainConstants.SCORE_MIN, DomainConstants.SCORE_MAX)
    }

    /** Spec 6.7 three-ring progress values, each clamped to [0.0, 1.0]. */
    fun ringProgress(
        steps: Int,
        distanceMeters: Int,
        caloriesCal: Int,
        targets: ActivityTargets
    ): RingProgress {
        val stepProgress = ratioClamped(steps.coerceAtLeast(0).toDouble(), targets.targetSteps.toDouble())
        val distanceProgress = ratioClamped(
            distanceMeters.coerceAtLeast(0).toDouble(),
            targets.targetDistanceMeters.toDouble()
        )
        val calorieProgress = ratioClamped(
            caloriesCal.coerceAtLeast(0).toDouble(),
            targets.targetCaloriesKcal * DomainConstants.CALORIES_PER_KCAL
        )
        return RingProgress(
            stepProgress = stepProgress,
            distanceProgress = distanceProgress,
            calorieProgress = calorieProgress
        )
    }

    /** Unclamped three-ring progress (>= 0.0) for overflow lap visualization (> 100%). */
    fun ringProgressUnclamped(
        steps: Int,
        distanceMeters: Int,
        caloriesCal: Int,
        targets: ActivityTargets
    ): RingProgress {
        fun ratioRaw(value: Double, target: Double): Double =
            if (target <= 0.0 || value <= 0.0) 0.0 else value / target

        return RingProgress(
            stepProgress = ratioRaw(steps.coerceAtLeast(0).toDouble(), targets.targetSteps.toDouble()),
            distanceProgress = ratioRaw(distanceMeters.coerceAtLeast(0).toDouble(), targets.targetDistanceMeters.toDouble()),
            calorieProgress = ratioRaw(
                caloriesCal.coerceAtLeast(0).toDouble(),
                targets.targetCaloriesKcal * DomainConstants.CALORIES_PER_KCAL
            ),
        )
    }

    /** Spec 6.6 workout validity gate. */
    fun isSportValid(distanceMeters: Int, duration: Duration, byDistance: Boolean): Boolean =
        if (byDistance) {
            distanceMeters > DomainConstants.SPORT_MIN_VALID_DISTANCE_METERS
        } else {
            duration.seconds > DomainConstants.SPORT_MIN_VALID_DURATION_SECONDS
        }

    fun paceSecondsPerKm(speedMetersPerSec: Double): Double? =
        if (speedMetersPerSec <= 0.0) null else DomainConstants.METERS_PER_KM / speedMetersPerSec

    fun cadenceStepsPerMin(steps: Int, duration: Duration): Double? {
        if (duration.seconds <= 0L) return null
        return steps.coerceAtLeast(0) / (duration.seconds / DomainConstants.SECONDS_PER_MINUTE)
    }

    fun strideFromDistance(distanceMeters: Int, steps: Int): Double? {
        if (steps <= 0) return null
        return distanceMeters.coerceAtLeast(0).toDouble() / steps
    }

    private fun ratioClamped(value: Double, target: Double): Double {
        if (target <= 0.0) return 0.0
        return (value / target).coerceIn(0.0, 1.0)
    }
}
