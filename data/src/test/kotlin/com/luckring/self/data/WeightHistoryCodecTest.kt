package com.luckring.self.data

import com.luckring.self.data.prefs.UserPreferencesStore
import com.luckring.self.data.prefs.WeightEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightHistoryCodecTest {

    @Test
    fun `encodeWeightHistory and decodeWeightHistory round-trip sorted entries and ignore malformed tokens`() {
        assertTrue(UserPreferencesStore.decodeWeightHistory("").isEmpty())
        assertTrue(UserPreferencesStore.decodeWeightHistory("bad;123:99999;-5:700").isEmpty())

        val entries = listOf(
            WeightEntry(epochSec = 1_797_300_000L, weightKg = 90.4f),
            WeightEntry(epochSec = 1_797_200_000L, weightKg = 91.0f),
        )
        val encoded = UserPreferencesStore.encodeWeightHistory(entries)
        val decoded = UserPreferencesStore.decodeWeightHistory(encoded)
        assertEquals(2, decoded.size)
        assertEquals(1_797_200_000L, decoded[0].epochSec)
        assertEquals(91.0f, decoded[0].weightKg, 1e-4f)
        assertEquals(1_797_300_000L, decoded[1].epochSec)
        assertEquals(90.4f, decoded[1].weightKg, 1e-4f)
    }
}
