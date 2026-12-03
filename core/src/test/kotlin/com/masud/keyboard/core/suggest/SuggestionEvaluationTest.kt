package com.masud.keyboard.core.suggest

import com.masud.keyboard.core.dictionary.DictionaryIndexLoader
import com.masud.keyboard.core.dictionary.PhoneticSuggester
import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import com.masud.keyboard.core.suggest.WordSuggester.Companion.SENTENCE_START
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Phase 4 validation: types held-out sentences the way a user would and measures the
 * suggestions (docs/suggestions.md). `./gradlew :core:evaluateSuggestions` runs the full sample
 * and writes the report; the ordinary test run checks a smaller sample against minimum scores.
 */
class SuggestionEvaluationTest {
    private val assets = File(requireNotNull(System.getProperty("bundledAssetsDir")))
    private val suggestSources = File(requireNotNull(System.getProperty("suggestSourcesDir")))
    private val bangla = File(requireNotNull(System.getProperty("banglaPackDir")))
    private val sentenceLimit = System.getProperty("evaluationSentences")?.toInt() ?: 200

    @Test
    fun english() {
        val dir = File(suggestSources, "en")
        val suggester = WordSuggesterLoader.load({ File(dir, it).takeIf(File::exists)?.readText() }, KeyProximity.QWERTY)
        val sentences = javaClass.getResource("/eval/en_heldout.txt")!!.readText().lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .take(sentenceLimit)
        val r = Evaluation(suggester).run(sentences)
        val report = r.report("English", sentences.size)
        println(report)
        System.getProperty("evaluationReport")?.let { File(it).apply { parentFile.mkdirs() }.writeText(report) }
        // Floors well below the measured values, to catch a broken dictionary or engine.
        assertTrue(r.keystrokeSavings > 0.25, "keystroke savings ${r.keystrokeSavings}")
        assertTrue(r.typoFixed.rate > 0.6, "typos fixed ${r.typoFixed.rate}")
        assertTrue(r.cleanChanged.rate < 0.03, "correct words changed ${r.cleanChanged.rate}")
    }

    @Test
    fun bangla() {
        val avro = PhoneticConverter(PhoneticRulesLoader.load(File(bangla, "phonetic/avro.json").readText()))
        val dir = File(bangla, "suggest/bn")
        val engine = PhoneticWordSuggesterLoader.load({ File(dir, it).takeIf(File::exists)?.readText() }, KeyProximity.QWERTY, avro::convert)
        val port = File(requireNotNull(System.getProperty("avroPortDir")))
        val avroDir = File(port, "dictionary/avro")
        val index = DictionaryIndexLoader.load(File(avroDir, "index.json").readText())
        val old = PhoneticSuggester(
            index, avro, PhoneticConverter(PhoneticRulesLoader.load(File(port, "phonetic/${index.searchRules}.json").readText())),
        ) { name -> File(avroDir, "$name.txt").takeIf(File::exists)?.readText() }
        val sentences = javaClass.getResource("/eval/bn_heldout.txt")!!.readText().lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .take(sentenceLimit / 2)
        val typists = listOf<Pair<String, (String) -> String?>>("Avro spelling" to { w -> BanglaTypist.precise(w, avro) }, "Casual spelling" to BanglaTypist::casual)
        val rows = StringBuilder()
        val results = HashMap<String, BanglaEvaluation>()
        for ((name, typist) in typists) {
            val new = BanglaEvaluation(avro, engine::suggest, engine::predict, typist).run(sentences)
            val previous = BanglaEvaluation(avro, { roman, _, _ -> old.suggest(roman).words }, null, typist).run(sentences)
            results[name] = new
            System.getProperty("evaluationReport")?.let { report ->
                File(File(report).parentFile, "bangla-misses-${name.substringBefore(' ').lowercase()}.txt").writeText(new.failures.joinToString("\n"))
            }
            rows.append("| $name | New ${new.row()}\n| $name | Avro port ${previous.row()}\n")
            println("$name: ${new.keystrokesNeeded} keystrokes, ${new.skipped} words skipped")
        }
        val report = """
            |## Bangla
            |
            |${sentences.size} held-out sentences. "Avro port" is the FR-23 suggester that copies Avro.
            |
            || Typist | Engine | Space commits the word | Word in the strip | Next word in the top 3 | Keystroke savings | Lookup median / p95 |
            ||---|---|---|---|---|---|---|
            |""".trimMargin() + rows
        println(report)
        System.getProperty("evaluationReport")?.let { File(it).appendText("\n" + report) }
        assertTrue(results.getValue("Avro spelling").committed.rate > 0.85, "Avro spelling commits ${results.getValue("Avro spelling").committed}")
        assertTrue(results.getValue("Casual spelling").committed.rate > 0.5, "casual spelling commits ${results.getValue("Casual spelling").committed}")
    }

    class Rate {
        var hits = 0
        var total = 0
        fun add(hit: Boolean) {
            total++
            if (hit) hits++
        }
        val rate: Double get() = if (total == 0) 0.0 else hits.toDouble() / total
        override fun toString() = "%.1f%% (%d of %d)".format(rate * 100, hits, total)
    }

    class Evaluation(private val suggester: WordSuggester) {
        private val token = Regex("[A-Za-zÀ-ÖØ-öø-ÿ]+(?:'[A-Za-z]+)*")
        val predicted = Rate()
        val afterLetters = List(3) { Rate() }
        val typoFixed = Rate()
        val typoChanged = Rate()
        val cleanChanged = Rate()
        var keystrokesNeeded = 0
        var keystrokesUsed = 0
        private val times = ArrayList<Long>()
        val keystrokeSavings: Double get() = 1 - keystrokesUsed.toDouble() / keystrokesNeeded
        private val random = Random(42)

        fun run(sentences: List<String>): Evaluation {
            for (sentence in sentences) {
                var previous = SENTENCE_START
                for (word in token.findAll(sentence.replace('’', '\'')).map { it.value }) {
                    typeWord(word, previous)
                    previous = word
                }
            }
            return this
        }

        private fun suggest(typed: String, previous: String) = timed { suggester.suggest(typed, previous) }

        private fun <T> timed(block: () -> T): T {
            val start = System.nanoTime()
            return block().also { times += System.nanoTime() - start }
        }

        /** Types [word] letter by letter, tapping it in the strip as soon as it appears. */
        private fun typeWord(word: String, previous: String) {
            val needed = word.length + 1 // The letters and a space.
            keystrokesNeeded += needed
            val predictions = timed { suggester.predict(previous) }
            predicted.add(word in predictions)
            var used = if (word in predictions) 1 else -1
            for (k in 1 until word.length) {
                val shown = suggest(word.substring(0, k), previous).words
                if (k <= 3) afterLetters[k - 1].add(word in shown)
                if (used < 0 && word in shown) used = k + 1
            }
            if (used < 0) used = needed
            keystrokesUsed += used
            // Typed in full and correctly: Space must not change it.
            if (suggester.isKnown(word)) cleanChanged.add(suggest(word, previous).commit != word)
            // The same word with one slip: Space should repair it.
            if (word.length >= 4 && suggester.isKnown(word) && word.all { it.isLowerCase() }) {
                val typo = typo(word)
                if (!suggester.isKnown(typo)) {
                    val commit = suggest(typo, previous).commit
                    typoFixed.add(commit == word)
                    typoChanged.add(commit != typo && commit != word)
                }
            }
        }

        private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

        private fun neighbour(c: Char): Char {
            val options = ('a'..'z').filter { KeyProximity.QWERTY.areNeighbours(c, it) }
            return if (options.isEmpty()) c else options[random.nextInt(options.size)]
        }

        /** One common slip: a neighbouring key, a missed letter, an extra letter, or a swap. */
        private fun typo(word: String): String {
            val i = random.nextInt(1, word.length) // Most people get the first letter right.
            return when (random.nextInt(4)) {
                0 -> word.substring(0, i) + neighbour(word[i]) + word.substring(i + 1)
                1 -> word.removeRange(i, i + 1)
                2 -> word.substring(0, i) + neighbour(word[i]) + word.substring(i)
                else -> if (i < word.length - 1) word.substring(0, i) + word[i + 1] + word[i] + word.substring(i + 2) else word.dropLast(1)
            }
        }

        fun report(language: String, sentences: Int): String {
            val sorted = times.sorted()
            fun ms(q: Double) = "%.2f ms".format(sorted[((sorted.size - 1) * q).toInt()] / 1e6)
            return """
                |## $language
                |
                |$sentences held-out sentences, $keystrokesNeeded keystrokes to type them in full.
                |
                || Measure | Result |
                ||---|---|
                || Next word in the top 3 before typing | $predicted |
                || Word in the top 3 after 1 letter | ${afterLetters[0]} |
                || Word in the top 3 after 2 letters | ${afterLetters[1]} |
                || Word in the top 3 after 3 letters | ${afterLetters[2]} |
                || Keystroke savings (tapping the word once it shows) | ${"%.1f%%".format(keystrokeSavings * 100)} |
                || One-slip typos repaired by Space | $typoFixed |
                || One-slip typos changed to a wrong word | $typoChanged |
                || Correctly typed words changed by Space | $cleanChanged |
                || Time per lookup on this computer, median / p95 | ${ms(0.5)} / ${ms(0.95)} |
                |""".trimMargin()
        }
    }
}
