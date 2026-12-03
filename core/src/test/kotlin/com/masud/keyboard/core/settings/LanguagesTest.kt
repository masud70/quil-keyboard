package com.masud.keyboard.core.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class LanguagesTest {

    @Test
    fun `English is enabled by default, other languages are downloaded (FR-10)`() {
        assertEquals(listOf("en"), KeyboardSettings().languages.enabled)
        assertEquals("en", KeyboardSettings().languages.active)
    }

    @Test
    fun `switching cycles through enabled languages in both directions`() {
        val langs = Languages(listOf("en", "bn", "hi"), active = "en")
        assertEquals("bn", langs.switched(1).active)
        assertEquals("hi", langs.switched(-1).active)
        assertEquals("en", langs.switched(3).active)
    }

    @Test
    fun `the last language cannot be disabled and the active one stays enabled`() {
        val one = Languages(listOf("bn"), active = "bn")
        assertEquals(one, one.withEnabled("bn", on = false))
        val two = Languages(listOf("en", "bn"), active = "bn").withEnabled("bn", on = false)
        assertEquals(Languages(listOf("en"), "en"), two)
    }

    @Test
    fun `stored settings with unknown or missing languages repair themselves`() {
        assertEquals(Languages(listOf("en"), "en"), Languages(emptyList(), "xx").sanitized())
        assertEquals(Languages(listOf("en"), "en"), Languages(listOf("en", "zz"), "zz").available { it == "en" })
        val decoded = KeyboardSettings.decode("""{"languages":{"enabled":["bn","bn"],"active":"fr"}}""")
        assertEquals(Languages(listOf("bn"), "bn"), decoded.languages)
    }

    @Test
    fun `downloaded languages are turned on when installed and off when removed`() {
        val start = Languages(enabled = listOf("fr"), active = "fr")
        val added = Languages().packsChanged(revision = 5, enabledId = "fr")
        assertEquals(listOf("en", "fr"), added.enabled)
        assertEquals(5L, added.packsRevision)
        val removed = start.packsChanged(revision = 6, removedId = "fr")
        assertEquals(listOf("en"), removed.enabled)
        assertEquals("en", removed.active)
    }

    @Test
    fun `Bangla is removed like any other downloaded language`() {
        val withBangla = Languages().packsChanged(revision = 1, enabledId = "bn")
        assertEquals(listOf("en", "bn"), withBangla.enabled)
        val removed = withBangla.copy(active = "bn").packsChanged(revision = 2, removedId = "bn")
        assertEquals(listOf("en"), removed.enabled)
        assertEquals("en", removed.active)
    }
}
