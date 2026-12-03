package com.masud.keyboard.core.suggest

import com.masud.keyboard.core.input.FieldInfo
import com.masud.keyboard.core.input.FieldType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Words the user typed that the dictionary doesn't have (FR-33), per language. They are kept
 * only on the phone (NFR-10), in the app's private storage, and the user can see and delete
 * them in Settings → Text correction.
 *
 * A word is counted each time it is typed and kept as typed; after [LEARN_AFTER] times it is
 * suggested like a dictionary word and never autocorrected. Undoing an autocorrection, or
 * tapping the word as typed in the strip, learns it at once.
 */
@Serializable
data class LearnedWords(
    /** Language ID → word → times typed. */
    val languages: Map<String, Map<String, Int>> = emptyMap(),
) {
    /** The learned words of [language], most used first. */
    fun learned(language: String): List<String> =
        languages[language].orEmpty().filterValues { it >= LEARN_AFTER }.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }

    /** Counts one more use of [word]. */
    fun record(language: String, word: String): LearnedWords = change(language, word) { (it ?: 0) + 1 }

    /** Learns [word] straight away. */
    fun accept(language: String, word: String): LearnedWords = change(language, word) { maxOf(it ?: 0, LEARN_AFTER) }

    fun remove(language: String, word: String): LearnedWords {
        val words = languages[language] ?: return this
        return copy(languages = languages + (language to words - word))
    }

    fun clear(language: String): LearnedWords = copy(languages = languages - language)

    private fun change(language: String, word: String, count: (Int?) -> Int): LearnedWords {
        if (!isLearnable(word)) return this
        val words = languages[language].orEmpty().toMutableMap()
        // "Dhanmondi" at the start of a sentence is the same word as "dhanmondi": one entry,
        // spelt with a small first letter if it was ever typed that way.
        val existing = words.keys.firstOrNull { it.equals(word, ignoreCase = true) }
        val spelling = when {
            existing == null -> word
            existing[0].isLowerCase() -> existing
            word[0].isLowerCase() -> word
            else -> existing
        }
        val previous = existing?.let { words.remove(it) }
        words[spelling] = minOf(count(previous), MAX_COUNT)
        if (words.size > MAX_WORDS) {
            // Forget the least used, oldest first among equals (maps keep insertion order).
            val drop = words.entries.minByOrNull { it.value }!!.key
            words.remove(drop)
        }
        return copy(languages = languages + (language to words))
    }

    /** A user's suggestions as a word list; more uses, lower cost. */
    fun asWordList(language: String): WordList? {
        val counts = languages[language].orEmpty().filterValues { it >= LEARN_AFTER }
        if (counts.isEmpty()) return null
        return WordList.parse(counts.entries.joinToString("\n") { (w, n) -> "$w\t${maxOf(MIN_COST, BASE_COST - 3 * n)}" })
    }

    /** For a phonetic language: the learned words under their [keys], as [WordList.parseKeyed] reads them. */
    fun asKeyedWordList(language: String, keys: PhoneticKeys, base: Int): WordList? {
        val counts = languages[language].orEmpty().filterValues { it >= LEARN_AFTER }
        val lines = counts.mapNotNull { (w, n) -> keys.ofWord(w)?.takeIf { it.isNotEmpty() }?.let { "$it\t$w\t${maxOf(MIN_COST, BASE_COST - 3 * n)}" } }
        if (lines.isEmpty()) return null
        return WordList.parseKeyed(lines.joinToString("\n"), base)
    }

    companion object {
        const val LEARN_AFTER = 2
        const val MAX_WORDS = 2000
        private const val MAX_COUNT = 1000
        /** About as common as an everyday word at first, rising to a very common one. */
        private const val BASE_COST = 48
        private const val MIN_COST = 25

        /**
         * Words of 2 to 32 letters (with apostrophes, and the vowel signs of scripts like Bangla),
         * no digits or symbols, so codes and links aren't kept.
         */
        fun isLearnable(word: String): Boolean =
            word.length in 2..32 && word.all { it.isLetter() || it == '\'' || it.isMark() } && word.first().isLetter()

        private fun Char.isMark(): Boolean = Character.getType(this).let {
            it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt()
        }

        /**
         * NFR-11: nothing is learned or remembered in password fields, when the app asks for no
         * personalised learning (incognito), in fields that aren't ordinary text, or when the
         * user turned learning off.
         */
        fun mayLearn(field: FieldInfo, enabled: Boolean): Boolean =
            enabled && field.type == FieldType.TEXT && !field.noPersonalizedLearning

        val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String): LearnedWords = json.decodeFromString(serializer(), text)
        fun encode(words: LearnedWords): String = json.encodeToString(serializer(), words)
    }
}

/**
 * Learning changes waiting to be saved (FR-33). The keyboard applies them to its own copy at
 * once, so suggestions change straight away, and saves them in batches, so typing doesn't
 * rewrite the file for every new word. Saving applies the changes to the latest stored list
 * instead of replacing it, so a word deleted in the settings app meanwhile stays deleted unless
 * it is typed again.
 */
class PendingLearning {
    data class Change(val language: String, val word: String, val learnNow: Boolean)

    private val changes = ArrayList<Change>()

    val isEmpty: Boolean get() = changes.isEmpty()

    fun add(change: Change) {
        changes += change
    }

    /** [words] with every waiting change applied. */
    fun applyTo(words: LearnedWords): LearnedWords = changes.fold(words, ::apply)

    /** Takes the waiting changes, for saving. */
    fun drain(): List<Change> = changes.toList().also { changes.clear() }

    companion object {
        fun apply(words: LearnedWords, change: Change): LearnedWords =
            if (change.learnNow) words.accept(change.language, change.word) else words.record(change.language, change.word)
    }
}
