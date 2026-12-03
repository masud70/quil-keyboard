package com.masud.keyboard.core.input

import com.masud.keyboard.core.layout.BundledLayouts
import com.masud.keyboard.core.layout.FieldVariant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeyboardModeSelectorTest {

    private fun select(type: FieldType, numberRow: Boolean = false) =
        KeyboardModeSelector.select(FieldInfo(type), BundledLayouts.ENGLISH, numberRow)

    @Test
    fun `text uses the language layout without variant`() {
        val mode = select(FieldType.TEXT)
        assertEquals(BundledLayouts.ENGLISH, mode.layoutId)
        assertEquals("letters", mode.sheetId)
        assertNull(mode.variant)
    }

    @Test
    fun `email and url swap keys through variants`() {
        assertEquals(FieldVariant.EMAIL, select(FieldType.EMAIL).variant)
        assertEquals(FieldVariant.URL, select(FieldType.URL).variant)
    }

    @Test
    fun `numbers and dates use the number pad`() {
        assertEquals(BundledLayouts.NUMPAD, select(FieldType.NUMBER).layoutId)
        assertEquals(BundledLayouts.NUMPAD, select(FieldType.DATETIME).layoutId)
    }

    @Test
    fun `phone uses the phone pad`() {
        assertEquals(BundledLayouts.PHONE, select(FieldType.PHONE).layoutId)
    }

    @Test
    fun `password always shows the number row`() {
        assertTrue(select(FieldType.PASSWORD, numberRow = false).showNumberRow)
    }

    @Test
    fun `number row follows the setting elsewhere`() {
        assertEquals(false, select(FieldType.TEXT, numberRow = false).showNumberRow)
        assertEquals(true, select(FieldType.TEXT, numberRow = true).showNumberRow)
    }
}
