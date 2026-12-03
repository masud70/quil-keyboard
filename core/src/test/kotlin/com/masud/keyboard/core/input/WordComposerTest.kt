package com.masud.keyboard.core.input

import com.masud.keyboard.core.suggest.WordSuggester
import com.masud.keyboard.core.suggest.WordSuggester.Companion.SENTENCE_START
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WordComposerTest {
    @Test
    fun `letters join the word, apostrophes only inside it`() {
        val c = WordComposer()
        assertFalse(c.accepts("'"))
        assertTrue(c.accepts("d"))
        "don".forEach { c.type(it.toString()) }
        assertTrue(c.accepts("’"))
        c.type("’")
        c.type("t")
        assertEquals("don't", c.text)
        assertFalse(c.accepts("."))
        assertFalse(c.accepts("3"))
    }

    @Test
    fun `stale suggestions are refused`() {
        val c = WordComposer()
        c.type("t")
        c.type("e")
        val s = WordSuggester.Suggestions(listOf("the"), "the", true)
        assertFalse(c.offer("t", s))
        assertNull(c.suggestions)
        assertTrue(c.offer("te", s))
        c.backspace()
        assertNull(c.suggestions, "changing the word drops its suggestions")
    }

    @Test
    fun `the previous word gives the context`() {
        assertEquals(SENTENCE_START, previousWord(""))
        assertEquals(SENTENCE_START, previousWord("Hello there. "))
        assertEquals(SENTENCE_START, previousWord("Really? "))
        assertEquals(SENTENCE_START, previousWord("Line one\n"))
        assertEquals("good", previousWord("Have a good "))
        assertEquals("don't", previousWord("I don’t "))
        assertNull(previousWord("Call me at 555 "))
        assertNull(previousWord("("))
    }
}
