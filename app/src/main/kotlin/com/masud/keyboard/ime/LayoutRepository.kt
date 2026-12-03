package com.masud.keyboard.ime

import android.content.res.AssetManager
import com.masud.keyboard.core.layout.KeyboardLayout
import com.masud.keyboard.core.layout.LayoutLoader
import com.masud.keyboard.data.Language
import com.masud.keyboard.data.LanguagePacks

/**
 * Loads layouts once and keeps them in memory: bundled ones from `assets/layouts/<id>.json`, and
 * a downloaded language's own layouts from its pack (FR-12).
 */
class LayoutRepository(assets: AssetManager) {
    private val bundled = LanguagePacks.bundled(assets)
    private val cache = HashMap<String, KeyboardLayout>()

    /** The layout [id], looked up in [language]'s pack first if it was downloaded. */
    fun get(id: String, language: Language? = null): KeyboardLayout {
        val path = "layouts/$id.json"
        return cache.getOrPut(language?.cacheKey(path) ?: path) {
            val text = (language?.content ?: bundled).read(path) ?: error("Missing layout $path")
            LayoutLoader.load(text, expectedId = id)
        }
    }

    /** Forgets downloaded layouts after packs change. */
    fun clearDownloaded() {
        cache.keys.removeAll { it.startsWith("pack:") }
    }
}
