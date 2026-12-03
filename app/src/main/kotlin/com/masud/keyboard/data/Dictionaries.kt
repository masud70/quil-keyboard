package com.masud.keyboard.data

import androidx.annotation.WorkerThread
import com.masud.keyboard.core.suggest.KeyProximity
import com.masud.keyboard.core.suggest.PhoneticWordSuggester
import com.masud.keyboard.core.suggest.PhoneticWordSuggesterLoader
import com.masud.keyboard.core.suggest.WordSuggester
import com.masud.keyboard.core.suggest.WordSuggesterLoader

/**
 * Suggestion data, `suggest/<id>/` in the bundled assets or a downloaded pack (FR-23, FR-30 to
 * FR-32). Bundled data is compiled (`words.bin`, `next.bin`) and memory-mapped, which takes a
 * few milliseconds; text in a downloaded pack is parsed, which takes longer. Either way, first
 * use is off the main thread. Directly typed languages get a [WordSuggester], phonetic ones a
 * [PhoneticWordSuggester].
 */
object Dictionaries {
    private val wordSuggesters = HashMap<String, WordSuggester>()
    private val phoneticSuggesters = HashMap<String, PhoneticWordSuggester>()

    private fun cacheKey(language: Language): String? =
        language.pack.suggestions?.let { language.cacheKey("suggest/$it/${WordSuggesterLoader.WORDS}") }

    /** The word suggester of a direct-input [language]. */
    @WorkerThread
    @Synchronized
    fun words(language: Language, proximity: KeyProximity): WordSuggester {
        val dir = "suggest/${requireNotNull(language.pack.suggestions)}"
        return wordSuggesters.getOrPut(requireNotNull(cacheKey(language))) {
            WordSuggesterLoader.load({ language.content.read("$dir/$it") }, proximity, map = { language.content.map("$dir/$it") })
        }
    }

    /** The suggester of a phonetic [language]. */
    @WorkerThread
    @Synchronized
    fun phonetic(language: Language, proximity: KeyProximity): PhoneticWordSuggester {
        val dir = "suggest/${requireNotNull(language.pack.suggestions)}"
        val rules = requireNotNull(language.pack.phoneticRules)
        return phoneticSuggesters.getOrPut(requireNotNull(cacheKey(language))) {
            val converter = LanguagePacks.converter(language, rules)
            PhoneticWordSuggesterLoader.load({ language.content.read("$dir/$it") }, proximity, converter::convert, map = { language.content.map("$dir/$it") })
        }
    }

    /** [language]'s word suggester if [words] has already loaded it; never reads anything. */
    @Synchronized
    fun loadedWords(language: Language): WordSuggester? = cacheKey(language)?.let { wordSuggesters[it] }

    /** [language]'s phonetic suggester if [phonetic] has already loaded it; never reads anything. */
    @Synchronized
    fun loadedPhonetic(language: Language): PhoneticWordSuggester? = cacheKey(language)?.let { phoneticSuggesters[it] }

    /** Forgets downloaded data after packs change. */
    @Synchronized
    fun clearDownloaded() {
        wordSuggesters.keys.removeAll { it.contains("pack:") }
        phoneticSuggesters.keys.removeAll { it.contains("pack:") }
    }
}
