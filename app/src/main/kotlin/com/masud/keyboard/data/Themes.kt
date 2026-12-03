package com.masud.keyboard.data

import android.content.Context
import com.masud.keyboard.core.settings.BuiltInThemes
import com.masud.keyboard.core.settings.KeyboardSettings
import com.masud.keyboard.core.settings.ThemeCatalog
import com.masud.keyboard.core.theme.KeyboardTheme
import com.masud.keyboard.core.theme.ThemeLoader

/** Built-in themes from `assets/themes/`, loaded once per process. */
object Themes {
    @Volatile
    private var builtIn: List<KeyboardTheme>? = null

    fun builtIn(context: Context): List<KeyboardTheme> =
        builtIn ?: synchronized(this) {
            builtIn ?: BuiltInThemes.all.map { id ->
                context.assets.open("themes/$id.json").bufferedReader().use { ThemeLoader.load(it.readText(), id) }
            }.also { builtIn = it }
        }

    fun catalog(context: Context, settings: KeyboardSettings) = ThemeCatalog(builtIn(context), settings.customThemes)
}
