package com.masud.keyboard.keyboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import com.masud.keyboard.core.emoji.EmojiCatalog
import com.masud.keyboard.core.theme.KeyboardTheme
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * The emoji panel (FR-04), drawn by [KeyboardView] in place of the strip and keys: a scrolling
 * grid of emoji under category headings, recently used first, with a tab per category along the
 * top and ABC, space and backspace along the bottom, as wide as the keyboard's own keys. Holding an emoji with skin tones (marked in its corner) opens a popup
 * of them: slide to one and release, or release and then tap one.
 */
internal class EmojiPanel(private val host: View, private val listener: Listener) {

    interface Listener {
        fun onEmoji(text: String)
        fun onEmojiBackspace()
        fun onEmojiSpace()
        fun onEmojiClose()
    }

    private class Section(val title: String, val icon: String, val emoji: List<EmojiCatalog.Emoji>) {
        var top = 0f
        var rows = 0
    }

    private var sections: List<Section> = emptyList()
    private var recentTitle = "Recent"

    /** The emoji to offer ([catalog]) and the recently used ones; call [layout] after. */
    fun setContent(catalog: EmojiCatalog, recents: List<String>, recentTitle: String) {
        this.recentTitle = recentTitle
        val recent = if (recents.isEmpty()) emptyList() else listOf(Section(recentTitle, RECENT_ICON, recents.map { EmojiCatalog.Emoji(it) }))
        sections = recent + catalog.categories.map { Section(it.name, it.icon, it.emoji) }
        relayout()
    }

    // --- Geometry ---

    private val area = RectF()
    private val grid = RectF()
    private val bar = RectF()
    private val tabRow = RectF()
    private val spaceRect = RectF()
    private var columns = 8
    private var cellW = 0f
    private var cellH = 0f
    private var headerH = 0f
    private var contentHeight = 0f
    private var scrollY = 0f
    private var density = 1f
    private var cornerRadius = 0f
    private var gap = 0f

    private val tabRects = ArrayList<RectF>()
    private val abcRect = RectF()
    private val backspaceRect = RectF()

    fun layout(area: RectF, rowHeight: Float, density: Float, cornerRadius: Float, gap: Float) {
        this.area.set(area)
        this.density = density
        this.cornerRadius = cornerRadius
        this.gap = gap
        bar.set(area.left, area.bottom - rowHeight, area.right, area.bottom)
        tabRow.set(area.left, area.top, area.right, area.top + rowHeight * 0.8f)
        grid.set(area.left, tabRow.bottom, area.right, bar.top)
        columns = max(6, (grid.width() / (44 * density)).toInt())
        cellW = grid.width() / columns
        cellH = min(cellW, rowHeight * 0.9f)
        headerH = 22 * density
        relayout()
    }

    private fun relayout() {
        var y = 0f
        for (s in sections) {
            s.top = y
            s.rows = ceil(s.emoji.size / columns.toFloat()).toInt()
            y += headerH + s.rows * cellH
        }
        contentHeight = y
        scrollY = scrollY.coerceIn(0f, maxScroll)
        // Bottom: ABC and backspace as wide as ?123 and Enter (1.5 of the keyboard's 10 units),
        // space between. Top: the category tabs share the whole width.
        val unit = bar.width() / 10f
        abcRect.set(bar.left, bar.top, bar.left + 1.5f * unit, bar.bottom)
        backspaceRect.set(bar.right - 1.5f * unit, bar.top, bar.right, bar.bottom)
        spaceRect.set(abcRect.right, bar.top, backspaceRect.left, bar.bottom)
        tabRects.clear()
        val tab = tabRow.width() / sections.size.coerceAtLeast(1)
        sections.indices.forEach { i ->
            tabRects += RectF(tabRow.left + i * tab, tabRow.top, tabRow.left + (i + 1) * tab, tabRow.bottom)
        }
    }

    private val maxScroll: Float get() = max(0f, contentHeight - grid.height())

    /** The section shown at the top of the grid, whose tab is highlighted. */
    private val currentSection: Int
        get() = sections.indexOfLast { it.top <= scrollY + headerH / 2 }.coerceAtLeast(0)

    // --- Drawing ---

    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cell = RectF()
    private val tonePath = android.graphics.Path()

    fun draw(canvas: Canvas, theme: KeyboardTheme, labelPaint: Paint, iconDrawer: (Canvas, RectF) -> Unit) {
        val c = theme.colors
        textPaint.typeface = labelPaint.typeface
        canvas.save()
        canvas.clipRect(grid)
        emojiPaint.textSize = cellH * 0.62f
        textPaint.textSize = 12 * density * 1.1f
        textPaint.color = c.hint.argb
        for ((i, s) in sections.withIndex()) {
            val top = grid.top + s.top - scrollY
            val bottom = top + headerH + s.rows * cellH
            if (bottom < grid.top || top > grid.bottom) continue
            canvas.drawText(s.title, grid.left + 6 * density, top + headerH * 0.72f, textPaint)
            s.emoji.forEachIndexed { k, e ->
                val r = k / columns
                val rowTop = top + headerH + r * cellH
                if (rowTop + cellH < grid.top || rowTop > grid.bottom) return@forEachIndexed
                val left = grid.left + (k % columns) * cellW
                if (pressed?.let { it.section == i && it.index == k } == true && popup == null) {
                    cell.set(left + gap / 2, rowTop + gap / 2, left + cellW - gap / 2, rowTop + cellH - gap / 2)
                    fill.color = c.keyPressed.argb
                    canvas.drawRoundRect(cell, cornerRadius, cornerRadius, fill)
                }
                drawEmoji(canvas, e.text, left + cellW / 2, rowTop + cellH / 2)
                if (e.variants.isNotEmpty()) {
                    // A tiny corner mark: this emoji has skin tones.
                    fill.color = c.hint.argb
                    fill.alpha = 110
                    val m = cellH * 0.045f
                    val x = left + cellW - gap - m
                    val yb = rowTop + cellH - gap
                    tonePath.reset()
                    tonePath.moveTo(x + m, yb - m * 2)
                    tonePath.lineTo(x + m, yb)
                    tonePath.lineTo(x - m, yb)
                    tonePath.close()
                    canvas.drawPath(tonePath, fill)
                    fill.alpha = 255
                }
            }
        }
        canvas.restore()

        // Bar
        drawBarKey(canvas, abcRect, c.functionKey.argb, abcPressed)
        drawBarKey(canvas, spaceRect, c.key.argb, spacePressed)
        textPaint.textSize = labelPaint.textSize * 0.7f
        textPaint.color = c.label.argb
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("ABC", abcRect.centerX(), abcRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
        val current = currentSection
        emojiPaint.textSize = min(tabRow.height() * 0.55f, tabRects.firstOrNull()?.width()?.times(0.62f) ?: 0f)
        tabRects.forEachIndexed { i, r ->
            if (i == current) {
                cell.set(r.left + gap / 2, r.top + gap, r.right - gap / 2, r.bottom - gap)
                fill.color = c.keyPressed.argb
                canvas.drawRoundRect(cell, cornerRadius, cornerRadius, fill)
            }
            drawEmoji(canvas, sections[i].icon, r.centerX(), r.centerY())
        }
        drawBarKey(canvas, backspaceRect, c.functionKey.argb, backspacePressed)
        iconDrawer(canvas, backspaceRect)

        popup?.let { drawPopup(canvas, theme, it) }
    }

    private fun drawEmoji(canvas: Canvas, text: String, cx: Float, cy: Float) {
        canvas.drawText(text, cx, cy - (emojiPaint.descent() + emojiPaint.ascent()) / 2, emojiPaint)
    }

    private fun drawBarKey(canvas: Canvas, r: RectF, color: Int, pressed: Boolean) {
        cell.set(r.left + gap / 2, r.top + gap / 2, r.right - gap / 2, r.bottom - gap / 2)
        fill.color = color
        if (pressed) fill.alpha = 160
        canvas.drawRoundRect(cell, cornerRadius, cornerRadius, fill)
        fill.alpha = 255
    }

    // --- Skin tones ---

    /** [moved]: the finger slid to another tone, so releasing chooses it; else the popup stays open for a tap. */
    private class Popup(val options: List<String>, val rect: RectF, val cellWidth: Float, var selected: Int, var moved: Boolean = false)

    /** True while the popup stays open after the finger lifted, waiting for a tap. */
    private var popupOpen = false

    private var popup: Popup? = null

    private fun openPopup(p: Pressed) {
        val e = sections[p.section].emoji[p.index]
        val tones = listOf(e.text) + e.variants
        val w = min(cellW, area.width() / tones.size)
        val cellLeft = grid.left + (p.index % columns) * cellW + (cellW - w) / 2
        // The plain emoji stays under the finger and the tones extend towards the side with
        // room, as the letter keys' popups do; only sliding to another one chooses it.
        val extendRight = cellLeft + w * tones.size <= area.right
        val options = if (extendRight) tones else tones.reversed()
        val left = if (extendRight) cellLeft else (cellLeft + w - w * tones.size).coerceAtLeast(area.left)
        val cellTop = grid.top + sections[p.section].top + headerH + (p.index / columns) * cellH - scrollY
        // Above the emoji, or below it when the top row leaves no room above.
        val top = if (cellTop - cellH >= 0f) cellTop - cellH else cellTop + cellH
        val rect = RectF(left, top, left + w * options.size, top + cellH)
        // Highlight what is under the finger (in the middle columns the popup can't keep the
        // plain emoji there), so only a real slide changes the choice.
        val under = ((downX - rect.left) / w).toInt()
        popup = Popup(options, rect, w, if (under in options.indices) under else options.indexOf(e.text))
        host.invalidate()
    }

    private fun drawPopup(canvas: Canvas, theme: KeyboardTheme, p: Popup) {
        val c = theme.colors
        fill.color = c.popupBackground.argb
        canvas.drawRoundRect(p.rect, cornerRadius, cornerRadius, fill)
        emojiPaint.textSize = cellH * 0.62f
        p.options.forEachIndexed { i, option ->
            val left = p.rect.left + i * p.cellWidth
            if (i == p.selected) {
                cell.set(left + gap / 2, p.rect.top + gap / 2, left + p.cellWidth - gap / 2, p.rect.bottom - gap / 2)
                fill.color = c.keyPressed.argb
                canvas.drawRoundRect(cell, cornerRadius, cornerRadius, fill)
            }
            drawEmoji(canvas, option, left + p.cellWidth / 2, p.rect.centerY())
        }
    }

    // --- Touch ---

    private data class Pressed(val section: Int, val index: Int)

    private var pressed: Pressed? = null
    private var abcPressed = false
    private var backspacePressed = false
    private var spacePressed = false
    private var pressedTab = -1
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private var tapAwayFromPopup = false
    private val touchSlop = ViewConfiguration.get(host.context).scaledTouchSlop
    private val scroller = OverScroller(host.context)
    private var velocity: VelocityTracker? = null

    private val longPress = Runnable { pressed?.let(::openPopup) }
    private val repeatBackspace = object : Runnable {
        override fun run() {
            listener.onEmojiBackspace()
            host.postDelayed(this, REPEAT_MS)
        }
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val open = popup
                if (popupOpen && open != null) {
                    // The tones are showing: a tap on one chooses it, anywhere else closes them.
                    if (open.rect.contains(x, y)) {
                        open.selected = ((x - open.rect.left) / open.cellWidth).toInt().coerceIn(0, open.options.lastIndex)
                        open.moved = true
                    } else {
                        popupOpen = false
                        popup = null
                        tapAwayFromPopup = true
                    }
                    host.invalidate()
                    return true
                }
                tapAwayFromPopup = false
                scroller.forceFinished(true)
                velocity?.recycle()
                velocity = VelocityTracker.obtain().apply { addMovement(event) }
                downX = x
                downY = y
                lastY = y
                dragging = false
                when {
                    abcRect.contains(x, y) -> abcPressed = true
                    backspaceRect.contains(x, y) -> {
                        backspacePressed = true
                        listener.onEmojiBackspace()
                        host.postDelayed(repeatBackspace, REPEAT_DELAY_MS)
                    }
                    spaceRect.contains(x, y) -> spacePressed = true
                    tabRow.contains(x, y) -> pressedTab = tabRects.indexOfFirst { it.contains(x, y) }
                    grid.contains(x, y) -> {
                        pressed = emojiAt(x, y)
                        val p = pressed
                        if (p != null && sections[p.section].emoji[p.index].variants.isNotEmpty()) {
                            host.postDelayed(longPress, LONG_PRESS_MS)
                        }
                    }
                }
                host.invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (tapAwayFromPopup) return true
                velocity?.addMovement(event)
                val p = popup
                if (p != null) {
                    // Inside the popup's column span only; outside it, keep the current tone.
                    if (x >= p.rect.left && x < p.rect.right) {
                        val index = ((x - p.rect.left) / p.cellWidth).toInt().coerceIn(0, p.options.lastIndex)
                        if (index != p.selected) {
                            p.selected = index
                            p.moved = true
                            host.invalidate()
                        }
                    }
                    return true
                }
                if (!dragging && grid.contains(downX, downY) && abs(y - downY) > touchSlop) {
                    dragging = true
                    pressed = null
                    host.removeCallbacks(longPress)
                }
                if (dragging) {
                    scrollY = (scrollY - (y - lastY)).coerceIn(0f, maxScroll)
                    host.invalidate()
                }
                lastY = y
            }
            MotionEvent.ACTION_UP -> {
                if (tapAwayFromPopup) {
                    tapAwayFromPopup = false
                    return true
                }
                velocity?.addMovement(event)
                host.removeCallbacks(longPress)
                host.removeCallbacks(repeatBackspace)
                val p = popup
                val pr = pressed
                if (p != null && !p.moved) {
                    // Held and released without choosing: keep the tones open for a tap.
                    popupOpen = true
                    pressed = null
                    host.invalidate()
                    return true
                }
                when {
                    p != null -> listener.onEmoji(p.options[p.selected])
                    dragging -> {
                        velocity?.computeCurrentVelocity(1000)
                        val vy = velocity?.yVelocity ?: 0f
                        scroller.fling(0, scrollY.toInt(), 0, -vy.toInt(), 0, 0, 0, maxScroll.toInt())
                        host.postInvalidateOnAnimation()
                    }
                    abcPressed && abcRect.contains(x, y) -> listener.onEmojiClose()
                    spacePressed && spaceRect.contains(x, y) -> listener.onEmojiSpace()
                    pressedTab >= 0 && tabRects[pressedTab].contains(x, y) -> jumpTo(pressedTab)
                    pr != null && emojiAt(x, y) == pr -> listener.onEmoji(sections[pr.section].emoji[pr.index].text)
                }
                reset()
            }
            MotionEvent.ACTION_CANCEL -> {
                host.removeCallbacks(longPress)
                host.removeCallbacks(repeatBackspace)
                reset()
            }
        }
        return true
    }

    private fun reset() {
        popup = null
        popupOpen = false
        pressed = null
        abcPressed = false
        backspacePressed = false
        spacePressed = false
        pressedTab = -1
        dragging = false
        velocity?.recycle()
        velocity = null
        host.invalidate()
    }

    /** Called from the host's computeScroll, for flings. */
    fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollY = scroller.currY.toFloat().coerceIn(0f, maxScroll)
            host.postInvalidateOnAnimation()
        }
    }

    /** Back to the top (recently used) each time the panel opens. */
    fun scrollToStart() {
        popup = null
        popupOpen = false
        scroller.forceFinished(true)
        scrollY = 0f
    }

    private fun jumpTo(section: Int) {
        scroller.forceFinished(true)
        scrollY = sections[section].top.coerceIn(0f, maxScroll)
        host.invalidate()
    }

    private fun emojiAt(x: Float, y: Float): Pressed? {
        val contentY = y - grid.top + scrollY
        for ((i, s) in sections.withIndex()) {
            val rowsTop = s.top + headerH
            val bottom = rowsTop + s.rows * cellH
            if (contentY < rowsTop || contentY >= bottom) continue
            val index = ((contentY - rowsTop) / cellH).toInt() * columns + ((x - grid.left) / cellW).toInt().coerceIn(0, columns - 1)
            return if (index < s.emoji.size) Pressed(i, index) else null
        }
        return null
    }

    private companion object {
        const val RECENT_ICON = "🕘"
        const val LONG_PRESS_MS = 400L
        const val REPEAT_DELAY_MS = 400L
        const val REPEAT_MS = 60L
    }
}
