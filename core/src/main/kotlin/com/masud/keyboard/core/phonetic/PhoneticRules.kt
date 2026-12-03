package com.masud.keyboard.core.phonetic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val PHONETIC_SCHEMA_VERSION = 1

/**
 * Rules for phonetic input (FR-20), in the Avro format: Roman text is scanned left to right,
 * and at each position the first pattern whose [Pattern.find] matches is applied. A pattern's
 * conditional [Pattern.rules] can replace it with something else depending on the text around
 * it. The bundled Avro rules are MPL-2.0 (see `assets/phonetic/`).
 */
@Serializable
data class PhoneticRules(
    val schemaVersion: Int,
    val id: String,
    val name: String,
    /** SPDX ID of the rule data's licence (NFR-50). */
    val licence: String,
    val source: String,
    /** Roman letters treated as vowels by `vowel` conditions. */
    val vowels: String,
    /** Roman letters treated as consonants by `consonant` conditions. */
    val consonants: String,
    /** Letters whose case is meaningful (e.g. `t` and `T`); all others are lower-cased first. */
    val caseSensitive: String,
    /** Characters dropped from the input before conversion. */
    val ignore: String = "",
    /**
     * Set only in search-pattern files (used by dictionaries, FR-23): [Pattern.replace] values are
     * regular expressions, and this one is appended after every matched pattern.
     */
    val afterMatch: String = "",
    /** Tried in order; the first match wins, so longer patterns come first. */
    val patterns: List<Pattern>,
) {
    @Serializable
    data class Pattern(val find: String, val replace: String, val rules: List<Rule> = emptyList())

    /** Applies [replace] instead of the pattern's own when every match holds. */
    @Serializable
    data class Rule(val matches: List<Match>, val replace: String)

    @Serializable
    data class Match(
        val type: MatchType,
        /** `vowel`, `consonant`, `punctuation` or `exact`, optionally negated with a leading `!`. */
        val scope: String,
        /** The text to compare for `exact`. */
        val value: String = "",
    ) {
        val negative: Boolean get() = scope.startsWith("!")
        val baseScope: String get() = scope.removePrefix("!")
    }

    @Serializable
    enum class MatchType {
        /** The text just before the pattern. */
        @SerialName("prefix") PREFIX,

        /** The text just after the pattern. */
        @SerialName("suffix") SUFFIX,
    }
}

class PhoneticRulesException(message: String, cause: Throwable? = null) : Exception(message, cause)

object PhoneticRulesLoader {
    private val json = Json { ignoreUnknownKeys = false }

    /** Parses and checks a rule file; throws [PhoneticRulesException] listing every problem. */
    fun load(text: String): PhoneticRules {
        val rules = try {
            json.decodeFromString(PhoneticRules.serializer(), text)
        } catch (e: SerializationException) {
            throw PhoneticRulesException("Invalid phonetic rules JSON: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw PhoneticRulesException("Invalid phonetic rules JSON: ${e.message}", e)
        }
        val problems = validate(rules)
        if (problems.isNotEmpty()) throw PhoneticRulesException(problems.joinToString("\n"))
        return rules
    }

    private val SCOPES = setOf("vowel", "consonant", "punctuation", "exact")

    fun validate(rules: PhoneticRules): List<String> = buildList {
        if (rules.schemaVersion != PHONETIC_SCHEMA_VERSION) add("schemaVersion ${rules.schemaVersion} is not supported")
        if (rules.patterns.isEmpty()) add("patterns must not be empty")
        val seen = HashSet<String>()
        rules.patterns.forEachIndexed { i, p ->
            if (p.find.isEmpty()) add("patterns[$i].find must not be empty")
            if (!seen.add(p.find)) add("patterns[$i].find '${p.find}' repeats an earlier pattern, so it can never match")
            p.rules.forEachIndexed { j, r ->
                if (r.matches.isEmpty()) add("patterns[$i].rules[$j] has no matches")
                r.matches.forEachIndexed { k, m ->
                    val where = "patterns[$i].rules[$j].matches[$k]"
                    if (m.baseScope !in SCOPES) add("$where.scope '${m.scope}' is not one of $SCOPES (optionally with '!')")
                    if (m.baseScope == "exact" && m.value.isEmpty()) add("$where: exact needs a value")
                }
            }
        }
        if (rules.afterMatch.isNotEmpty()) {
            compiles(rules.afterMatch)?.let { add("afterMatch is not a valid regular expression: $it") }
            rules.patterns.forEachIndexed { i, p ->
                compiles(p.replace)?.let { add("patterns[$i].replace is not a valid regular expression: $it") }
                p.rules.forEachIndexed { j, r -> compiles(r.replace)?.let { add("patterns[$i].rules[$j].replace is not a valid regular expression: $it") } }
            }
        }
        // A shorter pattern listed before a longer one with the same start hides it.
        rules.patterns.forEachIndexed { i, p ->
            rules.patterns.subList(0, i).firstOrNull { earlier -> earlier.find.length < p.find.length && p.find.startsWith(earlier.find) && earlier.rules.isEmpty() }
                ?.let { add("patterns[$i] '${p.find}' is hidden by the earlier, shorter '${it.find}'") }
        }
    }

    private fun compiles(regex: String): String? = try {
        Regex(regex)
        null
    } catch (e: IllegalArgumentException) {
        e.message?.lineSequence()?.firstOrNull() ?: "invalid"
    }
}
