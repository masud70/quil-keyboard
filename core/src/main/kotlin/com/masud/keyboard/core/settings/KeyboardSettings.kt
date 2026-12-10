package com.masud.keyboard.core.settings

import com.masud.keyboard.core.language.BundledLanguages
import com.masud.keyboard.core.theme.KeyboardTheme
import com.masud.keyboard.core.theme.ThemeValidator
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Everything the user can change, as one typed model (NFR-60: a misspelled setting is a
 * compile error). Stored by the app in a multi-process DataStore so the settings app and the
 * keyboard see changes live.
 */
@Serializable
data class KeyboardSettings(
    val theme: ThemeSelection = ThemeSelection(),
    /** Themes the user created in the theme editor (FR-42). */
    val customThemes: List<KeyboardTheme> = emptyList(),
    val appearance: Appearance = Appearance(),
    val feedback: Feedback = Feedback(),
    val languages: Languages = Languages(),
    val suggestions: Suggestions = Suggestions(),
) {
    /** Clamps every value into its allowed range and drops custom themes that are not valid. */
    fun sanitized(): KeyboardSettings = copy(
        customThemes = customThemes
            .filter { it.id.startsWith(BuiltInThemes.CUSTOM_PREFIX) && ThemeValidator.validate(it).isEmpty() }
            .distinctBy { it.id },
        appearance = appearance.sanitized(),
        feedback = feedback.sanitized(),
        languages = languages.sanitized(),
    )

    /**
     * Adds or replaces a custom theme. With [select], it also becomes the active theme: for the
     * current light/dark mode when following the system.
     */
    fun saveCustomTheme(theme: KeyboardTheme, select: Boolean, systemIsDark: Boolean): KeyboardSettings {
        require(theme.id.startsWith(BuiltInThemes.CUSTOM_PREFIX)) { "Custom theme IDs start with ${BuiltInThemes.CUSTOM_PREFIX}" }
        val problems = ThemeValidator.validate(theme)
        require(problems.isEmpty()) { problems.joinToString() }
        val replaced = customThemes.any { it.id == theme.id }
        val themes = if (replaced) customThemes.map { if (it.id == theme.id) theme else it } else customThemes + theme
        return copy(
            customThemes = themes,
            theme = if (select) this.theme.select(theme.id, systemIsDark) else this.theme,
        )
    }

    /** Removes a custom theme; anything that used it goes back to the built-in default. */
    fun deleteCustomTheme(id: String): KeyboardSettings = copy(
        customThemes = customThemes.filterNot { it.id == id },
        theme = theme.withoutTheme(id),
    )

    /** Background picture files still referred to by a custom theme. */
    fun backgroundFilesInUse(): Set<String> = customThemes.mapNotNullTo(HashSet()) { it.backgroundImage?.file }

    companion object {
        /** Lenient on purpose: settings written by an older or newer version must still load. */
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
        }

        fun decode(text: String): KeyboardSettings =
            json.decodeFromString(serializer(), text).sanitized()

        fun encode(settings: KeyboardSettings): String = json.encodeToString(serializer(), settings)
    }
}

/** Which theme is active (FR-40, FR-41). */
@Serializable
data class ThemeSelection(
    /** Follow the system's light/dark mode (FR-41). */
    val followSystem: Boolean = true,
    /** The theme used when not following the system. */
    val themeId: String = BuiltInThemes.LIGHT,
    val lightThemeId: String = BuiltInThemes.LIGHT,
    val darkThemeId: String = BuiltInThemes.DARK,
) {
    fun activeThemeId(systemIsDark: Boolean): String = when {
        !followSystem -> themeId
        systemIsDark -> darkThemeId
        else -> lightThemeId
    }

    /** Makes [id] the active theme for the current mode. */
    fun select(id: String, systemIsDark: Boolean): ThemeSelection = when {
        !followSystem -> copy(themeId = id)
        systemIsDark -> copy(darkThemeId = id)
        else -> copy(lightThemeId = id)
    }

    /** Replaces every use of [id] with the built-in default for that slot. */
    fun withoutTheme(id: String) = copy(
        themeId = if (themeId == id) BuiltInThemes.LIGHT else themeId,
        lightThemeId = if (lightThemeId == id) BuiltInThemes.LIGHT else lightThemeId,
        darkThemeId = if (darkThemeId == id) BuiltInThemes.DARK else darkThemeId,
    )
}

/** Size and layout options (FR-50 to FR-53). */
@Serializable
data class Appearance(
    /** Keyboard height relative to the default (FR-50). */
    val heightPercent: Int = 100,
    /** Show a row of digits above the letters (FR-51). */
    val numberRow: Boolean = false,
    /** Gap between keys relative to the default (FR-52). */
    val keySpacingPercent: Int = 100,
    /** Key label size relative to the default (FR-52). */
    val labelSizePercent: Int = 100,
    /** Show an enlarged key above the finger while pressing (FR-52). */
    val keyPopup: Boolean = true,
    /** One-handed mode (FR-53). */
    val oneHanded: OneHandedMode = OneHandedMode.OFF,
    /** How round key corners are, relative to the theme's own rounding (FR-46). */
    val cornerPercent: Int = 60,
) {
    fun sanitized() = copy(
        cornerPercent = cornerPercent.coerceIn(CORNER_RANGE),
        heightPercent = heightPercent.coerceIn(HEIGHT_RANGE),
        keySpacingPercent = keySpacingPercent.coerceIn(SPACING_RANGE),
        labelSizePercent = labelSizePercent.coerceIn(LABEL_RANGE),
    )

    companion object {
        val HEIGHT_RANGE = 70..140
        val SPACING_RANGE = 0..200
        val LABEL_RANGE = 70..150
        val CORNER_RANGE = 0..200
    }
}

@Serializable
enum class OneHandedMode {
    @SerialName("off") OFF,
    @SerialName("left") LEFT,
    @SerialName("right") RIGHT,
}

/** Keypress sound and vibration, each with its own strength (FR-54). */
@Serializable
data class Feedback(
    val sound: Boolean = false,
    val soundVolumePercent: Int = 50,
    val vibration: Boolean = true,
    val vibrationStrengthPercent: Int = 40,
) {
    fun sanitized() = copy(
        soundVolumePercent = soundVolumePercent.coerceIn(1, 100),
        vibrationStrengthPercent = vibrationStrengthPercent.coerceIn(1, 100),
    )
}

/** Enabled languages, in switching order, and the one in use (FR-10, FR-11, FR-13). */
@Serializable
data class Languages(
    val enabled: List<String> = listOf(BundledLanguages.ENGLISH),
    val active: String = BundledLanguages.ENGLISH,
    /** Dictionary word suggestions while typing phonetically (FR-23). */
    val phoneticSuggestions: Boolean = true,
    /**
     * Changes whenever a language pack is downloaded, updated or removed (FR-12), so the
     * keyboard, in its own process, knows to reload its languages.
     */
    val packsRevision: Long = 0,
) {
    /** At least one language stays enabled, and the active one is always enabled. */
    fun sanitized(): Languages {
        val list = enabled.distinct().ifEmpty { listOf(BundledLanguages.ENGLISH) }
        return copy(enabled = list, active = if (active in list) active else list.first())
    }

    /** Keeps only languages that [exists]; falls back to English. */
    fun available(exists: (String) -> Boolean): Languages =
        copy(enabled = enabled.filter(exists)).sanitized()

    /** The language [steps] places after the active one, wrapping around (globe key, space swipe). */
    fun switched(steps: Int): Languages {
        val s = sanitized()
        val i = s.enabled.indexOf(s.active)
        return s.copy(active = s.enabled[Math.floorMod(i + steps, s.enabled.size)])
    }

    /** Turns [id] on or off. The last enabled language can't be turned off. */
    fun withEnabled(id: String, on: Boolean): Languages = when {
        on && id !in enabled -> copy(enabled = enabled + id)
        !on && id in enabled && enabled.size > 1 -> copy(enabled = enabled - id).sanitized()
        else -> this
    }

    /**
     * After a downloaded language is installed, updated or removed (FR-12): [enabledId] is turned
     * on, [removedId] off (English takes over if nothing else is left), and [packsRevision] changes
     * so the keyboard reloads its languages.
     */
    fun packsChanged(revision: Long, enabledId: String? = null, removedId: String? = null): Languages {
        var list = enabled
        if (enabledId != null && enabledId !in list) list = list + enabledId
        if (removedId != null) list = (list - removedId).ifEmpty { listOf(BundledLanguages.ENGLISH) }
        return copy(enabled = list, packsRevision = revision).sanitized()
    }
}

/** Word suggestions for directly typed languages (FR-30 to FR-32). */
@Serializable
data class Suggestions(
    /** Completions and corrections in the strip while typing a word (FR-30). */
    val show: Boolean = true,
    /**
     * Space replaces the word with the best suggestion (FR-31): a misspelled word with its
     * correction, and a phonetic word with the dictionary's best match. Backspace undoes it.
     * Off by default: the word stays as typed, and the best suggestion waits in the middle of
     * the strip to be tapped. Stored under a new name, so that the old default (on) saved by
     * earlier versions is dropped once instead of being kept.
     */
    @SerialName("replaceOnSpace")
    val autocorrect: Boolean = false,
    /** After a word, the strip offers likely next words (FR-32). */
    val nextWord: Boolean = true,
    /** Remember new words the user types, to suggest them later (FR-33). Never in password or incognito fields (NFR-11). */
    val learnWords: Boolean = true,
)
