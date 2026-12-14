package com.luckring.self.domain

import java.time.Duration
import java.time.Instant

enum class WearState {
    WORN,
    OFF_CHARGING,
    OFF_WRIST,
    UNKNOWN,
}

enum class WearConfidence {
    HIGH,
    MEDIUM,
    LOW,
}

enum class OpticalProbeOutcome {
    NONE,
    PULSE_DETECTED,
    OFF_WRIST_STOPPED,
    TIMEOUT_NO_SIGNAL,
}

data class WearSignals(
    val connected: Boolean,
    val chargingStatus: Int?,
    val now: Instant,
    val hardwareWearWorn: Boolean? = null,
    val hardwareWearInstant: Instant? = null,
    val lastValidHrInstant: Instant? = null,
    val lastValidHrBpm: Int? = null,
    val lastTempCelsius: Double? = null,
    val lastTempInstant: Instant? = null,
    val lastStepDeltaInstant: Instant? = null,
    val lastStepDelta: Int = 0,
    val opticalProbeOutcome: OpticalProbeOutcome = OpticalProbeOutcome.NONE,
    val opticalProbeInstant: Instant? = null,
    val opticalProbeBpm: Int? = null,
)

data class WearEvaluation(
    val state: WearState,
    val confidence: WearConfidence,
    val reason: String,
    val passiveSummary: String,
)

/**
 * Pure low-power wear state evaluator combining zero-extra-power passive signals
 * (charging state, auto-HR recency, step delta) with on-demand probes (skin temperature, short optical probe).
 */
object WearStateDetector {

    fun evaluate(signals: WearSignals): WearEvaluation {
        val summary = buildPassiveSummary(signals)
        if (!signals.connected) {
            return WearEvaluation(
                state = WearState.UNKNOWN,
                confidence = WearConfidence.LOW,
                reason = "戒指未连接，暂无法判断佩戴状态",
                passiveSummary = summary,
            )
        }

        if (signals.chargingStatus != null && signals.chargingStatus != 0) {
            return WearEvaluation(
                state = WearState.OFF_CHARGING,
                confidence = WearConfidence.HIGH,
                reason = "戒指正在充电（零耗电被动确认未佩戴）",
                passiveSummary = summary,
            )
        }

        val opticalAgeMin = minutesSince(signals.opticalProbeInstant, signals.now)
        val hasFreshDecisiveOptical = opticalAgeMin != null &&
            opticalAgeMin <= DomainConstants.WEAR_OPTICAL_FRESH_MINUTES &&
            (signals.opticalProbeOutcome == OpticalProbeOutcome.PULSE_DETECTED ||
                signals.opticalProbeOutcome == OpticalProbeOutcome.OFF_WRIST_STOPPED)

        val hwInstant = signals.hardwareWearInstant
        val hwWorn = signals.hardwareWearWorn
        val hasValidHardwareWear = hwWorn != null && hwInstant != null && !hwInstant.isAfter(signals.now)

        val opticalNewerThanHardware = hasFreshDecisiveOptical &&
            (!hasValidHardwareWear || signals.opticalProbeInstant!!.isAfter(hwInstant))

        if (opticalNewerThanHardware) {
            if (signals.opticalProbeOutcome == OpticalProbeOutcome.PULSE_DETECTED) {
                val bpmText = signals.opticalProbeBpm?.let { "（$it bpm）" } ?: ""
                return WearEvaluation(
                    state = WearState.WORN,
                    confidence = WearConfidence.HIGH,
                    reason = "短时光学探测到有效脉搏$bpmText（${opticalAgeMin}分钟前）",
                    passiveSummary = summary,
                )
            }
            return WearEvaluation(
                state = WearState.OFF_WRIST,
                confidence = WearConfidence.HIGH,
                reason = "短时光学探测触发脱手自动停止（${opticalAgeMin}分钟前）",
                passiveSummary = summary,
            )
        }

        if (hasValidHardwareWear) {
            val hwAgeMin = minutesSince(hwInstant, signals.now) ?: 0L
            val ageText = if (hwAgeMin == 0L) "刚刚" else "${hwAgeMin}分钟前"
            return if (hwWorn == true) {
                WearEvaluation(
                    state = WearState.WORN,
                    confidence = WearConfidence.HIGH,
                    reason = "戒指固件实时回报：已佩戴（$ageText，零耗电）",
                    passiveSummary = summary,
                )
            } else {
                WearEvaluation(
                    state = WearState.OFF_WRIST,
                    confidence = WearConfidence.HIGH,
                    reason = "戒指固件实时回报：已摘下（$ageText，零耗电）",
                    passiveSummary = summary,
                )
            }
        }

        val hasFreshHr = isFreshValidHr(signals)
        val hasFreshSteps = isFreshStepDelta(signals)

        val tempAgeMin = minutesSince(signals.lastTempInstant, signals.now)
        val tempC = signals.lastTempCelsius
        if (tempC != null && tempAgeMin != null && tempAgeMin <= DomainConstants.WEAR_TEMP_FRESH_MINUTES) {
            val formattedTemp = String.format("%.1f℃", tempC)
            if (tempC in DomainConstants.WEAR_TEMP_WORN_MIN_C..DomainConstants.WEAR_TEMP_WORN_MAX_C) {
                return WearEvaluation(
                    state = WearState.WORN,
                    confidence = WearConfidence.HIGH,
                    reason = "皮肤温度 $formattedTemp 处于人体佩戴区间（${tempAgeMin}分钟前）",
                    passiveSummary = summary,
                )
            }
            if (tempC < DomainConstants.WEAR_TEMP_AMBIENT_MAX_C) {
                val confidence = if (!hasFreshHr && !hasFreshSteps) WearConfidence.HIGH else WearConfidence.MEDIUM
                return WearEvaluation(
                    state = WearState.OFF_WRIST,
                    confidence = confidence,
                    reason = "温度 $formattedTemp 接近室温，疑似已摘下（${tempAgeMin}分钟前）",
                    passiveSummary = summary,
                )
            }
        }

        if (hasFreshSteps) {
            val ageMin = minutesSince(signals.lastStepDeltaInstant, signals.now) ?: 0L
            return WearEvaluation(
                state = WearState.WORN,
                confidence = WearConfidence.MEDIUM,
                reason = "被动检测到步数增加 +${signals.lastStepDelta}（${ageMin}分钟前）",
                passiveSummary = summary,
            )
        }

        if (hasFreshHr) {
            val ageMin = minutesSince(signals.lastValidHrInstant, signals.now) ?: 0L
            val bpm = signals.lastValidHrBpm
            return WearEvaluation(
                state = WearState.WORN,
                confidence = WearConfidence.MEDIUM,
                reason = "被动收到有效心率 ${bpm ?: "--"} bpm（${ageMin}分钟前）",
                passiveSummary = summary,
            )
        }

        val inconclusiveReason = if (
            signals.opticalProbeOutcome == OpticalProbeOutcome.TIMEOUT_NO_SIGNAL &&
            opticalAgeMin != null &&
            opticalAgeMin <= DomainConstants.WEAR_OPTICAL_FRESH_MINUTES
        ) {
            "短时光学探测未在限时内出数，结论未定；可戴上/摘下触发固件回报或重试"
        } else {
            "近期无新佩戴事件或心率变化，可戴上/摘下触发固件回报或点一次探测"
        }
        return WearEvaluation(
            state = WearState.UNKNOWN,
            confidence = WearConfidence.LOW,
            reason = inconclusiveReason,
            passiveSummary = summary,
        )
    }

    private fun isFreshValidHr(signals: WearSignals): Boolean {
        val bpm = signals.lastValidHrBpm ?: return false
        if (!HealthValidator.isValidHeartRate(bpm)) return false
        val ageMin = minutesSince(signals.lastValidHrInstant, signals.now) ?: return false
        return ageMin <= DomainConstants.WEAR_HR_FRESH_MINUTES
    }

    private fun isFreshStepDelta(signals: WearSignals): Boolean {
        if (signals.lastStepDelta <= 0) return false
        val ageMin = minutesSince(signals.lastStepDeltaInstant, signals.now) ?: return false
        return ageMin <= DomainConstants.WEAR_STEP_FRESH_MINUTES
    }

    private fun minutesSince(instant: Instant?, now: Instant): Long? {
        if (instant == null || instant.isAfter(now)) return null
        return Duration.between(instant, now).toMinutes()
    }

    private fun buildPassiveSummary(signals: WearSignals): String {
        val parts = mutableListOf<String>()
        val chargePart = when (signals.chargingStatus) {
            null -> "充电未知"
            0 -> "未充电"
            else -> "充电中"
        }
        parts.add(chargePart)

        val hwAge = minutesSince(signals.hardwareWearInstant, signals.now)
        if (signals.hardwareWearWorn != null && hwAge != null) {
            val hwLabel = if (signals.hardwareWearWorn) "已佩戴" else "已摘下"
            parts.add("固件事件:$hwLabel(${hwAge}分前)")
        }

        val hrAge = minutesSince(signals.lastValidHrInstant, signals.now)
        if (signals.lastValidHrBpm != null && hrAge != null) {
            parts.add("心率 ${signals.lastValidHrBpm} bpm(${hrAge}分前)")
        } else {
            parts.add("无近期心率")
        }

        val stepAge = minutesSince(signals.lastStepDeltaInstant, signals.now)
        if (signals.lastStepDelta > 0 && stepAge != null) {
            parts.add("步数+${signals.lastStepDelta}(${stepAge}分前)")
        }

        val tempAge = minutesSince(signals.lastTempInstant, signals.now)
        if (signals.lastTempCelsius != null && tempAge != null) {
            parts.add(String.format("温度%.1f℃(%d分前)", signals.lastTempCelsius, tempAge))
        }
        return parts.joinToString(" · ")
    }
}
