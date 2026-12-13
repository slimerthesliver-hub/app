package com.one.app.testutil

import com.one.app.domain.Character
import com.one.app.domain.CharacterRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

class FakeCharacterRepository(
    initialCharacter: Character? = null,
) : CharacterRepository {
    private val characterFlow = MutableStateFlow(initialCharacter)
    var shouldFailOnSave: Boolean = false
    val savedCharacters = mutableListOf<Character>()

    override fun observeCharacter(): Flow<Character?> = characterFlow.asStateFlow()

    override suspend fun getCharacter(): Character? = characterFlow.value

    override suspend fun saveCharacter(character: Character) {
        if (shouldFailOnSave) {
            error("Simulated persistence failure")
        }
        savedCharacters.add(character)
        characterFlow.value = character
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
