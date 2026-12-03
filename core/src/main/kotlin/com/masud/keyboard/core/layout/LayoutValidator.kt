package com.masud.keyboard.core.layout

/**
 * Semantic checks the JSON parser cannot express: required sheets and keys, sheet links,
 * and per-key-type rules. Returns a list of human-readable problems; empty means valid.
 */
object LayoutValidator {
    private val ID_PATTERN = Regex("[a-z][a-z0-9_]*")
    private const val MAX_KEY_WIDTH = 10f

    fun validate(layout: KeyboardLayout, expectedId: String? = null): List<String> {
        val problems = mutableListOf<String>()

        if (layout.schemaVersion != LAYOUT_SCHEMA_VERSION) {
            problems += "schemaVersion ${layout.schemaVersion} is not supported (expected $LAYOUT_SCHEMA_VERSION)"
        }
        if (!ID_PATTERN.matches(layout.id)) {
            problems += "id '${layout.id}' must be lower_snake_case"
        }
        if (expectedId != null && layout.id != expectedId) {
            problems += "id '${layout.id}' does not match file name '$expectedId'"
        }
        if (layout.name.isBlank()) problems += "name must not be blank"
        if (layout.locale.isBlank()) problems += "locale must not be blank"

        val requiredSheet = when (layout.kind) {
            LayoutKind.TEXT -> KeyboardLayout.SHEET_LETTERS
            LayoutKind.NUMERIC, LayoutKind.PHONE -> KeyboardLayout.SHEET_MAIN
        }
        if (requiredSheet !in layout.sheets) {
            problems += "missing required sheet '$requiredSheet'"
        }

        for ((sheetId, sheet) in layout.sheets) {
            if (sheet.rows.isEmpty()) problems += "sheet '$sheetId' has no rows"
            sheet.rows.forEachIndexed { r, row ->
                if (row.isEmpty()) problems += "sheet '$sheetId' row ${r + 1} is empty"
                row.forEachIndexed { k, key ->
                    validateKey(key, "sheet '$sheetId' row ${r + 1} key ${k + 1}", layout, problems, nested = false)
                }
            }

            val types = sheet.rows.flatten().map { it.type }.toSet()
            val required = buildList {
                add(KeyType.BACKSPACE)
                add(KeyType.ENTER)
                if (layout.kind == LayoutKind.TEXT) add(KeyType.SPACE)
                // Scripts without capitals (Arabic, Hebrew, Georgian) leave shift out.
                if (sheetId == KeyboardLayout.SHEET_LETTERS && sheet.rows.flatten().any { it.hasCase() }) add(KeyType.SHIFT)
            }
            for (type in required) {
                if (type !in types) problems += "sheet '$sheetId' has no ${type.name.lowercase()} key"
            }
        }

        if (layout.numberRow.isNotEmpty() && layout.kind != LayoutKind.TEXT) {
            problems += "numberRow is only allowed in text layouts"
        }
        layout.numberRow.forEachIndexed { k, key ->
            validateKey(key, "numberRow key ${k + 1}", layout, problems, nested = false)
        }

        return problems
    }

    private fun KeyDef.hasCase(): Boolean {
        val text = value ?: return false
        return type == KeyType.CHAR && text.uppercase() != text.lowercase()
    }

    private fun validateKey(
        key: KeyDef,
        where: String,
        layout: KeyboardLayout,
        problems: MutableList<String>,
        nested: Boolean,
    ) {
        if (!(key.width > 0f && key.width <= MAX_KEY_WIDTH)) {
            problems += "$where: width ${key.width} must be > 0 and <= $MAX_KEY_WIDTH"
        }

        when (key.type) {
            KeyType.CHAR -> if (key.value.isNullOrEmpty()) problems += "$where: char key needs a non-empty value"
            KeyType.SHEET -> when {
                key.target == null -> problems += "$where: sheet key needs a target"
                key.target !in layout.sheets -> problems += "$where: target sheet '${key.target}' does not exist"
            }
            else -> Unit
        }

        if (key.type != KeyType.CHAR && key.value != null) {
            problems += "$where: only char keys can have a value"
        }
        if (key.type != KeyType.SHEET && key.target != null) {
            problems += "$where: only sheet keys can have a target"
        }
        if (key.type != KeyType.CHAR && key.popup.isNotEmpty()) {
            problems += "$where: only char keys can have a popup"
        }
        if (key.popup.any { it.isEmpty() }) {
            problems += "$where: popup entries must not be empty"
        }
        if (key.type == KeyType.SPACER && key.label != null) {
            problems += "$where: spacer keys cannot have a label"
        }

        if (nested && key.variants.isNotEmpty()) {
            problems += "$where: variants cannot be nested"
        }
        for ((variant, replacement) in key.variants) {
            validateKey(replacement, "$where variant '${variant.name.lowercase()}'", layout, problems, nested = true)
        }
    }
}
