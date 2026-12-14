package com.luckring.self.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartSeriesSplitterTest {

    @Test
    fun `empty and single point inputs`() {
        assertTrue(ChartSeriesSplitter.splitByGap(emptyList()).isEmpty())

        val single = ChartSeriesSplitter.splitByGap(listOf(TimeValuePoint(480f, 72f)))
        assertEquals(1, single.size)
        assertEquals(1, single[0].size)
        assertEquals(72f, single[0][0].value, 0.001f)
    }

    @Test
    fun `splits on gaps greater than threshold and preserves isolated islands`() {
        val points = listOf(
            TimeValuePoint(720f, 80f), // unsorted on purpose
            TimeValuePoint(60f, 62f),
            TimeValuePoint(90f, 64f),
            TimeValuePoint(120f, 65f),
            // 3-hour gap -> isolated island at 300f
            TimeValuePoint(300f, 75f),
            // 7-hour gap -> pair at 720f, 750f
            TimeValuePoint(750f, 84f),
            // duplicate minuteOfDay keeps latest value
            TimeValuePoint(750f, 86f),
        )
        val segments = ChartSeriesSplitter.splitByGap(points, maxGapMinutes = 45f)
        assertEquals(3, segments.size)
        assertEquals(listOf(60f, 90f, 120f), segments[0].map { it.minuteOfDay })
        assertEquals(listOf(300f), segments[1].map { it.minuteOfDay })
        assertEquals(listOf(720f, 750f), segments[2].map { it.minuteOfDay })
        assertEquals(86f, segments[2].last().value, 0.001f)
    }

    @Test
    fun `unit formatter formats metric imperial and clamps age`() {
        assertEquals("5.00 km", UnitFormatter.formatDistance(5_000, imperial = false))
        assertEquals("1.00 mi", UnitFormatter.formatDistance(1_609, imperial = true))
        assertEquals("0.00 km", UnitFormatter.formatDistance(-10, imperial = false))
        assertEquals("70 kg", UnitFormatter.formatWeight(70, imperial = false))
        assertEquals("154 lb", UnitFormatter.formatWeight(70, imperial = true))
        assertEquals(30, UnitFormatter.calculateAgeYears(birthYear = 1996, currentYear = 2026))
        assertEquals(10, UnitFormatter.calculateAgeYears(birthYear = 2025, currentYear = 2026))
        assertEquals(100, UnitFormatter.calculateAgeYears(birthYear = 1900, currentYear = 2026))
    }
}
