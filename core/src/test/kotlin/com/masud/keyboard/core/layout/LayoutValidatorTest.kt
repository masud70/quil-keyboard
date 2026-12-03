package com.masud.keyboard.core.layout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LayoutValidatorTest {

    private val shift = KeyDef(KeyType.SHIFT)
    private val backspace = KeyDef(KeyType.BACKSPACE)
    private val space = KeyDef(KeyType.SPACE)
    private val enter = KeyDef(KeyType.ENTER)
    private fun char(c: String) = KeyDef(KeyType.CHAR, value = c)

    private fun textLayout(vararg letters: KeyDef, sheets: Map<String, Sheet> = emptyMap()) = KeyboardLayout(
        schemaVersion = LAYOUT_SCHEMA_VERSION,
        id = "test",
        name = "Test",
        locale = "en",
        kind = LayoutKind.TEXT,
        sheets = mapOf("letters" to Sheet(listOf(letters.toList()))) + sheets,
    )

    private fun problems(layout: KeyboardLayout) = LayoutValidator.validate(layout)

    private fun assertProblem(fragment: String, layout: KeyboardLayout) {
        val found = problems(layout)
        assertTrue(found.any { fragment in it }, "Expected a problem containing '$fragment' but got $found")
    }

    @Test
    fun `minimal text layout is valid`() {
        assertEquals(emptyList(), problems(textLayout(char("a"), shift, backspace, space, enter)))
    }

    @Test
    fun `unsupported schema version`() {
        assertProblem("schemaVersion", textLayout(shift, backspace, space, enter).copy(schemaVersion = 99))
    }

    @Test
    fun `letters sheet needs shift backspace space and enter`() {
        val layout = textLayout(char("a"))
        assertProblem("no shift key", layout)
        assertProblem("no backspace key", layout)
        assertProblem("no space key", layout)
        assertProblem("no enter key", layout)
    }

    @Test
    fun `scripts without capitals need no shift`() {
        assertEquals(emptyList(), problems(textLayout(char("ب"), char("ש"), backspace, space, enter)))
    }

    @Test
    fun `text layout needs a letters sheet`() {
        val layout = textLayout(shift, backspace, space, enter).let {
            it.copy(sheets = mapOf("other" to it.sheet("letters")))
        }
        assertProblem("missing required sheet 'letters'", layout)
    }

    @Test
    fun `char key without value`() {
        assertProblem("non-empty value", textLayout(KeyDef(KeyType.CHAR), shift, backspace, space, enter))
    }

    @Test
    fun `sheet key with unknown target`() {
        val toNowhere = KeyDef(KeyType.SHEET, target = "nowhere")
        assertProblem("'nowhere' does not exist", textLayout(toNowhere, shift, backspace, space, enter))
    }

    @Test
    fun `width must be positive`() {
        assertProblem("width", textLayout(char("a").copy(width = 0f), shift, backspace, space, enter))
    }

    @Test
    fun `popup only on char keys`() {
        assertProblem("only char keys can have a popup", textLayout(shift.copy(popup = listOf("x")), backspace, space, enter))
    }

    @Test
    fun `variants are validated and cannot nest`() {
        val nested = char(",").copy(
            variants = mapOf(FieldVariant.EMAIL to KeyDef(KeyType.CHAR, variants = mapOf(FieldVariant.URL to char("/")))),
        )
        val layout = textLayout(nested, shift, backspace, space, enter)
        assertProblem("variant 'email': char key needs a non-empty value", layout)
        assertProblem("variants cannot be nested", layout)
    }

    @Test
    fun `number row only in text layouts`() {
        val numpad = KeyboardLayout(
            schemaVersion = LAYOUT_SCHEMA_VERSION,
            id = "pad",
            name = "Pad",
            locale = "en",
            kind = LayoutKind.NUMERIC,
            sheets = mapOf("main" to Sheet(listOf(listOf(char("1"), backspace, enter)))),
            numberRow = listOf(char("1")),
        )
        assertProblem("numberRow is only allowed in text layouts", numpad)
    }
}
