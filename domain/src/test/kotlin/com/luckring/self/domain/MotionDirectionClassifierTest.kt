package com.luckring.self.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MotionDirectionClassifierTest {

    private val t0 = Instant.parse("2026-12-14T15:40:00Z")

    @Test
    fun `stationary gravity stays STILL with near-zero linear acceleration`() {
        val classifier = MotionDirectionClassifier()
        var state = MotionFrameState()
        for (i in 0 until 20) {
            state = classifier.update(0, 0, 1000, t0.plusMillis(i * 40L))
        }
        assertEquals(HandDirection.STILL, state.direction)
        assertTrue(kotlin.math.abs(state.linearZ) < 0.05)
        assertTrue(state.recentEvents.isEmpty())
    }

    @Test
    fun `detects +X RIGHT impulse and suppresses opposite braking rebound during cooldown`() {
        val classifier = MotionDirectionClassifier()
        for (i in 0 until 10) {
            classifier.update(0, 0, 1000, t0.plusMillis(i * 40L))
        }
        // Flick right (+X = +800 -> ~0.68g linear after EMA)
        val right = classifier.update(800, 0, 1000, t0.plusMillis(440L))
        assertEquals(HandDirection.RIGHT, right.direction)
        assertEquals(1, right.recentEvents.size)

        // Immediate opposite braking rebound (-X = -800) within 100ms must be ignored by cooldown
        val rebound = classifier.update(-800, 0, 1000, t0.plusMillis(540L))
        assertEquals(HandDirection.RIGHT, rebound.direction)
        assertEquals(1, rebound.recentEvents.size)

        // After hold window passes while still, returns to STILL
        var settled = rebound
        for (i in 0 until 15) {
            settled = classifier.update(0, 0, 1000, t0.plusMillis(1800L + i * 40L))
        }
        assertEquals(HandDirection.STILL, settled.direction)
    }

    @Test
    fun `classifies all six hand directions accurately and works across sensor scales`() {
        val classifier = MotionDirectionClassifier()
        // Test at smaller 1g = 256 scale
        for (i in 0 until 10) {
            classifier.update(0, 0, 256, t0.plusMillis(i * 40L))
        }

        val left = classifier.update(-200, 0, 256, t0.plusMillis(500L))
        assertEquals(HandDirection.LEFT, left.direction)

        val fwd = classifier.update(0, 220, 256, t0.plusMillis(1100L))
        assertEquals(HandDirection.FORWARD, fwd.direction)

        val back = classifier.update(0, -220, 256, t0.plusMillis(1700L))
        assertEquals(HandDirection.BACKWARD, back.direction)

        val up = classifier.update(0, 0, 500, t0.plusMillis(2300L))
        assertEquals(HandDirection.UP, up.direction)

        val down = classifier.update(0, 0, 40, t0.plusMillis(2900L))
        assertEquals(HandDirection.DOWN, down.direction)

        assertEquals(5, down.recentEvents.size)

        classifier.reset()
        val afterReset = classifier.update(0, 0, 256, t0.plusMillis(3500L))
        assertEquals(HandDirection.STILL, afterReset.direction)
        assertTrue(afterReset.recentEvents.isEmpty())
    }
}
