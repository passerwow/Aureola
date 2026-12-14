package com.luckring.self.domain

import java.time.Duration
import java.time.Instant
import kotlin.math.abs
import kotlin.math.sqrt

enum class HandDirection(val label: String, val arrow: String) {
    STILL("静止", "●"),
    RIGHT("向右 (+X)", "→"),
    LEFT("向左 (-X)", "←"),
    FORWARD("向前 (+Y)", "↗"),
    BACKWARD("向后 (-Y)", "↙"),
    UP("向上 (+Z)", "↑"),
    DOWN("向下 (-Z)", "↓"),
}

data class MotionDirectionEvent(
    val direction: HandDirection,
    val peakG: Double,
    val timestamp: Instant,
)

data class MotionFrameState(
    val rawX: Int = 0,
    val rawY: Int = 0,
    val rawZ: Int = 0,
    val linearX: Double = 0.0,
    val linearY: Double = 0.0,
    val linearZ: Double = 0.0,
    val direction: HandDirection = HandDirection.STILL,
    val peakG: Double = 0.0,
    val recentEvents: List<MotionDirectionEvent> = emptyList(),
)

/**
 * Pure-JVM 3-axis G-sensor hand movement direction classifier.
 * Uses an EMA high-pass filter to remove static 1g gravity regardless of ring orientation,
 * auto-normalizes by observed gravity magnitude, and applies a refractory cooldown to suppress
 * opposite deceleration rebound spikes.
 */
class MotionDirectionClassifier(
    private val maxHistory: Int = 6,
) {
    private var initialized: Boolean = false
    private var gx: Double = 0.0
    private var gy: Double = 0.0
    private var gz: Double = 0.0
    private var gRef: Double = DomainConstants.MOTION_MIN_GRAVITY_REF

    private var currentDirection: HandDirection = HandDirection.STILL
    private var currentPeakG: Double = 0.0
    private var lastTriggerInstant: Instant? = null
    private val history = ArrayList<MotionDirectionEvent>(maxHistory + 1)

    fun reset() {
        initialized = false
        gx = 0.0
        gy = 0.0
        gz = 0.0
        gRef = DomainConstants.MOTION_MIN_GRAVITY_REF
        currentDirection = HandDirection.STILL
        currentPeakG = 0.0
        lastTriggerInstant = null
        history.clear()
    }

    fun update(rawX: Int, rawY: Int, rawZ: Int, timestamp: Instant): MotionFrameState {
        val fx = rawX.toDouble()
        val fy = rawY.toDouble()
        val fz = rawZ.toDouble()

        if (!initialized) {
            initialized = true
            gx = fx
            gy = fy
            gz = fz
            val mag = sqrt(fx * fx + fy * fy + fz * fz)
            gRef = mag.coerceAtLeast(DomainConstants.MOTION_MIN_GRAVITY_REF)
            return MotionFrameState(
                rawX = rawX,
                rawY = rawY,
                rawZ = rawZ,
                direction = HandDirection.STILL,
                recentEvents = history.toList(),
            )
        }

        val alpha = DomainConstants.MOTION_GRAVITY_EMA_ALPHA
        gx = alpha * gx + (1.0 - alpha) * fx
        gy = alpha * gy + (1.0 - alpha) * fy
        gz = alpha * gz + (1.0 - alpha) * fz

        val gravityMag = sqrt(gx * gx + gy * gy + gz * gz)
        if (gravityMag >= DomainConstants.MOTION_MIN_GRAVITY_REF) {
            gRef = alpha * gRef + (1.0 - alpha) * gravityMag
        }
        val norm = gRef.coerceAtLeast(DomainConstants.MOTION_MIN_GRAVITY_REF)

        val ax = (fx - gx) / norm
        val ay = (fy - gy) / norm
        val az = (fz - gz) / norm

        val absX = abs(ax)
        val absY = abs(ay)
        val absZ = abs(az)
        val maxAxisG = maxOf(absX, absY, absZ)

        val msSinceLastTrigger = lastTriggerInstant?.let {
            Duration.between(it, timestamp).toMillis()
        } ?: Long.MAX_VALUE

        if (maxAxisG >= DomainConstants.MOTION_TRIGGER_THRESHOLD_G &&
            msSinceLastTrigger >= DomainConstants.MOTION_COOLDOWN_MS
        ) {
            val detected = when {
                absX >= absY && absX >= absZ -> if (ax >= 0.0) HandDirection.RIGHT else HandDirection.LEFT
                absY >= absX && absY >= absZ -> if (ay >= 0.0) HandDirection.FORWARD else HandDirection.BACKWARD
                else -> if (az >= 0.0) HandDirection.UP else HandDirection.DOWN
            }
            currentDirection = detected
            currentPeakG = maxAxisG
            lastTriggerInstant = timestamp
            history.add(MotionDirectionEvent(detected, maxAxisG, timestamp))
            if (history.size > maxHistory) {
                history.removeAt(0)
            }
        } else if (maxAxisG < DomainConstants.MOTION_STILL_THRESHOLD_G &&
            msSinceLastTrigger >= DomainConstants.MOTION_HOLD_DIRECTION_MS
        ) {
            currentDirection = HandDirection.STILL
            currentPeakG = 0.0
        }

        return MotionFrameState(
            rawX = rawX,
            rawY = rawY,
            rawZ = rawZ,
            linearX = ax,
            linearY = ay,
            linearZ = az,
            direction = currentDirection,
            peakG = currentPeakG,
            recentEvents = history.toList(),
        )
    }
}
