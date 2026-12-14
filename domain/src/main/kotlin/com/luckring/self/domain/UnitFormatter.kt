package com.luckring.self.domain

import java.util.Locale
import kotlin.math.roundToInt

/** Pure JVM unit conversion and age helpers shared across `:data` and `:ui`. */
object UnitFormatter {
    const val METERS_PER_KM: Double = 1000.0
    const val METERS_PER_MILE: Double = 1609.344
    const val LB_PER_KG: Double = 2.20462262
    const val MIN_AGE_YEARS: Int = 10
    const val MAX_AGE_YEARS: Int = 100

    fun formatDistance(meters: Int, imperial: Boolean): String {
        val safeMeters = meters.coerceAtLeast(0)
        return if (imperial) {
            String.format(Locale.US, "%.2f mi", safeMeters / METERS_PER_MILE)
        } else {
            String.format(Locale.US, "%.2f km", safeMeters / METERS_PER_KM)
        }
    }

    fun formatWeight(kg: Int, imperial: Boolean): String {
        val safeKg = kg.coerceAtLeast(1)
        return if (imperial) {
            "${(safeKg * LB_PER_KG).roundToInt()} lb"
        } else {
            "$safeKg kg"
        }
    }

    fun calculateAgeYears(birthYear: Int, currentYear: Int): Int =
        (currentYear - birthYear).coerceIn(MIN_AGE_YEARS, MAX_AGE_YEARS)
}
