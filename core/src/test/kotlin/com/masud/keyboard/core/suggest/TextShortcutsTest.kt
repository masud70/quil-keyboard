package com.masud.keyboard.core.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextShortcutsTest {
    private val shortcuts = TextShortcuts().put("tnks", "Thanks").put("tnku", "Thank you").put("omw", "on my way")

    @Test
    fun `a shortcut gives its text`() {
        assertEquals("Thanks", shortcuts.expansionFor("tnks"))
        assertEquals("Thank you", shortcuts.expansionFor("tnku"))
        assertNull(shortcuts.expansionFor("tnk"))
        assertNull(shortcuts.expansionFor("tnkus"))
    }

    @Test
    fun `case follows what was typed`() {
        assertEquals("On my way", shortcuts.expansionFor("Omw"))
        assertEquals("ON MY WAY", shortcuts.expansionFor("OMW"))
        assertEquals("Thanks", shortcuts.expansionFor("Tnks"))
        assertEquals("THANKS", shortcuts.expansionFor("TNKS"))
    }

    @Test
    fun `adding the same trigger again replaces it, in any case`() {
        val changed = shortcuts.put("TNKS", "Thanks a lot")
        assertEquals(3, changed.shortcuts.size)
        assertEquals("Thanks a lot", changed.expansionFor("tnks"))
    }

    @Test
    fun `editing can rename a trigger`() {
        val changed = shortcuts.put("ty", "Thank you", replacing = "tnku")
        assertNull(changed.expansionFor("tnku"))
        assertEquals("Thank you", changed.expansionFor("ty"))
    }

    @Test
    fun `remove deletes one shortcut`() {
        assertNull(shortcuts.remove("omw").expansionFor("omw"))
    }

    @Test
    fun `triggers are single words`() {
        assertTrue(TextShortcuts.isValidTrigger("brb"))
        assertTrue(TextShortcuts.isValidTrigger("i'd"))
        assertFalse(TextShortcuts.isValidTrigger("on my"))
        assertFalse(TextShortcuts.isValidTrigger("b4"))
        assertFalse(TextShortcuts.isValidTrigger("hi!"))
        assertFalse(TextShortcuts.isValidTrigger("'quoted"))
        assertFalse(TextShortcuts.isValidTrigger(""))
    }

    @Test
    fun `survives saving and loading`() {
        assertEquals(shortcuts, TextShortcuts.decode(TextShortcuts.encode(shortcuts)))
    }
}
