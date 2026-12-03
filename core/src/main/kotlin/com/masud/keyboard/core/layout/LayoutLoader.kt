package com.masud.keyboard.core.layout

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class LayoutException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Parses and validates layout files. Every bundled or downloaded layout goes through [load]. */
object LayoutLoader {
    // Strict on purpose: an unknown (e.g. misspelled) property is an error, not silently ignored.
    private val json = Json {
        ignoreUnknownKeys = false
        isLenient = false
    }

    /** Parses [text] without semantic validation. Throws [LayoutException] on malformed input. */
    fun parse(text: String): KeyboardLayout =
        try {
            json.decodeFromString(KeyboardLayout.serializer(), text)
        } catch (e: SerializationException) {
            throw LayoutException("Malformed layout: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw LayoutException("Malformed layout: ${e.message}", e)
        }

    /**
     * Parses and validates [text]. [expectedId], when given, must match the layout's `id`
     * (bundled files are named `<id>.json`). Throws [LayoutException] listing every problem.
     */
    fun load(text: String, expectedId: String? = null): KeyboardLayout {
        val layout = parse(text)
        val problems = LayoutValidator.validate(layout, expectedId)
        if (problems.isNotEmpty()) {
            throw LayoutException(
                "Invalid layout '${layout.id}':\n" + problems.joinToString("\n") { "  - $it" },
            )
        }
        return layout
    }
}
