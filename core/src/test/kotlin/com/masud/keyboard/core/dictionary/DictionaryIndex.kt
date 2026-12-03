package com.masud.keyboard.core.dictionary

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val DICTIONARY_SCHEMA_VERSION = 1

/**
 * Avro's word list (`src/test/resources/avro-port/dictionary/avro/`): this index plus one
 * `<table>.txt` per table, one word per line, MPL-2.0. Used only by the baseline suggester in
 * the tests ([PhoneticSuggester]).
 */
@Serializable
data class DictionaryIndex(
    val schemaVersion: Int,
    val id: String,
    val name: String,
    /** SPDX ID of the data's licence (NFR-50). */
    val licence: String,
    val source: String,
    /** ID of the search-pattern rules in `assets/phonetic/` that turn Roman text into a regex. */
    val searchRules: String,
    /** Which tables to search, by the first (lower-case) Roman letter typed. */
    val tablesByFirstLetter: Map<String, List<String>>,
    /** Roman word endings and the Bangla they add to a dictionary word, e.g. `er` → `ের`. */
    val suffixes: Map<String, String> = emptyMap(),
    /**
     * Roman words and their correct Roman spelling, e.g. `account` → `oZakaunT`. An entry equal to
     * its key (such as an emoticon) is kept exactly as typed.
     */
    val autocorrect: Map<String, String> = emptyMap(),
) {
    val tables: Set<String> get() = tablesByFirstLetter.values.flatten().toSet()
}

class DictionaryException(message: String, cause: Throwable? = null) : Exception(message, cause)

object DictionaryIndexLoader {
    private val json = Json { ignoreUnknownKeys = false }
    private val ID = Regex("[a-z][a-z0-9_]*")

    fun load(text: String, expectedId: String? = null): DictionaryIndex {
        val index = try {
            json.decodeFromString(DictionaryIndex.serializer(), text)
        } catch (e: SerializationException) {
            throw DictionaryException("Invalid dictionary JSON: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw DictionaryException("Invalid dictionary JSON: ${e.message}", e)
        }
        val problems = validate(index, expectedId)
        if (problems.isNotEmpty()) throw DictionaryException(problems.joinToString("\n"))
        return index
    }

    fun validate(index: DictionaryIndex, expectedId: String? = null): List<String> = buildList {
        if (index.schemaVersion != DICTIONARY_SCHEMA_VERSION) add("schemaVersion ${index.schemaVersion} is not supported")
        if (!ID.matches(index.id)) add("id '${index.id}' must be lower_snake_case")
        if (expectedId != null && index.id != expectedId) add("id '${index.id}' does not match folder name '$expectedId'")
        if (!ID.matches(index.searchRules)) add("searchRules '${index.searchRules}' must be a rule file ID")
        if (index.tablesByFirstLetter.isEmpty()) add("tablesByFirstLetter must not be empty")
        index.tablesByFirstLetter.forEach { (letter, tables) ->
            if (letter.length != 1 || letter != letter.lowercase()) add("tablesByFirstLetter key '$letter' must be one lower-case letter")
            tables.filterNot { ID.matches(it) }.forEach { add("table name '$it' must be lower_snake_case") }
        }
        index.suffixes.filter { (k, v) -> k.isEmpty() || v.isEmpty() }.keys.forEach { add("suffix '$it' must not be empty") }
    }
}
