package com.masud.keyboard.keyboard

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface

/**
 * The arrow in phonetic language names ("Abc → Српски"). Fonts put → on the math axis, low
 * beside capitals, so it is raised to the middle of the capitals wherever it is drawn. The
 * lift is measured from the font itself, so it suits any typeface.
 */
object ArrowText {
    const val ARROW = '→'

    private const val SIZE = 100f

    /** How far to raise the arrow, as a fraction of the text size. */
    fun lift(typeface: Typeface?): Float {
        val paint = Paint().apply {
            textSize = SIZE
            this.typeface = typeface
        }
        val bounds = Rect()
        paint.getTextBounds("H", 0, 1, bounds)
        val capMiddle = -bounds.top / 2f
        paint.getTextBounds(ARROW.toString(), 0, 1, bounds)
        val arrowMiddle = -(bounds.top + bounds.bottom) / 2f
        return ((capMiddle - arrowMiddle) / SIZE).coerceIn(0f, 0.3f)
    }

    /** The same lift as a fraction of the font's ascent, the unit Compose's BaselineShift uses. */
    fun baselineShift(typeface: Typeface?): Float {
        val paint = Paint().apply {
            textSize = SIZE
            this.typeface = typeface
        }
        return lift(typeface) * SIZE / -paint.ascent()
    }
}
