package com.masud.keyboard.core.settings

import com.masud.keyboard.core.theme.BackgroundImage
import com.masud.keyboard.core.theme.KeyboardTheme
import com.masud.keyboard.core.theme.ThemeColor
import com.masud.keyboard.core.theme.ThemeColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KeyboardSettingsTest {

    private fun theme(id: String, bg: String = "#000000"): KeyboardTheme {
        val c = ThemeColor.parse(bg)
        return KeyboardTheme(id = id, name = id, colors = ThemeColors(c, c, c, c, c, c, c, c, c, c))
    }

    @Test
    fun `settings round-trip with custom themes`() {
        val settings = KeyboardSettings(
            theme = ThemeSelection(followSystem = false, themeId = "custom_1"),
            customThemes = listOf(theme("custom_1").copy(backgroundImage = BackgroundImage("a.jpg", 0.5f))),
            appearance = Appearance(heightPercent = 120, numberRow = true, oneHanded = OneHandedMode.LEFT),
            feedback = Feedback(sound = true, soundVolumePercent = 80),
        )
        assertEquals(settings, KeyboardSettings.decode(KeyboardSettings.encode(settings)))
    }

    @Test
    fun `out-of-range values are clamped`() {
        val text = """{"appearance":{"heightPercent":999,"labelSizePercent":1},"feedback":{"soundVolumePercent":0}}"""
        val settings = KeyboardSettings.decode(text)
        assertEquals(Appearance.HEIGHT_RANGE.last, settings.appearance.heightPercent)
        assertEquals(Appearance.LABEL_RANGE.first, settings.appearance.labelSizePercent)
        assertEquals(1, settings.feedback.soundVolumePercent)
    }

    @Test
    fun `settings from another version still load`() {
        val text = """{"appearance":{"numberRow":true,"oneHanded":"diagonal","futureOption":42},"somethingNew":{}}"""
        val settings = KeyboardSettings.decode(text)
        assertEquals(true, settings.appearance.numberRow)
        assertEquals(OneHandedMode.OFF, settings.appearance.oneHanded)
    }

    @Test
    fun `follow system picks light or dark theme (FR-41)`() {
        val selection = ThemeSelection(followSystem = true, lightThemeId = "rose", darkThemeId = "midnight")
        assertEquals("rose", selection.activeThemeId(systemIsDark = false))
        assertEquals("midnight", selection.activeThemeId(systemIsDark = true))
        assertEquals("sand", selection.copy(followSystem = false, themeId = "sand").activeThemeId(systemIsDark = true))
    }

    @Test
    fun `missing theme falls back to built-in light or dark`() {
        val catalog = ThemeCatalog(builtIn = listOf(theme("light"), theme("dark")), custom = listOf(theme("custom_1")))
        val gone = ThemeSelection(followSystem = false, themeId = "custom_deleted")
        assertEquals("dark", catalog.resolve(gone, systemIsDark = true).id)
        assertEquals("light", catalog.resolve(gone, systemIsDark = false).id)
        assertEquals("custom_1", catalog.resolve(gone.copy(themeId = "custom_1"), systemIsDark = false).id)
    }

    @Test
    fun `saving a new custom theme selects it for the current mode`() {
        val followSystem = KeyboardSettings().saveCustomTheme(theme("custom_a"), select = true, systemIsDark = true)
        assertEquals(listOf("custom_a"), followSystem.customThemes.map { it.id })
        assertEquals("custom_a", followSystem.theme.darkThemeId)
        assertEquals(BuiltInThemes.LIGHT, followSystem.theme.lightThemeId)

        val fixed = KeyboardSettings(theme = ThemeSelection(followSystem = false))
            .saveCustomTheme(theme("custom_a"), select = true, systemIsDark = false)
        assertEquals("custom_a", fixed.theme.themeId)
    }

    @Test
    fun `saving an existing custom theme replaces it in place`() {
        val settings = KeyboardSettings(customThemes = listOf(theme("custom_a"), theme("custom_b")))
        val edited = theme("custom_a", bg = "#FFFFFF")
        val saved = settings.saveCustomTheme(edited, select = false, systemIsDark = false)
        assertEquals(listOf(edited, theme("custom_b")), saved.customThemes)
        assertEquals(settings.theme, saved.theme)
    }

    @Test
    fun `invalid or built-in ids cannot be saved as custom themes`() {
        assertFailsWith<IllegalArgumentException> {
            KeyboardSettings().saveCustomTheme(theme("light"), select = false, systemIsDark = false)
        }
        assertFailsWith<IllegalArgumentException> {
            KeyboardSettings().saveCustomTheme(theme("custom_a").copy(name = " "), select = false, systemIsDark = false)
        }
    }

    @Test
    fun `deleting a custom theme resets every slot that used it`() {
        val settings = KeyboardSettings(
            theme = ThemeSelection(followSystem = true, themeId = "custom_a", lightThemeId = "custom_a", darkThemeId = "custom_a"),
            customThemes = listOf(theme("custom_a").copy(backgroundImage = BackgroundImage("a.jpg"))),
        )
        val deleted = settings.deleteCustomTheme("custom_a")
        assertEquals(emptyList(), deleted.customThemes)
        assertEquals(ThemeSelection(followSystem = true), deleted.theme)
        assertEquals(setOf("a.jpg"), settings.backgroundFilesInUse())
        assertEquals(emptySet(), deleted.backgroundFilesInUse())
    }

    @Test
    fun `invalid and duplicate custom themes are dropped on load`() {
        val good = theme("custom_a")
        val settings = KeyboardSettings(customThemes = listOf(good, good.copy(name = "dup"), theme("custom_b").copy(cornerRadiusDp = 99f)))
        assertEquals(listOf(good), KeyboardSettings.decode(KeyboardSettings.encode(settings)).customThemes)
    }
}
