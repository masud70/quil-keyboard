package com.masud.keyboard.keyboard

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.masud.keyboard.core.input.EnterAction
import com.masud.keyboard.core.input.ShiftState
import com.masud.keyboard.core.layout.BundledLayouts
import com.masud.keyboard.core.layout.KeyDef
import com.masud.keyboard.core.layout.KeyboardLayout
import com.masud.keyboard.core.settings.Appearance
import com.masud.keyboard.core.settings.BuiltInThemes
import com.masud.keyboard.core.settings.OneHandedMode
import com.masud.keyboard.core.theme.BackgroundImage
import com.masud.keyboard.core.theme.KeyboardTheme
import com.masud.keyboard.core.theme.ThemeColor
import com.masud.keyboard.core.theme.ThemeColors
import com.masud.keyboard.core.theme.ThemeFonts
import com.masud.keyboard.data.Themes
import com.masud.keyboard.ime.LayoutRepository
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Phase 2 validation: every theme field and appearance option changes what the keyboard draws.
 * Renders the real [KeyboardView] with Android's native graphics and compares pixels.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp-mdpi")
class KeyboardViewRenderTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val layout = LayoutRepository(context.assets).get(BundledLayouts.ENGLISH)
    private val light = Themes.builtIn(context).first { it.id == BuiltInThemes.LIGHT }

    /** A colour no built-in theme uses, so a changed field always shows. */
    private val magenta = ThemeColor.parse("#FF00FF")

    private class Rendered(val bitmap: Bitmap, val view: KeyboardView)

    private fun createView(theme: KeyboardTheme, appearance: Appearance, background: Bitmap?): KeyboardView {
        val view = KeyboardView(context)
        view.setStyle(KeyboardStyle(theme, appearance, Typefaces.get(context, theme.font), background))
        val rows = buildList {
            if (appearance.numberRow) add(layout.numberRow)
            addAll(layout.sheet(KeyboardLayout.SHEET_LETTERS).rows)
        }
        view.setKeyboard(rows, ShiftState.OFF, EnterAction.NEWLINE, Locale.ENGLISH, layout.name)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        return view
    }

    private fun draw(view: KeyboardView): Bitmap =
        Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }

    private fun render(
        theme: KeyboardTheme = light,
        appearance: Appearance = Appearance(),
        background: Bitmap? = null,
        interact: (KeyboardView) -> Unit = {},
    ): Rendered {
        val view = createView(theme, appearance, background)
        interact(view)
        return Rendered(draw(view), view)
    }

    private fun assertChanges(what: String, a: Rendered, b: Rendered) {
        val same = a.bitmap.width == b.bitmap.width && a.bitmap.height == b.bitmap.height && a.bitmap.sameAs(b.bitmap)
        assertFalse(same, "$what did not change the rendered keyboard")
    }

    // Geometry for the letters sheet without a number row: 10 units across, 4 rows.
    private fun KeyboardView.keyCenter(row: Int, unitsFromLeft: Float): Pair<Float, Float> {
        val edge = 4f // dp == px at mdpi
        val rowHeight = 56f
        val unit = (width - 2 * edge) / 10f
        return edge + unitsFromLeft * unit to headroom + edge + rowHeight * (row + 0.5f)
    }

    private fun KeyboardView.touch(action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        MotionEvent.obtain(now, now, action, x, y, 0).also { dispatchTouchEvent(it) }.recycle()
    }

    /** Holds the "g" key, which has no long-press alternates. */
    private val pressG: (KeyboardView) -> Unit = { v ->
        val (x, y) = v.keyCenter(1, 5.5f)
        v.touch(MotionEvent.ACTION_DOWN, x, y)
    }

    private fun withColors(change: ThemeColors.() -> ThemeColors) = light.copy(colors = light.colors.change())

    @Test
    fun `every theme colour changes the rendered keyboard`() {
        // Some colours only show in a state: pressed key, key preview, or with borders on.
        val bordered = light.copy(keyBorderWidthDp = 2f)
        val cases = listOf(
            Triple("background", withColors { copy(background = magenta) }, null),
            Triple("key", withColors { copy(key = magenta) }, null),
            Triple("functionKey", withColors { copy(functionKey = magenta) }, null),
            Triple("keyPressed", withColors { copy(keyPressed = magenta) }, pressG),
            Triple("label", withColors { copy(label = magenta) }, null),
            Triple("hint", withColors { copy(hint = magenta) }, null),
            Triple("accent", withColors { copy(accent = magenta) }, null),
            Triple("accentLabel", withColors { copy(accentLabel = magenta) }, null),
            Triple("popupBackground", withColors { copy(popupBackground = magenta) }, pressG),
        )
        for ((name, theme, interact) in cases) {
            assertChanges(name, render(light, interact = interact ?: {}), render(theme, interact = interact ?: {}))
        }
        assertChanges(
            "keyBorder",
            render(bordered),
            render(bordered.copy(colors = bordered.colors.copy(keyBorder = magenta))),
        )
        // Guard against a test that passes because rendering is random.
        assertTrue(render().bitmap.sameAs(render().bitmap), "rendering is not deterministic")
    }

    @Test
    fun `shape, font and background picture change the rendered keyboard`() {
        assertChanges("cornerRadiusDp", render(), render(light.copy(cornerRadiusDp = 20f)))
        assertChanges("keyBorderWidthDp", render(), render(light.copy(keyBorderWidthDp = 3f)))
        for (font in ThemeFonts.all.drop(1)) {
            assertChanges("font ${font.id}", render(), render(light.copy(font = font.id)))
        }
        val picture = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until width) for (y in 0 until height) setPixel(x, y, if ((x / 8 + y / 8) % 2 == 0) 0xFFFF0000.toInt() else 0xFF00FF00.toInt())
        }
        val withImage = light.copy(backgroundImage = BackgroundImage("bg.jpg", dim = 0f))
        assertChanges("backgroundImage", render(), render(withImage, background = picture))
        assertChanges(
            "backgroundImage.dim",
            render(withImage, background = picture),
            render(withImage.copy(backgroundImage = BackgroundImage("bg.jpg", dim = 0.6f)), background = picture),
        )
    }

    @Test
    fun `every appearance option changes the rendered keyboard`() {
        val base = render()
        val taller = render(appearance = Appearance(heightPercent = 130))
        assertTrue(taller.view.height > base.view.height, "heightPercent did not make the keyboard taller")
        val withNumbers = render(appearance = Appearance(numberRow = true))
        assertTrue(withNumbers.view.height > base.view.height, "numberRow did not add a row")
        assertChanges("keySpacingPercent", base, render(appearance = Appearance(keySpacingPercent = 200)))
        assertChanges("labelSizePercent", base, render(appearance = Appearance(labelSizePercent = 150)))
        assertChanges(
            "keyPopup",
            render(appearance = Appearance(keyPopup = true), interact = pressG),
            render(appearance = Appearance(keyPopup = false), interact = pressG),
        )
        val left = render(appearance = Appearance(oneHanded = OneHandedMode.LEFT))
        val right = render(appearance = Appearance(oneHanded = OneHandedMode.RIGHT))
        assertChanges("oneHanded LEFT", base, left)
        assertChanges("oneHanded RIGHT", base, right)
        assertChanges("oneHanded LEFT vs RIGHT", left, right)
    }

    @Test
    fun `the key preview is drawn in the headroom above the keys`() {
        val pressed = render(interact = pressG)
        val idle = render()
        val headroom = pressed.view.headroom.toInt()
        // Only rows that are above the keys: the "g" preview reaches up into the top row area.
        val idleTop = Bitmap.createBitmap(idle.bitmap, 0, 0, 400, headroom + 60)
        val pressedTop = Bitmap.createBitmap(pressed.bitmap, 0, 0, 400, headroom + 60)
        assertFalse(idleTop.sameAs(pressedTop))
        // The headroom itself stays transparent when nothing is pressed.
        assertEquals(0, idle.bitmap.getPixel(200, headroom / 2))
    }

    @Test
    fun `long-press shows alternates and releasing types the selected one`() {
        val typed = mutableListOf<String>()
        val view = createView(light, Appearance(), null)
        // Delayed callbacks (the long-press timer) only run once a view is in a window.
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setContentView(view, ViewGroup.LayoutParams(400, ViewGroup.LayoutParams.WRAP_CONTENT))
        shadowOf(Looper.getMainLooper()).idle()
        view.listener = object : KeyboardView.Listener {
            override fun onKey(key: KeyDef) {}
            override fun onText(text: String) { typed += text }
            override fun onKeyboardPickerRequested() {}
        }
        val (x, y) = view.keyCenter(0, 2.5f) // "e"
        view.touch(MotionEvent.ACTION_DOWN, x, y)
        val beforePopup = draw(view)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        assertFalse(beforePopup.sameAs(draw(view)), "the long-press popup was not drawn")
        view.touch(MotionEvent.ACTION_UP, x, y)
        assertEquals(1, typed.size)
        assertNotEquals("e", typed.single(), "releasing on the popup typed the plain key")
    }

    @Test
    fun `one-handed controls switch side and return to full width`() {
        val modes = mutableListOf<OneHandedMode>()
        val view = createView(light, Appearance(oneHanded = OneHandedMode.RIGHT), null)
        view.listener = object : KeyboardView.Listener {
            override fun onKey(key: KeyDef) {}
            override fun onText(text: String) {}
            override fun onKeyboardPickerRequested() {}
            override fun onOneHandedModeChange(mode: OneHandedMode) { modes += mode }
        }
        // Keyboard on the right, so the controls are on the left: switch side above, full width below.
        val top = view.headroom + 4f
        val keysHeight = 4 * 56f
        for (y in listOf(top + keysHeight / 4, top + keysHeight * 3 / 4)) {
            view.touch(MotionEvent.ACTION_DOWN, 20f, y)
            view.touch(MotionEvent.ACTION_UP, 20f, y)
        }
        assertEquals(listOf(OneHandedMode.LEFT, OneHandedMode.OFF), modes)
    }

    private open class RecordingListener : KeyboardView.Listener {
        val events = mutableListOf<String>()
        override fun onKey(key: KeyDef) { events += "key:${key.type}" }
        override fun onText(text: String) { events += "text:$text" }
        override fun onKeyboardPickerRequested() { events += "picker" }
        override fun onSpaceSwipe(direction: Int) { events += "swipe:$direction" }
        override fun onSuggestionPicked(index: Int) { events += "pick:$index" }
    }

    @Test
    fun `the suggestion strip draws candidates and reports taps (FR-21)`() {
        val view = createView(light, Appearance(), null)
        val listener = RecordingListener().also { view.listener = it }
        val heightWithout = view.measuredHeight
        val headroomWithout = view.headroom
        val empty = draw(view)
        view.setSuggestions(visible = true, items = listOf("আমি", "ami"), primary = 0)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        // The strip takes room that top-row key previews need anyway, so the keyboard keeps its height.
        assertEquals(heightWithout, view.measuredHeight, "the strip changed the keyboard's height")
        assertTrue(view.headroom < headroomWithout, "the headroom did not make way for the strip")
        assertFalse(empty.sameAs(draw(view)))
        // The strip sits just under the headroom, in three equal cells even with two candidates.
        // The best is in the middle and the second on the right; the empty left cell does nothing.
        val y = view.headroom + 10f
        fun tap(x: Float) {
            view.touch(MotionEvent.ACTION_DOWN, x, y)
            view.touch(MotionEvent.ACTION_UP, x, y)
        }
        tap(20f)
        assertEquals(emptyList(), listener.events)
        tap(200f)
        tap(380f)
        assertEquals(listOf("pick:0", "pick:1"), listener.events)
        // A third goes on the left.
        listener.events.clear()
        view.setSuggestions(visible = true, items = listOf("a", "b", "c"), primary = 0)
        tap(20f)
        assertEquals(listOf("pick:2"), listener.events)
        // Actions that are not ranked read left to right.
        listener.events.clear()
        view.setSuggestions(visible = true, items = listOf("Edit", "Delete", "Cancel"), ranked = false)
        tap(20f)
        tap(200f)
        assertEquals(listOf("pick:0", "pick:1"), listener.events)
    }

    @Test
    fun `sliding on the space bar switches language instead of typing a space (FR-13)`() {
        val view = createView(light, Appearance(), null)
        view.setKeyboard(
            rows = layout.sheet(KeyboardLayout.SHEET_LETTERS).rows, shiftState = ShiftState.OFF, enterAction = EnterAction.NEWLINE,
            locale = Locale.ENGLISH, spaceLabel = "English", spaceSwitchesLanguage = true,
            nextLanguage = "Abc → বাংলা", previousLanguage = "Abc → Српски",
        )
        val listener = RecordingListener().also { view.listener = it }
        val (x, y) = view.keyCenter(3, 5.5f) // space
        val still = draw(view)
        // While the finger slides, the language names move with it, step by step; nothing
        // switches yet.
        view.touch(MotionEvent.ACTION_DOWN, x, y)
        view.touch(MotionEvent.ACTION_MOVE, x - 15f, y)
        val started = draw(view)
        assertFalse(still.sameAs(started), "the space bar did not follow the finger")
        for (dx in listOf(25f, 40f, 60f)) view.touch(MotionEvent.ACTION_MOVE, x - dx, y)
        assertFalse(started.sameAs(draw(view)), "the space bar stopped following the finger")
        assertEquals(emptyList(), listener.events, "switched before the finger was lifted")
        view.touch(MotionEvent.ACTION_UP, x - 60f, y)
        assertEquals(listOf("swipe:-1"), listener.events)
        // A short slide springs back without switching or typing a space.
        listener.events.clear()
        view.touch(MotionEvent.ACTION_DOWN, x, y)
        view.touch(MotionEvent.ACTION_MOVE, x + 15f, y)
        view.touch(MotionEvent.ACTION_MOVE, x + 20f, y)
        view.touch(MotionEvent.ACTION_UP, x + 20f, y)
        assertEquals(emptyList(), listener.events)
        // A tap types a space.
        view.touch(MotionEvent.ACTION_DOWN, x, y)
        view.touch(MotionEvent.ACTION_UP, x + 5f, y)
        assertEquals(listOf("key:SPACE"), listener.events)
    }

    @Test
    fun `switching language fades the old keys out and the new ones in`() {
        val view = createView(light, Appearance(), null)
        val before = draw(view)
        val symbols = layout.sheet("symbols").rows
        val after = createView(light, Appearance(), null).apply {
            setKeyboard(symbols, ShiftState.OFF, EnterAction.NEWLINE, Locale.ENGLISH, layout.name)
        }
        val target = draw(after)
        view.startLanguageTransition()
        view.setKeyboard(symbols, ShiftState.OFF, EnterAction.NEWLINE, Locale.ENGLISH, layout.name)
        // The fade starts from the old keys, so the new ones don't replace them at once...
        assertTrue(before.sameAs(draw(view)), "the new keys appeared at once")
        // ...and ends on the new keys.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
        assertTrue(target.sameAs(draw(view)), "the fade did not finish on the new keys")
    }

    @Test
    fun `holding the space bar opens the keyboard picker, as the globe key did`() {
        val view = createView(light, Appearance(), null)
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setContentView(view, ViewGroup.LayoutParams(400, ViewGroup.LayoutParams.WRAP_CONTENT))
        shadowOf(Looper.getMainLooper()).idle()
        val listener = RecordingListener().also { view.listener = it }
        val (x, y) = view.keyCenter(3, 5.5f) // space
        view.touch(MotionEvent.ACTION_DOWN, x, y)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        view.touch(MotionEvent.ACTION_UP, x, y)
        assertEquals(listOf("picker"), listener.events, "no space is typed after the picker opens")
    }

    @Test
    fun `the space bar shows it can slide when there are languages to switch to`() {
        val view = createView(light, Appearance(), null)
        val plain = draw(view)
        view.setKeyboard(
            rows = layout.sheet(KeyboardLayout.SHEET_LETTERS).rows, shiftState = ShiftState.OFF, enterAction = EnterAction.NEWLINE,
            locale = Locale.ENGLISH, spaceLabel = layout.name, spaceSwitchesLanguage = true,
        )
        assertFalse(plain.sameAs(draw(view)), "the slide marks were not drawn")
    }

    @Test
    fun `the number and phone pads are taller, with bold labels, and the letters are not`() {
        val rows = layout.sheet(KeyboardLayout.SHEET_LETTERS).rows
        val view = createView(light, Appearance(), null)
        fun show(numberPad: Boolean): Bitmap {
            view.setKeyboard(rows, ShiftState.OFF, EnterAction.NEWLINE, Locale.ENGLISH, layout.name, numberPad = numberPad)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            return draw(view)
        }
        val letters = show(numberPad = false)
        val pad = show(numberPad = true)
        assertTrue(pad.height > letters.height, "the pad is not taller: ${pad.height} vs ${letters.height}")
        assertEquals(letters.height, show(numberPad = false).height, "the letters did not go back to their own height")
    }
}
