package com.masud.keyboard.core.suggest

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The user's text shortcuts: type a short word such as `tnku` and press Space to get the saved
 * text, "Thank you". Only Space expands a shortcut, so typing on (`tnkus`) or punctuation
 * keeps what was typed, and Backspace straight after an expansion puts the shortcut back.
 *
 * Shortcuts are kept only on the phone, like learned words, and edited in
 * Settings → Text correction.
 */
@Serializable
data class TextShortcuts(val shortcuts: List<Shortcut> = emptyList()) {
    @Serializable
    data class Shortcut(val trigger: String, val text: String)

    /**
     * The text for [typed], or null when it isn't a shortcut. Triggers match in any case; a
     * capitalised trigger capitalises the text (Tnku → Thank you at the start of a sentence),
     * and an all-capitals one turns it into capitals.
     */
    fun expansionFor(typed: String): String? {
        val shortcut = shortcuts.firstOrNull { it.trigger.equals(typed, ignoreCase = true) } ?: return null
        val text = shortcut.text
        return when {
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } && typed != shortcut.trigger -> text.uppercase()
            typed.first().isUpperCase() && !shortcut.trigger.first().isUpperCase() -> text.replaceFirstChar { it.uppercaseChar() }
            else -> text
        }
    }

    /** Adds [trigger] → [text], replacing [replacing] (when editing) and any shortcut with the same trigger. */
    fun put(trigger: String, text: String, replacing: String? = null): TextShortcuts {
        require(isValidTrigger(trigger)) { "Not a valid shortcut: $trigger" }
        require(isValidText(text)) { "Not a valid text" }
        val kept = shortcuts.filterNot { it.trigger.equals(trigger, ignoreCase = true) || it.trigger == replacing }
        return copy(shortcuts = (kept + Shortcut(trigger.trim(), text)).sortedBy { it.trigger.lowercase() })
    }

    fun remove(trigger: String): TextShortcuts = copy(shortcuts = shortcuts.filterNot { it.trigger == trigger })

    companion object {
        const val MAX_TRIGGER_LENGTH = 32
        const val MAX_TEXT_LENGTH = 1000

        /**
         * A trigger is typed as one word: letters, with apostrophes inside (`ill` or `i'd`), and
         * no spaces, digits or other punctuation, which would end the word before Space.
         */
        fun isValidTrigger(trigger: String): Boolean {
            val t = trigger.trim()
            if (t.isEmpty() || t.length > MAX_TRIGGER_LENGTH || !t.first().isLetter() || !t.last().isLetter()) return false
            return t.all { it.isLetter() || it == '\'' }
        }

        fun isValidText(text: String): Boolean = text.isNotBlank() && text.length <= MAX_TEXT_LENGTH

        private val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String): TextShortcuts = json.decodeFromString(serializer(), text)
        fun encode(shortcuts: TextShortcuts): String = json.encodeToString(serializer(), shortcuts)
    }
}
