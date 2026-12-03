package com.masud.keyboard.core.input

import com.masud.keyboard.core.suggest.WordSuggester

/**
 * The word being typed in a directly typed language with suggestions (FR-30, FR-31). The field
 * shows it as composing text, so Space can replace it with a correction in one step.
 */
class WordComposer {
    private val typed = StringBuilder()

    val text: String get() = typed.toString()

    val isComposing: Boolean get() = typed.isNotEmpty()

    /** Suggestions for [text]; null until they arrive. */
    var suggestions: WordSuggester.Suggestions? = null
        private set

    /** Letters always join the word; an apostrophe only inside one (don't, but not 'quoted'). */
    fun accepts(text: String): Boolean =
        text.length == 1 && (text[0].isLetter() || (text[0] == '\'' || text[0] == '’') && isComposing)

    fun type(text: String) {
        typed.append(if (text == "’") "'" else text)
        suggestions = null
    }

    /** Removes the last letter; returns false when there was nothing to remove. */
    fun backspace(): Boolean {
        if (typed.isEmpty()) return false
        typed.setLength(typed.length - 1)
        suggestions = null
        return true
    }

    /** Sets suggestions computed for [forText]; returns false, changing nothing, if the word changed since. */
    fun offer(forText: String, result: WordSuggester.Suggestions): Boolean {
        if (forText.isEmpty() || forText != text) return false
        suggestions = result
        return true
    }

    fun clear() {
        typed.setLength(0)
        suggestions = null
    }
}

/**
 * The context for suggestions: the word before the cursor, or [WordSuggester.SENTENCE_START]
 * at the start of a sentence, or null when what's before the cursor isn't a word (a number,
 * a bracket). [before] is the text before the word being typed.
 */
fun previousWord(before: CharSequence): String? {
    var end = before.length
    while (end > 0 && before[end - 1] == ' ') end--
    if (end == 0) return WordSuggester.SENTENCE_START
    val last = before[end - 1]
    if (last in ".!?\n" || last == '।') return WordSuggester.SENTENCE_START
    // Only a space separates words; "(word" or "3,word" gives no context.
    if (end == before.length && before.isNotEmpty()) return null
    var start = end
    while (start > 0 && before[start - 1].let { it.isLetter() || it == '\'' || it == '’' || it.isMark() }) start--
    if (start == end) return null
    return before.substring(start, end).replace('’', '\'')
}

/** Vowel signs and the virama of scripts like Bangla are marks, not letters. */
private fun Char.isMark(): Boolean = Character.getType(this).let {
    it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt()
}
