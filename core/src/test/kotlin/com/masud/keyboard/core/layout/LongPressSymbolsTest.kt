package com.masud.keyboard.core.layout

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class LongPressSymbolsTest {
    private val english: KeyboardLayout by lazy {
        val dir = System.getProperty("bundledAssetsDir") ?: fail("Run this test through Gradle")
        LayoutLoader.load(File(dir, "layouts/en_qwerty.json").readText(), expectedId = "en_qwerty")
    }

    private fun letterRows() = english.sheet(KeyboardLayout.SHEET_LETTERS).rows.dropLast(1)

    @Test
    fun `every letter key gets a long press`() {
        LongPressSymbols.apply(letterRows()).flatten().filter { it.type == KeyType.CHAR }.forEach {
            assertTrue(it.popup.isNotEmpty(), "No long press on ${it.value}")
        }
    }

    @Test
    fun `the symbol goes after the digit and before the accents`() {
        val top = LongPressSymbols.apply(letterRows()).first()
        assertEquals(listOf("1", "%"), top.first { it.value == "q" }.popup)
        assertEquals(listOf("3", "~", "è"), top.first { it.value == "e" }.popup.take(3))
        val middle = LongPressSymbols.apply(letterRows())[1]
        assertEquals(listOf("@", "à"), middle.first { it.value == "a" }.popup.take(2))
        assertEquals(listOf(")"), middle.first { it.value == "l" }.popup)
    }

    @Test
    fun `positions count character keys only`() {
        val bottom = LongPressSymbols.apply(letterRows())[2]
        assertEquals(listOf("_"), bottom.first { it.value == "z" }.popup)
        assertEquals(listOf("/"), bottom.first { it.value == "m" }.popup)
        assertEquals(emptyList(), bottom.first { it.type == KeyType.SHIFT }.popup)
    }

    @Test
    fun `with the number row the symbol comes first`() {
        val top = LongPressSymbols.apply(letterRows().map(NumberRow::withoutDigitPopups)).first()
        assertEquals(listOf("%"), top.first { it.value == "q" }.popup)
    }

    @Test
    fun `the comma gets punctuation`() {
        val row = LongPressSymbols.withCommaPopup(english.sheet(KeyboardLayout.SHEET_LETTERS).rows.last())
        assertEquals(LongPressSymbols.COMMA, row.first { it.value == "," }.popup)
    }

    @Test
    fun `with the number row every sheet has as many rows as the letters`() {
        val numberRow = english.numberRow
        val letters = english.sheet(KeyboardLayout.SHEET_LETTERS).rows.size + 1
        for (sheet in english.sheets.keys - KeyboardLayout.SHEET_LETTERS) {
            assertEquals(letters, NumberRow.symbolSheetRows(english, sheet, numberRow).size, sheet)
        }
        val symbols = NumberRow.symbolSheetRows(english, "symbols", numberRow)
        assertEquals("1", symbols[0].first().value)
        assertEquals(listOf("_", "^", "=", "<", ">", "{", "}", "[", "]", "\\"), symbols[1].map { it.value })
        val more = NumberRow.symbolSheetRows(english, "symbols_more", numberRow)
        assertEquals("1", more[0].first().value)
        assertEquals("~", more[1].first().value)
    }

    @Test
    fun `with the number row the two symbol pages share no row but the digits`() {
        val symbols = NumberRow.symbolSheetRows(english, "symbols", english.numberRow).drop(1)
        val more = NumberRow.symbolSheetRows(english, "symbols_more", english.numberRow).drop(1)
        val values = { rows: List<List<KeyDef>> -> rows.map { row -> row.map { it.value } } }
        assertTrue(values(symbols).none { it in values(more) }, "A row repeats on both pages")
        assertTrue(symbols[0].mapNotNull { it.value }.none { key -> english.sheet("symbols").rows.flatten().any { it.value == key } })
    }

    @Test
    fun `the first symbol page has percent`() {
        assertTrue(english.sheet("symbols").rows.flatten().any { it.value == "%" })
    }

    @Test
    fun `symbol page digits offer the other languages' digits, with or without the number row`() {
        val bangla = "১২৩৪৫৬৭৮৯০".map { KeyDef(KeyType.CHAR, value = it.toString()) }
        for (numberRow in listOf(null, NumberRow.withOtherDigits(english.numberRow, listOf(bangla)))) {
            val rows = SheetRows.build(english, "symbols", variant = null, numberRow = numberRow, otherDigits = listOf(bangla))
            val one = rows.first().first { it.value == "1" }
            assertEquals(listOf("১"), one.popup, "number row ${if (numberRow == null) "off" else "on"}")
            assertEquals(listOf("০"), rows.first().first { it.value == "0" }.popup)
        }
    }

    @Test
    fun `digits are matched by value, not by position`() {
        val shuffled = listOf("০", "১").map { KeyDef(KeyType.CHAR, value = it) }
        val row = NumberRow.withOtherDigits(english.numberRow, listOf(shuffled))
        assertEquals(listOf("১"), row.first { it.value == "1" }.popup)
        assertEquals(listOf("০"), row.first { it.value == "0" }.popup)
        assertEquals(emptyList(), row.first { it.value == "5" }.popup)
    }
}
