package com.masud.keyboard.core.language

import com.masud.keyboard.core.layout.LayoutKind
import com.masud.keyboard.core.layout.LayoutLoader
import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import com.masud.keyboard.core.suggest.KeyProximity
import com.masud.keyboard.core.suggest.PhoneticWordSuggesterLoader
import com.masud.keyboard.core.suggest.WordSuggesterLoader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The bundled language pack (English) is valid and everything it points to exists (FR-11, FR-14). */
class BundledLanguagesTest {
    private val assets = File(requireNotNull(System.getProperty("bundledAssetsDir")))
    private val suggestSources = File(requireNotNull(System.getProperty("suggestSourcesDir")))

    @Test
    fun `every pack file is listed, valid and complete`() {
        val files = File(assets, "languages").listFiles { f -> f.extension == "json" }.orEmpty()
        assertEquals(BundledLanguages.all.toSet(), files.map { it.nameWithoutExtension }.toSet())
        for (file in files) {
            val pack = LanguagePackLoader.load(file.readText(), expectedId = file.nameWithoutExtension)
            val layout = LayoutLoader.load(File(assets, "layouts/${pack.layout}.json").readText(), pack.layout)
            assertEquals(LayoutKind.TEXT, layout.kind, "${pack.id}: language layouts must be text layouts")
            pack.phoneticRules?.let { PhoneticRulesLoader.load(File(assets, "phonetic/$it.json").readText()) }
            pack.suggestions?.let { id ->
                val dir = File(suggestSources, "$id")
                val read = { f: String -> File(dir, f).takeIf(File::exists)?.readText() }
                val rules = pack.phoneticRules
                if (rules != null) {
                    val converter = PhoneticConverter(PhoneticRulesLoader.load(File(assets, "phonetic/$rules.json").readText()))
                    val suggester = PhoneticWordSuggesterLoader.load(read, KeyProximity.fromLayout(layout), converter::convert)
                    assertTrue(suggester.predict(com.masud.keyboard.core.suggest.WordSuggester.SENTENCE_START).isNotEmpty(), "${pack.id}: no next words")
                } else {
                    val suggester = WordSuggesterLoader.load(read, KeyProximity.fromLayout(layout))
                    assertTrue(suggester.predict(com.masud.keyboard.core.suggest.WordSuggester.SENTENCE_START).isNotEmpty(), "${pack.id}: no next words")
                }
            }
        }
    }

    @Test
    fun `only English is built in, Bangla is a pack`() {
        assertEquals(listOf(BundledLanguages.ENGLISH), BundledLanguages.all)
        assertTrue(!File(assets, "languages/bn.json").exists() && !File(assets, "phonetic").exists())
    }

    @Test
    fun `Bangla types phonetically and shows its own name on the space bar`() {
        val bangla = File(requireNotNull(System.getProperty("banglaPackDir")))
        val bn = LanguagePackLoader.load(File(bangla, "languages/bn.json").readText())
        assertEquals(InputMethod.PHONETIC, bn.input)
        assertEquals("বাংলা", bn.nativeName)
        assertEquals("bn", bn.suggestions)
        val layout = LayoutLoader.load(File(bangla, "layouts/${bn.layout}.json").readText())
        // FR-24: Bangla digits, taka and dari are on the symbols sheet.
        val symbols = layout.sheet("symbols").rows.flatten().mapNotNull { it.value }
        assertTrue(symbols.containsAll("০১২৩৪৫৬৭৮৯".map(Char::toString) + "৳" + "।"), "missing Bangla symbols: $symbols")
    }

    @Test
    fun `invalid packs are rejected`() {
        val base = """{"schemaVersion":1,"id":"xx","name":"X","nativeName":"X","locale":"xx","layout":"en_qwerty""""
        assertTrue(runCatching { LanguagePackLoader.load("$base,\"input\":\"phonetic\"}") }.isFailure)
        assertTrue(runCatching { LanguagePackLoader.load("$base,\"phoneticRules\":\"avro\"}") }.isFailure)
        assertTrue(runCatching { LanguagePackLoader.load("$base,\"colour\":1}") }.isFailure)
        assertTrue(runCatching { LanguagePackLoader.load("$base,\"dictionary\":\"avro\"}") }.isFailure, "dictionary is no longer a field")
        assertEquals("en", LanguagePackLoader.load("$base,\"suggestions\":\"en\"}").suggestions)
        assertEquals("xx", LanguagePackLoader.load("$base}").id)
    }
}
