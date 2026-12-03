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

    private fun String.isDigits() = isNotEmpty() && all { it.isDigit() }
}
