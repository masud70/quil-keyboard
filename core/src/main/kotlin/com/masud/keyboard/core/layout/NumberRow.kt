package com.masud.keyboard.core.layout

/**
 * The number row (FR-51) and the digits of the user's other languages.
 *
 * With the number row shown, each digit's long press offers the same digit in the other enabled
 * languages that write digits differently: ১ for 1 when Bangla is enabled, 1 for ১ in Bangla.
 * With one such language that is the only option; with several, the popup lets the user choose.
 * The letter rows then drop their long-press digits, which the number row already types.
 */
object NumberRow {
    /**
     * [row] with each digit's popup set to the matching digit of [others]: the number rows of
     * the other enabled languages, in the order they are enabled.
     */
    fun withOtherDigits(row: List<KeyDef>, others: List<List<KeyDef>>): List<KeyDef> = row.mapIndexed { i, key ->
        val own = key.value ?: return@mapIndexed key
        val digits = others.mapNotNull { other -> other.getOrNull(i)?.value }
            .filter { it != own && it.isDigits() }
            .distinct()
        key.copy(popup = digits)
    }

    /** [row] without long-press digits, for letter rows while the number row is shown. */
    fun withoutDigitPopups(row: List<KeyDef>): List<KeyDef> = row.map { key ->
        if (key.popup.none { it.isDigits() }) key else key.copy(popup = key.popup.filterNot { it.isDigits() })
    }

    /**
     * The rows of symbol sheet [sheetId] while the number row is shown, so it has as many rows
     * as the letters: [numberRow] goes on top of a sheet that has no row of digits. A sheet that
     * starts with digits (?123) keeps them and gets the first row of another symbol sheet (=\<)
     * as well.
     */
    fun symbolSheetRows(layout: KeyboardLayout, sheetId: String, numberRow: List<KeyDef>): List<List<KeyDef>> {
        val rows = layout.sheet(sheetId).rows
        if (rows.isEmpty()) return rows
        if (!rows.first().isDigitRow()) return listOf(numberRow) + rows
        val extra = layout.sheets
            .filterKeys { it != sheetId && it != KeyboardLayout.SHEET_LETTERS }
            .values.mapNotNull { it.rows.firstOrNull() }
            .firstOrNull { !it.isDigitRow() }
            ?: return rows
        return listOf(rows.first(), extra) + rows.drop(1)
    }

    private fun List<KeyDef>.isDigitRow() = isNotEmpty() && all { it.type == KeyType.CHAR && it.value?.isDigits() == true }

    private fun String.isDigits() = isNotEmpty() && all { it.isDigit() }
}
