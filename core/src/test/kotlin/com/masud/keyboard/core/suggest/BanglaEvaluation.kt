package com.masud.keyboard.core.suggest

import com.masud.keyboard.core.input.PhoneticComposer
import com.masud.keyboard.core.phonetic.PhoneticConverter

/**
 * How a user might type a Bangla word in Roman letters, for the evaluation. Two typists:
 * [precise] spells it the Avro way (case matters, and Avro converts it back to the word exactly),
 * [casual] spells it by sound in lower case, as most people text (`bhalobashi`, `kotha`).
 */
object BanglaTypist {
    private val consonants = "কখগঘঙচছজঝঞটঠডঢণতথদধনপফবভমযরলশষসহ\u09dc\u09dd\u09dfৎ".toSet()
    private val signs = "ািীুূৃেৈোৌ".toSet()
    private const val VIRAMA = '্'

    private val precise = mapOf(
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "Ng", 'চ' to "c", 'ছ' to "ch", 'জ' to "j", 'ঝ' to "jh", 'ঞ' to "NG",
        'ট' to "T", 'ঠ' to "Th", 'ড' to "D", 'ঢ' to "Dh", 'ণ' to "N", 'ত' to "t", 'থ' to "th", 'দ' to "d", 'ধ' to "dh", 'ন' to "n",
        'প' to "p", 'ফ' to "ph", 'ব' to "b", 'ভ' to "bh", 'ম' to "m", 'য' to "z", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'ষ' to "Sh",
        'স' to "s", 'হ' to "h", '\u09dc' to "R", '\u09dd' to "Rh", '\u09df' to "y", 'ৎ' to "t``", 'ং' to "ng", 'ঃ' to ":", 'ঁ' to "^",
        'অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "I", 'উ' to "u", 'ঊ' to "U", 'ঋ' to "rri", 'এ' to "e", 'ঐ' to "OI", 'ও' to "O", 'ঔ' to "OU",
        'া' to "a", 'ি' to "i", 'ী' to "I", 'ু' to "u", 'ূ' to "U", 'ৃ' to "rri", 'ে' to "e", 'ৈ' to "OI", 'ো' to "O", 'ৌ' to "OU",
    )

    private val casual = mapOf(
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng", 'চ' to "ch", 'ছ' to "ch", 'জ' to "j", 'ঝ' to "jh", 'ঞ' to "n",
        'ট' to "t", 'ঠ' to "th", 'ড' to "d", 'ঢ' to "dh", 'ণ' to "n", 'ত' to "t", 'থ' to "th", 'দ' to "d", 'ধ' to "dh", 'ন' to "n",
        'প' to "p", 'ফ' to "f", 'ব' to "b", 'ভ' to "bh", 'ম' to "m", 'য' to "j", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'ষ' to "sh",
        'স' to "s", 'হ' to "h", '\u09dc' to "r", '\u09dd' to "r", '\u09df' to "y", 'ৎ' to "t", 'ং' to "ng", 'ঃ' to "h", 'ঁ' to "",
        'অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u", 'ঊ' to "u", 'ঋ' to "ri", 'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou",
        'া' to "a", 'ি' to "i", 'ী' to "i", 'ু' to "u", 'ূ' to "u", 'ৃ' to "ri", 'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou",
    )

    /** The Avro spelling of [word], or null if Avro wouldn't convert it back exactly. */
    fun precise(word: String, avro: PhoneticConverter): String? {
        val roman = spell(word, precise, ya = "y", ba = "w", inherent = "o", kssa = "kkh", gya = "gg") ?: return null
        return roman.takeIf { avro.convert(it) == word }
    }

    fun casual(word: String): String? = spell(word, casual, ya = "y", ba = "", inherent = "o", kssa = "kkh", gya = "gg")

    private fun spell(word: String, letters: Map<Char, String>, ya: String, ba: String, inherent: String, kssa: String, gya: String): String? {
        val out = StringBuilder()
        var i = 0
        while (i < word.length) {
            val c = word[i]
            when {
                word.startsWith("ক্ষ", i) -> { out.append(kssa); i += 3; afterConsonant(word, i, out, inherent); continue }
                word.startsWith("জ্ঞ", i) -> { out.append(gya); i += 3; afterConsonant(word, i, out, inherent); continue }
                c == VIRAMA && i + 1 < word.length && word[i + 1] == 'য' -> { out.append(ya); i += 2; afterConsonant(word, i, out, inherent); continue }
                c == VIRAMA && i + 1 < word.length && word[i + 1] == 'ব' -> { out.append(ba); i += 2; afterConsonant(word, i, out, inherent); continue }
                c == VIRAMA -> { i++; continue }
            }
            out.append(letters[c] ?: return null)
            i++
            if (c in consonants && c != 'ৎ') afterConsonant(word, i, out, inherent)
        }
        return out.toString()
    }

    /** The inherent vowel, said between two consonants, is typed (`kotha`); not at the end. */
    private fun afterConsonant(word: String, next: Int, out: StringBuilder, inherent: String) {
        if (next < word.length && word[next] in consonants) out.append(inherent)
    }
}

/** Compares Bangla suggestion engines on held-out sentences typed by [BanglaTypist]. */
class BanglaEvaluation(
    private val avro: PhoneticConverter,
    private val engine: (roman: String, classic: String, previous: String?) -> List<String>,
    private val predict: ((String?) -> List<String>)?,
    private val typist: (String) -> String?,
) {
    private val token = Regex("[\\u0981-\\u09e3]+")
    val committed = SuggestionEvaluationTest.Rate()
    val inStrip = SuggestionEvaluationTest.Rate()
    val predicted = SuggestionEvaluationTest.Rate()
    var keystrokesNeeded = 0
    var keystrokesUsed = 0
    var skipped = 0
    val failures = ArrayList<String>()
    private val times = ArrayList<Long>()
    val keystrokeSavings: Double get() = 1 - keystrokesUsed.toDouble() / keystrokesNeeded

    fun run(sentences: List<String>): BanglaEvaluation {
        for (sentence in sentences) {
            var previous: String? = WordSuggester.SENTENCE_START
            for (word in token.findAll(PhoneticKeys.normalise(sentence)).map { it.value }) {
                val roman = typist(word)
                if (roman == null) {
                    skipped++
                    previous = null
                    continue
                }
                typeWord(word, roman, previous)
                previous = word
            }
        }
        return this
    }

    /** The strip after typing [roman], as the keyboard shows it: two words and the Roman letters. */
    private fun strip(roman: String, previous: String?): Pair<String, List<String>> {
        val composer = PhoneticComposer(avro)
        roman.forEach { composer.type(it.toString()) }
        val start = System.nanoTime()
        val words = engine(roman, composer.converted, previous)
        times += System.nanoTime() - start
        composer.offerCandidates(roman, words)
        return composer.text to composer.stripChoices()
    }

    private fun typeWord(word: String, roman: String, previous: String?) {
        val needed = roman.length + 1
        keystrokesNeeded += needed
        var used = -1
        predict?.let { p ->
            val next = p(previous)
            predicted.add(word in next)
            if (word in next) used = 1
        }
        for (k in 1..roman.length) {
            val (commit, shown) = strip(roman.substring(0, k), previous)
            if (k == roman.length) {
                if (commit != word && failures.size < 60) failures += "$roman → $commit (wanted $word) ${shown}"
                committed.add(commit == word)
                inStrip.add(word in shown)
                if (used < 0) used = if (commit == word) needed else if (word in shown) k + 1 else needed
            } else if (used < 0 && word in shown) {
                used = k + 1
            }
        }
        keystrokesUsed += used
    }

    fun row(): String {
        val sorted = times.sorted()
        fun ms(q: Double) = "%.2f".format(sorted[((sorted.size - 1) * q).toInt()] / 1e6)
        return "| $committed | $inStrip | ${if (predict == null) "—" else predicted.toString()} | ${"%.1f%%".format(keystrokeSavings * 100)} | ${ms(0.5)} / ${ms(0.95)} ms |"
    }
}
