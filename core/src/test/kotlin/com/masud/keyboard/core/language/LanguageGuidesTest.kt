package com.masud.keyboard.core.language

import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import com.masud.keyboard.core.suggest.KeyProximity
import com.masud.keyboard.core.suggest.PhoneticWordSuggester
import com.masud.keyboard.core.suggest.PhoneticWordSuggesterLoader
import com.masud.keyboard.core.suggest.WordSuggester
import java.io.File
import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The typing guides on the website (`website/languages/<id>.md`) show what the keyboard really
 * types. Two kinds of table are checked:
 * - `| You type | You get |`: what the keyboard commits, suggestions included;
 * - `| Keys | Letter |` (the pair may repeat across the row): the plain conversion of each key
 *   sequence in backticks.
 */
class LanguageGuidesTest {
    private val assets = File(requireNotNull(System.getProperty("bundledAssetsDir")))
    private val packs = File(requireNotNull(System.getProperty("packSourcesDir")))
    private val suggest = File(requireNotNull(System.getProperty("suggestSourcesDir")))
    private val guides = File(requireNotNull(System.getProperty("websiteDir")), "languages")

    private val code = Regex("(`{1,3}) ?(.+?) ?\\1(?!`)")

    @Test
    fun `every language has a guide`() {
        val ids = (BundledLanguages.all + packs.listFiles { f -> f.isDirectory }.orEmpty().map { it.name }).toSet()
        val missing = ids.filterNot { File(guides, "$it.md").isFile }
        assertTrue(missing.isEmpty(), "no guide for $missing")
    }

    @Test
    fun `the examples in the guides are what the keyboard types`() {
        val problems = ArrayList<String>()
        var checked = 0
        for (file in guides.listFiles { f -> f.extension == "md" }.orEmpty().sortedBy { it.name }) {
            val id = file.nameWithoutExtension
            val languageFile = File(assets, "languages/$id.json").takeIf(File::exists) ?: File(packs, "$id/languages/$id.json")
            val pack = LanguagePackLoader.load(languageFile.readText(), id)
            val rules = pack.phoneticRules ?: continue
            val rulesFile = File(assets, "phonetic/$rules.json").takeIf(File::exists) ?: File(packs, "$id/phonetic/$rules.json")
            val converter = PhoneticConverter(PhoneticRulesLoader.load(rulesFile.readText()))
            val suggester = pack.suggestions?.let { s ->
                // A pack's own data (Bangla), or the app's.
                val dir = File(packs, "$id/suggest/$s").takeIf(File::isDirectory) ?: File(suggest, s)
                PhoneticWordSuggesterLoader.load({ File(dir, it).takeIf(File::exists)?.readText() }, KeyProximity.QWERTY, converter::convert)
            }
            for (table in tables(file.readLines())) {
                val header = table.first()
                val commit = header == listOf("You type", "You get")
                val classic = header.isNotEmpty() && header.size % 2 == 0 && header.chunked(2).all { it == listOf("Keys", "Letter") }
                if (!commit && !classic) continue
                for (row in table.drop(2)) {
                    for ((keysCell, letterCell) in row.chunked(2).filter { it.size == 2 }) {
                        val expected = letterCell.trim()
                        if (expected.isEmpty()) continue
                        for (m in code.findAll(keysCell)) {
                            val typed = m.groupValues[2]
                            val actual = if (commit) typeSentence(typed, converter, suggester) else converter.convert(typed)
                            checked++
                            if (nfc(actual) != nfc(expected)) problems += "$id: `$typed` gives $actual, the guide says $expected"
                        }
                    }
                }
            }
        }
        if (problems.isNotEmpty()) fail("${problems.size} of $checked examples differ:\n" + problems.joinToString("\n"))
        assertTrue(checked > 100, "only $checked examples checked")
    }

    /** What the keyboard commits for [typed], a word at a time as Space would. */
    private fun typeSentence(typed: String, converter: PhoneticConverter, suggester: PhoneticWordSuggester?): String {
        if (suggester == null) return converter.convert(typed)
        var previous: String? = WordSuggester.SENTENCE_START
        return typed.split(' ').joinToString(" ") { word ->
            suggester.suggest(word, converter.convert(word), previous).first().also { previous = it }
        }
    }

    /** Markdown tables: each a list of rows of cells (the separator row included). */
    private fun tables(lines: List<String>): List<List<List<String>>> {
        val out = ArrayList<List<List<String>>>()
        var current = ArrayList<List<String>>()
        for (line in lines + "") {
            if (line.trimStart().startsWith("|")) {
                current += line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
            } else if (current.isNotEmpty()) {
                out += current
                current = ArrayList()
            }
        }
        return out
    }

    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)
}
