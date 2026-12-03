package com.masud.keyboard.core.language

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val LANGUAGE_SCHEMA_VERSION = 1

/**
 * A language the keyboard can type (FR-11): which layout it uses and how key presses become
 * text. Bundled packs live in `assets/languages/<id>.json` (FR-12); adding one needs no code
 * change (FR-14).
 */
@Serializable
data class LanguagePack(
    val schemaVersion: Int,
    /** BCP 47-style ID in lower_snake_case, e.g. `en`, `bn`. */
    val id: String,
    /** Name in English, for lists. */
    val name: String,
    /** Name in the language itself, shown on the space bar (FR-13). */
    val nativeName: String,
    /** BCP 47 locale tag. */
    val locale: String,
    /** ID of the text layout in `assets/layouts/`. */
    val layout: String,
    val input: InputMethod = InputMethod.DIRECT,
    /** ID of the rule file in `assets/phonetic/`, for [InputMethod.PHONETIC]. */
    val phoneticRules: String? = null,
    /**
     * More rule files whose conversions the suggestion strip also offers, for scripts where one
     * Roman spelling can stand for several written forms (Hindi `sakta`: सक्ता or सकता).
     */
    val alternativeRules: List<String> = emptyList(),
    /**
     * Capitalise the start of sentences. Unset means on for direct input and off for phonetic
     * input, where case usually changes the letter (Avro `t` ত, `T` ট).
     */
    val autoCapitalize: Boolean? = null,
    /**
     * ID of the suggestion data in `assets/suggest/` (FR-23, FR-30 to FR-32): word completion,
     * correction and next-word prediction. Phonetic data also has a `keys.json`.
     */
    val suggestions: String? = null,
) {
    val capitalizes: Boolean get() = autoCapitalize ?: (input == InputMethod.DIRECT)
}

@Serializable
enum class InputMethod {
    /** Keys type their own characters. */
    @SerialName("direct") DIRECT,

    /** Roman letters are converted with phonetic rules while typing (FR-20). */
    @SerialName("phonetic") PHONETIC,
}

class LanguagePackException(message: String, cause: Throwable? = null) : Exception(message, cause)

object LanguagePackLoader {
    private val json = Json { ignoreUnknownKeys = false }
    private val ID = Regex("[a-z][a-z0-9_]*")

    fun load(text: String, expectedId: String? = null): LanguagePack {
        val pack = try {
            json.decodeFromString(LanguagePack.serializer(), text)
        } catch (e: SerializationException) {
            throw LanguagePackException("Invalid language pack JSON: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw LanguagePackException("Invalid language pack JSON: ${e.message}", e)
        }
        val problems = validate(pack, expectedId)
        if (problems.isNotEmpty()) throw LanguagePackException(problems.joinToString("\n"))
        return pack
    }

    fun validate(pack: LanguagePack, expectedId: String? = null): List<String> = buildList {
        if (pack.schemaVersion != LANGUAGE_SCHEMA_VERSION) add("schemaVersion ${pack.schemaVersion} is not supported")
        if (!ID.matches(pack.id)) add("id '${pack.id}' must be lower_snake_case")
        if (expectedId != null && pack.id != expectedId) add("id '${pack.id}' does not match file name '$expectedId'")
        if (pack.name.isBlank()) add("name must not be blank")
        if (pack.nativeName.isBlank()) add("nativeName must not be blank")
        if (!ID.matches(pack.layout)) add("layout '${pack.layout}' must be a layout ID")
        when (pack.input) {
            InputMethod.PHONETIC -> if (pack.phoneticRules.isNullOrBlank()) add("phonetic input needs phoneticRules")
            InputMethod.DIRECT -> {
                if (pack.phoneticRules != null) add("phoneticRules is only used with phonetic input")
                if (pack.alternativeRules.isNotEmpty()) add("alternativeRules is only used with phonetic input")
            }
        }
        pack.suggestions?.let { if (!ID.matches(it)) add("suggestions '$it' must be a suggestion data ID") }
        pack.alternativeRules.filterNot { ID.matches(it) }.forEach { add("alternativeRules '$it' must be a rule file ID") }
        if (pack.phoneticRules != null && pack.phoneticRules in pack.alternativeRules) add("alternativeRules repeats phoneticRules")
    }
}

/**
 * How a phonetic language is named: "Abc → Serbian", typed with English letters (Abc) and
 * turned into the language. A language can come both ways, as separate packs (Serbian with
 * Cyrillic keys, and Abc → Serbian), so the name tells them apart on the space bar and in lists.
 */
fun phoneticName(name: String): String = "Abc → $name"

/** The name on the space bar: the native name, as "Abc → Српски" for phonetic input. */
val LanguagePack.spaceBarName: String
    get() = if (input == InputMethod.PHONETIC) phoneticName(nativeName) else nativeName

/**
 * IDs of the packs bundled in `assets/languages/` (FR-10, FR-12). Only English is built in;
 * every other language, Bangla included, is a download that can be removed.
 */
object BundledLanguages {
    const val ENGLISH = "en"
    val all = listOf(ENGLISH)
}
