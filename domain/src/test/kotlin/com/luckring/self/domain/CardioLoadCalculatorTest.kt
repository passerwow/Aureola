package com.luckring.self.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CardioLoadCalculatorTest {

    private val todayStart: Instant = Instant.parse("2026-12-14T00:00:00Z")

    @Test
    fun `empty or invalid samples return all zeros`() {
        val empty = CardioLoadCalculator.calculate(emptyList(), todayStart)
        assertEquals(0, empty.pai7Day)
        assertEquals(0, empty.whoEquivalentMinutes7Day)

        val invalid = CardioLoadCalculator.calculate(
            listOf(HeartRateSample(todayStart, 10), HeartRateSample(todayStart.plusSeconds(60), 250)),
            todayStart,
        )
        assertEquals(0, invalid.pai7Day)
        assertEquals(0.0, invalid.whoTargetProgress, 1e-4)
    }

    @Test
    fun `resting samples produce zero PAI and zero WHO minutes`() {
        // age=30 -> HRmax=190, resting=60 -> HRR=130; bpm=80 -> hrr=0.15 < 0.40
        val samples = (0 until 60).map { min ->
            HeartRateSample(todayStart.plusSeconds(min * 60L), bpm = 75)
        }
        val summary = CardioLoadCalculator.calculate(samples, todayStart, ageYears = 30, restingBpmOverride = 60)
        assertEquals(0, summary.pai7Day)
        assertEquals(0, summary.todayPai)
        assertEquals(0, summary.whoEquivalentMinutes7Day)
    }

    @Test
    fun `150 minutes moderate effort yields 150 WHO minutes and ~100 PAI`() {
        // age=30 -> HRmax=190, resting=60 -> HRR=130; 55% HRR = 60 + 71.5 = 132 bpm
        val samples = (0 until 150).map { min ->
            HeartRateSample(todayStart.plusSeconds(min * 60L), bpm = 132)
        }
        val summary = CardioLoadCalculator.calculate(samples, todayStart, ageYears = 30, restingBpmOverride = 60)
        assertEquals(150, summary.moderateMinutes7Day)
        assertEquals(0, summary.vigorousMinutes7Day)
        assertEquals(150, summary.whoEquivalentMinutes7Day)
        assertEquals(1.0, summary.whoTargetProgress, 1e-4)
        assertTrue("Expected PAI near 100, got ${summary.pai7Day}", summary.pai7Day in 95..110)
    }

    @Test
    fun `75 minutes vigorous effort yields 150 WHO equivalent minutes and ~100 PAI`() {
        // age=30 -> HRmax=190, resting=60 -> HRR=130; 80% HRR = 60 + 104 = 164 bpm
        val samples = (0 until 75).map { min ->
            HeartRateSample(todayStart.plusSeconds(min * 60L), bpm = 164)
        }
        val summary = CardioLoadCalculator.calculate(samples, todayStart, ageYears = 30, restingBpmOverride = 60)
        assertEquals(0, summary.moderateMinutes7Day)
        assertEquals(75, summary.vigorousMinutes7Day)
        assertEquals(150, summary.whoEquivalentMinutes7Day)
        assertEquals(1.0, summary.whoTargetProgress, 1e-4)
        assertTrue("Expected PAI near 100, got ${summary.pai7Day}", summary.pai7Day in 95..110)
    }

    @Test
    fun `large 3-hour gap is capped to single minute and splits yesterday vs today PAI`() {
        val yesterday = todayStart.minusSeconds(3600 * 6)
        val samples = listOf(
            // Yesterday high HR, followed by 3-hour gap -> capped to 1 min (NOT 180 min)
            HeartRateSample(yesterday, bpm = 164),
            HeartRateSample(yesterday.plusSeconds(3600 * 3), bpm = 164),
            // Today high HR -> 1 min
            HeartRateSample(todayStart.plusSeconds(600), bpm = 164),
        )
        val summary = CardioLoadCalculator.calculate(samples, todayStart, ageYears = 30, restingBpmOverride = 60)
        assertEquals(3, summary.vigorousMinutes7Day)
        assertEquals(6, summary.whoEquivalentMinutes7Day)
        assertTrue(summary.pai7Day > summary.todayPai)
        assertTrue(summary.todayPai >= 1)
    }
}
