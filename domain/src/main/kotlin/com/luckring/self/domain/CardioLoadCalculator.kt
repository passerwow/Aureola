package com.luckring.self.domain

import java.time.Duration
import java.time.Instant
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-JVM heart-rate cardio load calculator combining:
 * - WHO adult physical activity guidelines (150 min/week moderate or 75 min/week vigorous, vigorous weighted 2x)
 * - PAI-style heart-rate reserve strain (calibrated so 150 min moderate @ 55% HRR or 75 min vigorous @ 80% HRR ~= 100 PAI).
 */
object CardioLoadCalculator {

    fun calculate(
        samples: List<HeartRateSample>,
        todayStart: Instant,
        ageYears: Int = DomainConstants.DEFAULT_AGE_YEARS,
        restingBpmOverride: Int? = null,
    ): CardioLoadSummary {
        val valid = samples
            .filter { HealthValidator.isValidHeartRate(it.bpm) }
            .sortedBy { it.timestamp }
        if (valid.isEmpty()) {
            return CardioLoadSummary(0, 0, 0, 0, 0, 0.0)
        }

        val resting = restingBpmOverride?.takeIf { HealthValidator.isValidHeartRate(it) }
            ?: HealthValidator.restingHeartRate(valid.map { it.bpm })
            ?: DomainConstants.DEFAULT_RESTING_HR_BPM

        val hrMax = (DomainConstants.HR_MAX_BASE - ageYears)
            .coerceAtLeast(resting + DomainConstants.MIN_HR_RESERVE_BPM)
        val hrReserve = (hrMax - resting).toDouble()

        var pai7DayTotal = 0.0
        var todayPaiTotal = 0.0
        var moderateMin = 0.0
        var vigorousMin = 0.0

        for (i in valid.indices) {
            val sample = valid[i]
            val spanMin = if (i + 1 < valid.size) {
                val gapMin = Duration.between(sample.timestamp, valid[i + 1].timestamp).seconds /
                    DomainConstants.SECONDS_PER_MINUTE
                if (gapMin in 0.0..DomainConstants.CARDIO_MAX_SAMPLE_SPAN_MINUTES) {
                    maxOf(gapMin, 1.0 / DomainConstants.SECONDS_PER_MINUTE)
                } else {
                    // Cap off-finger or sparse manual gaps so idle time never inflates active minutes.
                    DomainConstants.CARDIO_SINGLE_SAMPLE_MINUTES
                }
            } else {
                DomainConstants.CARDIO_SINGLE_SAMPLE_MINUTES
            }

            val hrr = ((sample.bpm - resting) / hrReserve).coerceIn(0.0, 1.0)
            if (hrr >= DomainConstants.HRR_VIGOROUS_MIN) {
                vigorousMin += spanMin
            } else if (hrr >= DomainConstants.HRR_MODERATE_MIN) {
                moderateMin += spanMin
            }

            if (hrr >= DomainConstants.HRR_ACTIVE_MIN) {
                val paiDelta = hrr.pow(DomainConstants.PAI_EXPONENT) *
                    spanMin *
                    DomainConstants.PAI_MINUTE_SCALE
                pai7DayTotal += paiDelta
                if (!sample.timestamp.isBefore(todayStart)) {
                    todayPaiTotal += paiDelta
                }
            }
        }

        val modRounded = moderateMin.roundToInt()
        val vigRounded = vigorousMin.roundToInt()
        val whoEquiv = (moderateMin + 2.0 * vigorousMin).roundToInt()
        val whoProgress = (whoEquiv.toDouble() / DomainConstants.WHO_WEEKLY_TARGET_MINUTES)
            .coerceIn(0.0, 1.0)

        return CardioLoadSummary(
            pai7Day = pai7DayTotal.roundToInt(),
            todayPai = todayPaiTotal.roundToInt(),
            moderateMinutes7Day = modRounded,
            vigorousMinutes7Day = vigRounded,
            whoEquivalentMinutes7Day = whoEquiv,
            whoTargetProgress = whoProgress,
        )
    }
}
