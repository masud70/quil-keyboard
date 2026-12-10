package com.masud.keyboard.core.input

import com.masud.keyboard.core.phonetic.PhoneticConverter

/**
 * The word being typed phonetically (FR-20, FR-21). Keeps the Roman letters as typed and
 * converts the whole word on every change, because Avro rules depend on the letters around
 * each one (e.g. `k` + `h` is খ, not ক + হ).
 */
class PhoneticComposer(
    private val converter: PhoneticConverter,
    /** Other readings of the same letters ([com.masud.keyboard.core.language.LanguagePack.alternativeRules]). */
    private val alternativeConverters: List<PhoneticConverter> = emptyList(),
    /**
     * The field shows, and Space commits, the best candidate instead of the classic conversion
     * (the autocorrect setting). Off, the word stays as converted and the best candidate is
     * offered first in the strip, to be tapped.
     */
    private val replacesWithBest: Boolean = true,
) {
    private val roman = StringBuilder()

    /** The Roman letters typed so far. */
    val romanText: String get() = roman.toString()

    /** The classic conversion of [romanText]. */
    var converted: String = ""
        private set

    /** Conversions of [romanText] with the alternative rules, where they differ from [converted]. */
    var alternatives: List<String> = emptyList()
        private set

    /** Dictionary candidates for [romanText], best first (FR-23); empty until they arrive. */
    var candidates: List<String> = emptyList()
        private set

    /**
     * What the field shows and Space commits: the best candidate when [replacesWithBest],
     * otherwise (or before candidates arrive) the classic conversion.
     */
    val text: String get() = if (replacesWithBest) best else converted

    /** The best candidate, or the classic conversion when there is none. */
    private val best: String get() = candidates.firstOrNull() ?: converted

    val isComposing: Boolean get() = roman.isNotEmpty()

    fun type(text: String) {
        roman.append(text)
        changed()
    }

    /** Removes the last Roman letter; returns false when there was nothing to remove. */
    fun backspace(): Boolean {
        if (roman.isEmpty()) return false
        roman.setLength(roman.length - 1)
        changed()
        return true
    }

    /**
     * Sets the candidates computed for [forRoman] (on another thread). Returns false, changing
     * nothing, if the word has changed since.
     */
    fun offerCandidates(forRoman: String, words: List<String>): Boolean {
        if (forRoman.isEmpty() || forRoman != romanText) return false
        candidates = words
        return true
    }

    /**
     * Up to three choices for the suggestion strip (FR-21, FR-30), most relevant first: the two
     * best candidates and the Roman letters as typed. The classic conversion takes the second
     * place if no candidate there already is it, so it is always one tap away.
     */
    fun stripChoices(): List<String> {
        if (!isComposing) return emptyList()
        if (candidates.isEmpty() && alternatives.isNotEmpty()) {
            return (listOf(converted) + alternatives).distinct().take(2) + romanText
        }
        val best = best
        val second = candidates.getOrNull(1)?.takeIf { converted in candidates.take(2) } ?: converted
        return listOf(best, second, romanText).distinct()
    }

    /** [text] converted on its own, outside the word: what a punctuation key types (`.` is `।`). */
    fun convertAlone(text: String): String = converter.convert(text)

    fun clear() {
        roman.setLength(0)
        converted = ""
        alternatives = emptyList()
        candidates = emptyList()
    }

    private fun changed() {
        val roman = romanText
        converted = converter.convert(roman)
        alternatives = alternativeConverters.map { it.convert(roman) }.filter { it != converted }.distinct()
        candidates = emptyList()
    }
}
