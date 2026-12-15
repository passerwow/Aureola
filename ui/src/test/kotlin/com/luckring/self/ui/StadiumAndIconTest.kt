package com.luckring.self.ui

import com.luckring.self.ui.components.overflowLapFraction
import com.luckring.self.ui.device.parseCustomMonitorInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StadiumAndIconTest {

    @Test
    fun `app icon styles expose V1 default and three distinct aliases`() {
        val entries = AppIconStyle.entries
        assertEquals(3, entries.size)
        assertEquals(AppIconStyle.V1, entries.first())
        assertEquals(3, entries.map { it.aliasSuffix }.toSet().size)
    }

    @Test
    fun `overflowLapFraction returns null at or below 100 percent and wraps above`() {
        assertNull(overflowLapFraction(0f))
        assertNull(overflowLapFraction(0.5f))
        assertNull(overflowLapFraction(1.0f))
        assertNull(overflowLapFraction(1.01f))

        assertEquals(0.17f, overflowLapFraction(1.17f)!!, 1e-4f)
        assertEquals(0.506f, overflowLapFraction(1.506f)!!, 1e-4f)
        assertEquals(0.694f, overflowLapFraction(1.694f)!!, 1e-4f)
        // Exact integer multiples >= 2.0 still show a minimum visible overlap tip
        val twoX = overflowLapFraction(2.0f)
        assertNotNull(twoX)
        assertEquals(0.045f, twoX!!, 1e-4f)
    }

    @Test
    fun `parseCustomMonitorInterval clamps 5 to 240 and falls back on invalid input`() {
        assertEquals(5, parseCustomMonitorInterval("1", 30))
        assertEquals(5, parseCustomMonitorInterval("5", 30))
        assertEquals(20, parseCustomMonitorInterval("20", 30))
        assertEquals(240, parseCustomMonitorInterval("240", 30))
        assertEquals(240, parseCustomMonitorInterval("999", 30))
        assertEquals(30, parseCustomMonitorInterval("0", 30))
        assertEquals(30, parseCustomMonitorInterval("", 30))
    }
}
