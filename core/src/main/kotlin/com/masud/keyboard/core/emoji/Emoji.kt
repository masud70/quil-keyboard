package com.masud.keyboard.core.emoji

/**
 * The emoji the panel offers (FR-04), from `assets/emoji/emoji.txt` (Unicode's list, built by
 * tools/emoji/emoji.py), in Unicode's order and categories.
 */
class EmojiCatalog(val categories: List<Category>) {

    /** One emoji and its skin-tone variants (👋 👋🏻 … 👋🏿), offered on a long press. */
    data class Emoji(val text: String, val variants: List<String> = emptyList())

    data class Category(val name: String, val icon: String, val emoji: List<Emoji>)

    /** Only the emoji [canDraw] says the phone's font has, so older phones show no empty boxes. */
    fun filter(canDraw: (String) -> Boolean): EmojiCatalog = EmojiCatalog(
        categories.map { c ->
            c.copy(emoji = c.emoji.filter { canDraw(it.text) }.map { e -> e.copy(variants = e.variants.filter(canDraw)) })
        }.filter { it.emoji.isNotEmpty() },
    )

    val size: Int get() = categories.sumOf { it.emoji.size }

    companion object {
        /** Reads `= Name icon` category lines and `emoji variant variant…` lines; `#` starts a comment. */
        fun parse(text: String): EmojiCatalog {
            val categories = ArrayList<Category>()
            var name: String? = null
            var icon = ""
            var emoji = ArrayList<Emoji>()
            fun close() {
                name?.let { categories += Category(it, icon, emoji) }
            }
            text.lineSequence().forEachIndexed { n, line ->
                when {
                    line.isBlank() || line.startsWith("#") -> Unit
                    line.startsWith("= ") -> {
                        close()
                        val rest = line.removePrefix("= ").trim()
                        val space = rest.lastIndexOf(' ')
                        require(space > 0) { "line ${n + 1}: expected '= Name icon'" }
                        name = rest.substring(0, space)
                        icon = rest.substring(space + 1)
                        emoji = ArrayList()
                    }
                    else -> {
                        require(name != null) { "line ${n + 1}: emoji before the first category" }
                        val parts = line.trim().split(' ')
                        emoji += Emoji(parts[0], parts.drop(1))
                    }
                }
            }
            close()
            return EmojiCatalog(categories)
        }
    }
}

/**
 * Recently used emoji, newest first (FR-04). Kept only on the phone, and nothing is added in
 * password or incognito fields (the keyboard checks NFR-11 before calling [used]).
 */
class EmojiRecents(initial: List<String> = emptyList()) {
    private val list = ArrayList(initial.distinct().take(MAX))

    val emoji: List<String> get() = list.toList()

    fun used(emoji: String) {
        list.remove(emoji)
        list.add(0, emoji)
        while (list.size > MAX) list.removeAt(list.lastIndex)
    }

    fun encode(): String = list.joinToString("\n")

    companion object {
        const val MAX = 32

        fun decode(text: String): EmojiRecents = EmojiRecents(text.lines().map { it.trim() }.filter { it.isNotEmpty() })
    }
}
