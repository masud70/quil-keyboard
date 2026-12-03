package com.masud.keyboard.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import com.masud.keyboard.core.settings.Appearance
import com.masud.keyboard.core.theme.KeyboardTheme
import com.masud.keyboard.core.theme.ThemeFonts
import com.masud.keyboard.data.BackgroundImages

/** Everything [KeyboardView] needs to know about how to look, resolved to Android objects. */
data class KeyboardStyle(
    val theme: KeyboardTheme,
    val appearance: Appearance,
    val typeface: Typeface,
    val background: Bitmap?,
) {
    companion object {
        /**
         * Resolves fonts and the background picture for [theme]. [previous] lets an unchanged
         * background picture be reused instead of decoded again.
         */
        fun resolve(
            context: Context,
            theme: KeyboardTheme,
            appearance: Appearance,
            previous: KeyboardStyle? = null,
        ): KeyboardStyle {
            val imageName = theme.backgroundImage?.file
            val background = when {
                imageName == null -> null
                previous?.theme?.backgroundImage?.file == imageName && previous.background != null -> previous.background
                else -> BackgroundImages.load(context, imageName, context.resources.displayMetrics.widthPixels)
            }
            return KeyboardStyle(theme, appearance, Typefaces.get(context, theme.font), background)
        }
    }
}

/** Typefaces for [ThemeFonts], cached per process (FR-44). */
object Typefaces {
    private val cache = HashMap<String, Typeface>()

    @Synchronized
    fun get(context: Context, fontId: String): Typeface = cache.getOrPut(fontId) {
        when (fontId) {
            ThemeFonts.SERIF -> Typeface.SERIF
            ThemeFonts.MONOSPACE -> Typeface.MONOSPACE
            else -> ThemeFonts.find(fontId)?.assetPath
                ?.let { path -> runCatching { Typeface.createFromAsset(context.assets, path) }.getOrNull() }
                ?: Typeface.DEFAULT
        }
    }
}
