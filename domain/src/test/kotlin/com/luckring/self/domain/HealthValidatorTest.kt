package com.luckring.self.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class HealthValidatorTest {

    private val t0: Instant = Instant.parse("2026-12-14T00:00:00Z")

    @Test
    fun `outlier filters enforce exact spec 8_8_2 boundaries`() {
        assertFalse(HealthValidator.isValidHeartRate(29))
        assertTrue(HealthValidator.isValidHeartRate(30))
        assertTrue(HealthValidator.isValidHeartRate(220))
        assertFalse(HealthValidator.isValidHeartRate(221))

        assertFalse(HealthValidator.isValidSpo2(69))
        assertTrue(HealthValidator.isValidSpo2(70))
        assertTrue(HealthValidator.isValidSpo2(100))
        assertFalse(HealthValidator.isValidSpo2(101))

        assertFalse(HealthValidator.isValidWristTemp(29.9))
        assertTrue(HealthValidator.isValidWristTemp(30.0))
        assertTrue(HealthValidator.isValidWristTemp(42.0))
        assertFalse(HealthValidator.isValidWristTemp(42.1))

        assertFalse(HealthValidator.isValidHourlySteps(-1))
        assertTrue(HealthValidator.isValidHourlySteps(0))
        assertTrue(HealthValidator.isValidHourlySteps(10_000))
        assertFalse(HealthValidator.isValidHourlySteps(10_001))

        assertFalse(HealthValidator.isValidGpsAccuracy(-0.1))
        assertTrue(HealthValidator.isValidGpsAccuracy(0.0))
        assertTrue(HealthValidator.isValidGpsAccuracy(50.0))
        assertFalse(HealthValidator.isValidGpsAccuracy(50.1))
    }

    @Test
    fun `restingHeartRate and summarizeHeartRate filter outliers and average lowest 10 percent`() {
        assertNull(HealthValidator.restingHeartRate(emptyList()))
        assertNull(HealthValidator.restingHeartRate(listOf(0, 25, 250)))
        assertNull(HealthValidator.summarizeHeartRate(listOf(HeartRateSample(t0, 25))))

        // 20 valid samples (50, 52, and 18 samples of 80) plus 2 outliers (10, 240)
        // Lowest 10% = 2 samples: avg(50, 52) = 51
        val bpms = listOf(10, 240, 52, 50) + List(18) { 80 }
        assertEquals(51, HealthValidator.restingHeartRate(bpms))

        val samples = bpms.mapIndexed { i, bpm -> HeartRateSample(t0.plusSeconds(i * 60L), bpm) }
        val summary = HealthValidator.summarizeHeartRate(samples)!!
        assertEquals(20, summary.sampleCount)
        assertEquals(50, summary.minBpm)
        assertEquals(80, summary.maxBpm)
        assertEquals(51, summary.restingBpm)
        assertEquals(77, summary.avgBpm)
    }

    @Test
    fun `heartRateZone classifies all bands for HRmax 200 and rejects invalid inputs`() {
        // age = 20 -> HRmax = 200
        assertEquals(HeartRateZone.BELOW_WARMUP, HealthValidator.heartRateZone(99, 20))
        assertEquals(HeartRateZone.WARMUP, HealthValidator.heartRateZone(100, 20))
        assertEquals(HeartRateZone.FAT_BURN, HealthValidator.heartRateZone(120, 20))
        assertEquals(HeartRateZone.AEROBIC, HealthValidator.heartRateZone(140, 20))
        assertEquals(HeartRateZone.ANAEROBIC, HealthValidator.heartRateZone(160, 20))
        assertEquals(HeartRateZone.PEAK, HealthValidator.heartRateZone(180, 20))

        assertNull(HealthValidator.heartRateZone(25, 20))
        assertNull(HealthValidator.heartRateZone(100, 220))
    }

    @Test
    fun `stress calculations clamp to 0_100 and classify all 4 levels`() {
        assertEquals(35, HealthValidator.stressFromRmssd(65.0))
        assertEquals(0, HealthValidator.stressFromRmssd(150.0))
        assertEquals(100, HealthValidator.stressFromRmssd(-10.0))

        assertEquals(60, HealthValidator.stressFromHeartRate(70, 60))
        assertEquals(0, HealthValidator.stressFromHeartRate(40, 70))
        assertEquals(100, HealthValidator.stressFromHeartRate(120, 60))

        assertEquals(StressLevel.RELAXED, HealthValidator.classifyStress(29))
        assertEquals(StressLevel.NORMAL, HealthValidator.classifyStress(30))
        assertEquals(StressLevel.NORMAL, HealthValidator.classifyStress(59))
        assertEquals(StressLevel.ELEVATED, HealthValidator.classifyStress(60))
        assertEquals(StressLevel.ELEVATED, HealthValidator.classifyStress(79))
        assertEquals(StressLevel.HIGH, HealthValidator.classifyStress(80))
    }

    @Test
    fun `SpO2 summary filters outliers and classifies min level`() {
        assertNull(HealthValidator.summarizeSpo2(listOf(Spo2Sample(t0, 60), Spo2Sample(t0, 105))))

        val normal = HealthValidator.summarizeSpo2(
            listOf(Spo2Sample(t0, 96), Spo2Sample(t0.plusSeconds(60), 98), Spo2Sample(t0.plusSeconds(120), 50))
        )!!
        assertEquals(2, normal.sampleCount)
        assertEquals(97, normal.avgPercent)
        assertEquals(96, normal.minPercent)
        assertEquals(98, normal.maxPercent)
        assertEquals(Spo2Level.NORMAL, normal.minLevel)

        assertEquals(Spo2Level.LOW, HealthValidator.classifySpo2(94))
        assertEquals(Spo2Level.LOW, HealthValidator.classifySpo2(90))
        assertEquals(Spo2Level.CRITICAL, HealthValidator.classifySpo2(89))
    }

    @Test
    fun `temperature converts wrist to core splits sleep vs daytime and flags 0_5C fluctuation`() {
        assertEquals(36.7, HealthValidator.wristToCoreTemp(36.2), 1e-4)
        assertNull(HealthValidator.summarizeTemperature(listOf(TemperatureSample(t0, 25.0)), null, null, null))

        val sleepStart = t0
        val sleepEnd = t0.plusSeconds(3600)
        val samples = listOf(
            TemperatureSample(t0.plusSeconds(1800), 36.0), // sleep
            TemperatureSample(t0.plusSeconds(7200), 36.8), // daytime
            TemperatureSample(t0.plusSeconds(7300), 45.0)  // outlier -> dropped
        )
        // todayMean = 36.4
        val abnormal = HealthValidator.summarizeTemperature(samples, sleepStart, sleepEnd, baseline7DayCelsius = 35.9)!!
        assertEquals(36.0, abnormal.sleepAvgCelsius!!, 1e-4)
        assertEquals(36.8, abnormal.daytimeAvgCelsius!!, 1e-4)
        assertTrue(abnormal.isAbnormalFluctuation)

        val normal = HealthValidator.summarizeTemperature(samples, sleepStart, sleepEnd, baseline7DayCelsius = 36.0)!!
        assertFalse(normal.isAbnormalFluctuation)
    }

    @Test
    fun `summarizeHeartZones distributes valid samples across all 6 zones and ignores invalid values`() {
        assertTrue(HealthValidator.summarizeHeartZones(emptyList(), ageYears = 20).isEmpty())
        assertTrue(HealthValidator.summarizeHeartZones(listOf(10, 250), ageYears = 20).isEmpty())
        assertTrue(HealthValidator.summarizeHeartZones(listOf(75), ageYears = 220).isEmpty())

        // age = 20 -> HRmax = 200; 1 sample in each of the 6 zones + 2 outliers
        val slices = HealthValidator.summarizeHeartZones(
            bpms = listOf(15, 70, 105, 125, 145, 165, 185, 240),
            ageYears = 20,
        )
        assertEquals(6, slices.size)
        assertEquals(HeartRateZone.entries, slices.map { it.zone })
        slices.forEach { slice ->
            assertEquals(1, slice.sampleCount)
            assertEquals(1.0 / 6.0, slice.ratio, 1e-6)
        }
        assertEquals(1.0, slices.sumOf { it.ratio }, 1e-6)
    }

    @Test
    fun `sleepAverageHeartRate averages valid samples within inclusive sleep window`() {
        val sleepStart = t0.plusSeconds(3600)
        val sleepEnd = t0.plusSeconds(7200)
        val samples = listOf(
            HeartRateSample(t0.plusSeconds(1800), 90), // before sleep
            HeartRateSample(sleepStart, 58),           // inclusive start
            HeartRateSample(t0.plusSeconds(5400), 62), // inside sleep
            HeartRateSample(t0.plusSeconds(6000), 20), // invalid outlier inside sleep
            HeartRateSample(sleepEnd, 60),             // inclusive end
            HeartRateSample(t0.plusSeconds(9000), 95), // after sleep
        )

        assertEquals(60, HealthValidator.sleepAverageHeartRate(samples, sleepStart, sleepEnd))
        assertNull(HealthValidator.sleepAverageHeartRate(samples, null, sleepEnd))
        assertNull(HealthValidator.sleepAverageHeartRate(samples, sleepStart, null))
        assertNull(HealthValidator.sleepAverageHeartRate(samples, sleepEnd, sleepStart))
        assertNull(HealthValidator.sleepAverageHeartRate(listOf(HeartRateSample(t0, 70)), sleepStart, sleepEnd))
    }

    @Test
    fun `isValidHrv and summarizeHrv filter outliers and derive stress score`() {
        assertEquals(false, HealthValidator.isValidHrv(4))
        assertEquals(true, HealthValidator.isValidHrv(55))
        assertEquals(false, HealthValidator.isValidHrv(250))

        assertNull(HealthValidator.summarizeHrv(listOf(HrvSampleDomain(t0, 0), HrvSampleDomain(t0, 250))))

        val summary = HealthValidator.summarizeHrv(
            listOf(
                HrvSampleDomain(t0, 2), // filtered
                HrvSampleDomain(t0.plusSeconds(60), 40),
                HrvSampleDomain(t0.plusSeconds(120), 60),
                HrvSampleDomain(t0.plusSeconds(180), 80),
            ),
        )!!
        assertEquals(60, summary.avgHrv)
        assertEquals(40, summary.minHrv)
        assertEquals(80, summary.maxHrv)
        assertEquals(40, summary.stressScore)
        assertEquals(StressLevel.NORMAL, summary.stressLevel)
        assertEquals(3, summary.sampleCount)
    }
}
