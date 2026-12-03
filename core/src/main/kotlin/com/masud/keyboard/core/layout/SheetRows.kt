package com.masud.keyboard.core.layout

/** The rows the keyboard shows for one sheet, with the number row and long-press extras. */
object SheetRows {
    /**
     * The rows of [sheetId] in [layout] for field [variant]. [numberRow] is the number row to
     * show, or null when it is off.
     *
     * - Letters: the number row on top; every letter key offers a symbol when held
     *   ([LongPressSymbols]), and the comma offers punctuation. The number row types digits,
     *   so the letters then don't offer them on a long press.
     * - Symbol sheets: with the number row on, as many rows as the letters
     *   ([NumberRow.symbolSheetRows]).
     */
    fun build(layout: KeyboardLayout, sheetId: String, variant: FieldVariant?, numberRow: List<KeyDef>?): List<List<KeyDef>> {
        if (sheetId != KeyboardLayout.SHEET_LETTERS || layout.kind != LayoutKind.TEXT) {
            val rows = if (numberRow != null && layout.kind == LayoutKind.TEXT) {
                NumberRow.symbolSheetRows(layout, sheetId, numberRow)
            } else {
                layout.sheet(sheetId).rows
            }
            return rows.map { row -> row.map { it.forVariant(variant) } }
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
