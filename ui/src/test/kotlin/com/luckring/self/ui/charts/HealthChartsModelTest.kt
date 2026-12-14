package com.luckring.self.ui.charts

import com.luckring.self.domain.TimeValuePoint
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import kotlin.math.roundToInt
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthChartsModelTest {

    @Test
    fun `quantizeDailySegments feeds Vico lineSeries without precision crash on fractional-second timestamps`() = runTest {
        // Previously crashed Vico getXDeltaGcd() with:
        // "The x values are too precise. The maximum precision is four decimal places."
        val rawPoints = listOf(
            TimeValuePoint(10 * 60f + 51f + 23f / 60f, 85f),
            TimeValuePoint(10 * 60f + 51f + 47f / 60f, 87f),
            TimeValuePoint(10 * 60f + 52f + 11f / 60f, 84f),
            // >2h gap -> isolated single-point island
            TimeValuePoint(13 * 60f + 5f + 19f / 60f, 76f),
        )

        val segments = quantizeDailySegments(rawPoints)
        assertEquals(2, segments.size)
        assertEquals(listOf(651, 652), segments[0].map { it.minuteOfDay.roundToInt() })
        assertEquals(listOf(785), segments[1].map { it.minuteOfDay.roundToInt() })

        val producer = CartesianChartModelProducer()
        producer.runTransaction {
            lineSeries {
                segments.forEach { seg ->
                    series(
                        x = seg.map { it.minuteOfDay.roundToInt() },
                        y = seg.map { it.value.toDouble() },
                    )
                }
            }
        }
    }
}
