package com.masud.keyboard.core.phonetic

import com.masud.keyboard.core.phonetic.PhoneticRules.MatchType

/**
 * Converts Roman text to Bangla with Avro-format [PhoneticRules] (FR-20). The behaviour follows
 * the reference Avro implementation exactly, including its edge cases, so output matches what
 * Avro users expect; `AvroReferenceTest` checks this against the reference test suite.
 */
class PhoneticConverter(private val rules: PhoneticRules) {

    /** Patterns grouped by first character, keeping their order, so each position tries only a few. */
    private val byFirstChar: Map<Char, List<PhoneticRules.Pattern>> = rules.patterns.groupBy { it.find[0] }

    fun convert(input: String): String {
        val out = StringBuilder(input.length * 2)
        scan(normalise(input), matched = { out.append(it) }, unmatched = { out.append(it) })
        return out.toString()
    }

    /**
     * For search-pattern rules ([PhoneticRules.afterMatch] set): a regular expression matching
     * every spelling the Roman text could stand for, as Avro's dictionary search builds it (FR-23).
     */
    fun toRegex(input: String): String {
        val out = StringBuilder(input.length * 32)
        scan(
            normalise(input),
            matched = { out.append(it).append(rules.afterMatch) },
            unmatched = { out.append(Regex.escape(it.toString())) },
        )
        return out.toString()
    }

    private inline fun scan(text: String, matched: (String) -> Unit, unmatched: (Char) -> Unit) {
        var cur = 0
        while (cur < text.length) {
            val pattern = byFirstChar[text[cur]]?.firstOrNull { text.startsWith(it.find, cur) }
            if (pattern == null) {
                unmatched(text[cur])
                cur++
                continue
            }
            val end = cur + pattern.find.length
            val rule = pattern.rules.firstOrNull { rule -> rule.matches.all { holds(it, text, cur, end) } }
            matched(rule?.replace ?: pattern.replace)
            cur = end
        }
    }

    /**
     * Drops [PhoneticRules.ignore] characters and lower-cases everything except letters whose
     * case carries meaning (e.g. `T` for ট).
     */
    fun normalise(input: String): String = buildString(input.length) {
        for (c in input) {
            if (rules.ignore.indexOf(c) >= 0) continue
            append(if (isCaseSensitive(c)) c else c.lowercaseChar())
        }
    }

    private fun holds(match: PhoneticRules.Match, text: String, start: Int, end: Int): Boolean {
        val prefix = match.type == MatchType.PREFIX
        // The character just before (prefix) or just after (suffix) the pattern.
        val chk = if (prefix) start - 1 else end
        val inRange = if (prefix) chk >= 0 else chk < text.length
        val result = when (match.baseScope) {
            "punctuation" -> !inRange || isPunctuation(text[chk])
            "vowel" -> inRange && isVowel(text[chk])
            "consonant" -> inRange && isConsonant(text[chk])
            "exact" -> {
                val s = if (prefix) start - match.value.length else end
                val e = s + match.value.length
                // As in Avro, a suffix that runs to the very end of the text does not count.
                s >= 0 && e < text.length && text.regionMatches(s, match.value, 0, match.value.length)
            }
            else -> error("Unknown scope ${match.scope}")
        }
        return result != match.negative
    }

    private fun isVowel(c: Char) = rules.vowels.indexOf(c.lowercaseChar()) >= 0
    private fun isConsonant(c: Char) = rules.consonants.indexOf(c.lowercaseChar()) >= 0
    private fun isPunctuation(c: Char) = !isVowel(c) && !isConsonant(c)
    private fun isCaseSensitive(c: Char) = rules.caseSensitive.indexOf(c.lowercaseChar()) >= 0
}
