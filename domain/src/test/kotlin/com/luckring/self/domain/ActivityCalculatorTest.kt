package com.luckring.self.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class ActivityCalculatorTest {

    @Test
    fun `strideLengthMeters converts cm formula to meters and handles unknown or invalid inputs`() {
        assertEquals(0.7055, ActivityCalculator.strideLengthMeters(170, Gender.MALE), 1e-4)
        assertEquals(0.6608, ActivityCalculator.strideLengthMeters(160, Gender.FEMALE), 1e-4)
        assertEquals(0.70, ActivityCalculator.strideLengthMeters(175, Gender.UNKNOWN), 1e-4)
        assertEquals(0.70, ActivityCalculator.strideLengthMeters(null, Gender.MALE), 1e-4)
        assertEquals(0.70, ActivityCalculator.strideLengthMeters(0, Gender.FEMALE), 1e-4)
        assertEquals(0.70, ActivityCalculator.strideLengthMeters(-170, Gender.MALE), 1e-4)
    }

    @Test
    fun `resolveDistanceMeters prefers device value and falls back to steps times stride`() {
        assertEquals(457, ActivityCalculator.resolveDistanceMeters(603, 0.70, deviceDistanceMeters = 457))
        assertEquals(700, ActivityCalculator.resolveDistanceMeters(1000, 0.70, deviceDistanceMeters = null))
        assertEquals(700, ActivityCalculator.resolveDistanceMeters(1000, 0.70, deviceDistanceMeters = 0))
        assertEquals(0, ActivityCalculator.resolveDistanceMeters(-10, 0.70, deviceDistanceMeters = null))
    }

    @Test
    fun `calorie estimation distinguishes walking and running and prefers device calories`() {
        assertEquals(30.0, ActivityCalculator.estimateCaloriesKcal(1000, 60.0, isRunning = false), 1e-4)
        assertEquals(60.0, ActivityCalculator.estimateCaloriesKcal(1000, 60.0, isRunning = true), 1e-4)
        assertEquals(18768, ActivityCalculator.resolveCaloriesCal(603, 60.0, deviceCaloriesCal = 18768))
        assertEquals(30_000, ActivityCalculator.resolveCaloriesCal(1000, 60.0, isRunning = false, deviceCaloriesCal = null))
    }

    @Test
    fun `unit conversions match spec 6_1_3`() {
        assertEquals(18.768, ActivityCalculator.caloriesToKcal(18768), 1e-4)
        assertEquals(1.5, ActivityCalculator.metersToKm(1500), 1e-4)
        assertEquals(1.0, ActivityCalculator.metersToMiles(1609), 1e-3)
        assertEquals(132.2772, ActivityCalculator.kgToLb(60.0), 1e-4)
        assertEquals(98.6, ActivityCalculator.celsiusToFahrenheit(37.0), 1e-4)
    }

    @Test
    fun `activityScore protects against zero targets and clamps between 0 and 100`() {
        val zeroTargets = ActivityTargets(targetSteps = 0, targetDistanceMeters = 0, targetCaloriesKcal = 0)
        assertEquals(0, ActivityCalculator.activityScore(0, 0, 0, zeroTargets))
        assertEquals(100, ActivityCalculator.activityScore(100, 50, 1000, zeroTargets))

        val normalTargets = ActivityTargets(targetSteps = 10_000, targetDistanceMeters = 7_000, targetCaloriesKcal = 300)
        // 50% on every component (150 kcal = 150,000 cal) -> ~50
        assertEquals(50, ActivityCalculator.activityScore(5_000, 3_500, 150_000, normalTargets))
        // Exceeding targets clamps to 100
        assertEquals(100, ActivityCalculator.activityScore(20_000, 15_000, 600_000, normalTargets))
        // Negative inputs clamp to 0
        assertEquals(0, ActivityCalculator.activityScore(-500, -100, -1000, normalTargets))
    }

    @Test
    fun `ringProgress clamps to 0_1 and handles zero targets safely`() {
        val targets = ActivityTargets(targetSteps = 10_000, targetDistanceMeters = 5_000, targetCaloriesKcal = 400)
        val half = ActivityCalculator.ringProgress(5_000, 7_500, 200_000, targets)
        assertEquals(0.5, half.stepProgress, 1e-4)
        assertEquals(1.0, half.distanceProgress, 1e-4)
        assertEquals(0.5, half.calorieProgress, 1e-4)

        val zeroTargets = ActivityTargets(0, 0, 0)
        val zeroProgress = ActivityCalculator.ringProgress(1000, 500, 10_000, zeroTargets)
        assertEquals(0.0, zeroProgress.stepProgress, 1e-4)
        assertEquals(0.0, zeroProgress.distanceProgress, 1e-4)
        assertEquals(0.0, zeroProgress.calorieProgress, 1e-4)
    }

    @Test
    fun `ringProgressUnclamped preserves overflow above 1_0 and guards zero targets`() {
        val targets = ActivityTargets(targetSteps = 8_000, targetDistanceMeters = 5_000, targetCaloriesKcal = 500)
        val over = ActivityCalculator.ringProgressUnclamped(13_551, 5_660, 753_000, targets)
        assertEquals(13_551.0 / 8_000.0, over.stepProgress, 1e-4)
        assertEquals(1.132, over.distanceProgress, 1e-4)
        assertEquals(1.506, over.calorieProgress, 1e-4)

        val zeroTargets = ActivityTargets(0, 0, 0)
        val zeroProgress = ActivityCalculator.ringProgressUnclamped(-100, 0, 50_000, zeroTargets)
        assertEquals(0.0, zeroProgress.stepProgress, 1e-4)
        assertEquals(0.0, zeroProgress.distanceProgress, 1e-4)
        assertEquals(0.0, zeroProgress.calorieProgress, 1e-4)
    }

    @Test
    fun `sport validity and pace cadence stride handle boundaries and zero divisors`() {
        assertFalse(ActivityCalculator.isSportValid(100, Duration.ofSeconds(120), byDistance = true))
        assertTrue(ActivityCalculator.isSportValid(101, Duration.ofSeconds(10), byDistance = true))
        assertFalse(ActivityCalculator.isSportValid(500, Duration.ofSeconds(60), byDistance = false))
        assertTrue(ActivityCalculator.isSportValid(10, Duration.ofSeconds(61), byDistance = false))

        assertNull(ActivityCalculator.paceSecondsPerKm(0.0))
        assertEquals(200.0, ActivityCalculator.paceSecondsPerKm(5.0)!!, 1e-4)

        assertNull(ActivityCalculator.cadenceStepsPerMin(100, Duration.ZERO))
        assertEquals(180.0, ActivityCalculator.cadenceStepsPerMin(1800, Duration.ofMinutes(10))!!, 1e-4)

        assertNull(ActivityCalculator.strideFromDistance(1000, 0))
        assertEquals(0.8, ActivityCalculator.strideFromDistance(800, 1000)!!, 1e-4)
    }
}
