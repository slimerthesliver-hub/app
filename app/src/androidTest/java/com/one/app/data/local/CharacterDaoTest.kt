package com.one.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.one.app.data.repository.RoomCharacterRepository
import com.one.app.domain.Character
import com.one.app.domain.Race
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CharacterDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: RoomCharacterRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomCharacterRepository(
            characterDao = database.characterDao(),
            clockMillis = { 1_700_000_000_000L },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun returnsNullWhenDatabaseIsEmpty() = runTest {
        assertNull(repository.getCharacter())
        assertNull(repository.observeCharacter().first())
    }

    @Test
    fun savesAndReadsSingleCharacterWithRace() = runTest {
        val character = Character(name = "Thorin", race = Race.ANAO)

        repository.saveCharacter(character)

        assertEquals(character, repository.getCharacter())
        assertEquals(character, repository.observeCharacter().first())
    }

    @Test
    fun savingAgainReplacesSingleCharacterRow() = runTest {
        repository.saveCharacter(Character(name = "Primeiro", race = Race.HUMANO))
        val updated = Character(name = "Segundo", race = Race.ORC)

        repository.saveCharacter(updated)

        assertEquals(updated, repository.getCharacter())
    }
}
