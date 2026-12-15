package com.luckring.self.data

import com.luckring.self.domain.SleepCalculator
import com.luckring.self.domain.SleepStageType
import com.luckring.self.domain.SleepValidity
import com.luckring.self.protocol.SleepStage
import com.luckring.self.protocol.payload.SleepSegment as ProtocolSleepEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SleepEventMapperTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")

    private fun atLocal(year: Int, month: Int, day: Int, hour: Int, min: Int): Instant =
        ZonedDateTime.of(year, month, day, hour, min, 0, 0, shanghai).toInstant()

    @Test
    fun `maps single night transitions into contiguous segments and computes VALID score`() {
        val events = listOf(
            ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 13, 23, 0)),
            ProtocolSleepEvent(SleepStage.DEEP, atLocal(2026, 12, 14, 0, 0)),
            ProtocolSleepEvent(SleepStage.LIGHT, atLocal(2026, 12, 14, 2, 0)),
            ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 14, 7, 0)),
        )

        val nights = SleepEventMapper.toNightSegments(events, shanghai)
        assertEquals(1, nights.size)

        val expectedDate = LocalDate.of(2026, 12, 14).atStartOfDay(shanghai).toEpochSecond()
        assertEquals(expectedDate, nights[0].dateEpochSec)
        // START marker + 3 spans (START->LIGHT 60m, DEEP 120m, LIGHT 300m)
        assertEquals(SleepStageType.START, nights[0].segments[0].stage)
        assertEquals(SleepStageType.LIGHT, nights[0].segments[1].stage)

        val summary = SleepCalculator.summarize(nights[0].segments)!!
        assertEquals(SleepValidity.VALID, summary.validity)
        assertEquals(480L, summary.totalDuration.toMinutes())
        assertEquals(120L, summary.deepDuration.toMinutes())
        assertEquals(360L, summary.lightDuration.toMinutes())
        assertNotNull(summary.sleepScore)
        assertEquals(100, summary.sleepScore)
    }

    @Test
    fun `splits multiple nights and attributes wake time at or after 20_00 to next day`() {
        val events = listOf(
            // Night 1: short 40 min nap ending at 21:00 Dec 12 -> attributed to Dec 13, L0 DISCARD
            ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 12, 20, 20)),
            ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 12, 21, 0)),
            // Night 2: 90 min sleep with 60m light + 30m wakeup -> L1 INSUFFICIENT (score == null)
            ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 14, 1, 0)),
            ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 14, 2, 0)),
            ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 14, 2, 30)),
        )

        val nights = SleepEventMapper.toNightSegments(events, shanghai)
        assertEquals(2, nights.size)

        val dec13 = LocalDate.of(2026, 12, 13).atStartOfDay(shanghai).toEpochSecond()
        val dec14 = LocalDate.of(2026, 12, 14).atStartOfDay(shanghai).toEpochSecond()
        assertEquals(dec13, nights[0].dateEpochSec)
        assertEquals(dec14, nights[1].dateEpochSec)

        val s0 = SleepCalculator.summarize(nights[0].segments)!!
        assertEquals(SleepValidity.DISCARD, s0.validity)
        assertNull(s0.sleepScore)

        val s1 = SleepCalculator.summarize(nights[1].segments)!!
        assertEquals(SleepValidity.INSUFFICIENT, s1.validity)
        assertNull(s1.sleepScore)
    }

    @Test
    fun `merges broken night segments with WAKEUP bridge and keeps afternoon nap separate`() {
        val events = listOf(
            // Part 1: 23:00 - 02:00 (180 min)
            ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 13, 23, 0)),
            ProtocolSleepEvent(SleepStage.DEEP, atLocal(2026, 12, 14, 0, 0)),
            ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 14, 2, 0)),
            // Part 2: 02:20 - 07:00 (gap=20m <= 30m and <= 08:30 -> merged with 20m WAKEUP bridge)
            ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 14, 2, 20)),
            ProtocolSleepEvent(SleepStage.LIGHT, atLocal(2026, 12, 14, 3, 0)),
            ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 14, 7, 0)),
            // Afternoon nap: 13:00 - 13:45 (> 08:30 and gap > 30m -> kept as napMinutes, main sleep intact)
            ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 14, 13, 0)),
            ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 14, 13, 45)),
        )

        val nights = SleepEventMapper.toNightSegments(events, shanghai)
        assertEquals(1, nights.size)
        assertEquals(45, nights[0].napMinutes)

        val summary = SleepCalculator.summarize(nights[0].segments)!!
        assertEquals(460L, summary.totalDuration.toMinutes())
        assertEquals(20L, summary.awakeDuration.toMinutes())
        assertEquals(1, summary.awakeCount)
        assertEquals(120L, summary.deepDuration.toMinutes())
        assertEquals(SleepValidity.VALID, summary.validity)
    }

    @Test
    fun `merges incremental overnight packets from 2026-12-15 log with 30m wakeup bridge and 10m REM`() {
        val packet1 = listOf(
            ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 15, 2, 18)),
            ProtocolSleepEvent(SleepStage.DEEP, atLocal(2026, 12, 15, 2, 37)),
            ProtocolSleepEvent(SleepStage.LIGHT, atLocal(2026, 12, 15, 2, 53)),
            ProtocolSleepEvent(SleepStage.DEEP, atLocal(2026, 12, 15, 3, 20)),
            ProtocolSleepEvent(SleepStage.LIGHT, atLocal(2026, 12, 15, 3, 43)),
            ProtocolSleepEvent(SleepStage.DEEP, atLocal(2026, 12, 15, 3, 57)),
            ProtocolSleepEvent(SleepStage.LIGHT, atLocal(2026, 12, 15, 4, 18)),
            ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 4, 38)),
        )
        val packet2 = listOf(
            ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 15, 5, 8)),
            ProtocolSleepEvent(SleepStage.DEEP, atLocal(2026, 12, 15, 5, 27)),
            ProtocolSleepEvent(SleepStage.LIGHT, atLocal(2026, 12, 15, 5, 48)),
            ProtocolSleepEvent(SleepStage.DEEP, atLocal(2026, 12, 15, 6, 8)),
            ProtocolSleepEvent(SleepStage.LIGHT, atLocal(2026, 12, 15, 6, 29)),
            ProtocolSleepEvent(SleepStage.MOVEMENT, atLocal(2026, 12, 15, 6, 59)),
            ProtocolSleepEvent(SleepStage.LIGHT, atLocal(2026, 12, 15, 7, 9)),
            ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 7, 22)),
        )

        val firstNight = SleepEventMapper.toNightSegments(packet1, shanghai).single()
        val secondNight = SleepEventMapper.toNightSegments(packet2, shanghai).single()
        assertEquals(firstNight.dateEpochSec, secondNight.dateEpochSec)

        val merged = SleepEventMapper.mergeWithExisting(
            dateEpochSec = firstNight.dateEpochSec,
            existingSegments = firstNight.segments,
            incomingSegments = secondNight.segments,
            zoneId = shanghai,
        )
        val summary = SleepCalculator.summarize(merged.segments)!!
        assertEquals(atLocal(2026, 12, 15, 2, 18), summary.startTime)
        assertEquals(atLocal(2026, 12, 15, 7, 22), summary.endTime)
        assertEquals(274L, summary.totalDuration.toMinutes())
        assertEquals(102L, summary.deepDuration.toMinutes())
        assertEquals(162L, summary.lightDuration.toMinutes())
        assertEquals(10L, summary.remDuration.toMinutes())
        assertEquals(30L, summary.awakeDuration.toMinutes())
        assertEquals(1, summary.awakeCount)
        assertEquals(SleepValidity.VALID, summary.validity)
    }

    @Test
    fun `separate afternoon nap packet does not overwrite or stretch morning main sleep`() {
        val morning = SleepEventMapper.toNightSegments(
            listOf(
                ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 15, 2, 18)),
                ProtocolSleepEvent(SleepStage.DEEP, atLocal(2026, 12, 15, 3, 0)),
                ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 7, 22)),
            ),
            shanghai,
        ).single()
        val nap = SleepEventMapper.toNightSegments(
            listOf(
                ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 15, 13, 0)),
                ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 13, 45)),
            ),
            shanghai,
        ).single()

        val merged = SleepEventMapper.mergeWithExisting(
            dateEpochSec = morning.dateEpochSec,
            existingSegments = morning.segments,
            incomingSegments = nap.segments,
            zoneId = shanghai,
        )
        assertEquals(45, merged.napMinutes)
        val summary = SleepCalculator.summarize(merged.segments)!!
        assertEquals(atLocal(2026, 12, 15, 2, 18), summary.startTime)
        assertEquals(atLocal(2026, 12, 15, 7, 22), summary.endTime)
        assertEquals(304L, summary.totalDuration.toMinutes())
    }

    @Test
    fun `duplicate or subset packet re-delivery is idempotent`() {
        val part1 = SleepEventMapper.toNightSegments(
            listOf(
                ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 15, 2, 18)),
                ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 4, 38)),
            ),
            shanghai,
        ).single()
        val part2 = SleepEventMapper.toNightSegments(
            listOf(
                ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 15, 5, 8)),
                ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 7, 22)),
            ),
            shanghai,
        ).single()

        val mergedOnce = SleepEventMapper.mergeWithExisting(part1.dateEpochSec, part1.segments, part2.segments, shanghai)
        val mergedAgain = SleepEventMapper.mergeWithExisting(part1.dateEpochSec, mergedOnce.segments, part2.segments, shanghai)
        val summary = SleepCalculator.summarize(mergedAgain.segments)!!
        assertEquals(274L, summary.totalDuration.toMinutes())
        assertEquals(30L, summary.awakeDuration.toMinutes())
        assertEquals(1, summary.awakeCount)
    }

    @Test
    fun `out-of-order incremental arrival merges identically`() {
        val part1 = SleepEventMapper.toNightSegments(
            listOf(
                ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 15, 2, 18)),
                ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 4, 38)),
            ),
            shanghai,
        ).single()
        val part2 = SleepEventMapper.toNightSegments(
            listOf(
                ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 15, 5, 8)),
                ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 7, 22)),
            ),
            shanghai,
        ).single()

        val merged = SleepEventMapper.mergeWithExisting(part1.dateEpochSec, part2.segments, part1.segments, shanghai)
        val summary = SleepCalculator.summarize(merged.segments)!!
        assertEquals(atLocal(2026, 12, 15, 2, 18), summary.startTime)
        assertEquals(atLocal(2026, 12, 15, 7, 22), summary.endTime)
        assertEquals(274L, summary.totalDuration.toMinutes())
        assertEquals(30L, summary.awakeDuration.toMinutes())
    }

    @Test
    fun `short first half under 60m merges with later second half into valid night`() {
        val shortFirst = SleepEventMapper.toNightSegments(
            listOf(
                ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 14, 23, 30)),
                ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 0, 20)),
            ),
            shanghai,
        ).single()
        assertEquals(SleepValidity.DISCARD, SleepCalculator.summarize(shortFirst.segments)!!.validity)

        val secondHalf = SleepEventMapper.toNightSegments(
            listOf(
                ProtocolSleepEvent(SleepStage.START, atLocal(2026, 12, 15, 0, 35)),
                ProtocolSleepEvent(SleepStage.DEEP, atLocal(2026, 12, 15, 2, 0)),
                ProtocolSleepEvent(SleepStage.WAKEUP, atLocal(2026, 12, 15, 7, 0)),
            ),
            shanghai,
        ).single()

        val merged = SleepEventMapper.mergeWithExisting(
            shortFirst.dateEpochSec,
            shortFirst.segments,
            secondHalf.segments,
            shanghai,
        )
        val summary = SleepCalculator.summarize(merged.segments)!!
        assertEquals(435L, summary.totalDuration.toMinutes())
        assertEquals(15L, summary.awakeDuration.toMinutes())
        assertEquals(SleepValidity.VALID, summary.validity)
    }
}
