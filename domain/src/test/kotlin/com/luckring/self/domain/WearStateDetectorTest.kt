package com.luckring.self.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WearStateDetectorTest {

    private val now = Instant.parse("2026-12-14T10:00:00Z")

    @Test
    fun `disconnected ring always evaluates as UNKNOWN`() {
        val result = WearStateDetector.evaluate(
            WearSignals(
                connected = false,
                chargingStatus = 0,
                now = now,
                lastValidHrInstant = now.minusSeconds(60),
                lastValidHrBpm = 72,
            ),
        )
        assertEquals(WearState.UNKNOWN, result.state)
        assertEquals(WearConfidence.LOW, result.confidence)
    }

    @Test
    fun `charging overrides all other signals as OFF_CHARGING`() {
        val result = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 1,
                now = now,
                lastTempCelsius = 35.5,
                lastTempInstant = now.minusSeconds(30),
                opticalProbeOutcome = OpticalProbeOutcome.PULSE_DETECTED,
                opticalProbeInstant = now.minusSeconds(30),
                opticalProbeBpm = 75,
            ),
        )
        assertEquals(WearState.OFF_CHARGING, result.state)
        assertEquals(WearConfidence.HIGH, result.confidence)
        assertTrue(result.passiveSummary.contains("充电中"))
    }

    @Test
    fun `fresh optical probe decides WORN or OFF_WRIST with high confidence`() {
        val worn = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                opticalProbeOutcome = OpticalProbeOutcome.PULSE_DETECTED,
                opticalProbeInstant = now.minusSeconds(120),
                opticalProbeBpm = 82,
            ),
        )
        assertEquals(WearState.WORN, worn.state)
        assertEquals(WearConfidence.HIGH, worn.confidence)
        assertTrue(worn.reason.contains("82 bpm"))

        val offStopped = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                opticalProbeOutcome = OpticalProbeOutcome.OFF_WRIST_STOPPED,
                opticalProbeInstant = now.minusSeconds(60),
            ),
        )
        assertEquals(WearState.OFF_WRIST, offStopped.state)
        assertEquals(WearConfidence.HIGH, offStopped.confidence)

        val timeoutInconclusive = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                opticalProbeOutcome = OpticalProbeOutcome.TIMEOUT_NO_SIGNAL,
                opticalProbeInstant = now.minusSeconds(60),
            ),
        )
        assertEquals(WearState.UNKNOWN, timeoutInconclusive.state)
        assertEquals(WearConfidence.LOW, timeoutInconclusive.confidence)

        // Stale optical probe (> 10 min) is ignored
        val staleOptical = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                opticalProbeOutcome = OpticalProbeOutcome.PULSE_DETECTED,
                opticalProbeInstant = now.minusSeconds(11 * 60),
                opticalProbeBpm = 75,
            ),
        )
        assertEquals(WearState.UNKNOWN, staleOptical.state)
    }

    @Test
    fun `hardware DLOG wear event persists and arbitrates by recency against optical probe`() {
        val hwWorn = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                hardwareWearWorn = true,
                hardwareWearInstant = now.minusSeconds(30 * 60),
            ),
        )
        assertEquals(WearState.WORN, hwWorn.state)
        assertEquals(WearConfidence.HIGH, hwWorn.confidence)
        assertTrue(hwWorn.passiveSummary.contains("固件事件:已佩戴"))

        val hwOff = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                hardwareWearWorn = false,
                hardwareWearInstant = now.minusSeconds(20),
                opticalProbeOutcome = OpticalProbeOutcome.PULSE_DETECTED,
                opticalProbeInstant = now.minusSeconds(120),
                opticalProbeBpm = 78,
            ),
        )
        assertEquals(WearState.OFF_WRIST, hwOff.state)
        assertEquals(WearConfidence.HIGH, hwOff.confidence)

        val newerOpticalOverridesHw = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                hardwareWearWorn = false,
                hardwareWearInstant = now.minusSeconds(120),
                opticalProbeOutcome = OpticalProbeOutcome.PULSE_DETECTED,
                opticalProbeInstant = now.minusSeconds(20),
                opticalProbeBpm = 80,
            ),
        )
        assertEquals(WearState.WORN, newerOpticalOverridesHw.state)
        assertEquals(WearConfidence.HIGH, newerOpticalOverridesHw.confidence)
    }

    @Test
    fun `fresh skin temperature distinguishes worn ambient and borderline`() {
        val wornTemp = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                lastTempCelsius = 33.8,
                lastTempInstant = now.minusSeconds(180),
            ),
        )
        assertEquals(WearState.WORN, wornTemp.state)
        assertEquals(WearConfidence.HIGH, wornTemp.confidence)

        val ambientNoPassive = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                lastTempCelsius = 25.4,
                lastTempInstant = now.minusSeconds(180),
            ),
        )
        assertEquals(WearState.OFF_WRIST, ambientNoPassive.state)
        assertEquals(WearConfidence.HIGH, ambientNoPassive.confidence)

        val ambientWithRecentHr = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                lastTempCelsius = 26.0,
                lastTempInstant = now.minusSeconds(180),
                lastValidHrInstant = now.minusSeconds(10 * 60),
                lastValidHrBpm = 68,
            ),
        )
        assertEquals(WearState.OFF_WRIST, ambientWithRecentHr.state)
        assertEquals(WearConfidence.MEDIUM, ambientWithRecentHr.confidence)

        // Borderline 30.0C falls through to passive HR
        val borderline = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                lastTempCelsius = 30.0,
                lastTempInstant = now.minusSeconds(60),
                lastValidHrInstant = now.minusSeconds(15 * 60),
                lastValidHrBpm = 70,
            ),
        )
        assertEquals(WearState.WORN, borderline.state)
        assertEquals(WearConfidence.MEDIUM, borderline.confidence)
    }

    @Test
    fun `passive step delta and fresh auto HR report WORN with medium confidence`() {
        val bySteps = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                lastStepDelta = 24,
                lastStepDeltaInstant = now.minusSeconds(5 * 60),
            ),
        )
        assertEquals(WearState.WORN, bySteps.state)
        assertEquals(WearConfidence.MEDIUM, bySteps.confidence)
        assertTrue(bySteps.passiveSummary.contains("步数+24"))

        val byHr = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                lastValidHrInstant = now.minusSeconds(30 * 60),
                lastValidHrBpm = 66,
            ),
        )
        assertEquals(WearState.WORN, byHr.state)
        assertEquals(WearConfidence.MEDIUM, byHr.confidence)

        val staleHr = WearStateDetector.evaluate(
            WearSignals(
                connected = true,
                chargingStatus = 0,
                now = now,
                lastValidHrInstant = now.minusSeconds(40 * 60),
                lastValidHrBpm = 66,
            ),
        )
        assertEquals(WearState.UNKNOWN, staleHr.state)
        assertEquals(WearConfidence.LOW, staleHr.confidence)
    }
}
