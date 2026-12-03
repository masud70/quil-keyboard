package com.masud.keyboard.core.suggest

import java.nio.ByteBuffer

/**
 * Word suggestions for a directly typed language (FR-30 to FR-32): completions and corrections
 * of the word being typed, the word Space should put in its place (FR-31), and predictions of
 * the next word. Everything runs on the device from the bundled data (FR-34).
 */
class WordSuggester(
    private val words: WordList,
    private val nextWords: NextWords?,
    /** Common misspellings and their fixes, applied even when [WordSearch] would not (`dont` → don't). */
    private val corrections: Map<String, String>,
    private val proximity: KeyProximity,
    private val tuning: Tuning = Tuning(),
) {
    data class Tuning(
        val weights: WordSearch.Weights = WordSearch.Weights(),
        /** Candidates looked up before the context reorders them. */
        val searchLimit: Int = 24,
        /**
         * A correction replaces an unknown word on Space only if it scores at most this, and
         * beats the next correction by [autocorrectMargin]. Chosen on held-out text: a smaller
         * margin fixes more typos but also changes more of them to the wrong word.
         */
        val autocorrectMaxScore: Float = 85f,
        val autocorrectMargin: Float = 4f,
    )

    private val search = WordSearch(words, proximity, tuning.weights)

    private class User(val words: WordList, val search: WordSearch)

    @Volatile
    private var user: User? = null

    /** The user's learned words (FR-33), searched with the dictionary; null for none. */
    fun setUserWords(list: WordList?) {
        user = list?.let { User(it, WordSearch(it, proximity, tuning.weights)) }
    }

    /**
     * What the strip shows for a typed word: [words], at most three, and what Space commits,
     * [commit]. [autocorrected] is true when [commit] is not the word as typed; then [words] start
     * with it and end with the word as typed, so the original is one tap away.
     */
    data class Suggestions(val words: List<String>, val commit: String, val autocorrected: Boolean) {
        /** Where [commit] is in [words], to highlight it; -1 if it isn't shown. */
        val commitIndex: Int get() = words.indexOf(commit)
    }

    /** True if [word] is in the dictionary, including words never offered, or was learned. */
    fun isKnown(word: String): Boolean = isKnownKey(word.lowercase())

    private fun isKnownKey(key: String) = !words.find(key).isEmpty() || user?.words?.find(key)?.isEmpty() == false

    /**
     * Suggestions for the word being typed. [previous] is the word before it, or
     * [SENTENCE_START], or null when there is none to go by.
     */
    fun suggest(typed: String, previous: String?): Suggestions {
        if (typed.isEmpty()) return Suggestions(emptyList(), typed, false)
        val key = typed.lowercase()
        val context = contextIndex(previous)
        val scored = LinkedHashMap<String, Scored>()
        fun offer(s: Scored) {
            val old = scored[s.word]
            if (old == null || s.score < old.score) scored[s.word] = s
        }
        for (m in search.search(key, maxError(key.length), tuning.searchLimit)) {
            offer(Scored(words.word(m.index), m.isCompletion, m.error, rescore(m, context)))
        }
        user?.let { u ->
            // Learned words have no context, so they cost what an unseen pair would.
            for (m in u.search.search(key, maxError(key.length), tuning.searchLimit / 3)) {
                offer(Scored(u.words.word(m.index), m.isCompletion, m.error, m.score + UNSEEN_PAIR_COST))
            }
        }
        // Words that often come next, that the typed letters begin.
        if (nextWords != null && context != null) {
            for (f in nextWords.followers(context)) {
                if (words.isSuggestible(f) && words.key(f).startsWith(key)) {
                    val isCompletion = words.keyLength(f) > key.length
                    val score = nextWords.cost(context, f) + if (isCompletion) tuning.weights.completion else 0f
                    offer(Scored(words.word(f), isCompletion, 0f, score))
                }
            }
        }
        val ranked = scored.values.sortedBy { it.score }
        val autocorrection = autocorrection(typed, key, ranked)
        val commit = autocorrection ?: typed
        val candidates = ranked.asSequence().map { cased(it.word, typed) }.distinct()
        val list = if (autocorrection != null) {
            // The fix, the next best, and the word as typed, to undo the fix with one tap.
            (listOf(autocorrection) + candidates.filter { it != autocorrection && it != typed }.take(1) + typed).distinct()
        } else {
            // Space keeps the typed letters anyway, so all three places go to words.
            candidates.take(3).toList()
        }
        return Suggestions(list, commit, autocorrection != null)
    }

    /** Up to [limit] likely next words after [previous] (a word, or [SENTENCE_START]). */
    fun predict(previous: String?, limit: Int = 3): List<String> {
        val context = contextIndex(previous) ?: return emptyList()
        val model = nextWords ?: return emptyList()
        return model.followers(context).asSequence()
            .filter { words.isSuggestible(it) }
            .map { words.word(it) }
            .map { if (previous == SENTENCE_START) it.replaceFirstChar { c -> c.uppercaseChar() } else it }
            .distinct().take(limit).toList()
    }

    private class Scored(val word: String, val isCompletion: Boolean, val error: Float, val score: Float)

    /** Replaces the word's own cost in [m]'s score with its cost after the previous word. */
    private fun rescore(m: WordSearch.Match, context: Int?): Float {
        val model = nextWords ?: return m.score
        return m.score - words.cost(m.index) + model.cost(context, m.index)
    }

    /** What Space should commit instead of [typed], or null to keep it. */
    private fun autocorrection(typed: String, key: String, ranked: List<Scored>): String? {
        if (typed.any { it.isDigit() }) return null
        // A learned word is the user's own spelling: leave it as typed.
        if (user?.words?.find(key)?.isEmpty() == false) return null
        val known = words.find(key)
        corrections[key]?.let { fix ->
            // A known word is only fixed when the fix just adds an apostrophe or capitals (ill → I'll).
            if (known.isEmpty() || fix.filter { it != '\'' }.equals(key, ignoreCase = true)) return cased(fix, typed)
        }
        if (!known.isEmpty()) {
            // Known: keep it, but in its own spelling if typed in lower case (i → I, paris → Paris).
            if (typed != key || known.any { words.word(it) == typed }) return null
            val spelling = known.filter { words.isSuggestible(it) }.minByOrNull { words.cost(it) } ?: return null
            return words.word(spelling).takeIf { it != typed }
        }
        if (typed.length < 2) return null
        // Whole words only; an error of 0 here means only an apostrophe or accent differs (cant → can't).
        val whole = ranked.filter { !it.isCompletion }
        val best = whole.firstOrNull() ?: return null
        // If a longer word fits better, the word is probably unfinished: leave it (keyb ↛ key).
        if (ranked.first() !== best || best.score > tuning.autocorrectMaxScore) return null
        val second = whole.getOrNull(1)
        if (second != null && second.score - best.score < tuning.autocorrectMargin) return null
        return cased(best.word, typed)
    }

    private fun contextIndex(previous: String?): Int? = when (previous) {
        null -> null
        SENTENCE_START -> NextWords.SENTENCE_START
        else -> NextWords.lookup(words, previous)
    }

    companion object {
        /** Pass as the previous word at the start of a sentence. */
        const val SENTENCE_START = "\u0000"

        /** -10 log10(1 - λ): what [NextWords] adds to a word never seen after the previous one. */
        private const val UNSEEN_PAIR_COST = 4f

        /** How far a correction may be from what was typed, in edits. */
        fun maxError(length: Int): Float = when {
            length <= 1 -> 0f
            length <= 3 -> 1f
            length <= 6 -> 1.5f
            else -> 2f
        }

        /** [word] with the typed word's capitals: `Teh` → The, `TEH` → THE. */
        fun cased(word: String, typed: String): String = when {
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase()
            typed.first().isUpperCase() -> word.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }
    }
}

/** Loads a language's suggestion data, `suggest/<id>/` (docs/suggestions.md). */
object WordSuggesterLoader {
    const val WORDS = "words.txt"
    const val NEXT = "next.txt"
    const val CORRECTIONS = "corrections.txt"
    /** The compiled forms of [WORDS] and [NEXT], which the keyboard maps instead of parsing. */
    const val WORDS_BIN = "words.bin"
    const val NEXT_BIN = "next.bin"

    /**
     * [read] gives a file's text by name, or null if the file is missing; [map] gives a compiled
     * file. The words are required, compiled ([WORDS_BIN]) or as text ([WORDS]).
     */
    fun load(
        read: (String) -> String?,
        proximity: KeyProximity,
        tuning: WordSuggester.Tuning = WordSuggester.Tuning(),
        map: (String) -> ByteBuffer? = { null },
    ): WordSuggester {
        val (words, next) = loadWords(read, map, parseWords = WordList::parse) { text, w -> NextWords.parse(text, w) }
        val corrections = read(CORRECTIONS)?.let(::parseCorrections).orEmpty()
        return WordSuggester(words, next, corrections, proximity, tuning)
    }

    /** Words and next words: the compiled files when there are both, else the text. */
    internal fun loadWords(
        read: (String) -> String?,
        map: (String) -> ByteBuffer?,
        parseWords: (String) -> WordList,
        parseNext: (String, WordList) -> NextWords,
    ): Pair<WordList, NextWords?> {
        map(WORDS_BIN)?.let { bin ->
            val words = WordList.read(bin)
            val next = map(NEXT_BIN)?.let { NextWords.read(it, words) } ?: read(NEXT)?.let { parseNext(it, words) }
            return words to next
        }
        val words = parseWords(requireNotNull(read(WORDS)) { "$WORDS is missing" })
        return words to read(NEXT)?.let { parseNext(it, words) }
    }

    fun parseCorrections(text: String): Map<String, String> = text.lineSequence()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .associate { line ->
            val parts = line.split('\t')
            require(parts.size == 2) { "expected misspelling<TAB>fix: '$line'" }
            parts[0].lowercase() to parts[1]
        }
}
