package com.masud.keyboard.core.layout

import kotlin.test.Test
import kotlin.test.assertEquals

class NumberRowTest {
    private fun row(vararg digits: String) = digits.map { KeyDef(KeyType.CHAR, it) }
    private val latin = row("1", "2", "3")
    private val bangla = row("১", "২", "৩")
    private val devanagari = row("१", "२", "३")

    @Test
    fun `one other language gives its digit`() {
        assertEquals(listOf(listOf("১"), listOf("২"), listOf("৩")), NumberRow.withOtherDigits(latin, listOf(bangla)).map { it.popup })
        assertEquals(listOf("1"), NumberRow.withOtherDigits(bangla, listOf(latin)).first().popup)
    }

    @Test
    fun `several other languages offer a choice, in the order they are enabled`() {
        assertEquals(listOf("১", "१"), NumberRow.withOtherDigits(latin, listOf(bangla, devanagari, latin)).first().popup)
    }

    @Test
    fun `languages with the same digits add nothing`() {
        assertEquals(emptyList(), NumberRow.withOtherDigits(latin, listOf(latin, latin)).first().popup)
    }

    @Test
    fun `letter keys lose their long-press digits but keep other alternates`() {
        val letters = listOf(KeyDef(KeyType.CHAR, "q", popup = listOf("1")), KeyDef(KeyType.CHAR, "e", popup = listOf("৩", "é", "è")))
        assertEquals(listOf(emptyList(), listOf("é", "è")), NumberRow.withoutDigitPopups(letters).map { it.popup })
    }
}
