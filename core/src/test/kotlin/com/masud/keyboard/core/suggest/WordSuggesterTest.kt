package com.masud.keyboard.core.suggest

import com.masud.keyboard.core.suggest.WordSuggester.Companion.SENTENCE_START
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WordSuggesterTest {
    private val words = WordList.parse(
        """
        the	13
        they	25
        then	26
        there	24
        their	27
        these	29
        this	20
        to	15
        too	30
        two	29
        I	17
        I'm	24
        it	18
        its	30
        it's	26
        don't	26
        can't	27
        dont	60
        keyboard	45
        keyboards	55
        key	38
        letter	40
        cafe	58
        café	55
        Paris	42
        will	22
        Will	40
        damn	50	h
        good	24
        morning	36
        mourning	55
        """.trimIndent(),
    )
    private val next = NextWords.parse(
        """
        <s>	I 8	the 10	it 12
        good	morning 6	idea 12
        """.trimIndent(),
        words,
    )
    private val corrections = mapOf("dont" to "don't", "im" to "I'm")
    private val suggester = WordSuggester(words, next, corrections, KeyProximity.QWERTY)

    @Test
    fun `the word list is a trie`() {
        assertEquals(listOf("the"), words.find("the").map { words.word(it) })
        assertEquals(setOf("will", "Will"), words.find("will").map { words.word(it) }.toSet())
        assertTrue(words.find("th").isEmpty())
        assertEquals(13, words.minCost(0, words.size))
    }

    @Test
    fun `completes the word being typed`() {
        val s = suggester.suggest("keyb", previous = null)
        assertEquals("keyboard", s.words.first())
        assertEquals("keyb", s.commit)
        assertEquals(-1, s.commitIndex)
        assertFalse(s.autocorrected)
    }

    @Test
    fun `corrects neighbouring keys, swaps and missing letters`() {
        assertEquals("the", suggester.suggest("teh", null).commit)
        assertEquals("the", suggester.suggest("tge", null).commit)
        assertEquals("letter", suggester.suggest("leter", null).commit)
        assertEquals("keyboard", suggester.suggest("keybaord", null).commit)
    }

    @Test
    fun `keeps the typed word one tap away when correcting`() {
        val s = suggester.suggest("teh", null)
        assertTrue(s.autocorrected)
        assertEquals("the", s.words.first())
        assertEquals("teh", s.words.last())
    }

    @Test
    fun `never corrects a known word, but gives it its spelling`() {
        assertNull(suggester.suggest("then", null).takeIf { it.autocorrected })
        assertEquals("I", suggester.suggest("i", null).commit)
        assertEquals("Paris", suggester.suggest("paris", null).commit)
        assertEquals("will", suggester.suggest("will", null).commit)
        assertEquals("Will", suggester.suggest("Will", null).commit)
    }

    @Test
    fun `fixes common misspellings from the list`() {
        assertEquals("don't", suggester.suggest("dont", null).commit)
        assertEquals("I'm", suggester.suggest("im", null).commit)
        assertEquals("Don't", suggester.suggest("Dont", null).commit)
        assertEquals("can't", suggester.suggest("cant", null).commit, "not in the list: the apostrophe is added anyway")
    }

    @Test
    fun `apostrophes and accents are optional while searching`() {
        assertTrue("it's" in suggester.suggest("its", null).words)
        assertTrue("café" in suggester.suggest("caf", null).words)
    }

    @Test
    fun `keeps the typed capitals`() {
        assertEquals("The", suggester.suggest("Teh", null).commit)
        assertEquals("THE", suggester.suggest("TEH", null).commit)
    }

    @Test
    fun `hidden words are known but never offered`() {
        assertTrue(suggester.isKnown("damn"))
        assertFalse(suggester.suggest("dam", null).words.contains("damn"))
        assertFalse(suggester.suggest("damn", null).autocorrected)
    }

    @Test
    fun `the previous word changes the order`() {
        assertEquals("morning", suggester.suggest("mo", "good").words[0])
        assertEquals(listOf("I", "The", "It"), suggester.predict(SENTENCE_START))
        assertEquals(listOf("morning"), suggester.predict("good"))
        assertEquals(emptyList(), suggester.predict("zebra"))
    }

    @Test
    fun `short and numeric words are left alone`() {
        assertFalse(suggester.suggest("x", null).autocorrected)
        assertFalse(suggester.suggest("th3", null).autocorrected)
    }

    @Test
    fun `neighbouring keys`() {
        val q = KeyProximity.QWERTY
        assertTrue(q.areNeighbours('g', 'h'))
        assertTrue(q.areNeighbours('g', 't'))
        assertTrue(q.areNeighbours('z', 's'))
        assertFalse(q.areNeighbours('g', 'k'))
        assertFalse(q.areNeighbours('q', 'p'))
    }
}
