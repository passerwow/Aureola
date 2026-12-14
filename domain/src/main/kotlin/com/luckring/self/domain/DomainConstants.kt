package com.luckring.self.domain

/**
 * Pure business algorithm constants from Chapter 06, Chapter 08, and Ruling Q6.
 * No Android dependencies are permitted in this module.
 */
object DomainConstants {
    // Stride estimation (Spec 6.1.1; height in cm * factor / 100 -> meters)
    const val STRIDE_FACTOR_MALE: Double = 0.415
    const val STRIDE_FACTOR_FEMALE: Double = 0.413
    const val DEFAULT_STRIDE_METERS: Double = 0.70
    const val CM_PER_METER: Double = 100.0

    // Calories & unit conversion (Spec 6.1.2, 6.1.3)
    const val CALORIES_PER_KCAL: Double = 1000.0
    const val WALK_KCAL_FACTOR: Double = 0.0005
    const val RUN_KCAL_FACTOR: Double = 0.0010
    const val RUN_PACE_THRESHOLD_SEC_PER_KM: Double = 360.0
    const val METERS_PER_KM: Double = 1000.0
    const val METERS_PER_MILE: Double = 1609.344
    const val LB_PER_KG: Double = 2.20462
    const val FAHRENHEIT_SCALE: Double = 1.8
    const val FAHRENHEIT_OFFSET: Double = 32.0
    const val SECONDS_PER_MINUTE: Double = 60.0

    // Activity score (Spec 6.2)
    const val ACTIVITY_TARGET_EPSILON: Double = 0.5
    const val ACTIVITY_COMPONENTS_COUNT: Double = 3.0
    const val SCORE_MIN: Int = 0
    const val SCORE_MAX: Int = 100
    const val SCORE_PERCENT_SCALE: Double = 100.0

    // Sleep validity & scoring (Spec 6.3 + Ruling Q6)
    const val SLEEP_DISCARD_THRESHOLD_MINUTES: Long = 60L
    const val SLEEP_VALID_TOTAL_MINUTES: Long = 180L
    const val SLEEP_VALID_CORE_MINUTES: Long = 120L
    const val SLEEP_DEEP_FULL_MINUTES: Double = 120.0
    const val SLEEP_DEEP_WEIGHT: Double = 30.0
    const val SLEEP_DURATION_WEIGHT: Double = 30.0
    const val SLEEP_AWAKE_MAX_COUNT: Double = 5.0
    const val SLEEP_AWAKE_WEIGHT: Double = 20.0
    const val SLEEP_LATENCY_MAX_MINUTES: Double = 60.0
    const val SLEEP_LATENCY_WEIGHT: Double = 10.0
    const val SLEEP_REGULAR_MAX_SCORE: Double = 8.0
    const val SLEEP_BASE_SCORE: Double = 2.0
    const val DEFAULT_TARGET_SLEEP_MINUTES: Long = 480L

    // Outlier validation bounds (Spec 8.8.2)
    const val HR_MIN_VALID: Int = 30
    const val HR_MAX_VALID: Int = 220
    const val HRV_MIN_VALID: Int = 5
    const val HRV_MAX_VALID: Int = 200
    const val SPO2_MIN_VALID: Int = 70
    const val SPO2_MAX_VALID: Int = 100
    const val TEMP_MIN_VALID_C: Double = 30.0
    const val TEMP_MAX_VALID_C: Double = 42.0
    const val HOURLY_STEPS_MAX_VALID: Int = 10_000
    const val GPS_MAX_ACCURACY_METERS: Double = 50.0

    // Heart rate, stress, SpO2, temperature thresholds (Spec 6.4, 6.5, 8.3, 8.4)
    const val HR_MAX_BASE: Int = 220
    const val RESTING_HR_QUANTILE: Double = 0.10
    const val HR_ZONE_WARMUP_MIN: Double = 0.50
    const val HR_ZONE_FAT_BURN_MIN: Double = 0.60
    const val HR_ZONE_AEROBIC_MIN: Double = 0.70
    const val HR_ZONE_ANAEROBIC_MIN: Double = 0.80
    const val HR_ZONE_PEAK_MIN: Double = 0.90

    const val STRESS_RELAXED_MAX: Int = 29
    const val STRESS_NORMAL_MAX: Int = 59
    const val STRESS_ELEVATED_MAX: Int = 79
    const val STRESS_HR_OFFSET: Int = 40
    const val STRESS_HR_MULTIPLIER: Int = 2

    const val SPO2_NORMAL_MIN: Int = 95
    const val SPO2_LOW_MIN: Int = 90

    const val TEMP_WRIST_TO_CORE_OFFSET_C: Double = 0.5
    const val TEMP_ABNORMAL_FLUCTUATION_C: Double = 0.5

    // Sport validity (Spec 6.6)
    const val SPORT_MIN_VALID_DISTANCE_METERS: Int = 100
    const val SPORT_MIN_VALID_DURATION_SECONDS: Long = 60L

    // Missing day sentinel in period series (Spec 6.8, 8.8.1)
    const val MISSING_VALUE: Int = -1

    // Heart-rate cardio load: PAI & WHO MVPA guidelines (calibrated to 150 min moderate / 75 min vigorous ~= 100 PAI)
    const val DEFAULT_AGE_YEARS: Int = 30
    const val DEFAULT_RESTING_HR_BPM: Int = 60
    const val MIN_HR_RESERVE_BPM: Int = 20
    const val HRR_ACTIVE_MIN: Double = 0.40
    const val HRR_MODERATE_MIN: Double = 0.50
    const val HRR_VIGOROUS_MIN: Double = 0.70
    const val PAI_EXPONENT: Double = 1.8
    const val PAI_MINUTE_SCALE: Double = 2.0
    const val PAI_WEEKLY_TARGET: Int = 100
    const val WHO_WEEKLY_TARGET_MINUTES: Int = 150
    const val CARDIO_MAX_SAMPLE_SPAN_MINUTES: Double = 30.0
    const val CARDIO_SINGLE_SAMPLE_MINUTES: Double = 1.0

    // Low-power wear detection thresholds (passive signals + skin temperature + short optical probe)
    const val WEAR_TEMP_WORN_MIN_C: Double = 30.5
    const val WEAR_TEMP_WORN_MAX_C: Double = 41.0
    const val WEAR_TEMP_AMBIENT_MAX_C: Double = 29.5
    const val WEAR_TEMP_FRESH_MINUTES: Long = 15L
    const val WEAR_HR_FRESH_MINUTES: Long = 35L
    const val WEAR_STEP_FRESH_MINUTES: Long = 20L
    const val WEAR_OPTICAL_FRESH_MINUTES: Long = 10L

    // 3-axis G-sensor gravity-removal & hand-motion direction detection
    const val MOTION_GRAVITY_EMA_ALPHA: Double = 0.85
    const val MOTION_MIN_GRAVITY_REF: Double = 64.0
    const val MOTION_TRIGGER_THRESHOLD_G: Double = 0.35
    const val MOTION_STILL_THRESHOLD_G: Double = 0.15
    const val MOTION_COOLDOWN_MS: Long = 400L
    const val MOTION_HOLD_DIRECTION_MS: Long = 1200L
}
