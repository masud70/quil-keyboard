package com.masud.keyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.masud.keyboard.core.input.EnterAction
import com.masud.keyboard.core.input.FieldInfo
import com.masud.keyboard.core.input.FieldType

/**
 * Reduces Android's EditorInfo flags to a [FieldInfo] (FR-01, FR-03, NFR-11). Takes the raw
 * ints so it can be unit-tested on the JVM.
 */
object EditorInfoMapper {

    fun map(inputType: Int, imeOptions: Int): FieldInfo {
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        val isNumberPassword = inputClass == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD

        val type = when (inputClass) {
            InputType.TYPE_CLASS_NUMBER -> FieldType.NUMBER
            InputType.TYPE_CLASS_PHONE -> FieldType.PHONE
            InputType.TYPE_CLASS_DATETIME -> FieldType.DATETIME
            InputType.TYPE_CLASS_TEXT -> when (variation) {
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> FieldType.EMAIL
                InputType.TYPE_TEXT_VARIATION_URI -> FieldType.URL
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> FieldType.PASSWORD
                else -> FieldType.TEXT
            }
            // TYPE_NULL: the app wants raw key events (e.g. a terminal); show the text keyboard.
            else -> FieldType.TEXT
        }

        val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val enterAction = if (noEnterAction) {
            EnterAction.NEWLINE
        } else {
            when (imeOptions and EditorInfo.IME_MASK_ACTION) {
                EditorInfo.IME_ACTION_DONE -> EnterAction.DONE
                EditorInfo.IME_ACTION_GO -> EnterAction.GO
                EditorInfo.IME_ACTION_SEARCH -> EnterAction.SEARCH
                EditorInfo.IME_ACTION_SEND -> EnterAction.SEND
                EditorInfo.IME_ACTION_NEXT -> EnterAction.NEXT
                EditorInfo.IME_ACTION_PREVIOUS -> EnterAction.PREVIOUS
                else -> EnterAction.NEWLINE
            }
        }

        val incognito = (imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        return FieldInfo(
            type = type,
            enterAction = enterAction,
            noPersonalizedLearning = incognito || type == FieldType.PASSWORD || isNumberPassword,
        )
    }
}
