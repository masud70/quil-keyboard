package com.masud.keyboard.core.theme

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class ThemeException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Parses, validates and writes theme files. */
object ThemeLoader {
    // Strict: unknown or misspelled properties are errors.
    private val strictJson = Json {
        ignoreUnknownKeys = false
        isLenient = false
    }

    /** Canonical file format: pretty-printed, defaults written out, so files round-trip unchanged. */
    private val writer = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        encodeDefaults = true
    }

    fun parse(text: String): KeyboardTheme =
        try {
            strictJson.decodeFromString(KeyboardTheme.serializer(), text)
        } catch (e: SerializationException) {
            throw ThemeException("Malformed theme: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw ThemeException("Malformed theme: ${e.message}", e)
        }

    /** Parses and validates; throws [ThemeException] listing every problem. */
    fun load(text: String, expectedId: String? = null): KeyboardTheme {
        val theme = parse(text)
        val problems = ThemeValidator.validate(theme, expectedId)
        if (problems.isNotEmpty()) {
            throw ThemeException("Invalid theme '${theme.id}':\n" + problems.joinToString("\n") { "  - $it" })
        }
        return theme
    }

    /** Writes [theme] in the canonical format (FR-45 export, and the round-trip check). */
    fun write(theme: KeyboardTheme): String = writer.encodeToString(KeyboardTheme.serializer(), theme) + "\n"
}

object ThemeValidator {
    private val ID_PATTERN = Regex("[a-z][a-z0-9_]*")
    private val FILE_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9_.-]*")

    fun validate(theme: KeyboardTheme, expectedId: String? = null): List<String> {
        val problems = mutableListOf<String>()
        if (theme.schemaVersion != THEME_SCHEMA_VERSION) {
            problems += "schemaVersion ${theme.schemaVersion} is not supported (expected $THEME_SCHEMA_VERSION)"
        }
        if (!ID_PATTERN.matches(theme.id)) problems += "id '${theme.id}' must be lower_snake_case"
        if (expectedId != null && theme.id != expectedId) {
            problems += "id '${theme.id}' does not match file name '$expectedId'"
        }
        if (theme.name.isBlank()) problems += "name must not be blank"
        if (theme.cornerRadiusDp !in 0f..KeyboardTheme.MAX_CORNER_RADIUS_DP) {
            problems += "cornerRadiusDp must be between 0 and ${KeyboardTheme.MAX_CORNER_RADIUS_DP}"
        }
        if (theme.keyBorderWidthDp !in 0f..KeyboardTheme.MAX_BORDER_WIDTH_DP) {
            problems += "keyBorderWidthDp must be between 0 and ${KeyboardTheme.MAX_BORDER_WIDTH_DP}"
        }
        if (ThemeFonts.find(theme.font) == null) {
            problems += "font '${theme.font}' is not one of ${ThemeFonts.all.map { it.id }}"
        }
        theme.backgroundImage?.let { image ->
            if (!FILE_PATTERN.matches(image.file) || ".." in image.file) {
                problems += "backgroundImage.file '${image.file}' must be a plain file name"
            }
            if (image.dim !in 0f..BackgroundImage.MAX_DIM) {
                problems += "backgroundImage.dim must be between 0 and ${BackgroundImage.MAX_DIM}"
            }
        }
        return problems
    }
}
