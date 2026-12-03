package com.masud.keyboard.core.input

/** What kind of text field has focus, reduced from Android's EditorInfo (FR-03). */
enum class FieldType { TEXT, EMAIL, URL, PASSWORD, NUMBER, PHONE, DATETIME }

/** What the Enter key does in the focused field (FR-01). */
enum class EnterAction { NEWLINE, DONE, GO, SEARCH, SEND, NEXT, PREVIOUS }

data class FieldInfo(
    val type: FieldType = FieldType.TEXT,
    val enterAction: EnterAction = EnterAction.NEWLINE,
    /**
     * NFR-11: true for password fields and when the app asks for no personalised learning
     * (incognito). Suggestion and learning code must not record anything while this is set.
     */
    val noPersonalizedLearning: Boolean = false,
)
