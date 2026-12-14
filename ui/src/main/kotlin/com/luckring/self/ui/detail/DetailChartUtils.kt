package com.luckring.self.ui.detail

import kotlin.math.abs

enum class DetailPeriod(val label: String, val days: Int) {
    DAY("日", 1),
    WEEK("周", 7),
    MONTH("月", 30),
}

/**
 * Computes a clean Y-axis upper bound rounded up to a multiple of [step],
 * never falling below [minCeiling].
 */
internal fun niceYAxisCeiling(maxValue: Int, minCeiling: Int, step: Int): Int {
    require(step > 0) { "step must be positive" }
    val safeMax = maxValue.coerceAtLeast(minCeiling)
    val remainder = safeMax % step
    return if (remainder == 0) safeMax else safeMax + (step - remainder)
}

/**
 * Finds the index of the nearest valid X coordinate to [touchX], or `null` if [pointsX] is empty.
 */
internal fun findNearestPointIndex(pointsX: List<Float>, touchX: Float): Int? {
    if (pointsX.isEmpty()) return null
    var bestIdx = 0
    var bestDist = abs(pointsX[0] - touchX)
    for (i in 1 until pointsX.size) {
        val d = abs(pointsX[i] - touchX)
        if (d < bestDist) {
            bestDist = d
            bestIdx = i
        }
    }
    return bestIdx
}
