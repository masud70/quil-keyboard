package com.masud.keyboard.core.layout

/** The rows the keyboard shows for one sheet, with the number row and long-press extras. */
object SheetRows {
    /**
     * The rows of [sheetId] in [layout] for field [variant]. [numberRow] is the number row to
     * show, or null when it is off. [otherDigits] are the number rows of the user's other
     * languages, whose digits each digit key offers on a long press.
     *
     * - Letters: the number row on top; every letter key offers a symbol when held
     *   ([LongPressSymbols]), and the comma offers punctuation. The number row types digits,
     *   so the letters then don't offer them on a long press.
     * - Symbol sheets: with the number row on, as many rows as the letters
     *   ([NumberRow.symbolSheetRows]). Their digits offer the other languages' digits too,
     *   whether the number row is on or off.
     */
    fun build(
        layout: KeyboardLayout,
        sheetId: String,
        variant: FieldVariant?,
        numberRow: List<KeyDef>?,
        otherDigits: List<List<KeyDef>> = emptyList(),
    ): List<List<KeyDef>> {
        if (sheetId != KeyboardLayout.SHEET_LETTERS || layout.kind != LayoutKind.TEXT) {
            val text = layout.kind == LayoutKind.TEXT
            val rows = if (numberRow != null && text) {
                NumberRow.symbolSheetRows(layout, sheetId, numberRow)
            } else {
                layout.sheet(sheetId).rows
            }
            // The layout's own number row too: a symbol page may show other digits than it.
            val digitSources = listOf(layout.numberRow) + otherDigits
            return rows.map { row ->
                val keys = row.map { it.forVariant(variant) }
                if (text && NumberRow.isDigitRow(keys)) NumberRow.withOtherDigits(keys, digitSources) else keys
            }
        }
        val keys = layout.sheet(sheetId).rows.map { row -> row.map { it.forVariant(variant) } }
        val letters = keys.dropLast(1).map { if (numberRow != null) NumberRow.withoutDigitPopups(it) else it }
        return buildList {
            numberRow?.let(::add)
            addAll(LongPressSymbols.apply(letters))
            keys.lastOrNull()?.let { add(LongPressSymbols.withCommaPopup(it)) }
        }
    }
}
