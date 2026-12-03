package com.masud.keyboard.core.suggest

import java.nio.ByteBuffer

/**
 * Word suggestions for a phonetically typed language (FR-23, FR-30, FR-32), such as Bangla.
 *
 * Words are found by their [PhoneticKeys] key, so loose spellings find them
 * (`bhalobashi`, `valobasi` → ভালোবাসি), with completions (`bhalob` → ভালোবাসা) and small typos.
 * They are ranked by how common they are after the previous word.
 *
 * Space commits the best close whole word, where the classic conversion of the Roman letters has
 * an advantage when it is a real word (`bhalobashi` → ভালোবাসি, `tuli` → তুলি), and otherwise the
 * classic conversion, so names and new words come out as typed. Backspace straight after Space
 * puts the classic conversion back, and teaches it: a learned conversion always wins.
 */
class PhoneticWordSuggester(
    private val words: WordList,
    private val nextWords: NextWords?,
    private val keys: PhoneticKeys,
    /** Typed English spellings and the word they mean (`account` → অ্যাকাউন্ট), checked first. */
    private val autocorrect: Map<String, String>,
    private val proximity: KeyProximity,
    private val tuning: Tuning = Tuning(),
    /** Where the script's block starts; words are stored a byte per letter above it. */
    private val base: Int = PhoneticWordSuggesterLoader.BANGLA_BASE,
    /** The language's phonetic conversion, for punctuation typed around a word. */
    private val convert: (String) -> String = { it },
) {
    data class Tuning(
        val errorCost: Float = 20f,
        val searchLimit: Int = 24,
        /**
         * Space may commit a word other than the classic conversion only within this error: soft
         * letters (a typed `o`, a dropped `h`), not a different letter.
         */
        val replaceMaxError: Float = 0.45f,
        /**
         * The classic conversion's advantage when it is a known word. Corpora contain common
         * misspellings (জিবনে for জীবনে), so a far more common word with the same key still wins.
         */
        val classicBonus: Float = 12f,
        /** A typed final vowel the word doesn't end with (`charao` is ছাড়াও, not ছাড়া). */
        val finalVowelCost: Float = 8f,
        /** The same for a final `o`, which is often the spoken inherent vowel (`chitro` চিত্র). */
        val finalOCost: Float = 4f,
    )

    private val weights = WordSearch.Weights(
        errorCost = tuning.errorCost,
        extraCosts = keys.extraCosts,
        missingCosts = keys.missingCosts,
    )
    private val search = WordSearch(words, proximity, weights)

    private class User(val words: WordList, val search: WordSearch)

    @Volatile
    private var user: User? = null

    /** [learned]'s words for [language], as a list for [setUserWords]. */
    fun userWordList(learned: LearnedWords, language: String): WordList? = learned.asKeyedWordList(language, keys, base)

    /** The user's learned words ([userWordList]); null for none. */
    fun setUserWords(list: WordList?) {
        user = list?.let { User(it, WordSearch(it, proximity, weights)) }
    }

    /** Candidates for [roman], best first; the first is what Space commits. [classic] is its conversion. */
    fun suggest(roman: String, classic: String, previous: String?): List<String> {
        if (roman.isEmpty()) return emptyList()
        // Punctuation typed with the word (`ami,` or `"ami.`) is converted on its own and put
        // back around every candidate: `.` stays the danda after ভালোবাসি.
        // Avro spells with ` and ^ inside words (t`` is ৎ, cha^d is চাঁদ), so they stay with the word.
        val start = roman.indexOfFirst { it.isWordPart() }
        if (start < 0) return listOf(classic)
        val end = roman.indexOfLast { it.isWordPart() } + 1
        if (start > 0 || end < roman.length) {
            val before = convert(roman.substring(0, start))
            val after = convert(roman.substring(end))
            val word = roman.substring(start, end)
            return suggestWord(word, convert(word), previous).map { before + it + after }
        }
        return suggestWord(roman, classic, previous)
    }

    private fun suggestWord(roman: String, classic: String, previous: String?): List<String> {
        val key = keys.ofTyped(roman)
        val context = contextIndex(previous)
        val scored = LinkedHashMap<String, Scored>()
        fun offer(word: String, error: Float, score: Float, isCompletion: Boolean) {
            val old = scored[word]
            if (old == null || score < old.score) scored[word] = Scored(word, error, score, isCompletion)
        }
        if (key.isNotEmpty()) {
            for (m in search.search(key, WordSuggester.maxError(key.length), tuning.searchLimit)) {
                val cost = nextWords?.cost(context, m.index) ?: words.cost(m.index).toFloat()
                val finalVowel = when {
                    m.isCompletion || !endsWithOtherVowel(key, words.key(m.index)) -> 0f
                    key.last() == 'o' -> tuning.finalOCost
                    else -> tuning.finalVowelCost
                }
                offer(words.word(m.index), m.error, m.score - words.cost(m.index) + cost + finalVowel, m.isCompletion)
            }
            user?.let { u ->
                for (m in u.search.search(key, WordSuggester.maxError(key.length), tuning.searchLimit / 3)) {
                    offer(u.words.word(m.index), m.error, m.score + UNSEEN_PAIR_COST, m.isCompletion)
                }
            }
        }
        // The classic conversion, as a word, when it is one.
        val classicIndex = find(classic)
        val classicKnown = classicIndex != null || user?.let { u -> findIn(u.words, classic) } != null
        if (classicIndex != null) {
            val cost = nextWords?.cost(context, classicIndex) ?: words.cost(classicIndex).toFloat()
            scored[classic] = Scored(classic, 0f, minOf(scored[classic]?.score ?: Float.MAX_VALUE, cost), false)
        }
        val ranked = scored.values.sortedBy { it.score }
        // Avro's list is for words typed in English spelling, in lower case; capitals mean
        // precise Avro typing (tOIri), which the list must not change.
        val fix = if (roman.none { it.isUpperCase() }) autocorrect[roman.lowercase()] else null
        // The user chose the exact conversion over a suggestion before (Backspace after Space).
        val classicLearned = user?.let { findIn(it.words, classic) } != null
        // What Space commits: an English word from the list; else the best close whole word,
        // where the classic conversion, if it is a known word, has an advantage; else the
        // classic conversion as typed (names, new words). Completions only go in the strip.
        val commit = fix ?: classic.takeIf { classicLearned } ?: ranked
            .filter { !it.isCompletion && (it.word == classic || it.error <= tuning.replaceMaxError) }
            .minByOrNull { if (it.word == classic && classicKnown) it.score - tuning.classicBonus else it.score }
            ?.word ?: classic
        val out = LinkedHashSet<String>()
        out += commit
        ranked.forEach { out += it.word }
        out += classic
        return out.toList()
    }

    /** Up to [limit] likely words after [previous], or at the start of a sentence ([WordSuggester.SENTENCE_START]). */
    fun predict(previous: String?, limit: Int = 3): List<String> {
        val context = contextIndex(previous) ?: return emptyList()
        return nextWords?.followers(context)?.take(limit)?.map { words.word(it) }.orEmpty()
    }

    /** True if [word] is in the dictionary or was learned. */
    fun isKnown(word: String): Boolean = find(word) != null || user?.let { findIn(it.words, word) } != null

    private fun find(word: String): Int? = findIn(words, word)

    private fun findIn(list: WordList, word: String): Int? {
        val normal = PhoneticKeys.normalise(word)
        val key = keys.ofWord(normal) ?: return null
        return list.find(key).firstOrNull { list.word(it) == normal }
    }

    private class Scored(val word: String, val error: Float, val score: Float, val isCompletion: Boolean)

    private fun Char.isWordPart() = isLetter() || this == '`' || this == '^'

    private fun endsWithOtherVowel(typed: String, key: String): Boolean {
        val last = typed.lastOrNull() ?: return false
        return last in "aeiou" && !key.endsWith(last)
    }

    private fun contextIndex(previous: String?): Int? = when (previous) {
        null -> null
        WordSuggester.SENTENCE_START -> NextWords.SENTENCE_START
        else -> find(previous)
    }

    companion object {
        private const val UNSEEN_PAIR_COST = 4f
    }
}

/** Loads a phonetic language's suggestion data, `suggest/<id>/` (docs/suggestions.md). */
object PhoneticWordSuggesterLoader {
    const val KEYS = "keys.json"
    const val AUTOCORRECT = "autocorrect.txt"

    /** The Bangla block: every Bangla word is stored a byte per letter above it. */
    const val BANGLA_BASE = 0x0980

    /**
     * [read] gives a file's text by name, or null if it is missing; [WordSuggesterLoader.WORDS]
     * and [KEYS] are required. [convert] turns an autocorrect entry's Roman spelling into the
     * word, with the language's own phonetic rules.
     */
    fun load(
        read: (String) -> String?,
        proximity: KeyProximity,
        convert: (String) -> String,
        base: Int = BANGLA_BASE,
        tuning: PhoneticWordSuggester.Tuning = PhoneticWordSuggester.Tuning(),
        map: (String) -> ByteBuffer? = { null },
    ): PhoneticWordSuggester {
        val keys = PhoneticKeys.load(requireNotNull(read(KEYS)) { "$KEYS is missing" })
        val (words, next) = WordSuggesterLoader.loadWords(read, map, { WordList.parseKeyed(it, base) }) { text, w -> parseNext(text, w, keys) }
        val autocorrect = read(AUTOCORRECT)?.let(WordSuggesterLoader::parseCorrections)?.mapValues { convert(it.value) }.orEmpty()
        return PhoneticWordSuggester(words, next, keys, autocorrect, proximity, tuning, base, convert)
    }

    /** Next words for a keyed list: each word is found by its key. */
    fun parseNext(text: String, words: WordList, keys: PhoneticKeys): NextWords = NextWords.parse(text, words) { w ->
        val normal = PhoneticKeys.normalise(w)
        keys.ofWord(normal)?.let { k -> words.find(k).firstOrNull { words.word(it) == normal } }
    }
}
