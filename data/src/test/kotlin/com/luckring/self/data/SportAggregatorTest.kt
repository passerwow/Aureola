package com.luckring.self.data

import com.luckring.self.data.db.DevSportTb
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SportAggregatorTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")

    @Test
    fun `floorToHalfHour aligns timestamps to local 00 or 30 minute boundaries`() {
        val t1 = ZonedDateTime.of(2026, 12, 14, 11, 14, 22, 0, shanghai).toInstant()
        val expected1 = ZonedDateTime.of(2026, 12, 14, 11, 0, 0, 0, shanghai).toInstant()
        assertEquals(expected1, SportAggregator.floorToHalfHour(t1, shanghai))

        val t2 = ZonedDateTime.of(2026, 12, 14, 11, 33, 54, 0, shanghai).toInstant()
        val expected2 = ZonedDateTime.of(2026, 12, 14, 11, 30, 0, 0, shanghai).toInstant()
        assertEquals(expected2, SportAggregator.floorToHalfHour(t2, shanghai))
    }

    @Test
    fun `selectDailyCumulative picks highest cumulative snapshot instead of summing`() {
        assertNull(SportAggregator.selectDailyCumulative(emptyList()))

        // Replays real cumulative snapshots from luckring_log_20261214_113356.txt (927 -> 997 steps)
        val stepsSequence = listOf(927, 933, 941, 944, 950, 955, 964, 970, 975, 981, 986, 991, 997)
        val rows = stepsSequence.mapIndexed { idx, steps ->
            DevSportTb(
                userId = "local_self",
                devMac = "00:11:22:33:44:55",
                startTime = 1_797_219_188L + idx * 3L,
                steps = steps,
                distance = if (steps == 997) 756 else 703 + idx * 4,
                calories = if (steps == 997) 31_048 else 28_871 + idx * 150,
                duration = if (steps == 997) 660 else 619 + idx * 3,
                type = 4,
            )
        }

        val daily = SportAggregator.selectDailyCumulative(rows)!!
        assertEquals(997, daily.steps)
        assertEquals(756, daily.distance)
        assertEquals(31_048, daily.calories)
        assertEquals(660, daily.duration)
    }

    @Test
    fun `hourlyStepDeltas derives non-negative hourly increments whose sum equals daily max`() {
        val empty = SportAggregator.hourlyStepDeltas(emptyList(), shanghai)
        assertEquals(24, empty.size)
        assertEquals(0, empty.sum())

        fun rowAt(hour: Int, minute: Int, steps: Int): DevSportTb = DevSportTb(
            userId = "local_self",
            devMac = "00:11:22:33:44:55",
            startTime = ZonedDateTime.of(2026, 12, 14, hour, minute, 0, 0, shanghai).toEpochSecond(),
            steps = steps,
            distance = 0,
            calories = 0,
            duration = 0,
            type = 5,
        )

        // Intentionally out-of-order + includes a regressed snapshot (950 after 1200)
        val rows = listOf(
            rowAt(14, 0, 1200),
            rowAt(8, 30, 500),
            rowAt(8, 0, 300),
            rowAt(14, 30, 950),
            rowAt(18, 0, 2600),
        )
        val hourly = SportAggregator.hourlyStepDeltas(rows, shanghai)
        assertEquals(500, hourly[8])
        assertEquals(700, hourly[14])
        assertEquals(1400, hourly[18])
        assertEquals(2600, hourly.sum())
    }
}
