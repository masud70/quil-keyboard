package com.masud.keyboard.settings

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Quil brand colours (docs/brand/): indigo, amber, and the ink used for one-colour marks. */
object QuilColors {
    val Indigo = Color(0xFF2A2F8F)
    val IndigoLight = Color(0xFFBFC2FF)
    val Amber = Color(0xFFF5A524)
    val Ink = Color(0xFF16182E)
}

/**
 * Material 3 theme for the settings app: the wallpaper colours on Android 12+, and the Quil
 * colours before that.
 */
@Composable
fun QuilTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = QuilColors.IndigoLight, onPrimary = QuilColors.Ink, secondary = QuilColors.Amber, tertiary = QuilColors.Amber)
        else -> lightColorScheme(primary = QuilColors.Indigo, onPrimary = Color.White, secondary = QuilColors.Amber, tertiary = QuilColors.Amber)
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
