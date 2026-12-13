package com.one.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RaceTest {

    @Test
    fun `contains exactly the four expected races`() {
        val displayNames = Race.entries.map { it.displayName }

        assertEquals(4, Race.entries.size)
        assertEquals(listOf("Anão", "Elfo", "Orc", "Humano"), displayNames)
    }

    @Test
    fun `all races have unique storage keys and non-blank descriptions`() {
        val storageKeys = Race.entries.map { it.storageKey }

        assertEquals(Race.entries.size, storageKeys.toSet().size)
        Race.entries.forEach { race ->
            assertTrue(race.storageKey.isNotBlank())
            assertTrue(race.displayName.isNotBlank())
            assertTrue(race.description.isNotBlank())
        }
    }

    @Test
    fun `fromStorageKey resolves each race`() {
        Race.entries.forEach { race ->
            assertEquals(race, Race.fromStorageKey(race.storageKey))
        }
    }

    @Test(expected = IllegalStateException::class)
    fun `fromStorageKey throws for unknown key`() {
        Race.fromStorageKey("goblin")
    }
}
