package com.masud.keyboard.core.emoji

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmojiTest {
    private val assets = File(requireNotNull(System.getProperty("bundledAssetsDir")))
    private val catalog = EmojiCatalog.parse(File(assets, "emoji/emoji.txt").readText())

    @Test
    fun `the bundled list has every category and the skin tones`() {
        assertEquals(
            listOf("Smileys & Emotion", "People & Body", "Animals & Nature", "Food & Drink", "Travel & Places", "Activities", "Objects", "Symbols", "Flags"),
            catalog.categories.map { it.name },
        )
        assertTrue(catalog.size > 1800, "only ${catalog.size} emoji")
        assertEquals("😀", catalog.categories.first().emoji.first().text)
        val wave = catalog.categories.flatMap { it.emoji }.first { it.text == "👋" }
        assertEquals(listOf("👋🏻", "👋🏼", "👋🏽", "👋🏾", "👋🏿"), wave.variants)
    }

    @Test
    fun `emoji the phone can't draw are left out`() {
        val old = catalog.filter { it != "🫠" && it != "👋🏿" }
        val all = old.categories.flatMap { it.emoji }
        assertTrue(all.none { it.text == "🫠" })
        assertEquals(4, all.first { it.text == "👋" }.variants.size)
    }

    @Test
    fun `recent emoji, newest first, at most 32`() {
        val r = EmojiRecents()
        r.used("😀")
        r.used("👍")
        r.used("😀")
        assertEquals(listOf("😀", "👍"), r.emoji)
        repeat(40) { r.used("x$it") }
        assertEquals(EmojiRecents.MAX, r.emoji.size)
        assertEquals(r.emoji, EmojiRecents.decode(r.encode()).emoji)
    }
}
