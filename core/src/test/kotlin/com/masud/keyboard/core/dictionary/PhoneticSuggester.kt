package com.masud.keyboard.core.dictionary

import com.masud.keyboard.core.phonetic.PhoneticConverter
import java.util.regex.Pattern

/** Gives the text of a dictionary table, one word per line, or null if it is missing. */
fun interface DictionaryTables {
    fun table(name: String): String?
}

/**
 * The first Bangla suggester (FR-23), kept in the tests only as the baseline that the evaluation
 * compares the app's suggester with ([com.masud.keyboard.core.suggest.PhoneticWordSuggester]).
 *
 * Word suggestions for phonetic typing, ported from Avro's suggestion builder
 * (ibus-avro `suggestionbuilder.js` and `dbsearch.js`, MPL-2.0) so the candidates and their order
 * match what Avro users know:
 *
 * 1. an autocorrect entry for the word, if there is one;
 * 2. dictionary words the Roman text could spell, plus those words with a known suffix
 *    (`amader` → আমা + দের), closest to the classic conversion first;
 * 3. the classic conversion itself.
 *
 * Punctuation around the word (`"ami,"`) is converted separately and put back around every
 * candidate. Unlike Avro, earlier words are not remembered between calls except in a search
 * cache, so the result depends only on the word; Avro gives the same result when the word is
 * typed one letter at a time, which is how a keyboard uses it.
 *
 * Not thread-safe; use one instance per thread.
 */
class PhoneticSuggester(
    private val index: DictionaryIndex,
    /** The language's own rules, for the classic conversion. */
    private val phonetic: PhoneticConverter,
    /** The dictionary's search-pattern rules ([DictionaryIndex.searchRules]). */
    private val search: PhoneticConverter,
    private val tables: DictionaryTables,
) {
    data class Suggestions(
        /** Candidates, best first; never empty for non-empty input. */
        val words: List<String>,
        /** The classic conversion, which is always among [words]. */
        val phonetic: String,
    )

    private val searchCache = object : LinkedHashMap<String, List<String>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>) = size > SEARCH_CACHE_SIZE
    }

    fun suggest(word: String): Suggestions {
        val (rawBegin, middle, rawEnd) = separatePadding(word)
        val begin = phonetic.convert(rawBegin)
        val end = phonetic.convert(rawEnd)
        val classic = phonetic.convert(middle)
        val autocorrect = autocorrect(word, middle)

        val words = LinkedHashSet<String>()
        autocorrect?.let { words += it.text }
        val key = middle.lowercase()
        val candidates = dictionaryWords(key, autocorrect) + suffixForms(middle)
        // Stable sort, as in Avro: equally close words keep dictionary order.
        candidates.sortedBy { editDistance(classic, it) }.forEach { words += it }
        words += classic

        val padded = words.map { w -> if (autocorrect?.exact == true && w == autocorrect.text) w else begin + w + end }
        return Suggestions(padded.distinct(), begin + classic + end)
    }

    private data class Autocorrect(val text: String, val exact: Boolean)

    private fun autocorrect(word: String, middle: String): Autocorrect? {
        index.autocorrect[word]?.let { return if (it == word) Autocorrect(word, exact = true) else Autocorrect(phonetic.convert(it), exact = false) }
        return index.autocorrect[phonetic.normalise(middle)]?.let { Autocorrect(phonetic.convert(it), exact = false) }
    }

    /** Dictionary matches for [key], plus a non-exact autocorrection (so suffixes apply to it too). */
    private fun dictionaryWords(key: String, autocorrect: Autocorrect?): List<String> {
        val found = searchDictionary(key)
        return if (autocorrect != null && !autocorrect.exact) found + autocorrect.text else found
    }

    /** Dictionary words for the start of the word followed by a Bangla suffix for the rest. */
    private fun suffixForms(middle: String): List<String> {
        val word = middle.lowercase()
        if (word.length < 2) return emptyList()
        val out = ArrayList<String>()
        for (j in 1 until word.length) {
            val suffix = index.suffixes[word.substring(j)] ?: continue
            val prefix = middle.substring(0, j)
            for (base in dictionaryWords(word.substring(0, j), autocorrect(prefix, prefix))) out += join(base, suffix)
        }
        return out
    }

    private fun join(base: String, suffix: String): String {
        val last = base.lastOrNull() ?: return suffix
        return when {
            // য় (U+09DF) between a vowel and a vowel sign; ৎ becomes ত and ং becomes ঙ before a suffix.
            isVowel(last) && suffix.isNotEmpty() && isKar(suffix[0]) -> base + '\u09df' + suffix
            last == '\u09ce' -> base.dropLast(1) + '\u09a4' + suffix
            last == '\u0982' -> base.dropLast(1) + '\u0999' + suffix
            else -> base + suffix
        }
    }

    /** Words in the tables for the first letter that fully match the search pattern for [key]. */
    fun searchDictionary(key: String): List<String> {
        searchCache[key]?.let { return it }
        val first = key.firstOrNull()?.lowercaseChar() ?: return emptyList()
        val names = index.tablesByFirstLetter[first.toString()] ?: return emptyList()
        val matcher = Pattern.compile(search.toRegex(key)).matcher("")
        val found = ArrayList<String>()
        for (name in names) {
            val text = tables.table(name) ?: continue
            matcher.reset(text)
            var start = 0
            while (start < text.length) {
                var end = text.indexOf('\n', start)
                if (end < 0) end = text.length
                if (end > start && matcher.region(start, end).matches()) found += text.substring(start, end)
                start = end + 1
            }
        }
        searchCache[key] = found
        return found
    }

    companion object {
        private const val SEARCH_CACHE_SIZE = 256

        private const val PAD = """(?::`|\.`|[\-\]~!@#%&*()_=+\[{}'";<>/?|.,])"""

        /** Avro's split of a word into leading punctuation, the word, and trailing punctuation. */
        private val PADDING = Regex("""(^$PAD*?(?=,{2,})|^$PAD*)(.*?(?:,,)*)($PAD*$)""")

        internal fun separatePadding(word: String): Triple<String, String, String> {
            val m = PADDING.find(word) ?: return Triple("", word, "")
            return Triple(m.groupValues[1], m.groupValues[2], m.groupValues[3])
        }

        private fun isKar(c: Char) = c in "ািীুূৃেৈোৌৄ"

        private fun isVowel(c: Char) =
            c in "অআইঈউঊঋএঐওঔঌৡািীুূৃেৈোৌ"

        /** Optimal-string-alignment distance (Levenshtein plus adjacent swaps), as Avro uses. */
        internal fun editDistance(a: String, b: String): Int {
            if (a.isEmpty()) return b.length
            if (b.isEmpty()) return a.length
            val d = Array(a.length + 1) { IntArray(b.length + 1) }
            for (i in 0..a.length) d[i][0] = i
            for (j in 0..b.length) d[0][j] = j
            for (i in 1..a.length) {
                for (j in 1..b.length) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                        d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + cost)
                    }
                }
            }
            return d[a.length][b.length]
        }
    }
}
