package com.one.app.domain

/**
 * Resultado da validação do nome do personagem.
 */
sealed interface CharacterNameValidationResult {
    data class Valid(val normalizedName: String) : CharacterNameValidationResult
    data object Empty : CharacterNameValidationResult
    data class TooLong(val maxLength: Int) : CharacterNameValidationResult
    data object ContainsLineBreak : CharacterNameValidationResult
}

/**
 * Regras puras de normalização e validação do nome do personagem.
 */
object CharacterNameValidator {
    const val MIN_LENGTH = 1
    const val MAX_LENGTH = 20

    fun validate(rawName: String): CharacterNameValidationResult {
        if (rawName.contains('\n') || rawName.contains('\r')) {
            return CharacterNameValidationResult.ContainsLineBreak
        }

        val normalized = rawName.trim()
        return when {
            normalized.length < MIN_LENGTH -> CharacterNameValidationResult.Empty
            normalized.length > MAX_LENGTH -> CharacterNameValidationResult.TooLong(MAX_LENGTH)
            else -> CharacterNameValidationResult.Valid(normalized)
        }
    }
}
