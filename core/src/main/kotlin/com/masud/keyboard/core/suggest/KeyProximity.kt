package com.masud.keyboard.core.suggest

import com.masud.keyboard.core.layout.KeyType
import com.masud.keyboard.core.layout.KeyboardLayout
import kotlin.math.hypot

/**
 * Which letters sit next to each other on the keyboard, so a slip onto a neighbouring key costs
 * less than any other wrong letter when correcting a word (FR-30, FR-31).
 */
class KeyProximity private constructor(private val centres: Map<Char, Pair<Float, Float>>) {

    /** True when [a] and [b] are different keys that touch, including diagonally. */
    fun areNeighbours(a: Char, b: Char): Boolean {
        if (a == b) return false
        val (ax, ay) = centres[a] ?: return false
        val (bx, by) = centres[b] ?: return false
        return hypot(ax - bx, ay - by) <= NEIGHBOUR_DISTANCE
    }

    companion object {
        /** Diagonal neighbours are 1.1 to 1.4 key widths apart (rows are offset); the next key but one is 2. */
        private const val NEIGHBOUR_DISTANCE = 1.5f

        /** From rows of letters with each row's left offset in key widths. */
        fun fromRows(rows: List<Pair<String, Float>>): KeyProximity = KeyProximity(
            buildMap {
                rows.forEachIndexed { y, (letters, offset) ->
                    letters.forEachIndexed { x, c -> put(c, offset + x + 0.5f to y.toFloat()) }
                }
            },
        )

        /** From a layout's letters sheet, using the real key widths and spacers. */
        fun fromLayout(layout: KeyboardLayout): KeyProximity {
            val sheet = layout.sheets[KeyboardLayout.SHEET_LETTERS] ?: return fromRows(emptyList())
            val centres = mutableMapOf<Char, Pair<Float, Float>>()
            sheet.rows.forEachIndexed { y, row ->
                var x = 0f
                for (key in row) {
                    val value = key.value
                    if (key.type == KeyType.CHAR && value != null && value.length == 1 && value[0].isLetter()) {
                        centres[value[0].lowercaseChar()] = x + key.width / 2 to y.toFloat()
                    }
                    x += key.width
                }
            }
            return KeyProximity(centres)
        }

        val QWERTY: KeyProximity = fromRows(listOf("qwertyuiop" to 0f, "asdfghjkl" to 0.5f, "zxcvbnm" to 1.5f))
    }
}
