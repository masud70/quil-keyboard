package com.masud.keyboard.core.layout

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The layout file format version this build understands. Bump it on incompatible changes. */
const val LAYOUT_SCHEMA_VERSION = 1

/** IDs of the layouts bundled in the APK under `assets/layouts/<id>.json`. */
object BundledLayouts {
    const val ENGLISH = "en_qwerty"
    const val NUMPAD = "numpad"
    const val PHONE = "phone"
    const val BANGLA_PHONETIC = "bn_phonetic"

    val all = listOf(ENGLISH, BANGLA_PHONETIC, NUMPAD, PHONE)
}

/**
 * One keyboard layout, loaded from a JSON data file so that adding a language needs no code
 * change (FR-14). See `docs/layout-format.md` for the file format.
 */
@Serializable
data class KeyboardLayout(
    val schemaVersion: Int,
    val id: String,
    /** Shown on the spacebar (FR-13) and in settings. */
    val name: String,
    /** BCP 47 language tag, used for upper-casing and later for dictionaries. */
    val locale: String,
    val kind: LayoutKind,
    val sheets: Map<String, Sheet>,
    /** Optional row of digits shown above the letters (FR-51), and always in password fields. */
    @Serializable(with = KeyListSerializer::class)
    val numberRow: List<KeyDef> = emptyList(),
) {
    fun sheet(sheetId: String): Sheet =
        sheets[sheetId] ?: throw IllegalArgumentException("Layout '$id' has no sheet '$sheetId'")

    companion object {
        /** The main sheet of a [LayoutKind.TEXT] layout. */
        const val SHEET_LETTERS = "letters"

        /** The only required sheet of a [LayoutKind.NUMERIC] or [LayoutKind.PHONE] layout. */
        const val SHEET_MAIN = "main"
    }
}

@Serializable
enum class LayoutKind {
    /** Letters plus symbol sheets; used for text, email, URL and password fields. */
    @SerialName("text") TEXT,

    /** Number pad for number and date/time fields. */
    @SerialName("numeric") NUMERIC,

    /** Phone pad. */
    @SerialName("phone") PHONE,
}

/** One page of keys within a layout, for example letters or symbols. */
@Serializable
data class Sheet(
    @Serializable(with = KeyRowsSerializer::class)
    val rows: List<List<KeyDef>>,
)

/**
 * A single key. In layout files a plain string such as `"q"` is shorthand for
 * `{"type": "char", "value": "q"}`.
 */
@Serializable
data class KeyDef(
    val type: KeyType,
    /** Text inserted by a [KeyType.CHAR] key. May be more than one character, e.g. ".com". */
    val value: String? = null,
    /** Text drawn on the key instead of the default. */
    val label: String? = null,
    /** Width in key units; a standard letter key is 1. */
    val width: Float = 1f,
    /** Alternate characters offered on long-press (FR-02). */
    val popup: List<String> = emptyList(),
    /** Sheet to switch to, for [KeyType.SHEET] keys. */
    val target: String? = null,
    /** Replacement keys used in specific field types (FR-03), e.g. "@" in email fields. */
    val variants: Map<FieldVariant, @Serializable(with = KeyShorthandSerializer::class) KeyDef> = emptyMap(),
) {
    /** The key to show for [variant], falling back to this key when it has no replacement. */
    fun forVariant(variant: FieldVariant?): KeyDef =
        if (variant == null) this else variants[variant] ?: this
}

@Serializable
enum class KeyType {
    @SerialName("char") CHAR,
    @SerialName("shift") SHIFT,
    @SerialName("backspace") BACKSPACE,
    @SerialName("enter") ENTER,
    @SerialName("space") SPACE,

    /** Switches to another sheet of the same layout, e.g. "?123". */
    @SerialName("sheet") SHEET,

    /** Globe key: switches language (FR-13), or keyboard while only one language exists. */
    @SerialName("language") LANGUAGE,

    /** Opens the emoji panel (FR-04). */
    @SerialName("emoji") EMOJI,

    /** Empty space used to indent a row; touches go to the nearest real key. */
    @SerialName("spacer") SPACER,
}

/** Field types whose layouts can swap individual keys through [KeyDef.variants]. */
@Serializable
enum class FieldVariant {
    @SerialName("email") EMAIL,
    @SerialName("url") URL,
}
