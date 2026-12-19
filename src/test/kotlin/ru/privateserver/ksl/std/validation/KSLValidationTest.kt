package ru.privateserver.ksl.std.validation

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class KSLValidationTest {
    @Test
    fun accumulatesFailuresAndPreservesOriginalValue() {
        val validator = kslValidator(notBlank(), codePointLength(3, 12), noControlCharacters())
        val valid = validator.validate("KSL")
        assertTrue(valid.isValid)
        assertEquals("KSL", valid.getOrThrow())

        val invalid = validator.validate("  ")
        assertFalse(invalid.isValid)
        assertEquals(2, invalid.errors.size)
        assertNull(invalid.getOrNull())
    }

    @Test
    fun collectionRulesRejectEmptyAndDuplicateValues() {
        val validator = kslValidator(
            notEmptyCollection<String>(),
            uniqueElements<String>()
        )
        assertTrue(validator.validate(listOf("a", "b")).isValid)
        assertEquals(1, validator.validate(emptyList()).errors.size)
        assertEquals(1, validator.validate(listOf("a", "a")).errors.size)
    }

    @Test
    fun safeIdentifierRejectsTraversalAndControlCharacters() {
        val identifier = safeIdentifier()
        assertTrue(identifier.let { kslValidator(it).validate("script_01").isValid })
        assertFalse(identifier.let { kslValidator(it).validate("../secret").isValid })
        assertFalse(identifier.let { kslValidator(it).validate("bad\nname").isValid })
        assertFalse(noControlCharacters().let { kslValidator(it).validate("line\nbreak").isValid })
    }

    @Test
    fun invalidRuleBoundsFailFast() {
        assertThrows(IllegalArgumentException::class.java) { safeIdentifier(0) }
        assertThrows(IllegalArgumentException::class.java) { codePointLength(4, 2) }
    }
}
