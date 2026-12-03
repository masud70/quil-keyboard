package com.masud.keyboard.core.suggest

import com.masud.keyboard.core.pack.mapFile
import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import java.io.File
import java.nio.ByteBuffer
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The compiled (memory-mapped) data gives exactly what the text gives (docs/suggestions.md). */
class CompiledDataTest {
    private val assets = File(requireNotNull(System.getProperty("bundledAssetsDir")))
    private val suggestSources = File(requireNotNull(System.getProperty("suggestSourcesDir")))
    private val bangla = File(requireNotNull(System.getProperty("banglaPackDir")))

    /** English is the app's own data; Bangla's is in its pack, compiled the same way. */
    private fun sources(id: String) = if (id == "bn") File(bangla, "suggest") else suggestSources
    private val out = createTempDirectory("suggest").toFile().also {
        SuggestionCompiler.compile(suggestSources, it)
        SuggestionCompiler.compile(File(bangla, "suggest"), it)
    }

    private fun text(id: String) = { f: String -> File(sources(id), "$id/$f").takeIf(File::exists)?.readText() }
    private fun compiledText(id: String) = { f: String -> File(out, "$id/$f").takeIf(File::exists)?.readText() }
    private fun mapped(id: String) = { f: String -> File(out, "$id/$f").takeIf(File::exists)?.let(::mapFile) }

    @Test
    fun `the compiler writes binaries and copies the other files`() {
        for (id in listOf("en", "bn")) {
            assertTrue(File(out, "$id/words.bin").isFile && File(out, "$id/next.bin").isFile, id)
            assertTrue(!File(out, "$id/words.txt").exists() && !File(out, "$id/next.txt").exists(), "$id: text isn't shipped")
        }
        assertTrue(File(out, "en/corrections.txt").isFile && File(out, "bn/keys.json").isFile && File(out, "bn/autocorrect.txt").isFile)
    }

    @Test
    fun `English suggestions are identical`() {
        val fromText = WordSuggesterLoader.load(text("en"), KeyProximity.QWERTY)
        val fromBin = WordSuggesterLoader.load(compiledText("en"), KeyProximity.QWERTY, map = mapped("en"))
        val inputs = listOf("t", "th", "teh", "keyb", "dont", "i", "paris", "Iphone", "nasa", "cafe", "wether", "recieve", "x", "zzzz")
        for (typed in inputs) assertEquals(fromText.suggest(typed, null), fromBin.suggest(typed, null), typed)
        for (previous in listOf(WordSuggester.SENTENCE_START, "thank", "the", "I", "zebra")) {
            assertEquals(fromText.predict(previous), fromBin.predict(previous), previous)
            assertEquals(fromText.suggest("w", previous), fromBin.suggest("w", previous), "w after $previous")
        }
    }

    @Test
    fun `Bangla suggestions are identical`() {
        val avro = PhoneticConverter(PhoneticRulesLoader.load(File(bangla, "phonetic/avro.json").readText()))
        val fromText = PhoneticWordSuggesterLoader.load(text("bn"), KeyProximity.QWERTY, avro::convert)
        val fromBin = PhoneticWordSuggesterLoader.load(compiledText("bn"), KeyProximity.QWERTY, avro::convert, map = mapped("bn"))
        val inputs = listOf("ami", "tumi", "bhalobashi", "bhalob", "kotha", "cholochchitro", "account", "bush", "ami.", "kemon")
        for (roman in inputs) assertEquals(fromText.suggest(roman, avro.convert(roman), null), fromBin.suggest(roman, avro.convert(roman), null), roman)
        for (previous in listOf(WordSuggester.SENTENCE_START, "আমি", "এবং")) {
            assertEquals(fromText.predict(previous), fromBin.predict(previous), previous)
            assertEquals(fromText.suggest("k", "k", previous), fromBin.suggest("k", "k", previous))
        }
    }

    @Test
    fun `next words compiled for another word list are refused`() {
        val en = WordList.read(mapFile(File(out, "en/words.bin")))
        assertFailsWith<IllegalArgumentException> { NextWords.read(mapFile(File(out, "bn/next.bin")), en) }
        assertFailsWith<IllegalArgumentException> { WordList.read(ByteBuffer.wrap("not a word list".toByteArray())) }
    }

    @Test
    fun `round trip of a small list`() {
        val list = WordList.parse("the\t13\nThe\t40\niPhone\t50\ncafé\t55\ndamn\t50\th")
        val back = WordList.read(ByteBuffer.wrap(list.toBytes()))
        assertEquals((0 until list.size).map { list.word(it) to list.cost(it) }, (0 until back.size).map { back.word(it) to back.cost(it) })
        assertEquals((0 until list.size).map { list.isSuggestible(it) }, (0 until back.size).map { back.isSuggestible(it) })
    }
}
