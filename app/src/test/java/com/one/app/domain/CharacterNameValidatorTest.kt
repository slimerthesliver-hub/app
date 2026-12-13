package com.one.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CharacterNameValidatorTest {

    @Test
    fun `empty and whitespace-only names return Empty`() {
        assertEquals(CharacterNameValidationResult.Empty, CharacterNameValidator.validate(""))
        assertEquals(CharacterNameValidationResult.Empty, CharacterNameValidator.validate("   \t  "))
    }

    @Test
    fun `names with line breaks return ContainsLineBreak`() {
        assertEquals(
            CharacterNameValidationResult.ContainsLineBreak,
            CharacterNameValidator.validate("Thorin\nEscudo"),
        )
        assertEquals(
            CharacterNameValidationResult.ContainsLineBreak,
            CharacterNameValidator.validate("Thorin\r"),
        )
    }

    @Test
    fun `single character after trim is valid and normalized`() {
        assertEquals(
            CharacterNameValidationResult.Valid("A"),
            CharacterNameValidator.validate("  A  "),
        )
    }

    @Test
    fun `twenty characters after trim is valid`() {
        val twentyChars = "12345678901234567890"
        assertEquals(
            CharacterNameValidationResult.Valid(twentyChars),
            CharacterNameValidator.validate("  $twentyChars  "),
        )
    }

    @Test
    fun `more than twenty characters returns TooLong`() {
        val twentyOneChars = "123456789012345678901"
        assertEquals(
            CharacterNameValidationResult.TooLong(20),
            CharacterNameValidator.validate(twentyOneChars),
        )
    }
}
