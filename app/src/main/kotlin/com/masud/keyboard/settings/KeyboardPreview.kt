package com.masud.keyboard.settings

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import com.masud.keyboard.core.input.EnterAction
import com.masud.keyboard.core.input.ShiftState
import com.masud.keyboard.core.layout.BundledLayouts
import com.masud.keyboard.core.layout.KeyboardLayout
import com.masud.keyboard.core.layout.SheetRows
import com.masud.keyboard.core.settings.Appearance
import com.masud.keyboard.core.theme.KeyboardTheme
import com.masud.keyboard.core.theme.ThemeColor
import com.masud.keyboard.data.BackgroundImages
import com.masud.keyboard.ime.LayoutRepository
import com.masud.keyboard.keyboard.KeyboardStyle
import com.masud.keyboard.keyboard.KeyboardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The real keyboard view, drawn with [theme] and [appearance], so what the editor shows is
 * exactly what the keyboard will look like (FR-46). Keys can be pressed to see previews.
 */
@Composable
fun KeyboardPreview(theme: KeyboardTheme, appearance: Appearance, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val layout = remember { LayoutRepository(context.assets).get(BundledLayouts.ENGLISH) }
    val lastStyle = remember { arrayOfNulls<KeyboardStyle>(1) }
    val style = remember(theme, appearance) {
        KeyboardStyle.resolve(context, theme, appearance, lastStyle[0]).also { lastStyle[0] = it }
    }
    AndroidView(
        factory = { KeyboardView(it) },
        modifier = modifier.fillMaxWidth(),
        update = { view ->
            view.setStyle(style)
            val numberRow = layout.numberRow.takeIf { appearance.numberRow && it.isNotEmpty() }
            val rows = SheetRows.build(layout, KeyboardLayout.SHEET_LETTERS, variant = null, numberRow = numberRow)
            view.setKeyboard(rows, ShiftState.OFF, EnterAction.NEWLINE, Locale.ENGLISH, layout.name)
        },
    )
}

/** A small drawing of a keyboard in [theme], for the theme grid. */
@Composable
fun ThemeThumbnail(theme: KeyboardTheme, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val imageFile = theme.backgroundImage?.file
    val image by produceState<Bitmap?>(null, imageFile) {
        value = imageFile?.let { withContext(Dispatchers.IO) { BackgroundImages.load(context, it, 400) } }
    }
    Canvas(modifier.fillMaxWidth().aspectRatio(1.6f)) {
        val c = theme.colors
        drawRect(c.background.compose())
        image?.let { bitmap ->
            val scale = max(size.width / bitmap.width, size.height / bitmap.height)
            val srcW = (size.width / scale).roundToInt()
            val srcH = (size.height / scale).roundToInt()
            drawImage(
                bitmap.asImageBitmap(),
                srcOffset = IntOffset((bitmap.width - srcW) / 2, (bitmap.height - srcH) / 2),
                srcSize = IntSize(srcW, srcH),
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            )
            drawRect(Color.Black.copy(alpha = theme.backgroundImage?.dim ?: 0f))
        }
        val pad = size.width * 0.03f
        val rowH = (size.height - pad) / 4
        val unit = (size.width - pad) / 10
        val radius = theme.cornerRadiusDp * unit / 30f
        val border = theme.keyBorderWidthDp * unit / 30f
        fun key(col: Float, row: Int, units: Float, color: ThemeColor) {
            drawKey(
                Offset(pad / 2 + col * unit + pad / 2, pad / 2 + row * rowH + pad / 2),
                Size(units * unit - pad, rowH - pad),
                color, theme, radius, border,
            )
        }
        repeat(10) { key(it.toFloat(), 0, 1f, c.key) }
        repeat(9) { key(it + 0.5f, 1, 1f, c.key) }
        key(0f, 2, 1.5f, c.functionKey)
        repeat(7) { key(it + 1.5f, 2, 1f, c.key) }
        key(8.5f, 2, 1.5f, c.functionKey)
        key(0f, 3, 2f, c.functionKey)
        key(2f, 3, 6f, c.key)
        key(8f, 3, 2f, c.accent)
    }
}

private fun DrawScope.drawKey(
    topLeft: Offset,
    size: Size,
    color: ThemeColor,
    theme: KeyboardTheme,
    radius: Float,
    border: Float,
) {
    drawRoundRect(color.compose(), topLeft, size, CornerRadius(radius))
    if (border > 0f) {
        drawRoundRect(theme.colors.keyBorder.compose(), topLeft, size, CornerRadius(radius), style = Stroke(border))
    }
    // A short bar in the label colour stands in for the key's letter.
    val bar = Size(size.width * 0.3f, size.height * 0.12f)
    drawRect(
        theme.colors.label.compose(),
        Offset(topLeft.x + (size.width - bar.width) / 2, topLeft.y + (size.height - bar.height) / 2),
        bar,
    )
}

fun ThemeColor.compose() = Color(argb)
