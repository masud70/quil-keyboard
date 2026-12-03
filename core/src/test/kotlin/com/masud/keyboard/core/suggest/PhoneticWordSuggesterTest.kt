package com.masud.keyboard.core.suggest

import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** Bangla suggestions from the bundled data (docs/suggestions.md). */
class PhoneticWordSuggesterTest {
    private val assets = File(requireNotNull(System.getProperty("bundledAssetsDir")))
    private val suggestSources = File(requireNotNull(System.getProperty("suggestSourcesDir")))
    private val bangla = File(requireNotNull(System.getProperty("banglaPackDir")))
    private val avro = PhoneticConverter(PhoneticRulesLoader.load(File(bangla, "phonetic/avro.json").readText()))
    private val dir = File(bangla, "suggest/bn")
    private val keys = PhoneticKeys.load(File(dir, "keys.json").readText())
    private val bn by lazy { PhoneticWordSuggesterLoader.load({ File(dir, it).takeIf(File::exists)?.readText() }, KeyProximity.QWERTY, avro::convert) }

    private fun commit(roman: String, previous: String? = null) = bn.suggest(roman, avro.convert(roman), previous).first()

    @Test
    fun `every word is stored under the key the keyboard computes`() {
        val bad = File(dir, "words.txt").readLines().filter { !it.startsWith("#") }.mapNotNull { line ->
            val (key, word) = line.split('\t')
            if (keys.ofWord(word) != key) "$word: file has $key, keyboard computes ${keys.ofWord(word)}" else null
        }
        if (bad.isNotEmpty()) fail("${bad.size} keys differ, e.g.\n" + bad.take(10).joinToString("\n"))
    }

    @Test
    fun `loose spellings reduce to the same key`() {
        assertEquals(keys.ofTyped("bhalobasi"), keys.ofTyped("bhalobashi"))
        assertEquals("valobasi", keys.ofWord("ভালোবাসি"))
        assertEquals("chhaya".let(keys::ofTyped), "chaya".let(keys::ofTyped))
        assertEquals("ngga", keys.ofTyped("ngga"), "ঙ্গ is not জ্ঞ")
        assertNull(keys.ofWord("abc"))
    }

    @Test
    fun `precise Avro typing commits the classic conversion when it is a word`() {
        for ((roman, word) in listOf("ami" to "আমি", "tumi" to "তুমি", "tuli" to "তুলি", "shikh" to "শিখ", "sat" to "সাত", "kotha" to "কথা")) {
            assertEquals(word, commit(roman), roman)
        }
    }

    @Test
    fun `casual spellings commit the word meant`() {
        assertEquals("ভালোবাসি", commit("bhalobashi"))
        assertEquals("চলচ্চিত্র", commit("cholochchitro"))
        assertEquals("বর্তমান", commit("bortoman"), "a whole word, not the completion বর্তমানে")
    }

    @Test
    fun `punctuation around a word is kept`() {
        assertEquals("ভালোবাসি।", commit("bhalobashi."))
        assertEquals("আমি,", commit("ami,"))
        assertEquals("হঠাৎ", commit("hoThat``"), "Avro's backticks belong to the word")
        assertEquals("চাঁদ", commit("cha^d"))
    }

    @Test
    fun `completions are offered but not committed`() {
        val s = bn.suggest("bhalob", avro.convert("bhalob"), null)
        assertTrue(s.any { it.startsWith("ভালোবাস") }, "no completion in $s")
    }

    @Test
    fun `names and new words come out as typed`() {
        assertEquals(avro.convert("bush"), commit("bush"))
        assertEquals(avro.convert("zorbix"), commit("zorbix"))
    }

    @Test
    fun `English words from Avro's list`() {
        assertEquals(avro.convert("oZakaunT"), commit("account"))
    }

    @Test
    fun `a conversion the user went back to wins from then on`() {
        assertEquals("চা", commit("cha"), "the common word")
        val learned = LearnedWords().accept("bn", avro.convert("cha"))
        bn.setUserWords(bn.userWordList(learned, "bn"))
        try {
            assertEquals("ছা", commit("cha"))
        } finally {
            bn.setUserWords(null)
        }
    }

    @Test
    fun `the next word is predicted`() {
        assertTrue(bn.predict(WordSuggester.SENTENCE_START).isNotEmpty())
        assertTrue(bn.predict("এবং").isNotEmpty())
    }
}
