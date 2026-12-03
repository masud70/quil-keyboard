package com.masud.keyboard.core.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ThemeLoaderTest {

    private val colors = ThemeColors(
        background = ThemeColor.parse("#E8EAED"),
        key = ThemeColor.parse("#FFFFFF"),
        functionKey = ThemeColor.parse("#D2D5DA"),
        keyPressed = ThemeColor.parse("#B9BDC4"),
        label = ThemeColor.parse("#1F1F1F"),
        hint = ThemeColor.parse("#5F6368"),
        accent = ThemeColor.parse("#1B6B50"),
        accentLabel = ThemeColor.parse("#FFFFFF"),
        popupBackground = ThemeColor.parse("#FFFFFF"),
        keyBorder = ThemeColor.parse("#80C4C7CC"),
    )
    private val theme = KeyboardTheme(id = "test", name = "Test", colors = colors)

    @Test
    fun `colours parse in short and long form`() {
        assertEquals(0xFF112233.toInt(), ThemeColor.parse("#112233").argb)
        assertEquals(0x80112233.toInt(), ThemeColor.parse("#80112233").argb)
        assertEquals("#112233", ThemeColor.parse("#FF112233").toHex())
        assertEquals("#80112233", ThemeColor.parse("#80112233").toHex())
    }

    @Test
    fun `bad colours fail`() {
        for (bad in listOf("112233", "#12345", "#GG0000", "red")) {
            assertFailsWith<IllegalArgumentException>(bad) { ThemeColor.parse(bad) }
        }
    }

    @Test
    fun `contrast ratio matches WCAG`() {
        assertEquals(21.0, ThemeColor.contrast(ThemeColor.parse("#000000"), ThemeColor.parse("#FFFFFF")), 0.01)
        assertEquals(1.0, ThemeColor.contrast(ThemeColor.parse("#777777"), ThemeColor.parse("#777777")), 0.01)
    }

    @Test
    fun `themes round-trip unchanged through write and load`() {
        val withImage = theme.copy(
            keyBorderWidthDp = 1.5f,
            cornerRadiusDp = 12f,
            font = ThemeFonts.HIND_SILIGURI,
            backgroundImage = BackgroundImage(file = "bg_1.jpg", dim = 0.4f),
        )
        for (t in listOf(theme, withImage)) {
            val text = ThemeLoader.write(t)
            val loaded = ThemeLoader.load(text)
            assertEquals(t, loaded)
            assertEquals(text, ThemeLoader.write(loaded))
        }
    }

    @Test
    fun `misspelled property fails`() {
        val text = ThemeLoader.write(theme).replace("\"cornerRadiusDp\"", "\"cornerRadius\"")
        assertFailsWith<ThemeException> { ThemeLoader.load(text) }
    }

    @Test
    fun `bad colour in a file fails`() {
        val text = ThemeLoader.write(theme).replace("\"#1F1F1F\"", "\"#1F1F1\"")
        assertFailsWith<ThemeException> { ThemeLoader.load(text) }
    }

    @Test
    fun `validator checks ranges, font and image file`() {
        val bad = theme.copy(
            id = "Bad Id",
            cornerRadiusDp = 99f,
            keyBorderWidthDp = -1f,
            font = "comic_sans",
            backgroundImage = BackgroundImage(file = "../secret", dim = 2f),
        )
        val problems = ThemeValidator.validate(bad)
        for (fragment in listOf("id", "cornerRadiusDp", "keyBorderWidthDp", "font", "backgroundImage.file", "backgroundImage.dim")) {
            assertTrue(problems.any { fragment in it }, "Expected a problem about $fragment in $problems")
        }
    }
}
