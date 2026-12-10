package com.masud.keyboard.keyboard

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Trace
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.masud.keyboard.R
import com.masud.keyboard.core.emoji.EmojiCatalog
import com.masud.keyboard.core.input.EnterAction
import com.masud.keyboard.core.input.ShiftState
import com.masud.keyboard.core.layout.KeyDef
import com.masud.keyboard.core.layout.KeyType
import com.masud.keyboard.core.settings.OneHandedMode
import com.masud.keyboard.ime.PerfLog
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The keyboard, drawn directly on a Canvas for low latency and memory use (see
 * docs/decisions.md). It draws keys and reports touches; the IME service owns all state.
 *
 * The top [headroom] of the view is transparent and not touchable (the service tells the system
 * through its insets), so the key preview and long-press popups of the top row have room to
 * draw above the keys. They may also cover the suggestion strip, so the headroom is only what a
 * preview needs beyond the strip: the window is no taller than it must be, which keeps its
 * buffers small (docs/performance-baseline.md).
 */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context) : View(context) {

    interface Listener {
        /** A finger went down on [key]: play sound and vibration. */
        fun onKeyDown(key: KeyDef) {}

        /** A non-character key was activated. Backspace also fires repeatedly while held. */
        fun onKey(key: KeyDef)

        /** Text from a character key, already cased. */
        fun onText(text: String)

        /** A long-press alternate was chosen. Phonetic input inserts these as they are. */
        fun onAlternateText(text: String) = onText(text)

        /** Shift, Enter, a sheet key or the emoji key was held. */
        fun onKeyLongPress(key: KeyDef) {}

        /** The space bar (or an old layout's globe key) was held: show the keyboard picker. */
        fun onKeyboardPickerRequested()

        /** A one-handed mode control was tapped (FR-53). */
        fun onOneHandedModeChange(mode: OneHandedMode) {}

        /**
         * The finger slid sideways on the space bar far enough and was lifted: +1 right, -1 left
         * (FR-13). Switching language should call [startLanguageTransition].
         */
        fun onSpaceSwipe(direction: Int) {}

        /** A suggestion in the strip was tapped (FR-21). */
        fun onSuggestionPicked(index: Int) {}

        /**
         * A suggestion was held. Returns true when that did something; otherwise lifting the
         * finger still picks the suggestion.
         */
        fun onSuggestionLongPressed(index: Int): Boolean = false

        /** An emoji was chosen in the emoji panel (FR-04). */
        fun onEmoji(text: String) {}

        /** ABC was tapped in the emoji panel. */
        fun onEmojiPanelClosed() {}
    }

    var listener: Listener? = null

    private var style: KeyboardStyle? = null

    // --- What to draw, set by the service through setKeyboard() ---
    private var rows: List<List<KeyDef>> = emptyList()
    private var shiftState = ShiftState.OFF
    private var enterAction = EnterAction.NEWLINE
    private var locale: Locale = Locale.ENGLISH
    private var spaceLabel = ""

    // --- Emoji panel (FR-04), drawn in place of the keys while open ---
    private var emojiOpen = false
    private val emojiPanel = EmojiPanel(this, object : EmojiPanel.Listener {
        override fun onEmoji(text: String) { listener?.onEmoji(text) }
        override fun onEmojiBackspace() { listener?.onKey(BACKSPACE) }
        override fun onEmojiSpace() { listener?.onKey(SPACE) }
        override fun onEmojiClose() { listener?.onEmojiPanelClosed() }
    })

    /** Opens the emoji panel with [catalog] and [recents]; null closes it. */
    fun showEmoji(catalog: EmojiCatalog?, recents: List<String> = emptyList(), recentTitle: String = "") {
        cancelPress()
        if (catalog == null) {
            emojiOpen = false
        } else {
            emojiPanel.setContent(catalog, recents, recentTitle)
            emojiPanel.scrollToStart()
            emojiOpen = true
            layoutEmoji()
        }
        invalidate()
    }

    val isEmojiOpen: Boolean get() = emojiOpen

    private fun layoutEmoji() {
        if (width == 0) return
        // The panel takes the whole keyboard, the strip's space included.
        val bottom = keysTop + edgePadding + rows.size * rowHeight
        emojiArea.set(edgePadding, headroom + edgePadding, width - edgePadding, bottom)
        emojiPanel.layout(emojiArea, rowHeight, resources.displayMetrics.density, cornerRadius, keyGapX)
    }

    private val emojiArea = RectF()

    override fun computeScroll() {
        if (emojiOpen) emojiPanel.computeScroll()
    }
    private var spaceSwitchesLanguage = false

    /** The space bar names of the languages a swipe right (+1) and left (-1) switch to. */
    private var nextLanguageLabel = ""
    private var previousLanguageLabel = ""

    // --- Space bar swipe (FR-13): the language name follows the finger ---
    /** The space bar being swiped, and how far; also set while it springs back. */
    private var swipeKey: PlacedKey? = null
    private var swipeOffset = 0f
    private val swipeBackAnimator = ValueAnimator().apply {
        duration = SWIPE_BACK_MS
        interpolator = DecelerateInterpolator()
        addUpdateListener {
            swipeOffset = it.animatedValue as Float
            invalidate()
        }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                swipeKey = null
                swipeOffset = 0f
                invalidate()
            }
        })
    }

    // --- Language switch: the old keys fade out as the new ones fade in ---
    private var transition: Picture? = null
    private var transitionProgress = 1f
    private val transitionRect = RectF()
    private val transitionAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = TRANSITION_MS
        interpolator = DecelerateInterpolator()
        addUpdateListener {
            transitionProgress = it.animatedValue as Float
            invalidate()
        }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                transition = null
                invalidate()
            }
        })
    }

    private class PlacedKey(val key: KeyDef, val rect: RectF)

    private val placedRows = ArrayList<List<PlacedKey>>()

    // --- Suggestion strip, between the headroom and the keys ---
    private var stripVisible = false
    private var suggestions: List<String> = emptyList()
    private var primarySuggestion = -1
    private var pressedSuggestion = -1
    private var stripHeight = 0f

    private val keysTop: Float get() = headroom + stripHeight

    // --- Dimensions, recomputed from the style ---
    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val edgePadding = dp(4f)
    /** Row height from the appearance settings; the number pad's rows are taller than this. */
    private var baseRowHeight = dp(BASE_ROW_HEIGHT_DP)
    private var rowHeight = dp(BASE_ROW_HEIGHT_DP)

    /** The number or phone pad is showing (see [setKeyboard]). */
    private var numberPad = false

    /** Label sizes from the appearance settings; the number pad's labels are larger. */
    private var baseLabelSize = 0f
    private var baseSmallLabelSize = 0f
    private var keyGapX = dp(BASE_GAP_X_DP)
    private var keyGapY = dp(BASE_GAP_Y_DP)
    private var cornerRadius = dp(6f)

    /** Transparent space above the keys for previews and popups. */
    var headroom = 0f
        private set

    // --- Paints, allocated once (no allocation in onDraw) ---
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val labelPaint = textPaint(Paint.Align.CENTER)
    private val smallLabelPaint = textPaint(Paint.Align.CENTER)
    private val previewPaint = textPaint(Paint.Align.CENTER)

    /**
     * The comma in the phone's plain font, on its key and preview: in a decorative theme font it
     * looks unlike the comma it types, in English and in Bangla text alike.
     */
    private val plainLabelPaint = textPaint(Paint.Align.CENTER)
    private val plainPreviewPaint = textPaint(Paint.Align.CENTER)
    private val hintPaint = textPaint(Paint.Align.RIGHT)
    private val stripPaint = textPaint(Paint.Align.CENTER)
    private val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val keyRect = RectF()
    private val areaRect = RectF()
    private val srcRect = Rect()

    private fun textPaint(align: Paint.Align) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = align }

    // --- One-handed mode controls (FR-53) ---
    private val switchSideRect = RectF()
    private val fullWidthRect = RectF()
    private var pressedControl: RectF? = null

    // --- Touch state ---
    private class Popup(val options: List<String>, val rect: RectF, val cellWidth: Float, var selected: Int) {
        fun indexAt(x: Float) = ((x - rect.left) / cellWidth).toInt().coerceIn(0, options.lastIndex)
    }

    private class Press(val pointerId: Int, var target: PlacedKey, val downX: Float) {
        /** The key already acted (backspace, long-press), so releasing it does nothing more. */
        var consumed = false
        var popup: Popup? = null

        /** The finger is sliding on the space bar to switch language. */
        var swiping = false
    }

    private var press: Press? = null

    private val longPressRunnable = Runnable { press?.let(::onLongPress) }
    private val suggestionLongPressRunnable = Runnable {
        val index = pressedSuggestion
        if (index >= 0 && listener?.onSuggestionLongPressed(index) == true) {
            pressedSuggestion = -1
            invalidate()
        }
    }
    private val repeatRunnable = object : Runnable {
        override fun run() {
            val p = press ?: return
            if (p.target.key.type == KeyType.BACKSPACE) {
                listener?.onKey(p.target.key)
                postDelayed(this, REPEAT_INTERVAL_MS)
            }
        }
    }

    /** Applies a theme and appearance (FR-40 to FR-53). */
    fun setStyle(newStyle: KeyboardStyle) {
        val old = style
        style = newStyle
        val a = newStyle.appearance
        val t = newStyle.theme
        baseRowHeight = dp(BASE_ROW_HEIGHT_DP) * a.heightPercent / 100f
        rowHeight = baseRowHeight * if (numberPad) NUMBER_PAD_ROW_SCALE else 1f
        keyGapX = dp(BASE_GAP_X_DP) * a.keySpacingPercent / 100f
        keyGapY = dp(BASE_GAP_Y_DP) * a.keySpacingPercent / 100f
        cornerRadius = dp(t.cornerRadiusDp) * a.cornerPercent / 100f
        val labelScale = a.labelSizePercent / 100f
        baseLabelSize = sp(22f) * labelScale
        baseSmallLabelSize = sp(14f) * labelScale
        previewPaint.textSize = sp(30f) * labelScale
        plainPreviewPaint.textSize = previewPaint.textSize
        hintPaint.textSize = sp(10f) * labelScale
        stripPaint.textSize = sp(16f) * labelScale
        for (p in listOf(labelPaint, smallLabelPaint, previewPaint, hintPaint, stripPaint)) p.typeface = newStyle.typeface
        applyNumberPadFont()
        borderPaint.strokeWidth = dp(t.keyBorderWidthDp)
        borderPaint.color = t.colors.keyBorder.argb
        updateStripHeight()
        layoutKeys()
        if (old == null || old.appearance.heightPercent != a.heightPercent) requestLayout()
        invalidate()
    }

    /**
     * Shows the suggestion strip with [items]; [primary] is the one Space would commit.
     * The strip stays shown (empty) while [visible], so the keyboard doesn't change height.
     */
    fun setSuggestions(
        visible: Boolean,
        items: List<String>,
        primary: Int = -1,
        fullWidth: Boolean = false,
        /** [items] are best first, and shown best in the middle, then right, then left. */
        ranked: Boolean = true,
    ) {
        val heightChanged = visible != stripVisible
        stripVisible = visible
        stripFullWidth = fullWidth && items.size == 1
        stripRanked = ranked
        suggestions = items
        primarySuggestion = primary
        pressedSuggestion = -1
        if (heightChanged) {
            updateStripHeight()
            layoutKeys()
            requestLayout()
        }
        invalidate()
    }

    private fun updateStripHeight() {
        val scale = (style?.appearance?.heightPercent ?: 100) / 100f
        stripHeight = if (stripVisible) dp(STRIP_HEIGHT_DP) * scale else 0f
        // A top-row preview stands on its key's top edge and may cover the strip; the headroom
        // holds the rest. Long-press popups are lower (one row), so they fit too.
        val previewAboveKeys = rowHeight * PREVIEW_ROWS - edgePadding - keyGapY / 2
        headroom = max(0f, previewAboveKeys - stripHeight)
    }

    fun setKeyboard(
        rows: List<List<KeyDef>>,
        shiftState: ShiftState,
        enterAction: EnterAction,
        locale: Locale,
        spaceLabel: String,
        /** True when sliding on the space bar switches language; the bar then shows ‹ ›. */
        spaceSwitchesLanguage: Boolean = false,
        /** The number or phone pad: taller rows and bold labels, easier to hit and read. */
        numberPad: Boolean = false,
        /** The space bar names of the languages a swipe right and left switch to. */
        nextLanguage: String = "",
        previousLanguage: String = "",
    ) {
        val padChanged = numberPad != this.numberPad
        if (padChanged) {
            this.numberPad = numberPad
            rowHeight = baseRowHeight * if (numberPad) NUMBER_PAD_ROW_SCALE else 1f
            applyNumberPadFont()
            updateStripHeight()
        }
        val heightChanged = rows.size != this.rows.size || padChanged
        this.rows = rows
        this.shiftState = shiftState
        this.enterAction = enterAction
        this.locale = locale
        this.spaceLabel = spaceLabel
        this.spaceSwitchesLanguage = spaceSwitchesLanguage
        this.nextLanguageLabel = nextLanguage
        this.previousLanguageLabel = previousLanguage
        layoutKeys()
        if (heightChanged) requestLayout()
        invalidate()
    }

    /**
     * Larger, bold labels on the number and phone pads; the theme's font at its usual size
     * everywhere else.
     */
    private fun applyNumberPadFont() {
        val base = style?.typeface ?: Typeface.DEFAULT
        val face = if (numberPad) Typeface.create(base, Typeface.BOLD) else base
        val scale = if (numberPad) NUMBER_PAD_LABEL_SCALE else 1f
        labelPaint.typeface = face
        smallLabelPaint.typeface = face
        labelPaint.textSize = baseLabelSize * scale
        smallLabelPaint.textSize = baseSmallLabelSize * scale
        plainLabelPaint.typeface = if (numberPad) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        plainLabelPaint.textSize = labelPaint.textSize
    }

    /** Drops any key being held, e.g. when the keyboard is hidden. */
    fun cancelPress() {
        press?.let { finishPress(it, commit = false) }
        pressedControl = null
        pressedSuggestion = -1
        removeCallbacks(suggestionLongPressRunnable)
    }

    /** One item across the whole strip, for an action such as "Save as shortcut". */
    private var stripFullWidth = false

    /**
     * Suggestions always have at least [STRIP_SLOTS] cells, so the strip doesn't jump around;
     * a full-width action has one.
     */
    private val stripSlots: Int get() = if (stripFullWidth) 1 else max(STRIP_SLOTS, suggestions.size)

    /** Ranked suggestions go best in the middle, then right, then left (see [setSuggestions]). */
    private var stripRanked = true

    /** The cell, from the left, that suggestion [index] is shown in. */
    private fun slotOf(index: Int): Int {
        if (!stripRanked || stripFullWidth) return index
        val middle = (stripSlots - 1) / 2
        return if (index % 2 == 1) middle + (index + 1) / 2 else middle - index / 2
    }

    /** The suggestion under [x], or -1 over an empty cell. */
    private fun suggestionAt(x: Float): Int {
        val slot = (x / (width.toFloat() / stripSlots)).toInt().coerceIn(0, stripSlots - 1)
        return suggestions.indices.firstOrNull { slotOf(it) == slot } ?: -1
    }

    private val oneHanded get() = style?.appearance?.oneHanded ?: OneHandedMode.OFF

    // --- Layout ---

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = keysTop + rows.size * rowHeight + 2 * edgePadding + paddingBottom
        setMeasuredDimension(width, height.roundToInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        layoutKeys()
    }

    /** Places keys in rows; widths are in key units, and short rows are centred. */
    private fun layoutKeys() {
        placedRows.clear()
        if (width == 0 || rows.isEmpty()) return
        val keysLeft: Float
        val keysRight: Float
        when (oneHanded) {
            OneHandedMode.OFF -> { keysLeft = edgePadding; keysRight = width - edgePadding }
            OneHandedMode.LEFT -> { keysLeft = edgePadding; keysRight = width * ONE_HANDED_FRACTION }
            OneHandedMode.RIGHT -> { keysLeft = width * (1 - ONE_HANDED_FRACTION); keysRight = width - edgePadding }
        }
        val maxUnits = rows.maxOf { row -> row.sumOf { it.width.toDouble() } }.toFloat()
        val unit = (keysRight - keysLeft) / maxUnits
        rows.forEachIndexed { r, row ->
            val rowUnits = row.sumOf { it.width.toDouble() }.toFloat()
            var x = keysLeft + (maxUnits - rowUnits) * unit / 2f
            val top = keysTop + edgePadding + r * rowHeight
            placedRows += row.map { key ->
                val right = x + key.width * unit
                PlacedKey(key, RectF(x, top, right, top + rowHeight)).also { x = right }
            }
        }
        // Control strip on the empty side in one-handed mode: switch side above, full width below.
        val stripLeft = if (oneHanded == OneHandedMode.LEFT) keysRight else edgePadding
        val stripRight = if (oneHanded == OneHandedMode.LEFT) width - edgePadding else keysLeft
        val top = keysTop + edgePadding
        val bottom = top + rows.size * rowHeight
        val mid = (top + bottom) / 2
        switchSideRect.set(stripLeft, top, stripRight, mid)
        fullWidthRect.set(stripLeft, mid, stripRight, bottom)
        layoutEmoji()
    }

    /** The key under (x, y). Gaps and spacers resolve to the nearest key in the row. */
    private fun keyAt(x: Float, y: Float): PlacedKey? {
        if (placedRows.isEmpty()) return null
        val r = ((y - keysTop - edgePadding) / rowHeight).toInt().coerceIn(0, placedRows.lastIndex)
        return placedRows[r]
            .filter { it.key.type != KeyType.SPACER }
            .minByOrNull { pk ->
                when {
                    x < pk.rect.left -> pk.rect.left - x
                    x > pk.rect.right -> x - pk.rect.right
                    else -> 0f
                }
            }
    }

    private fun controlAt(x: Float, y: Float): RectF? = when {
        oneHanded == OneHandedMode.OFF -> null
        switchSideRect.contains(x, y) -> switchSideRect
        fullWidthRect.contains(x, y) -> fullWidthRect
        else -> null
    }

    // --- Touch ---

    @SuppressLint("ClickableViewAccessibility") // TalkBack support comes in Phase 7 (NFR-40).
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (emojiOpen) return emojiPanel.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // Typing straight away skips the rest of an animation.
                if (transitionAnimator.isRunning) transitionAnimator.end()
                if (swipeBackAnimator.isRunning) swipeBackAnimator.end()
                // A new finger finishes the previous key, so fast two-thumb typing keeps order.
                press?.let { finishPress(it, commit = true) }
                val i = event.actionIndex
                val x = event.getX(i)
                val y = event.getY(i)
                if (stripVisible && y < keysTop) {
                    pressedSuggestion = suggestionAt(x)
                    removeCallbacks(suggestionLongPressRunnable)
                    if (pressedSuggestion >= 0) postDelayed(suggestionLongPressRunnable, LONG_PRESS_MS)
                    invalidate()
                    return true
                }
                controlAt(x, y)?.let { control ->
                    pressedControl = control
                    invalidate()
                    return true
                }
                val target = keyAt(x, y) ?: return true
                PerfLog.begin(PerfLog.Metric.KEY_DOWN_TO_DRAW, event.eventTime)
                startPress(Press(event.getPointerId(i), target, x))
            }
            MotionEvent.ACTION_MOVE -> {
                val p = press ?: return true
                val i = event.findPointerIndex(p.pointerId)
                if (i >= 0) onPressMoved(p, event.getX(i), event.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                removeCallbacks(suggestionLongPressRunnable)
                if (pressedSuggestion >= 0) {
                    val index = pressedSuggestion
                    pressedSuggestion = -1
                    val upX = event.getX(event.actionIndex)
                    if (event.getY(event.actionIndex) < keysTop && suggestionAt(upX) == index) {
                        listener?.onSuggestionPicked(index)
                    }
                    invalidate()
                    return true
                }
                pressedControl?.let { control ->
                    pressedControl = null
                    if (control.contains(event.getX(event.actionIndex), event.getY(event.actionIndex))) {
                        onControlTapped(control)
                    }
                    invalidate()
                    return true
                }
                val p = press ?: return true
                if (event.getPointerId(event.actionIndex) == p.pointerId) finishPress(p, commit = true)
            }
            MotionEvent.ACTION_CANCEL -> cancelPress().also { invalidate() }
        }
        return true
    }

    private fun onControlTapped(control: RectF) {
        val mode = when {
            control === fullWidthRect -> OneHandedMode.OFF
            oneHanded == OneHandedMode.LEFT -> OneHandedMode.RIGHT
            else -> OneHandedMode.LEFT
        }
        listener?.onOneHandedModeChange(mode)
    }

    private fun startPress(p: Press) {
        press = p
        val key = p.target.key
        listener?.onKeyDown(key)
        if (key.type == KeyType.BACKSPACE) {
            // Delete at once; holding repeats (FR-01).
            listener?.onKey(key)
            p.consumed = true
        }
        scheduleLongPress(p)
        invalidate()
    }

    private fun scheduleLongPress(p: Press) {
        removeCallbacks(longPressRunnable)
        val key = p.target.key
        val hasLongPress = when (key.type) {
            // Space: holding it opens the keyboard picker (there is no globe key).
            KeyType.BACKSPACE, KeyType.LANGUAGE, KeyType.SPACE -> true
            KeyType.SHIFT, KeyType.ENTER, KeyType.SHEET, KeyType.EMOJI -> true
            KeyType.CHAR -> key.popup.isNotEmpty()
            KeyType.SPACER -> false
        }
        if (hasLongPress) postDelayed(longPressRunnable, LONG_PRESS_MS)
    }

    private fun onLongPress(p: Press) {
        val key = p.target.key
        when (key.type) {
            KeyType.BACKSPACE -> post(repeatRunnable)
            KeyType.LANGUAGE, KeyType.SPACE -> {
                p.consumed = true
                listener?.onKeyboardPickerRequested()
            }
            KeyType.CHAR -> {
                p.popup = createPopup(p.target, key.popup.map(::cased))
                p.consumed = true
                invalidate()
            }
            KeyType.SHIFT, KeyType.ENTER, KeyType.SHEET, KeyType.EMOJI -> {
                p.consumed = true
                listener?.onKeyLongPress(key)
            }
            KeyType.SPACER -> Unit
        }
    }

    private fun onPressMoved(p: Press, x: Float, y: Float) {
        val popup = p.popup
        if (popup != null) {
            val index = popup.indexAt(x)
            if (index != popup.selected) {
                popup.selected = index
                invalidate()
            }
            return
        }
        // A swipe keeps following the finger; a space bar that was held (the picker) does not.
        if (p.target.key.type == KeyType.SPACE && (p.swiping || !p.consumed)) {
            // Sliding sideways on the space bar switches language instead of moving to a key:
            // the language name follows the finger and the next one slides in; lifting the
            // finger past halfway switches (FR-13).
            val dx = x - p.downX
            if (!p.swiping && abs(dx) > dp(SWIPE_SLOP_DP)) {
                p.swiping = true
                p.consumed = true
                removeCallbacks(longPressRunnable)
            }
            if (p.swiping && spaceSwitchesLanguage) {
                val page = swipePage(p.target)
                swipeKey = p.target
                swipeOffset = dx.coerceIn(-page, page)
                invalidate()
            }
            return
        }
        if (p.consumed) return
        val target = keyAt(x, y) ?: return
        if (target !== p.target) {
            p.target = target
            scheduleLongPress(p)
            invalidate()
        }
    }

    private fun finishPress(p: Press, commit: Boolean) {
        removeCallbacks(longPressRunnable)
        removeCallbacks(repeatRunnable)
        press = null
        if (p.swiping && swipeKey != null) {
            val offset = swipeOffset
            if (commit && abs(offset) >= swipePage(p.target) * SWIPE_COMMIT_FRACTION) {
                // The listener switches language, which starts the fade from this frame.
                listener?.onSpaceSwipe(if (offset > 0) 1 else -1)
            }
            // Not far enough (or nothing to switch to): the name springs back.
            if (swipeKey != null) springBack()
        }
        if (commit) {
            val popup = p.popup
            when {
                popup != null -> listener?.onAlternateText(popup.options[popup.selected])
                !p.consumed -> activate(p.target.key)
            }
        }
        invalidate()
    }

    /** How far the space bar's language name slides before the next one is in its place. */
    private fun swipePage(space: PlacedKey) = max(space.rect.width() / 2, dp(MIN_SWIPE_PAGE_DP))

    private fun springBack() {
        val key = swipeKey
        val from = swipeOffset
        swipeBackAnimator.cancel() // Resets the swipe state.
        if (key == null || from == 0f) return
        swipeKey = key
        swipeOffset = from
        swipeBackAnimator.setFloatValues(from, 0f)
        swipeBackAnimator.start()
    }

    /**
     * Fades the keyboard as it is now out while the keys set next fade in. Call it just before
     * setting the keys of the new language.
     */
    fun startLanguageTransition() {
        val s = style
        swipeBackAnimator.cancel()
        if (s != null && width > 0 && height > 0 && !emojiOpen && placedRows.isNotEmpty()) {
            val picture = Picture()
            val c = picture.beginRecording(width, height)
            drawKeys(c, s, pressed = null)
            picture.endRecording()
            transition = picture
            transitionProgress = 0f
            transitionAnimator.cancel()
            transitionAnimator.start()
        }
        swipeKey = null
        swipeOffset = 0f
        invalidate()
    }

    private fun activate(key: KeyDef) {
        when (key.type) {
            KeyType.CHAR -> listener?.onText(cased(requireNotNull(key.value)))
            KeyType.SPACER -> Unit
            else -> listener?.onKey(key)
        }
    }

    private fun cased(text: String) = if (shiftState.isShifted) text.uppercase(locale) else text

    /**
     * Long-press alternates (FR-02), shown above the key. The first option sits under the finger
     * and the rest extend towards whichever side has room, so the default never moves away from
     * the finger near the screen edges.
     */
    private fun createPopup(anchor: PlacedKey, options: List<String>): Popup {
        val minX = edgePadding
        val maxX = width - edgePadding
        val cellWidth = minOf(anchor.rect.width().coerceAtLeast(dp(36f)), (maxX - minX) / options.size)
        val totalWidth = cellWidth * options.size
        val firstCellLeft = anchor.rect.centerX() - cellWidth / 2
        val extendRight = firstCellLeft + totalWidth <= maxX
        val left = if (extendRight) {
            firstCellLeft.coerceAtLeast(minX)
        } else {
            (minOf(firstCellLeft + cellWidth, maxX) - totalWidth).coerceAtLeast(minX)
        }
        val top = (anchor.rect.top - rowHeight).coerceAtLeast(0f)
        val rect = RectF(left, top, left + totalWidth, top + rowHeight)
        val ordered = if (extendRight) options else options.reversed()
        val popup = Popup(ordered, rect, cellWidth, selected = 0)
        popup.selected = popup.indexAt(anchor.rect.centerX())
        return popup
    }

    // --- Drawing ---

    override fun onDraw(canvas: Canvas) {
        val s = style ?: return
        Trace.beginSection("KeyboardView.onDraw")
        try {
            drawBackground(canvas, s)
            if (stripVisible && !emojiOpen) drawStrip(canvas, s)
            if (emojiOpen) {
                emojiPanel.draw(canvas, s.theme, labelPaint) { cv, r ->
                    iconStroke.color = s.theme.colors.label.argb
                    KeyIcons.backspace(cv, r, iconStroke)
                }
                return
            }
            val p = press
            val pressed = if (p?.popup == null) p?.target else null
            val old = transition
            if (old != null) {
                // The old keys fade out as the new ones fade in, in place.
                val t = transitionProgress
                transitionRect.set(0f, keysTop, width.toFloat(), height.toFloat())
                faded(canvas, ((1f - t) * 255).roundToInt()) { canvas.drawPicture(old) }
                faded(canvas, (t * 255).roundToInt()) { drawKeys(canvas, s, pressed) }
            } else {
                drawKeys(canvas, s, pressed)
            }
            if (pressed != null && s.appearance.keyPopup && pressed.key.type == KeyType.CHAR) {
                drawKeyPreview(canvas, s, pressed)
            }
            p?.popup?.let { drawPopup(canvas, s, it) }
        } finally {
            Trace.endSection()
        }
        PerfLog.onDrawn()
    }

    /** Runs [draw] at [alpha] (0 to 255) over [transitionRect]; an offscreen layer only in between. */
    private inline fun faded(canvas: Canvas, alpha: Int, draw: () -> Unit) {
        when {
            alpha <= 0 -> Unit
            alpha >= 255 -> draw()
            else -> {
                canvas.saveLayerAlpha(transitionRect, alpha)
                draw()
                canvas.restore()
            }
        }
    }

    private fun drawKeys(canvas: Canvas, s: KeyboardStyle, pressed: PlacedKey?) {
        for (row in placedRows) {
            for (pk in row) {
                if (pk.key.type != KeyType.SPACER) drawKey(canvas, s, pk, pressed === pk)
            }
        }
        if (oneHanded != OneHandedMode.OFF) drawOneHandedControls(canvas, s)
    }

    private fun drawBackground(canvas: Canvas, s: KeyboardStyle) {
        areaRect.set(0f, headroom, width.toFloat(), height.toFloat())
        fillPaint.color = s.theme.colors.background.argb
        canvas.drawRect(areaRect, fillPaint)
        val bitmap = s.background ?: return
        // Centre-crop the picture into the keyboard area (FR-43).
        val scale = max(areaRect.width() / bitmap.width, areaRect.height() / bitmap.height)
        val srcW = (areaRect.width() / scale).roundToInt()
        val srcH = (areaRect.height() / scale).roundToInt()
        val srcLeft = (bitmap.width - srcW) / 2
        val srcTop = (bitmap.height - srcH) / 2
        srcRect.set(srcLeft, srcTop, srcLeft + srcW, srcTop + srcH)
        canvas.drawBitmap(bitmap, srcRect, areaRect, bitmapPaint)
        val dim = s.theme.backgroundImage?.dim ?: 0f
        if (dim > 0f) {
            fillPaint.color = Color.argb((dim * 255).roundToInt(), 0, 0, 0)
            canvas.drawRect(areaRect, fillPaint)
        }
    }

    /** Suggestions in equal cells; the primary one in the label colour, others as hints. */
    private fun drawStrip(canvas: Canvas, s: KeyboardStyle) {
        if (stripHeight <= 0f) return
        val c = s.theme.colors
        val cell = width.toFloat() / stripSlots
        // Centred between the keyboard's top edge and the top of the first key row, so the space
        // above the words matches the space below them.
        val top = headroom
        val bottom = keysTop + edgePadding + keyGapY / 2
        // The separators are drawn even when there is nothing to suggest.
        fillPaint.color = c.hint.argb
        val inset = (bottom - top) * 0.3f
        for (i in 1 until stripSlots) {
            canvas.drawRect(i * cell, top + inset, i * cell + dp(1f), bottom - inset, fillPaint)
        }
        suggestions.forEachIndexed { i, text ->
            val slot = slotOf(i)
            keyRect.set(slot * cell, top, (slot + 1) * cell, bottom)
            if (i == pressedSuggestion) {
                keyRect.inset(keyGapX / 2, keyGapY / 2)
                fillPaint.color = c.keyPressed.argb
                canvas.drawRoundRect(keyRect, cornerRadius, cornerRadius, fillPaint)
                keyRect.set(slot * cell, top, (slot + 1) * cell, bottom)
            }
            val shown = ellipsize(text, stripPaint, cell - dp(12f))
            drawCentered(canvas, shown, keyRect, stripPaint, (if (i == primarySuggestion) c.label else c.hint).argb)
        }
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val n = paint.breakText(text, true, maxWidth - paint.measureText("…"), null)
        return text.take(n) + "…"
    }

    private fun drawKeyShape(canvas: Canvas, s: KeyboardStyle, rect: RectF, color: Int) {
        fillPaint.color = color
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint)
        if (s.theme.keyBorderWidthDp > 0f) {
            val inset = borderPaint.strokeWidth / 2
            rect.inset(inset, inset)
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)
            rect.inset(-inset, -inset)
        }
    }

    private fun drawKey(canvas: Canvas, s: KeyboardStyle, pk: PlacedKey, pressed: Boolean) {
        val key = pk.key
        val c = s.theme.colors
        keyRect.set(pk.rect)
        keyRect.inset(keyGapX / 2, keyGapY / 2)

        val color = when {
            pressed -> c.keyPressed
            key.type == KeyType.ENTER -> c.accent
            key.type in FUNCTION_KEYS -> c.functionKey
            else -> c.key
        }
        drawKeyShape(canvas, s, keyRect, color.argb)

        val foreground = if (key.type == KeyType.ENTER && !pressed) c.accentLabel.argb else c.label.argb
        iconStroke.color = foreground
        iconFill.color = foreground

        when (key.type) {
            KeyType.CHAR -> {
                val text = key.label ?: cased(requireNotNull(key.value))
                val paint = when {
                    text == COMMA -> plainLabelPaint
                    text.length == 1 -> labelPaint
                    else -> smallLabelPaint
                }
                drawCentered(canvas, text, keyRect, paint, foreground)
                key.popup.firstOrNull()?.let { hint ->
                    hintPaint.color = c.hint.argb
                    canvas.drawText(hint, keyRect.right - dp(4f), keyRect.top + hintPaint.textSize, hintPaint)
                }
            }
            KeyType.SPACE -> if (pk === swipeKey && swipeOffset != 0f) {
                drawSpaceSwipe(canvas, s, pk)
            } else {
                drawWithArrow(canvas, spaceLabel, keyRect, smallLabelPaint, c.hint.argb)
                if (spaceSwitchesLanguage) {
                    // Slide left or right to switch language (FR-13).
                    val inset = dp(14f)
                    drawCentered(canvas, "‹", keyRect.left + inset, keyRect, smallLabelPaint, c.hint.argb)
                    drawCentered(canvas, "›", keyRect.right - inset, keyRect, smallLabelPaint, c.hint.argb)
                }
            }
            KeyType.SHEET -> drawCentered(canvas, key.label ?: key.target.orEmpty(), keyRect, smallLabelPaint, foreground)
            KeyType.SHIFT -> KeyIcons.shift(canvas, keyRect, iconStroke, iconFill, shiftState)
            KeyType.BACKSPACE -> KeyIcons.backspace(canvas, keyRect, iconStroke)
            KeyType.LANGUAGE -> KeyIcons.globe(canvas, keyRect, iconStroke)
            KeyType.EMOJI -> KeyIcons.smiley(canvas, keyRect, iconStroke, iconFill)
            KeyType.ENTER -> when (enterAction) {
                EnterAction.NEWLINE -> KeyIcons.enter(canvas, keyRect, iconStroke)
                EnterAction.SEARCH -> KeyIcons.search(canvas, keyRect, iconStroke)
                else -> drawCentered(canvas, enterLabel(enterAction), keyRect, smallLabelPaint, foreground)
            }
            KeyType.SPACER -> Unit
        }
    }

    /**
     * The space bar while it is swiped: the current language name moves with the finger and
     * fades, and the next one comes in from the other side. Past the switching point the
     * incoming name takes the label colour, to show that lifting the finger switches.
     */
    private fun drawSpaceSwipe(canvas: Canvas, s: KeyboardStyle, space: PlacedKey) {
        val c = s.theme.colors
        val page = swipePage(space)
        val offset = swipeOffset
        val progress = (abs(offset) / page).coerceIn(0f, 1f)
        val incoming = if (offset > 0) nextLanguageLabel else previousLanguageLabel
        val switches = progress >= SWIPE_COMMIT_FRACTION
        canvas.save()
        canvas.clipRect(keyRect)
        canvas.translate(offset, 0f)
        drawWithArrow(canvas, spaceLabel, keyRect, smallLabelPaint, withAlpha(c.hint.argb, 1f - progress))
        canvas.translate(if (offset > 0) -page else page, 0f)
        val color = if (switches) c.label.argb else c.hint.argb
        drawWithArrow(canvas, incoming, keyRect, smallLabelPaint, withAlpha(color, progress.coerceAtLeast(0.25f)))
        canvas.restore()
    }

    private fun withAlpha(color: Int, fraction: Float): Int =
        Color.argb((Color.alpha(color) * fraction.coerceIn(0f, 1f)).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))

    private fun drawOneHandedControls(canvas: Canvas, s: KeyboardStyle) {
        val c = s.theme.colors
        iconStroke.color = c.label.argb
        for (rect in listOf(switchSideRect, fullWidthRect)) {
            keyRect.set(rect)
            keyRect.inset(keyGapX / 2, keyGapY / 2)
            drawKeyShape(canvas, s, keyRect, (if (pressedControl === rect) c.keyPressed else c.functionKey).argb)
            if (rect === switchSideRect) {
                KeyIcons.chevron(canvas, keyRect, iconStroke, pointLeft = oneHanded == OneHandedMode.RIGHT)
            } else {
                KeyIcons.expand(canvas, keyRect, iconStroke)
            }
        }
    }

    /** The enlarged key shown above the finger while pressing (FR-52). */
    private fun drawKeyPreview(canvas: Canvas, s: KeyboardStyle, pk: PlacedKey) {
        val c = s.theme.colors
        val w = max(pk.rect.width() * 1.2f, dp(44f))
        val h = rowHeight * PREVIEW_ROWS
        val left = (pk.rect.centerX() - w / 2).coerceIn(0f, width - w)
        val bottom = pk.rect.top + keyGapY / 2
        keyRect.set(left, (bottom - h).coerceAtLeast(0f), left + w, bottom)
        drawKeyShape(canvas, s, keyRect, c.popupBackground.argb)
        val text = pk.key.label ?: cased(requireNotNull(pk.key.value))
        val paint = when {
            text == COMMA -> plainPreviewPaint
            text.length == 1 -> previewPaint
            else -> labelPaint
        }
        drawCentered(canvas, text, keyRect, paint, c.label.argb)
    }

    private fun drawPopup(canvas: Canvas, s: KeyboardStyle, popup: Popup) {
        val c = s.theme.colors
        keyRect.set(popup.rect)
        drawKeyShape(canvas, s, keyRect, c.popupBackground.argb)
        popup.options.forEachIndexed { i, option ->
            keyRect.set(
                popup.rect.left + i * popup.cellWidth,
                popup.rect.top,
                popup.rect.left + (i + 1) * popup.cellWidth,
                popup.rect.bottom,
            )
            val selected = i == popup.selected
            if (selected) {
                fillPaint.color = c.accent.argb
                canvas.drawRoundRect(keyRect, cornerRadius, cornerRadius, fillPaint)
            }
            val paint = if (option.length == 1) labelPaint else smallLabelPaint
            drawCentered(canvas, option, keyRect, paint, (if (selected) c.accentLabel else c.label).argb)
        }
    }

    private fun drawCentered(canvas: Canvas, text: String, r: RectF, paint: Paint, color: Int) =
        drawCentered(canvas, text, r.centerX(), r, paint, color)

    /** [text] centred on [x] and on [r] vertically. */
    private fun drawCentered(canvas: Canvas, text: String, x: Float, r: RectF, paint: Paint, color: Int) {
        paint.color = color
        val y = r.centerY() - (paint.descent() + paint.ascent()) / 2
        canvas.drawText(text, x, y, paint)
    }

    /**
     * Like [drawCentered], with an arrow in [text] ("Abc → Српски") raised to the middle of the
     * capitals instead of sitting low on the math axis.
     */
    private fun drawWithArrow(canvas: Canvas, text: String, r: RectF, paint: Paint, color: Int) {
        val at = text.indexOf(ArrowText.ARROW)
        if (at < 0) return drawCentered(canvas, text, r, paint, color)
        val parts = listOf(text.substring(0, at), ArrowText.ARROW.toString(), text.substring(at + 1))
        val widths = parts.map(paint::measureText)
        val y = r.centerY() - (paint.descent() + paint.ascent()) / 2
        val lift = arrowLift.getOrPut(paint.typeface) { ArrowText.lift(paint.typeface) } * paint.textSize
        paint.color = color
        val align = paint.textAlign
        paint.textAlign = Paint.Align.LEFT
        var x = r.centerX() - widths.sum() / 2
        parts.forEachIndexed { i, part ->
            canvas.drawText(part, x, if (i == 1) y - lift else y, paint)
            x += widths[i]
        }
        paint.textAlign = align
    }

    /** [ArrowText.lift] per typeface, measured once. */
    private val arrowLift = HashMap<android.graphics.Typeface?, Float>()

    private fun enterLabel(action: EnterAction): String = context.getString(
        when (action) {
            EnterAction.DONE -> R.string.enter_done
            EnterAction.GO -> R.string.enter_go
            EnterAction.SEND -> R.string.enter_send
            EnterAction.NEXT -> R.string.enter_next
            EnterAction.PREVIOUS -> R.string.enter_previous
            EnterAction.NEWLINE, EnterAction.SEARCH -> error("$action is drawn as an icon")
        },
    )

    private companion object {
        const val BASE_ROW_HEIGHT_DP = 56f

        /** Drawn in the plain font (see plainLabelPaint). */
        const val COMMA = ","


        /** The number and phone pads' rows are this much taller than the letters' rows. */
        const val NUMBER_PAD_ROW_SCALE = 1.2f

        /** The number and phone pads' labels are this much larger than the letters' labels. */
        const val NUMBER_PAD_LABEL_SCALE = 1.2f
        const val BASE_GAP_X_DP = 5f
        const val BASE_GAP_Y_DP = 4f
        /** Height of the key preview, in rows. */
        const val PREVIEW_ROWS = 1.15f
        const val STRIP_HEIGHT_DP = 40f
        const val STRIP_SLOTS = 3
        /** The finger moves this far on the space bar before it counts as a swipe. */
        const val SWIPE_SLOP_DP = 12f

        /** The narrowest distance the language name slides over, for a short space bar. */
        const val MIN_SWIPE_PAGE_DP = 72f

        /** Lifting the finger this far along the slide switches language. */
        const val SWIPE_COMMIT_FRACTION = 0.4f
        const val SWIPE_BACK_MS = 160L
        const val TRANSITION_MS = 200L
        const val ONE_HANDED_FRACTION = 0.84f
        const val LONG_PRESS_MS = 400L
        const val REPEAT_INTERVAL_MS = 50L
        val FUNCTION_KEYS = setOf(KeyType.SHIFT, KeyType.BACKSPACE, KeyType.SHEET, KeyType.LANGUAGE, KeyType.EMOJI)

        /** What the emoji panel's backspace sends, like the keyboard's own. */
        private val BACKSPACE = KeyDef(KeyType.BACKSPACE)
        private val SPACE = KeyDef(KeyType.SPACE)
    }
}
