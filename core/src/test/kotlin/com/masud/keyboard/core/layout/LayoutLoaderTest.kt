package com.masud.keyboard.core.layout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LayoutLoaderTest {

    private fun layoutJson(
        letters: String = """[["q", {"type":"shift"}, {"type":"backspace"}, {"type":"space"}, {"type":"enter"}]]""",
        extraTop: String = "",
        extraSheets: String = "",
    ) = """
        {
          "schemaVersion": 1,
          "id": "test",
          "name": "Test",
          "locale": "en",
          "kind": "text",
          $extraTop
          "sheets": {
            "letters": { "rows": $letters }
            $extraSheets
          }
        }
    """.trimIndent()

    @Test
    fun `string shorthand becomes a char key`() {
        val layout = LayoutLoader.load(layoutJson())
        val first = layout.sheet("letters").rows[0][0]
        assertEquals(KeyDef(type = KeyType.CHAR, value = "q"), first)
    }

    @Test
    fun `misspelled property fails`() {
        val json = layoutJson(letters = """[[{"type":"char","value":"q","widht":2}, {"type":"shift"}, {"type":"backspace"}, {"type":"space"}, {"type":"enter"}]]""")
        assertFailsWith<LayoutException> { LayoutLoader.load(json) }
    }

    @Test
    fun `misspelled key type fails`() {
        val json = layoutJson(letters = """[[{"type":"shfit"}, {"type":"backspace"}, {"type":"space"}, {"type":"enter"}]]""")
        assertFailsWith<LayoutException> { LayoutLoader.load(json) }
    }

    @Test
    fun `missing required property fails`() {
        val json = layoutJson().replace(""""kind": "text",""", "")
        assertFailsWith<LayoutException> { LayoutLoader.load(json) }
    }

    @Test
    fun `unknown top-level property fails`() {
        assertFailsWith<LayoutException> { LayoutLoader.load(layoutJson(extraTop = """"colour": "red",""")) }
    }

    @Test
    fun `id must match the file name`() {
        val error = assertFailsWith<LayoutException> { LayoutLoader.load(layoutJson(), expectedId = "other") }
        assertTrue("does not match file name" in error.message!!)
    }

    @Test
    fun `variants replace keys per field type`() {
        val json = layoutJson(
            letters = """[[{"type":"char","value":",","variants":{"email":"@","url":{"type":"char","value":"/"}}},
                {"type":"shift"}, {"type":"backspace"}, {"type":"space"}, {"type":"enter"}]]""",
        )
        val comma = LayoutLoader.load(json).sheet("letters").rows[0][0]
        assertEquals(",", comma.forVariant(null).value)
        assertEquals("@", comma.forVariant(FieldVariant.EMAIL).value)
        assertEquals("/", comma.forVariant(FieldVariant.URL).value)
    }

    @Test
    fun `sheet links resolve`() {
        val json = layoutJson(
            letters = """[[{"type":"sheet","target":"symbols","label":"?123"}, {"type":"shift"}, {"type":"backspace"}, {"type":"space"}, {"type":"enter"}]]""",
            extraSheets = """, "symbols": { "rows": [[{"type":"sheet","target":"letters"}, {"type":"backspace"}, {"type":"space"}, {"type":"enter"}]] }""",
        )
        assertEquals(2, LayoutLoader.load(json).sheets.size)
    }
}
