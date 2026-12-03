package com.masud.keyboard.core.input

import com.masud.keyboard.core.layout.BundledLayouts
import com.masud.keyboard.core.layout.FieldVariant
import com.masud.keyboard.core.layout.KeyboardLayout

/** Which layout, sheet and key variant to show for a field. */
data class KeyboardMode(
    val layoutId: String,
    val sheetId: String,
    val variant: FieldVariant? = null,
    val showNumberRow: Boolean = false,
)

object KeyboardModeSelector {
    /**
     * Picks the keyboard for [field] (FR-03). [textLayoutId] is the active language's text layout;
     * [numberRowEnabled] is the user's number-row setting (FR-51).
     */
    fun select(field: FieldInfo, textLayoutId: String, numberRowEnabled: Boolean = false): KeyboardMode =
        when (field.type) {
            FieldType.TEXT -> letters(textLayoutId, null, numberRowEnabled)
            FieldType.EMAIL -> letters(textLayoutId, FieldVariant.EMAIL, numberRowEnabled)
            FieldType.URL -> letters(textLayoutId, FieldVariant.URL, numberRowEnabled)
            // Passwords often mix letters and digits, so the number row is always shown.
            FieldType.PASSWORD -> letters(textLayoutId, null, showNumberRow = true)
            FieldType.NUMBER, FieldType.DATETIME -> KeyboardMode(BundledLayouts.NUMPAD, KeyboardLayout.SHEET_MAIN)
            FieldType.PHONE -> KeyboardMode(BundledLayouts.PHONE, KeyboardLayout.SHEET_MAIN)
        }

    private fun letters(layoutId: String, variant: FieldVariant?, showNumberRow: Boolean) =
        KeyboardMode(layoutId, KeyboardLayout.SHEET_LETTERS, variant, showNumberRow)
}
