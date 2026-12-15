package com.luckring.self.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

class SleepCalculatorTest {

    private val baseTime: Instant = Instant.parse("2026-12-13T15:00:00Z") // 23:00 CST

    private fun seg(startMin: Long, endMin: Long, stage: SleepStageType): SleepSegment =
        SleepSegment(
            startTime = baseTime.plusSeconds(startMin * 60),
            endTime = baseTime.plusSeconds(endMin * 60),
            stage = stage
        )

    @Test
    fun `empty segments returns null and SleepStageType maps unknown codes to NONE`() {
        assertNull(SleepCalculator.summarize(emptyList()))
        assertEquals(SleepStageType.DEEP, SleepStageType.fromCode(2))
        assertEquals(SleepStageType.NONE, SleepStageType.fromCode(99))
    }

    @Test
    fun `mergeAdjacentSegments sorts drops inverted and merges contiguous identical stages`() {
        val raw = listOf(
            seg(60, 90, SleepStageType.DEEP),
            seg(30, 60, SleepStageType.DEEP),
            seg(100, 95, SleepStageType.LIGHT), // inverted -> dropped
            seg(90, 95, SleepStageType.WAKEUP),
            seg(95, 100, SleepStageType.WAKEUP)
        )
        val merged = SleepCalculator.mergeAdjacentSegments(raw)
        assertEquals(2, merged.size)
        assertEquals(SleepStageType.DEEP, merged[0].stage)
        assertEquals(Duration.ofMinutes(60), Duration.between(merged[0].startTime, merged[0].endTime))
        assertEquals(SleepStageType.WAKEUP, merged[1].stage)
        assertEquals(Duration.ofMinutes(10), Duration.between(merged[1].startTime, merged[1].endTime))
    }

    @Test
    fun `zero minutes and under 60 minutes are classified as DISCARD with null score`() {
        val zeroMin = SleepCalculator.summarize(listOf(seg(0, 0, SleepStageType.START)))!!
        assertEquals(Duration.ZERO, zeroMin.totalDuration)
        assertEquals(SleepValidity.DISCARD, zeroMin.validity)
        assertNull(zeroMin.sleepScore)

        val fiftyNineMin = SleepCalculator.summarize(
            listOf(
                seg(0, 0, SleepStageType.START),
                seg(0, 30, SleepStageType.LIGHT),
                seg(30, 59, SleepStageType.DEEP)
            )
        )!!
        assertEquals(Duration.ofMinutes(59), fiftyNineMin.totalDuration)
        assertEquals(SleepValidity.DISCARD, fiftyNineMin.validity)
        assertNull(fiftyNineMin.sleepScore)
    }

    @Test
    fun `intermediate duration below 180 min and core below 120 min is INSUFFICIENT with null score`() {
        // 100 min in-bed span: 80 min deep+light, 20 min awake -> 80 min actual sleep -> L1 INSUFFICIENT
        val summary = SleepCalculator.summarize(
            listOf(
                seg(0, 50, SleepStageType.LIGHT),
                seg(50, 80, SleepStageType.DEEP),
                seg(80, 100, SleepStageType.WAKEUP)
            )
        )!!
        assertEquals(Duration.ofMinutes(80), summary.totalDuration)
        assertEquals(Duration.ofMinutes(20), summary.awakeDuration)
        assertEquals(SleepValidity.INSUFFICIENT, summary.validity)
        assertNull(summary.sleepScore)
    }

    @Test
    fun `valid threshold triggers on either deep plus light at least 120 min or total at least 180 min`() {
        // 120 min actual sleep (<180), deep+light = 120 min -> VALID
        val byCore = SleepCalculator.summarize(
            listOf(
                seg(0, 60, SleepStageType.DEEP),
                seg(60, 120, SleepStageType.LIGHT),
                seg(120, 130, SleepStageType.WAKEUP)
            )
        )!!
        assertEquals(SleepValidity.VALID, byCore.validity)
        assertNotNull(byCore.sleepScore)

        // 180 min actual sleep (100m light + 80m REM, deep+light = 100 min < 120) -> VALID
        val byTotal = SleepCalculator.summarize(
            listOf(
                seg(0, 60, SleepStageType.LIGHT),
                seg(60, 140, SleepStageType.MOVEMENT),
                seg(140, 180, SleepStageType.LIGHT)
            )
        )!!
        assertEquals(Duration.ofMinutes(180), byTotal.totalDuration)
        assertEquals(SleepValidity.VALID, byTotal.validity)
        assertNotNull(byTotal.sleepScore)
    }

    @Test
    fun `all-deep sleep and over-long sleep clamp score to 100 and infer non-negative REM`() {
        val allDeep = SleepCalculator.summarize(
            listOf(seg(0, 480, SleepStageType.DEEP))
        )!!
        assertEquals(SleepValidity.VALID, allDeep.validity)
        assertEquals(Duration.ZERO, allDeep.remDuration)
        assertEquals(100, allDeep.sleepScore)

        // 14 hours (840 min) over-long sleep with 240 min deep
        val overLong = SleepCalculator.summarize(
            listOf(
                seg(0, 240, SleepStageType.DEEP),
                seg(240, 840, SleepStageType.LIGHT)
            )
        )!!
        assertEquals(SleepValidity.VALID, overLong.validity)
        assertEquals(100, overLong.sleepScore)
    }

    @Test
    fun `REM is inferred from unattributed gap and MOVEMENT does not count as awake`() {
        // 300 min in-bed: 60 deep + 150 light + 10 awake + 80 REM -> 290 min actual sleep
        val summary = SleepCalculator.summarize(
            listOf(
                seg(0, 0, SleepStageType.START),
                seg(0, 60, SleepStageType.DEEP),
                seg(60, 210, SleepStageType.LIGHT),
                seg(210, 220, SleepStageType.WAKEUP),
                seg(220, 225, SleepStageType.MOVEMENT),
                seg(295, 300, SleepStageType.MOVEMENT)
            )
        )!!
        assertEquals(Duration.ofMinutes(290), summary.totalDuration)
        assertEquals(Duration.ofMinutes(80), summary.remDuration)
        assertEquals(1, summary.awakeCount)
        assertEquals(Duration.ofMinutes(10), summary.awakeDuration)
        assertEquals(2, summary.movementCount)
        assertEquals(SleepValidity.VALID, summary.validity)
    }

    @Test
    fun `calculateScore guards against zero targetSleep and clamps awake and latency penalties`() {
        val score = SleepCalculator.calculateScore(
            totalDuration = Duration.ofMinutes(300),
            deepDuration = Duration.ofMinutes(60),
            awakeCount = 8, // >= 5 -> 0 awake score
            targetSleep = Duration.ZERO, // zero target -> 0 duration score, no div-by-zero
            sleepLatency = Duration.ofMinutes(90), // >= 60 -> 0 latency score
            regularScore = 0.0
        )
        // deepScore = 15, duration = 0, awake = 0, latency = 0, regular = 0, base = 2 -> 17
        assertEquals(17, score)
    }

    @Test
    fun `calculateOemSimpleScore matches SleepManagerFragment 60-40 capped formula`() {
        assertEquals(0, SleepCalculator.calculateOemSimpleScore(deepMinutes = 60, totalMinutes = 0))
        assertEquals(100, SleepCalculator.calculateOemSimpleScore(deepMinutes = 120, totalMinutes = 480))
        assertEquals(100, SleepCalculator.calculateOemSimpleScore(deepMinutes = 200, totalMinutes = 600))
        // 60 deep -> 30 pts, 240 total -> 20 pts -> 50
        assertEquals(50, SleepCalculator.calculateOemSimpleScore(deepMinutes = 60, totalMinutes = 240))
    }
}
