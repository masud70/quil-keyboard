package com.masud.keyboard.core.layout

/**
 * The number row (FR-51) and the digits of the user's other languages.
 *
 * Each digit's long press offers the same digit in the other enabled languages that write
 * digits differently: ১ for 1 when Bangla is enabled, 1 for ১ in Bangla. With one such language
 * that is the only option; with several, the popup lets the user choose. This holds wherever a
 * row of digits is shown: the number row, and the digits of the symbol pages.
 * With the number row shown, the letter rows drop their long-press digits, which the number
 * row already types.
 */
object NumberRow {
    /**
     * [row] with each digit's popup set to the digits of the same value in [others]: the number
     * rows of the other enabled languages, in the order they are enabled. Keys that are not
     * digits are left as they are.
     */
    fun withOtherDigits(row: List<KeyDef>, others: List<List<KeyDef>>): List<KeyDef> {
        val byValue = HashMap<Int, MutableList<String>>()
        for (other in others) {
            for (key in other) {
                val value = key.value?.digitValue() ?: continue
                byValue.getOrPut(value) { ArrayList() } += requireNotNull(key.value)
            }
        }
        return row.map { key ->
            val own = key.value ?: return@map key
            val value = own.digitValue() ?: return@map key
            key.copy(popup = byValue[value].orEmpty().filter { it != own }.distinct())
        }
    }

    /** [row] without long-press digits, for letter rows while the number row is shown. */
    fun withoutDigitPopups(row: List<KeyDef>): List<KeyDef> = row.map { key ->
        if (key.popup.none { it.isDigits() }) key else key.copy(popup = key.popup.filterNot { it.isDigits() })
    }

    /**
     * The rows of symbol sheet [sheetId] while the number row is shown, so it has as many rows
     * as the letters: [numberRow] goes on top of a sheet that has no row of digits. A sheet that
     * starts with digits (?123) keeps them and gets a row of symbols it doesn't have itself
     * ([extraSymbols]), so no row repeats on the other symbol page.
     */
    fun symbolSheetRows(layout: KeyboardLayout, sheetId: String, numberRow: List<KeyDef>): List<List<KeyDef>> {
        val rows = layout.sheet(sheetId).rows
        if (rows.isEmpty()) return rows
        if (!isDigitRow(rows.first())) return listOf(numberRow) + rows
        val extra = extraSymbols(rows)
        return if (extra.isEmpty()) rows else listOf(rows.first(), extra) + rows.drop(1)
    }

    /** Up to [EXTRA_ROW_KEYS] of [EXTRA_SYMBOLS] that are not already on [rows], as keys. */
    fun extraSymbols(rows: List<List<KeyDef>>): List<KeyDef> {
        val present = rows.flatten().flatMap { listOfNotNull(it.value) + it.popup }.toSet()
        return EXTRA_SYMBOLS.filter { it !in present }.take(EXTRA_ROW_KEYS).map { KeyDef(KeyType.CHAR, value = it) }
    }

    /** True for a row made only of digit keys. */
    fun isDigitRow(row: List<KeyDef>) = row.isNotEmpty() && row.all { it.type == KeyType.CHAR && it.value?.isDigits() == true }

    private fun String.isDigits() = isNotEmpty() && all { it.isDigit() }

    /** 0 to 9 for a single digit in any script (১ is 1), else null. */
    private fun String.digitValue(): Int? = singleOrNull()?.let { Character.digit(it, 10) }?.takeIf { it >= 0 }

    /** Symbols for the extra row of ?123, most useful first: the ones code and maths need. */
    private val EXTRA_SYMBOLS = listOf("_", "^", "=", "<", ">", "{", "}", "[", "]", "\\", "|", "~", "`", "°", "•")
    private const val EXTRA_ROW_KEYS = 10
}
