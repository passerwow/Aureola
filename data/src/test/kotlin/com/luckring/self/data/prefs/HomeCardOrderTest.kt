package com.luckring.self.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeCardOrderTest {

    @Test
    fun `decodeHomeCardOrder returns default 6 cards with HRV replacing VITALITY when blank`() {
        assertEquals(
            listOf("SLEEP", "HEART", "HRV", "SPO2", "WEIGHT", "TEMP"),
            UserPreferencesStore.decodeHomeCardOrder(null),
        )
        assertEquals(
            listOf("SLEEP", "HEART", "HRV", "SPO2", "WEIGHT", "TEMP"),
            UserPreferencesStore.decodeHomeCardOrder("   "),
        )
    }

    @Test
    fun `decodeHomeCardOrder preserves custom order deduplicates and ignores unknown ids`() {
        assertEquals(
            listOf("HRV", "HEART", "VITALITY", "SLEEP"),
            UserPreferencesStore.decodeHomeCardOrder("HRV,HEART,UNKNOWN,VITALITY,HRV,SLEEP"),
        )
    }
}
