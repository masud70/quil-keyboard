package com.masud.keyboard.core.settings

import com.masud.keyboard.core.theme.KeyboardTheme

/** IDs of the themes bundled in `assets/themes/<id>.json` (FR-40). */
object BuiltInThemes {
    const val LIGHT = "light"
    const val DARK = "dark"
    const val HIGH_CONTRAST = "high_contrast"

    /** Quil's own colours, from the app icon: indigo, with an amber Enter key like the pen nib. */
    const val QUIL_LIGHT = "quil_light"
    const val QUIL_DARK = "quil_dark"

    /** In display order. */
    val all = listOf(LIGHT, DARK, QUIL_LIGHT, QUIL_DARK, "midnight", "forest", "rose", "sand", HIGH_CONTRAST)

    /** Prefix for themes made in the theme editor, so they never clash with built-in IDs. */
    const val CUSTOM_PREFIX = "custom_"
}

/** Built-in plus custom themes, with a safe fallback when a theme ID no longer exists. */
class ThemeCatalog(val builtIn: List<KeyboardTheme>, val custom: List<KeyboardTheme>) {
    val all: List<KeyboardTheme> get() = builtIn + custom

    fun find(id: String): KeyboardTheme? = custom.firstOrNull { it.id == id } ?: builtIn.firstOrNull { it.id == id }

    /** The theme to draw for [selection]; falls back to the built-in light or dark theme. */
    fun resolve(selection: ThemeSelection, systemIsDark: Boolean): KeyboardTheme {
        val fallbackId = if (systemIsDark) BuiltInThemes.DARK else BuiltInThemes.LIGHT
        return find(selection.activeThemeId(systemIsDark)) ?: find(fallbackId) ?: builtIn.first()
    }

    fun isCustom(id: String) = custom.any { it.id == id }
}
