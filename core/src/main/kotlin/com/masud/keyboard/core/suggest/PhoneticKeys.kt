package com.masud.keyboard.core.suggest

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.text.Normalizer

/**
 * Loose Roman keys for a phonetically typed language (`suggest/<id>/keys.json`). Every word is
 * stored under a key that drops the distinctions people don't type: in Bangla, শ ষ স are all
 * `s`, ি ী are both `i`, and the inherent vowel has no letter. What the user types is reduced
 * to the same keys (`sh` → s, `bh` → v), so `bhalobashi`, `valobasi` and Avro's `bhalobasi` all
 * find ভালোবাসি. [WordSearch] then allows for the rest: an `o` typed for the inherent vowel or
 * a dropped `h` cost little ([extraCosts], [missingCosts]).
 */
class PhoneticKeys private constructor(private val table: Table) {

    @Serializable
    private data class Table(
        val schemaVersion: Int,
        val comment: String = "",
        /** Letters and letter groups of the script → key letters. */
        val letters: Map<String, String>,
        /** Typed Roman → key letters, tried longest first; letters not listed stay as they are. */
        val typed: List<List<String>>,
        /** Cost (in edits) of a typed letter the word doesn't have. */
        val extra: Map<String, Float> = emptyMap(),
        /** Cost (in edits) of a letter of the word that wasn't typed. */
        val missing: Map<String, Float> = emptyMap(),
    )

    private val letters = table.letters.mapKeys { normalise(it.key) }
    private val longestLetter = letters.keys.maxOf { it.length }
    private val typedRules = table.typed.map { it[0] to it[1] }.sortedByDescending { it.first.length }

    val extraCosts: Map<Char, Float> = table.extra.mapKeys { it.key.single() }
    val missingCosts: Map<Char, Float> = table.missing.mapKeys { it.key.single() }

    /** The key of a word in the script, or null if it has a character the table doesn't know. */
    fun ofWord(word: String): String? {
        val w = normalise(word)
        val out = StringBuilder(w.length)
        var i = 0
        outer@ while (i < w.length) {
            for (n in minOf(longestLetter, w.length - i) downTo 1) {
                val key = letters[w.substring(i, i + n)] ?: continue
                out.append(key)
                i += n
                continue@outer
            }
            return null
        }
        return out.toString()
    }

    /** The key of typed Roman letters. */
    fun ofTyped(roman: String): String {
        val r = roman.lowercase()
        val out = StringBuilder(r.length)
        var i = 0
        outer@ while (i < r.length) {
            for ((from, to) in typedRules) {
                if (r.startsWith(from, i)) {
                    out.append(to)
                    i += from.length
                    continue@outer
                }
            }
            if (r[i].isLetter()) out.append(r[i])
            i++
        }
        return out.toString()
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = false }

        fun load(text: String): PhoneticKeys {
            val table = try {
                json.decodeFromString(Table.serializer(), text)
            } catch (e: SerializationException) {
                throw IllegalArgumentException("Invalid keys.json: ${e.message}", e)
            }
            require(table.schemaVersion == 1) { "keys.json schemaVersion ${table.schemaVersion} is not supported" }
            require(table.typed.all { it.size == 2 && it[0].isNotEmpty() }) { "keys.json: each typed rule is [from, to]" }
            require((table.extra.keys + table.missing.keys).all { it.length == 1 }) { "keys.json: costs are per letter" }
            require(table.letters.values.all { v -> v.all { it in 'a'..'z' } }) { "keys.json: keys use the letters a to z" }
            return PhoneticKeys(table)
        }

        /**
         * The one spelling of each word: NFC, but with the precomposed ড় ঢ় য় that Avro types,
         * ৎ for its older form ত্‍, and no joiners.
         */
        fun normalise(word: String): String {
            var w = Normalizer.normalize(word, Normalizer.Form.NFC)
            if (w.indexOf('়') >= 0) {
                w = w.replace("ড়", "ড়").replace("ঢ়", "ঢ়").replace("য়", "য়")
            }
            if (w.indexOf('‍') >= 0 || w.indexOf('‌') >= 0) {
                w = w.replace("ত্‍", "ৎ").replace("‍", "").replace("‌", "")
            }
            return w
        }
    }
}
