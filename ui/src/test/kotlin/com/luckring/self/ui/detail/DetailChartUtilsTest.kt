package com.luckring.self.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailChartUtilsTest {

    @Test
    fun `niceYAxisCeiling respects minimum ceiling and rounds up to step`() {
        assertEquals(140, niceYAxisCeiling(maxValue = 95, minCeiling = 140, step = 20))
        assertEquals(140, niceYAxisCeiling(maxValue = 140, minCeiling = 140, step = 20))
        assertEquals(160, niceYAxisCeiling(maxValue = 141, minCeiling = 140, step = 20))
        assertEquals(10_000, niceYAxisCeiling(maxValue = 8_500, minCeiling = 2_000, step = 2_000))
    }

    @Test
    fun `findNearestPointIndex returns closest X index or null for empty input`() {
        assertNull(findNearestPointIndex(emptyList(), 50f))
        assertEquals(0, findNearestPointIndex(listOf(100f), 10f))
        val xs = listOf(10f, 40f, 90f, 150f)
        assertEquals(0, findNearestPointIndex(xs, 0f))
        assertEquals(1, findNearestPointIndex(xs, 55f))
        assertEquals(2, findNearestPointIndex(xs, 88f))
        assertEquals(3, findNearestPointIndex(xs, 300f))
    }
}
