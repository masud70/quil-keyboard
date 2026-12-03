package com.masud.keyboard.core.theme

import kotlinx.serialization.Serializable

/** The theme file format version this build understands. */
const val THEME_SCHEMA_VERSION = 1

/**
 * A keyboard theme (FR-40 to FR-44). Built-in themes are JSON files in `assets/themes/`;
 * custom themes are stored in the settings. See `docs/theme-format.md`.
 */
@Serializable
data class KeyboardTheme(
    val schemaVersion: Int = THEME_SCHEMA_VERSION,
    val id: String,
    val name: String,
    val colors: ThemeColors,
    /** Width of the key outline; 0 means no border. */
    val keyBorderWidthDp: Float = 0f,
    val cornerRadiusDp: Float = 6f,
    /** One of [ThemeFonts.all]. */
    val font: String = ThemeFonts.SYSTEM,
    val backgroundImage: BackgroundImage? = null,
) {
    companion object {
        const val MAX_CORNER_RADIUS_DP = 24f
        const val MAX_BORDER_WIDTH_DP = 4f
    }
}

@Serializable
data class ThemeColors(
    val background: ThemeColor,
    val key: ThemeColor,
    val functionKey: ThemeColor,
    val keyPressed: ThemeColor,
    val label: ThemeColor,
    val hint: ThemeColor,
    val accent: ThemeColor,
    val accentLabel: ThemeColor,
    val popupBackground: ThemeColor,
    val keyBorder: ThemeColor,
)

/** A picture behind the keys (FR-43), stored in the app's private files. */
@Serializable
data class BackgroundImage(
    /** File name inside the app's `backgrounds/` folder; no path separators. */
    val file: String,
    /** Darkening over the image so keys stay readable: 0 (none) to 0.9. */
    val dim: Float = 0.3f,
) {
    companion object {
        const val MAX_DIM = 0.9f
    }
}

/** Fonts for key labels (FR-44). Bundled fonts live in `assets/fonts/`. */
object ThemeFonts {
    const val SYSTEM = "system"
    const val SERIF = "serif"
    const val MONOSPACE = "monospace"
    const val HIND_SILIGURI = "hind_siliguri"
    const val NOTO_SANS_BENGALI = "noto_sans_bengali"

    data class Font(val id: String, val displayName: String, val assetPath: String?)

    val all = listOf(
        Font(SYSTEM, "System default", null),
        Font(SERIF, "Serif", null),
        Font(MONOSPACE, "Monospace", null),
        Font(HIND_SILIGURI, "Hind Siliguri (Bangla)", "fonts/hind_siliguri.ttf"),
        Font(NOTO_SANS_BENGALI, "Noto Sans Bengali (Bangla)", "fonts/noto_sans_bengali.ttf"),
    )

    fun find(id: String): Font? = all.firstOrNull { it.id == id }
}
