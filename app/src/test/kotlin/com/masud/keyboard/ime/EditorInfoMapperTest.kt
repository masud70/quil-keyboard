package com.masud.keyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.masud.keyboard.core.input.EnterAction
import com.masud.keyboard.core.input.FieldType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Uses only compile-time constants from android.jar, so it runs on the plain JVM.
class EditorInfoMapperTest {

    private val text = InputType.TYPE_CLASS_TEXT

    private fun map(inputType: Int, imeOptions: Int = 0) = EditorInfoMapper.map(inputType, imeOptions)

    @Test
    fun `field types (FR-03)`() {
        assertEquals(FieldType.TEXT, map(text).type)
        assertEquals(FieldType.EMAIL, map(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS).type)
        assertEquals(FieldType.EMAIL, map(text or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS).type)
        assertEquals(FieldType.URL, map(text or InputType.TYPE_TEXT_VARIATION_URI).type)
        assertEquals(FieldType.PASSWORD, map(text or InputType.TYPE_TEXT_VARIATION_PASSWORD).type)
        assertEquals(FieldType.PASSWORD, map(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD).type)
        assertEquals(FieldType.PASSWORD, map(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD).type)
        assertEquals(FieldType.NUMBER, map(InputType.TYPE_CLASS_NUMBER).type)
        assertEquals(FieldType.PHONE, map(InputType.TYPE_CLASS_PHONE).type)
        assertEquals(FieldType.DATETIME, map(InputType.TYPE_CLASS_DATETIME).type)
        assertEquals(FieldType.TEXT, map(InputType.TYPE_NULL).type)
    }

    @Test
    fun `enter key follows the field action (FR-01)`() {
        assertEquals(EnterAction.SEARCH, map(text, EditorInfo.IME_ACTION_SEARCH).enterAction)
        assertEquals(EnterAction.SEND, map(text, EditorInfo.IME_ACTION_SEND).enterAction)
        assertEquals(EnterAction.NEXT, map(text, EditorInfo.IME_ACTION_NEXT).enterAction)
        assertEquals(EnterAction.DONE, map(text, EditorInfo.IME_ACTION_DONE).enterAction)
        assertEquals(EnterAction.GO, map(text, EditorInfo.IME_ACTION_GO).enterAction)
        assertEquals(EnterAction.NEWLINE, map(text, EditorInfo.IME_ACTION_UNSPECIFIED).enterAction)
    }

    @Test
    fun `no-enter-action flag gives a newline key`() {
        val options = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        assertEquals(EnterAction.NEWLINE, map(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, options).enterAction)
    }

    @Test
    fun `no learning in password or incognito fields (NFR-11)`() {
        assertFalse(map(text).noPersonalizedLearning)
        assertTrue(map(text or InputType.TYPE_TEXT_VARIATION_PASSWORD).noPersonalizedLearning)
        assertTrue(map(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD).noPersonalizedLearning)
        assertTrue(map(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING).noPersonalizedLearning)
    }
}
