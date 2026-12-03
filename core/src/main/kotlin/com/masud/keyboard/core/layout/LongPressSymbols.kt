package com.masud.keyboard.core.layout

/**
 * Long-press symbols for the letter keys, so every key on the letters sheet does something when
 * held. They are given by position, so every layout gets them without listing them: the first
 * letter key of the top row offers `%`, the first of the middle row `@`, and so on.
 *
 * The symbol is placed after a long-press digit, if the key has one, and before its other
 * alternates (accents, ঁ), so it sits under the finger and is the hint drawn on the key.
 */
object LongPressSymbols {
    /** Symbols for the letter rows, top to bottom, left to right. Longer rows get the extras. */
    val ROWS: List<List<String>> = listOf(
        listOf("%", "^", "~", "|", "[", "]", "<", ">", "{", "}", "\\", "`"),
        listOf("@", "#", "&", "*", "-", "+", "=", "(", ")", "€", "£"),
        listOf("_", "$", "\"", "'", ":", ";", "/", "?", "!"),
    )

    /**
     * [letterRows] with a symbol added to each character key: the rows of the letters sheet
     * without the number row and the bottom row.
     */
    fun apply(letterRows: List<List<KeyDef>>): List<List<KeyDef>> = letterRows.mapIndexed { r, row ->
        val symbols = ROWS.getOrNull(r) ?: return@mapIndexed row
        var n = 0
        row.map { key ->
            if (key.type != KeyType.CHAR) return@map key
            val symbol = symbols.getOrNull(n++) ?: return@map key
            if (symbol == key.value || symbol in key.popup) return@map key
            val digits = key.popup.takeWhile { it.isDigits() }
            key.copy(popup = digits + symbol + key.popup.drop(digits.size))
        }
    }

    /** Long-press punctuation for the comma key, which has no alternates of its own. */
    val COMMA: List<String> = listOf(";", ":", "…", "/", "&", "@")

    /** [row] (the bottom row) with [COMMA] on a comma key that has no long press. */
    fun withCommaPopup(row: List<KeyDef>): List<KeyDef> = row.map { key ->
        if (key.type == KeyType.CHAR && key.value == "," && key.popup.isEmpty()) key.copy(popup = COMMA) else key
    }

    private fun String.isDigits() = isNotEmpty() && all { it.isDigit() }
}
