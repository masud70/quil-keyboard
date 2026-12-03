package com.masud.keyboard.keyboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.masud.keyboard.core.input.ShiftState
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Function-key icons drawn as paths, so they take any theme colour and never depend on
 * which symbol glyphs a phone's fonts include.
 */
internal object KeyIcons {
    private val path = Path()
    private val oval = RectF()

    private fun size(r: RectF) = min(r.width(), r.height()) * 0.42f

    fun shift(canvas: Canvas, r: RectF, stroke: Paint, fill: Paint, state: ShiftState) {
        val s = size(r)
        val cx = r.centerX()
        val cy = r.centerY() - if (state == ShiftState.LOCKED) s * 0.12f else 0f
        val top = cy - s / 2
        val bottom = cy + s / 2
        val shaft = s * 0.22f
        path.reset()
        path.moveTo(cx, top)
        path.lineTo(cx + s / 2, cy)
        path.lineTo(cx + shaft, cy)
        path.lineTo(cx + shaft, bottom)
        path.lineTo(cx - shaft, bottom)
        path.lineTo(cx - shaft, cy)
        path.lineTo(cx - s / 2, cy)
        path.close()
        canvas.drawPath(path, stroke)
        if (state != ShiftState.OFF) canvas.drawPath(path, fill)
        if (state == ShiftState.LOCKED) {
            canvas.drawRect(cx - s * 0.3f, bottom + s * 0.14f, cx + s * 0.3f, bottom + s * 0.26f, fill)
        }
    }

    fun backspace(canvas: Canvas, r: RectF, stroke: Paint) {
        val s = size(r)
        val cx = r.centerX()
        val cy = r.centerY()
        path.reset()
        path.moveTo(cx - s * 0.6f, cy)
        path.lineTo(cx - s * 0.25f, cy - s * 0.4f)
        path.lineTo(cx + s * 0.6f, cy - s * 0.4f)
        path.lineTo(cx + s * 0.6f, cy + s * 0.4f)
        path.lineTo(cx - s * 0.25f, cy + s * 0.4f)
        path.close()
        canvas.drawPath(path, stroke)
        val xc = cx + s * 0.17f
        val d = s * 0.15f
        canvas.drawLine(xc - d, cy - d, xc + d, cy + d, stroke)
        canvas.drawLine(xc - d, cy + d, xc + d, cy - d, stroke)
    }

    fun enter(canvas: Canvas, r: RectF, stroke: Paint) {
        val s = size(r)
        val cx = r.centerX()
        val cy = r.centerY()
        val baseline = cy + s * 0.1f
        path.reset()
        path.moveTo(cx + s * 0.5f, cy - s * 0.4f)
        path.lineTo(cx + s * 0.5f, baseline)
        path.lineTo(cx - s * 0.5f, baseline)
        path.moveTo(cx - s * 0.25f, baseline - s * 0.25f)
        path.lineTo(cx - s * 0.5f, baseline)
        path.lineTo(cx - s * 0.25f, baseline + s * 0.25f)
        canvas.drawPath(path, stroke)
    }

    fun search(canvas: Canvas, r: RectF, stroke: Paint) {
        val s = size(r)
        val cx = r.centerX() - s * 0.1f
        val cy = r.centerY() - s * 0.1f
        canvas.drawCircle(cx, cy, s * 0.3f, stroke)
        canvas.drawLine(cx + s * 0.22f, cy + s * 0.22f, cx + s * 0.52f, cy + s * 0.52f, stroke)
    }

    /** One-handed mode: move the keyboard to the other side. */
    fun chevron(canvas: Canvas, r: RectF, stroke: Paint, pointLeft: Boolean) {
        val s = size(r) * 0.6f
        val cx = r.centerX()
        val cy = r.centerY()
        val dir = if (pointLeft) -1 else 1
        path.reset()
        path.moveTo(cx - dir * s / 2, cy - s)
        path.lineTo(cx + dir * s / 2, cy)
        path.lineTo(cx - dir * s / 2, cy + s)
        canvas.drawPath(path, stroke)
    }

    /** One-handed mode: back to full width. */
    fun expand(canvas: Canvas, r: RectF, stroke: Paint) {
        val s = size(r) * 0.5f
        val cx = r.centerX()
        val cy = r.centerY()
        val arm = s * 0.6f
        // Two diagonal arrows pointing outwards.
        canvas.drawLine(cx - s, cy - s, cx + s, cy + s, stroke)
        canvas.drawLine(cx - s, cy - s, cx - s + arm, cy - s, stroke)
        canvas.drawLine(cx - s, cy - s, cx - s, cy - s + arm, stroke)
        canvas.drawLine(cx + s, cy + s, cx + s - arm, cy + s, stroke)
        canvas.drawLine(cx + s, cy + s, cx + s, cy + s - arm, stroke)
    }

    /** The emoji key (FR-04): a smiling face. */
    fun smiley(canvas: Canvas, r: RectF, stroke: Paint, fill: Paint) {
        val s = size(r)
        val radius = s * 0.55f
        val cx = r.centerX()
        val cy = r.centerY()
        canvas.drawCircle(cx, cy, radius, stroke)
        val eye = radius * 0.11f
        canvas.drawCircle(cx - radius * 0.35f, cy - radius * 0.25f, eye, fill)
        canvas.drawCircle(cx + radius * 0.35f, cy - radius * 0.25f, eye, fill)
        oval.set(cx - radius * 0.5f, cy - radius * 0.35f, cx + radius * 0.5f, cy + radius * 0.55f)
        canvas.drawArc(oval, 20f, 140f, false, stroke)
    }

    fun globe(canvas: Canvas, r: RectF, stroke: Paint) {
        val s = size(r)
        val radius = s * 0.5f
        val cx = r.centerX()
        val cy = r.centerY()
        canvas.drawCircle(cx, cy, radius, stroke)
        oval.set(cx - radius * 0.45f, cy - radius, cx + radius * 0.45f, cy + radius)
        canvas.drawOval(oval, stroke)
        canvas.drawLine(cx - radius, cy, cx + radius, cy, stroke)
        val latitude = radius * 0.5f
        val half = sqrt(radius * radius - latitude * latitude)
        canvas.drawLine(cx - half, cy - latitude, cx + half, cy - latitude, stroke)
        canvas.drawLine(cx - half, cy + latitude, cx + half, cy + latitude, stroke)
    }
}
