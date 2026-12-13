package com.one.app.di

import android.content.Context
import com.one.app.data.local.AppDatabase
import com.one.app.data.repository.RoomCharacterRepository
import com.one.app.domain.CharacterRepository

/**
 * Container simples de dependências para evitar acoplamento com frameworks pesados na Sprint 1.
 */
interface AppContainer {
    val characterRepository: CharacterRepository
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val database: AppDatabase by lazy {
        AppDatabase.create(context)
    }

    override val characterRepository: CharacterRepository by lazy {
        RoomCharacterRepository(database.characterDao())
    }
}
