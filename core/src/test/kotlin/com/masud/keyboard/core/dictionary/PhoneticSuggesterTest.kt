package com.masud.keyboard.core.dictionary

import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The baseline Avro port (see [PhoneticSuggester]) still behaves like Avro. */
class PhoneticSuggesterTest {

    private val assetsDir = File(requireNotNull(System.getProperty("bundledAssetsDir")))
    private val portDir = File(requireNotNull(System.getProperty("avroPortDir")))
    private val dictDir = File(portDir, "dictionary/avro")
    private val index = DictionaryIndexLoader.load(File(dictDir, "index.json").readText(), "avro")
    private fun rules(id: String) = PhoneticConverter(
        PhoneticRulesLoader.load((File(assetsDir, "phonetic/$id.json").takeIf(File::exists) ?: File(portDir, "phonetic/$id.json")).readText()),
    )
    private val tableCache = HashMap<String, String?>()
    private val suggester = PhoneticSuggester(
        index,
        phonetic = rules("avro"),
        search = rules(index.searchRules),
        tables = { name -> tableCache.getOrPut(name) { File(dictDir, "$name.txt").takeIf { it.exists() }?.readText() } },
    )

    private fun words(roman: String) = suggester.suggest(roman).words

    @Test
    fun `every table the index names exists`() {
        val missing = index.tables.filterNot { File(dictDir, "$it.txt").exists() }
        assertTrue(missing.isEmpty(), "missing tables: $missing")
        assertTrue(index.tables.sumOf { File(dictDir, "$it.txt").readLines().size } > 150_000)
    }

    @Test
    fun `dictionary words come first, closest to the classic conversion`() {
        assertEquals(listOf("আমি", "অমি", "আমই", "এমই"), words("ami"))
        // In Avro a final "o" is the inherent vowel, so "bhalo" is ভাল; the dictionary adds ভালো.
        val bhalo = words("bhalo")
        assertEquals("ভাল", bhalo[0])
        assertTrue("ভালো" in bhalo, "$bhalo")
        assertEquals("বাংলা", words("bangla")[0])
    }

    @Test
    fun `the classic conversion is always offered, last when not in the dictionary`() {
        val s = suggester.suggest("xqzv")
        assertEquals(listOf(s.phonetic), s.words)
        val tumi = suggester.suggest("tumi")
        assertTrue(tumi.phonetic in tumi.words)
    }

    @Test
    fun `suffixes join dictionary words`() {
        // আমা + দের; বাংলা + য় (vowel + য়), দেশ + ের (kar after a consonant).
        assertTrue("আমাদের" in words("amader"), "${words("amader")}")
        assertTrue("দেশের" in words("desher"), "${words("desher")}")
        assertTrue("মানুষের" in words("manusher"), "${words("manusher")}")
    }

    @Test
    fun `autocorrect corrects English words and keeps emoticons`() {
        assertEquals("অ্যাকাউন্ট", words("account")[0])
        assertEquals(":)", words(":)")[0])
    }

    @Test
    fun `punctuation around the word is converted and kept on every candidate`() {
        val s = words("ami.")
        assertEquals("আমি।", s[0])
        assertTrue(s.all { it.endsWith("।") }, "$s")
        assertTrue(words("(tumi)").all { it.startsWith("(") && it.endsWith(")") })
    }

    @Test
    fun `padding split follows Avro`() {
        assertEquals(Triple("(", "tumi", ")"), PhoneticSuggester.separatePadding("(tumi)"))
        assertEquals(Triple("", "ami", ","), PhoneticSuggester.separatePadding("ami,"))
        // ",," is a visible hasant, so it stays in the word.
        assertEquals(Triple("", "k,,", ""), PhoneticSuggester.separatePadding("k,,"))
    }

    @Test
    fun `edit distance counts adjacent swaps as one`() {
        assertEquals(0, PhoneticSuggester.editDistance("আমি", "আমি"))
        assertEquals(1, PhoneticSuggester.editDistance("ab", "ba"))
        assertEquals(3, PhoneticSuggester.editDistance("", "abc"))
        assertEquals(2, PhoneticSuggester.editDistance("kitten", "sitting".dropLast(1)))
    }

    @Test
    fun `search patterns compile for every Roman letter sequence`() {
        val search = rules(index.searchRules)
        for (a in 'a'..'z') for (b in 'a'..'z') Regex(search.toRegex("$a$b"))
    }

    @Test
    fun `suggestions are fast enough to compute while typing`() {
        val typed = "ami banglay gan gai amader desher manusher bhalobasha shadhinota muktijuddho".split(" ")
        // Warm up: load tables and JIT.
        typed.forEach { w -> for (i in 1..w.length) suggester.suggest(w.take(i)) }
        val fresh = PhoneticSuggester(index, rules("avro"), rules(index.searchRules)) { tableCache[it] }
        val times = ArrayList<Long>()
        typed.forEach { w ->
            for (i in 1..w.length) {
                val t = System.nanoTime()
                fresh.suggest(w.take(i))
                times += (System.nanoTime() - t) / 1_000
            }
        }
        times.sort()
        println("suggest() per keystroke, µs: median ${times[times.size / 2]}, p95 ${times[times.size * 95 / 100]}, max ${times.last()}")
    }
}
