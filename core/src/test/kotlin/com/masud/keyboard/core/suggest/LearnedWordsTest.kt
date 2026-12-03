package com.masud.keyboard.core.suggest

import com.masud.keyboard.core.input.FieldInfo
import com.masud.keyboard.core.input.FieldType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LearnedWordsTest {
    @Test
    fun `a word is learned after two uses, or at once when accepted`() {
        var l = LearnedWords().record("en", "Dhaka")
        assertEquals(emptyList(), l.learned("en"))
        l = l.record("en", "Dhaka")
        assertEquals(listOf("Dhaka"), l.learned("en"))
        l = l.accept("en", "yeet")
        assertEquals(setOf("Dhaka", "yeet"), l.learned("en").toSet())
        assertEquals(emptyList(), l.learned("bn"), "each language keeps its own words")
    }

    @Test
    fun `a capital at the start of a sentence is the same word`() {
        val l = LearnedWords().record("en", "Dhanmondi").record("en", "dhanmondi")
        assertEquals(listOf("dhanmondi"), l.learned("en"))
        assertEquals(listOf("NASA"), LearnedWords().record("en", "NASA").record("en", "NASA").learned("en"))
    }

    @Test
    fun `learned words can be deleted`() {
        val l = LearnedWords().accept("en", "yeet").accept("en", "Dhaka")
        assertEquals(listOf("Dhaka"), l.remove("en", "yeet").learned("en"))
        assertEquals(emptyList(), l.clear("en").learned("en"))
    }

    @Test
    fun `codes, links and numbers are never kept`() {
        val l = LearnedWords().accept("en", "a1b2c3").accept("en", "x").accept("en", "http://x.y").accept("en", "4567")
        assertEquals(emptyList(), l.learned("en"))
    }

    @Test
    fun `the list is capped, forgetting the least used`() {
        var l = LearnedWords().record("en", "rare")
        repeat(LearnedWords.MAX_WORDS) { l = l.accept("en", "word" + "abcdefghij"[it % 10] + "abcdefghij"[it / 10 % 10] + "abcdefghij"[it / 100 % 10] + "abcd"[it / 1000]) }
        assertEquals(LearnedWords.MAX_WORDS, l.languages.getValue("en").size)
        assertFalse("rare" in l.languages.getValue("en"))
    }

    @Test
    fun `NFR-11 nothing is learned in password or incognito fields`() {
        assertTrue(LearnedWords.mayLearn(FieldInfo(FieldType.TEXT), enabled = true))
        assertFalse(LearnedWords.mayLearn(FieldInfo(FieldType.TEXT), enabled = false))
        assertFalse(LearnedWords.mayLearn(FieldInfo(FieldType.PASSWORD, noPersonalizedLearning = true), enabled = true))
        assertFalse(LearnedWords.mayLearn(FieldInfo(FieldType.PASSWORD), enabled = true))
        assertFalse(LearnedWords.mayLearn(FieldInfo(FieldType.TEXT, noPersonalizedLearning = true), enabled = true))
        assertFalse(LearnedWords.mayLearn(FieldInfo(FieldType.EMAIL), enabled = true))
        assertFalse(LearnedWords.mayLearn(FieldInfo(FieldType.URL), enabled = true))
    }

    @Test
    fun `learned words are suggested and never autocorrected`() {
        val words = WordList.parse("the\t13\nthey\t25\ndhal\t40")
        val suggester = WordSuggester(words, null, emptyMap(), KeyProximity.QWERTY)
        assertTrue(suggester.suggest("dhaka", null).autocorrected, "before learning, it looks like a typo")
        suggester.setUserWords(LearnedWords().accept("en", "Dhaka").asWordList("en"))
        assertFalse(suggester.suggest("dhaka", null).autocorrected)
        assertTrue(suggester.isKnown("dhaka"))
        assertTrue("Dhaka" in suggester.suggest("dha", null).words)
    }

    @Test
    fun `round-trips through JSON`() {
        val l = LearnedWords().accept("en", "Dhaka").record("en", "yeet")
        assertEquals(l, LearnedWords.decode(LearnedWords.encode(l)))
    }
}

class PendingLearningTest {
    @Test
    fun `changes apply at once to the keyboard's copy and are saved together`() {
        val pending = PendingLearning()
        pending.add(PendingLearning.Change("en", "Dhaka", learnNow = false))
        pending.add(PendingLearning.Change("en", "Dhaka", learnNow = false))
        pending.add(PendingLearning.Change("bn", "ছা", learnNow = true))
        val copy = pending.applyTo(LearnedWords())
        assertEquals(listOf("Dhaka"), copy.learned("en"))
        assertEquals(listOf("ছা"), copy.learned("bn"))
        val saved = pending.drain().fold(LearnedWords(), PendingLearning::apply)
        assertEquals(copy, saved)
        assertTrue(pending.isEmpty)
    }

    @Test
    fun `saving merges with the stored list instead of replacing it`() {
        val stored = LearnedWords().accept("en", "yeet").accept("en", "Dhaka")
        // Meanwhile the settings app deleted "Dhaka"; the keyboard only learned "kacchi".
        val afterDelete = stored.remove("en", "Dhaka")
        val pending = PendingLearning().apply { add(PendingLearning.Change("en", "kacchi", learnNow = true)) }
        val saved = pending.drain().fold(afterDelete, PendingLearning::apply)
        assertEquals(setOf("yeet", "kacchi"), saved.learned("en").toSet())
    }
}
