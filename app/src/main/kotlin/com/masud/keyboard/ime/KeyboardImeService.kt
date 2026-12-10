package com.masud.keyboard.ime

import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.masud.keyboard.R
import com.masud.keyboard.core.emoji.EmojiCatalog
import com.masud.keyboard.core.emoji.EmojiRecents
import com.masud.keyboard.core.input.FieldInfo
import com.masud.keyboard.core.input.FieldType
import com.masud.keyboard.core.input.KeyboardMode
import com.masud.keyboard.core.input.KeyboardModeSelector
import com.masud.keyboard.core.input.PhoneticComposer
import com.masud.keyboard.core.input.ShiftController
import com.masud.keyboard.core.input.ShiftState
import com.masud.keyboard.core.input.WordComposer
import com.masud.keyboard.core.input.previousWord
import com.masud.keyboard.core.language.BundledLanguages
import com.masud.keyboard.core.language.InputMethod
import com.masud.keyboard.core.language.spaceBarName
import com.masud.keyboard.core.layout.KeyDef
import com.masud.keyboard.core.layout.KeyType
import com.masud.keyboard.core.layout.KeyboardLayout
import com.masud.keyboard.core.layout.LayoutKind
import com.masud.keyboard.core.layout.NumberRow
import com.masud.keyboard.core.layout.SheetRows
import com.masud.keyboard.core.settings.KeyboardSettings
import com.masud.keyboard.core.settings.Languages
import com.masud.keyboard.core.settings.OneHandedMode
import com.masud.keyboard.core.suggest.KeyProximity
import com.masud.keyboard.core.suggest.LearnedWords
import com.masud.keyboard.core.suggest.PendingLearning
import com.masud.keyboard.core.suggest.TextShortcuts
import com.masud.keyboard.core.suggest.WordSuggester
import com.masud.keyboard.data.Dictionaries
import com.masud.keyboard.data.Emojis
import com.masud.keyboard.data.Language
import com.masud.keyboard.data.LanguagePacks
import com.masud.keyboard.data.LearnedStore
import com.masud.keyboard.data.SettingsStore
import com.masud.keyboard.data.ShortcutStore
import com.masud.keyboard.data.Themes
import com.masud.keyboard.keyboard.KeyboardStyle
import com.masud.keyboard.keyboard.KeyboardView
import com.masud.keyboard.settings.MainActivity
import com.masud.keyboard.settings.ShortcutActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The keyboard service. Routes key presses from [KeyboardView] to the focused text field
 * through InputConnection, and owns the keyboard state: language, layout, sheet, shift and the
 * word being composed phonetically.
 */
class KeyboardImeService : InputMethodService(), KeyboardView.Listener {

    private lateinit var layouts: LayoutRepository
    private var keyboardView: KeyboardView? = null

    private val shift = ShiftController()
    private var fieldInfo = FieldInfo()
    private lateinit var mode: KeyboardMode
    private var sheetId = KeyboardLayout.SHEET_LETTERS

    private val layout: KeyboardLayout get() = layouts.get(mode.layoutId, fieldLanguage)

    private lateinit var scope: CoroutineScope
    private lateinit var feedback: KeyFeedback

    /** Latest settings; null until the store has been read once. */
    private var settings: KeyboardSettings? = null
    private var style: KeyboardStyle? = null

    private var languages = Languages()

    /** Set while the field types a phonetic language (FR-20); holds the word being typed. */
    private var composer: PhoneticComposer? = null

    /** The phonetic language whose data suggests words (FR-23, FR-32); null when suggestions are off. */
    private var suggestionLanguage: Language? = null

    /** The word before the phonetic word being typed, read once when the word starts. */
    private var phoneticContext: String? = null

    /** Dictionary lookups take a few milliseconds, so they run here, one at a time. */
    private val suggestionThread: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "suggestions").apply { priority = Thread.NORM_PRIORITY - 1 }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    /** The newest Roman word waiting for suggestions; older requests are skipped. */
    @Volatile
    private var latestRoman = ""

    /** What the strip shows now, so a tap commits exactly that. */
    private var stripItems: List<String> = emptyList()

    /**
     * Set while the field types a direct language with suggestion data (FR-30 to FR-32); the
     * word being typed is then composing text, so Space can replace it.
     */
    private var wordLanguage: Language? = null
    private val words = WordComposer()
    private var proximity = KeyProximity.QWERTY

    /** The word before the one being typed, read once when the word starts. */
    private var wordContext: String? = null

    @Volatile
    private var latestTyped = ""

    /** Next-word predictions shown while no word is being typed (FR-32). */
    private var predictions: List<String> = emptyList()
    private var predictionRequest = 0

    /**
     * The last autocorrection or shortcut, which Backspace straight after undoes (FR-31).
     * Undoing an autocorrection learns the word as typed; undoing a shortcut doesn't.
     */
    private class Undo(val committed: String, val original: String, val learnOriginal: Boolean = true)
    private var undo: Undo? = null

    /** Words whose autocorrection the user undid in this session; Space leaves them alone. */
    private val keptAsTyped = HashSet<String>()

    /** True right after a tapped suggestion added a space, which punctuation then replaces. */
    private var autoSpace = false

    /** Recently used emoji (FR-04), read when the service starts. */
    private lateinit var emojiRecents: EmojiRecents

    /** The user's learned words (FR-33): as last read from [LearnedStore], plus [pendingLearning]. */
    private var learned = LearnedWords()

    /** The user's text shortcuts (tnku → Thank you), expanded by Space. */
    private var shortcuts = TextShortcuts()

    /** Selected text the strip offers to save as a shortcut, or null. */
    private var shortcutOffer: String? = null

    /** The shortcut whose actions (edit, delete) the strip shows after a long press on its text. */
    private var shortcutMenu: TextShortcuts.Shortcut? = null

    /** A shortcut just deleted from the strip, which it offers to bring back. */
    private var deletedShortcut: TextShortcuts.Shortcut? = null

    /** Learning not saved yet; saved in batches ([flushLearning]), not on every word. */
    private val pendingLearning = PendingLearning()
    private val flushLearningTask = Runnable { flushLearning() }

    /** NFR-11: false in password and incognito fields, and when learning is turned off. */
    private val mayLearn: Boolean get() = LearnedWords.mayLearn(fieldInfo, settings?.suggestions?.learnWords ?: true)

    override fun onCreate() {
        super.onCreate()
        layouts = LayoutRepository(assets)
        emojiRecents = Emojis.readRecents(this)
        feedback = KeyFeedback(this)
        selectMode()
        scope = MainScope()
        // Settings change in the settings app's process; DataStore delivers them here live.
        scope.launch {
            SettingsStore.get(this@KeyboardImeService).data.collect(::applySettings)
        }
        scope.launch {
            LearnedStore.get(this@KeyboardImeService).data.collect { words ->
                // Changes not saved yet still count.
                learned = pendingLearning.applyTo(words)
                applyLearnedWords()
            }
        }
        scope.launch {
            ShortcutStore.get(this@KeyboardImeService).data.collect { saved ->
                val hadAny = shortcuts.shortcuts.isNotEmpty()
                shortcuts = saved
                // Shortcuts need the word being typed, even with suggestions turned off.
                if (hadAny != saved.shortcuts.isNotEmpty()) {
                    finishComposing()
                    selectMode()
                    render()
                }
            }
        }
    }

    override fun onDestroy() {
        flushLearning(wait = true)
        scope.cancel()
        suggestionThread.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        PerfLog.begin(PerfLog.Metric.CREATE_INPUT_VIEW_TO_DRAW)
        val view = KeyboardView(this).apply { listener = this@KeyboardImeService }
        // Keep keys clear of the navigation bar on edge-to-edge devices.
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            v.updatePadding(bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom)
            insets
        }
        keyboardView = view
        // Until DataStore delivers, read the small settings file directly, so the first frame
        // already has the chosen theme. (Blocking on DataStore here deadlocks on a cold start.)
        val current = settings ?: SettingsStore.readSnapshot(this)
        style = null
        applySettings(current)
        return view
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Dark mode may have changed, which picks a different theme when following the system.
        settings?.let { style = null; applySettings(it) }
    }

    private fun applySettings(new: KeyboardSettings) {
        val old = settings
        settings = new
        feedback.settings = new.feedback
        if (old != null && old.languages.packsRevision != new.languages.packsRevision) {
            // The settings app downloaded, updated or removed a language pack (FR-12).
            LanguagePacks.invalidate()
            layouts.clearDownloaded()
            Dictionaries.clearDownloaded()
        }
        val newLanguages = new.languages.available { LanguagePacks.find(this, it) != null }
        val languageChanged = newLanguages.active != languages.active
        languages = newLanguages
        if (languageChanged ||
            old?.appearance?.numberRow != new.appearance.numberRow ||
            old?.languages?.phoneticSuggestions != new.languages.phoneticSuggestions ||
            old?.suggestions != new.suggestions ||
            old?.languages?.packsRevision != new.languages.packsRevision
        ) {
            finishComposing()
            selectMode()
            sheetId = mode.sheetId
            render()
        }
        val view = keyboardView ?: return
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val theme = Themes.catalog(this, new).resolve(new.theme, night)
        val previous = style
        if (previous == null || previous.theme != theme || previous.appearance != new.appearance) {
            style = KeyboardStyle.resolve(this, theme, new.appearance, previous).also(view::setStyle)
            render()
        }
    }

    /**
     * Only the keyboard (strip and keys) is touchable and pushes the app's content up; the
     * headroom above it (for key previews and popups) lets touches through to the app.
     */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val view = keyboardView ?: return
        if (isFullscreenMode || !view.isShown) return
        val location = IntArray(2)
        view.getLocationInWindow(location)
        val top = location[1] + view.headroom.toInt()
        outInsets.contentTopInsets = top
        outInsets.visibleTopInsets = top
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.set(0, top, view.width, location[1] + view.height)
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        PerfLog.begin(PerfLog.Metric.START_INPUT_TO_DRAW)
        super.onStartInputView(info, restarting)
        composer?.clear()
        resetWords()
        keyboardView?.showEmoji(null)
        shortcutOffer = null
        shortcutMenu = null
        deletedShortcut = null
        fieldInfo = EditorInfoMapper.map(info.inputType, info.imeOptions)
        selectMode()
        sheetId = mode.sheetId
        shift.reset()
        updateAutoCaps()
        render()
        // The strip is never empty when the keyboard opens: it offers words for where the cursor is.
        requestPredictions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        keyboardView?.cancelPress()
        finishComposing()
        flushLearning()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // The cursor moved away from the word being composed (a tap elsewhere, or the app
        // changed the text): keep the word as it is and start fresh.
        val c = composer
        if (c != null && c.isComposing && (candidatesEnd < 0 || newSelStart != newSelEnd || newSelEnd != candidatesEnd)) {
            c.clear()
            currentInputConnection?.finishComposingText()
            updateStrip()
        }
        if (words.isComposing && (candidatesEnd < 0 || newSelStart != newSelEnd || newSelEnd != candidatesEnd)) {
            words.clear()
            currentInputConnection?.finishComposingText()
            updateStrip()
        }
        // Typing on, or moving the cursor, puts the strip back to suggestions.
        if ((oldSelStart != newSelStart || oldSelEnd != newSelEnd) && (shortcutMenu != null || deletedShortcut != null)) {
            shortcutMenu = null
            deletedShortcut = null
            updateStrip()
        }
        updateShortcutOffer(newSelStart, newSelEnd)
        // Mid-word the capitals can't change, so skip asking the app (a blocking call) on
        // every letter typed.
        if (words.isComposing || composer?.isComposing == true) return
        val before = shift.state
        updateAutoCaps()
        if (shift.state != before) render()
    }

    /**
     * While text is selected, the strip offers to save it as a shortcut. Not in password or
     * private fields, and not for text that already is a shortcut's.
     */
    private fun updateShortcutOffer(selStart: Int, selEnd: Int) {
        val offer = if (selStart != selEnd && mayLearnHistory && fieldInfo.type == FieldType.TEXT) {
            currentInputConnection?.getSelectedText(0)?.toString()
                ?.takeIf { TextShortcuts.isValidText(it) && shortcuts.shortcuts.none { s -> s.text == it } }
        } else {
            null
        }
        if (offer != shortcutOffer) {
            shortcutOffer = offer
            updateStrip()
        }
    }

    // --- KeyboardView.Listener ---

    override fun onKeyDown(key: KeyDef) = feedback.onKeyDown(key.type)

    override fun onOneHandedModeChange(mode: OneHandedMode) {
        scope.launch {
            SettingsStore.get(this@KeyboardImeService).updateData {
                it.copy(appearance = it.appearance.copy(oneHanded = mode))
            }
        }
    }

    override fun onText(text: String) {
        if (wordLanguage != null) {
            typeWithSuggestions(text)
            return
        }
        val c = composer
        if (c != null && !c.isComposing) {
            // On the letters, a phonetic punctuation key types its conversion (`.` is `।`).
            val shown = if (sheetId == KeyboardLayout.SHEET_LETTERS) c.convertAlone(text) else text
            if (attachPunctuation(text, shown)) return
        }
        if (c != null && sheetId != KeyboardLayout.SHEET_LETTERS && text == AVRO_CHANDRABINDU) {
            // `^` is Avro's chandrabindu; from the symbols page it joins the word (cha^d → চাঁদ),
            // then the letters come back for the rest of the word.
            typePhonetic(c, text)
            showSheet(KeyboardLayout.SHEET_LETTERS)
            return
        }
        if (c != null && c.isComposing && sheetId != KeyboardLayout.SHEET_LETTERS && text == AVRO_BACKTICK) {
            // Avro uses ` inside words: t`` is ৎ. The symbols page stays, for the second one.
            typePhonetic(c, text)
            return
        }
        if (c == null || sheetId != KeyboardLayout.SHEET_LETTERS) {
            commitLiteral(text)
            return
        }
        typePhonetic(c, text)
    }

    /** Phonetic: the letter joins the word, which is converted as a whole. */
    private fun typePhonetic(c: PhoneticComposer, text: String) {
        undo = null
        autoSpace = false
        if (!c.isComposing) {
            phoneticContext = previousWord(currentInputConnection?.getTextBeforeCursor(CONTEXT_LENGTH, 0) ?: "")
            predictions = emptyList()
        }
        c.type(text)
        currentInputConnection?.setComposingText(c.text, 1)
        updateStrip()
        requestSuggestions()
        afterCharacter()
    }

    /** Long-press alternates type exactly what they show (an accented letter joins the word). */
    override fun onAlternateText(text: String) {
        val c = composer
        when {
            wordLanguage != null -> typeWithSuggestions(text)
            // ঁ on a long-press joins the phonetic word as Avro's `^`, so the word converts whole.
            c != null && text == CHANDRABINDU -> typePhonetic(c, AVRO_CHANDRABINDU)
            c != null && !c.isComposing && attachPunctuation(text) -> Unit
            else -> commitLiteral(text)
        }
    }

    /** FR-30, FR-31: letters build the word; anything else ends it, with autocorrect. */
    private fun typeWithSuggestions(text: String) {
        val ic = currentInputConnection ?: return
        undo = null
        if (words.accepts(text)) {
            if (!words.isComposing) {
                wordContext = previousWord(ic.getTextBeforeCursor(CONTEXT_LENGTH, 0) ?: "")
                predictions = emptyList()
            }
            autoSpace = false
            words.type(text)
            ic.setComposingText(words.text, 1)
            requestWordSuggestions()
            afterCharacter()
            return
        }
        if (words.isComposing) {
            commitWord(text)
        } else {
            // "word " from a tapped suggestion, then "." gives "word. ".
            if (autoSpace && text in ATTACHING_PUNCTUATION && ic.getTextBeforeCursor(1, 0)?.toString() == " ") {
                ic.deleteSurroundingText(1, 0)
                // In a web address the punctuation joins the word: google + . -> google.
                ic.commitText(if (fieldInfo.type == FieldType.URL) text else "$text ", 1)
            } else {
                ic.commitText(text, 1)
            }
            autoSpace = false
            predictions = emptyList()
        }
        updateStrip()
        afterCharacter()
    }

    /**
     * Commits the word being typed and [separator]: the autocorrection if there is one and
     * autocorrect is on, else the word as typed. Remembers what to restore for Backspace.
     */
    private fun commitWord(separator: String) {
        val ic = currentInputConnection ?: return
        val typed = words.text
        // Only Space expands a shortcut; Backspace straight after puts the shortcut back.
        val expansion = if (separator == " ") shortcuts.expansionFor(typed) else null
        if (expansion != null) {
            ic.commitText(expansion + separator, 1)
            undo = Undo(expansion + separator, typed + separator, learnOriginal = false)
            words.clear()
            latestTyped = ""
            return
        }
        val result = words.suggestions ?: suggestNow(typed)
        val fix = result?.takeIf { it.autocorrected && autocorrects && typed.lowercase() !in keptAsTyped }?.commit
        val commit = fix ?: typed
        ic.commitText(commit + separator, 1)
        undo = if (fix != null) Undo(commit + separator, typed + separator) else null
        if (fix == null) learn(typed, now = false)
        words.clear()
        latestTyped = ""
    }

    /**
     * FR-33: counts a new word kept as typed, or learns it [now] (an undone autocorrection, or
     * the typed word tapped in the strip). Never when [mayLearn] is false (NFR-11).
     */
    private fun learn(word: String, now: Boolean) {
        val language = wordLanguage ?: suggestionLanguage ?: return
        if (!mayLearn || !LearnedWords.isLearnable(word)) return
        val known = Dictionaries.loadedWords(language)?.isKnown(word)
            ?: Dictionaries.loadedPhonetic(language)?.isKnown(word)
            ?: return
        // Dictionary words need no learning, unless the user overruled a change to one (ill ↛ I'll).
        if (!now && known) return
        val change = PendingLearning.Change(language.id, word, learnNow = now)
        pendingLearning.add(change)
        val before = learned.learned(language.id).size
        learned = PendingLearning.apply(learned, change)
        // Suggestions use a newly learned word at once; the file is written later, in a batch.
        if (learned.learned(language.id).size != before) applyLearnedWords()
        mainHandler.removeCallbacks(flushLearningTask)
        mainHandler.postDelayed(flushLearningTask, LEARNING_SAVE_DELAY_MS)
    }

    /**
     * Saves waiting learning changes in one write, applied to the latest stored list so a word
     * the settings app deleted meanwhile stays deleted. Runs at most every few seconds while
     * typing, and when the keyboard closes; [wait] blocks briefly, for when the service stops.
     */
    private fun flushLearning(wait: Boolean = false) {
        mainHandler.removeCallbacks(flushLearningTask)
        if (pendingLearning.isEmpty) return
        val changes = pendingLearning.drain()
        val save: suspend () -> Unit = {
            LearnedStore.get(this@KeyboardImeService).updateData { stored -> changes.fold(stored, PendingLearning::apply) }
        }
        if (wait) {
            runBlocking { withTimeoutOrNull(SAVE_ON_STOP_TIMEOUT_MS) { save() } }
        } else {
            scope.launch { save() }
        }
    }

    /** Gives the suggester the active language's learned words. */
    private fun applyLearnedWords() {
        val language = wordLanguage ?: suggestionLanguage ?: return
        val phonetic = wordLanguage == null
        val learned = learned
        val proximity = proximity
        // Loads the data on first use, off the main thread, so the first word has suggestions.
        suggestionThread.execute {
            try {
                val start = SystemClock.uptimeMillis()
                if (phonetic) {
                    val loaded = Dictionaries.loadedPhonetic(language) != null
                    val suggester = Dictionaries.phonetic(language, proximity)
                    suggester.setUserWords(suggester.userWordList(learned, language.id))
                    if (!loaded) PerfLog.log("loadSuggestions", start)
                } else {
                    val loaded = Dictionaries.loadedWords(language) != null
                    Dictionaries.words(language, proximity).setUserWords(learned.asWordList(language.id))
                    if (!loaded) PerfLog.log("loadSuggestions", start)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not load suggestions for ${language.id}", e)
            }
        }
    }

    /**
     * Never in web-address fields, where a typed address must stay as typed; suggestions are
     * still offered there.
     */
    private val autocorrects: Boolean get() = (settings?.suggestions?.autocorrect ?: false) && fieldInfo.type != FieldType.URL

    /**
     * Fields with word suggestions and shortcuts: ordinary text, and web addresses (a browser's
     * address bar is also where people search). Nothing is learned in web-address fields.
     */
    private val suggestsWords: Boolean get() = fieldInfo.type == FieldType.TEXT || fieldInfo.type == FieldType.URL

    /** Suggestions on this thread, for Space pressed before the background lookup finished. */
    private fun suggestNow(typed: String): WordSuggester.Suggestions? {
        val language = wordLanguage ?: return null
        val suggester = Dictionaries.loadedWords(language) ?: return null
        return try {
            suggester.suggest(typed, wordContext)
        } catch (e: Exception) {
            Log.w(TAG, "Suggestions failed for ${language.id}", e)
            null
        }
    }

    private fun requestWordSuggestions() {
        val language = wordLanguage ?: return
        val typed = words.text
        val context = wordContext
        latestTyped = typed
        val proximity = proximity
        val typedAt = SystemClock.uptimeMillis()
        suggestionThread.execute {
            if (typed != latestTyped) return@execute
            val result = try {
                Dictionaries.words(language, proximity).suggest(typed, context)
            } catch (e: Exception) {
                Log.w(TAG, "Suggestions failed for ${language.id}", e)
                return@execute
            }
            mainHandler.post {
                if (wordLanguage === language && words.offer(typed, result)) {
                    updateStrip()
                    PerfLog.log("keyToSuggestions", typedAt)
                }
            }
        }
    }

    /** After a word and a space, the likely next words (FR-32). */
    private fun requestPredictions() {
        val language = wordLanguage ?: suggestionLanguage ?: return
        val phonetic = wordLanguage == null
        predictions = emptyList()
        if (settings?.suggestions?.nextWord == false) return
        val ic = currentInputConnection ?: return
        val previous = previousWord(ic.getTextBeforeCursor(CONTEXT_LENGTH, 0) ?: "")
        val request = ++predictionRequest
        val proximity = proximity
        suggestionThread.execute {
            if (request != predictionRequest) return@execute
            val next = try {
                if (phonetic) Dictionaries.phonetic(language, proximity).predict(previous) else Dictionaries.words(language, proximity).predict(previous)
            } catch (e: Exception) {
                Log.w(TAG, "Predictions failed for ${language.id}", e)
                return@execute
            }
            mainHandler.post {
                val current = wordLanguage ?: suggestionLanguage
                if (request == predictionRequest && current === language && !words.isComposing && composer?.isComposing != true) {
                    predictions = next
                    updateStrip()
                }
            }
        }
    }

    private fun resetWords() {
        words.clear()
        latestTyped = ""
        predictions = emptyList()
        predictionRequest++
        undo = null
        autoSpace = false
    }

    private fun commitLiteral(text: String) {
        autoSpace = false
        finishComposing()
        currentInputConnection?.commitText(text, 1) ?: return
        afterCharacter()
    }

    private fun afterCharacter() {
        if (shift.state.isShifted) {
            val before = shift.state
            shift.onCharacterTyped()
            if (shift.state != before) render()
        }
    }

    override fun onKey(key: KeyDef) {
        val ic = currentInputConnection ?: return
        when (key.type) {
            KeyType.SPACE -> {
                if (wordLanguage != null && words.isComposing) {
                    commitWord(" ")
                } else {
                    // Phonetic: when Space commits a suggested word instead of the exact
                    // conversion (cha: চা, not ছা), Backspace straight after puts the conversion back.
                    val c = composer
                    val replaced = c?.takeIf { it.isComposing && suggestionLanguage != null && it.text != it.converted }
                        ?.let { it.text to it.converted }
                    finishComposing()
                    ic.commitText(" ", 1)
                    undo = replaced?.let { (shown, exact) -> Undo("$shown ", "$exact ") }
                }
                autoSpace = false
                requestPredictions()
                updateStrip()
                // After a symbol and a space, go back to letters.
                if (layout.kind == LayoutKind.TEXT && sheetId != KeyboardLayout.SHEET_LETTERS) {
                    showSheet(KeyboardLayout.SHEET_LETTERS)
                }
            }
            KeyType.BACKSPACE -> {
                val c = composer
                val u = undo
                undo = null
                autoSpace = false
                if (wordLanguage != null && words.backspace()) {
                    ic.setComposingText(words.text, 1)
                    if (words.isComposing) requestWordSuggestions() else {
                        ic.finishComposingText()
                        latestTyped = ""
                    }
                    updateStrip()
                } else if (u != null && ic.getTextBeforeCursor(u.committed.length, 0)?.toString() == u.committed) {
                    // FR-31: Backspace straight after an autocorrection puts back what was typed
                    // (for phonetic typing, the exact conversion instead of the suggested word).
                    ic.deleteSurroundingText(u.committed.length, 0)
                    ic.commitText(u.original, 1)
                    val original = u.original.trimEnd()
                    if (u.learnOriginal) {
                        if (mayLearn) keptAsTyped += original.lowercase()
                        learn(original, now = true)
                    }
                    predictions = emptyList()
                    updateStrip()
                } else if (c != null && c.backspace()) {
                    // Composing an empty string removes the word from the field.
                    ic.setComposingText(c.text, 1)
                    if (!c.isComposing) ic.finishComposingText()
                    updateStrip()
                    requestSuggestions()
                } else {
                    // Key events let each app delete selections, emoji and clusters its own way.
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                    if (predictions.isNotEmpty()) {
                        predictions = emptyList()
                        updateStrip()
                    }
                }
            }
            // sendKeyChar('\n') runs the field's editor action (send, search, next...) when it
            // has one, and otherwise sends Enter, which inserts a newline (FR-01).
            KeyType.ENTER -> {
                finishComposing()
                undo = null
                autoSpace = false
                predictions = emptyList()
                sendKeyChar('\n')
                updateStrip()
            }
            KeyType.SHIFT -> {
                shift.onShiftTap(SystemClock.uptimeMillis())
                render()
            }
            KeyType.SHEET -> showSheet(requireNotNull(key.target))
            KeyType.LANGUAGE -> if (languages.enabled.size > 1) switchLanguage(1) else switchKeyboard()
            KeyType.EMOJI -> openEmoji()
            KeyType.CHAR, KeyType.SPACER -> Unit // Characters arrive through onText.
        }
    }

    /** Long presses on the special keys of the letters sheet, so every key does something when held. */
    override fun onKeyLongPress(key: KeyDef) {
        when (key.type) {
            // Caps lock.
            KeyType.SHIFT -> {
                shift.lock()
                render()
            }
            // A new line, even in fields where Enter sends or searches.
            KeyType.ENTER -> {
                finishComposing()
                undo = null
                predictions = emptyList()
                currentInputConnection?.commitText("\n", 1)
                updateStrip()
            }
            // ?123 goes straight to the second symbols page.
            KeyType.SHEET -> {
                val target = requireNotNull(key.target)
                val more = layout.sheets.keys.firstOrNull { it != target && it != KeyboardLayout.SHEET_LETTERS && it != sheetId }
                showSheet(if (target != KeyboardLayout.SHEET_LETTERS && more != null) more else target)
            }
            // The emoji key opens the keyboard's settings.
            KeyType.EMOJI -> {
                finishComposing()
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            else -> onKey(key)
        }
    }

    /** Holding a shortcut's text in the strip shows its actions: edit, delete, cancel. */
    override fun onSuggestionLongPressed(index: Int): Boolean {
        if (wordLanguage == null || !words.isComposing || index != 0) return false
        val typed = words.text
        val shortcut = shortcuts.shortcuts.firstOrNull { it.trigger.equals(typed, ignoreCase = true) } ?: return false
        if (stripItems.getOrNull(0) != shortcuts.expansionFor(typed)) return false
        shortcutMenu = shortcut
        updateStrip()
        return true
    }

    override fun onKeyboardPickerRequested() {
        getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }

    override fun onSpaceSwipe(direction: Int) {
        if (languages.enabled.size > 1) switchLanguage(direction)
    }

    /** FR-21, FR-23: a tap commits that candidate, or the Roman letters as typed. */
    // --- Emoji (FR-04) ---

    /** Ends the word being typed and opens the emoji panel; the list loads off the main thread the first time. */
    private fun openEmoji() {
        finishComposing()
        undo = null
        val catalog = Emojis.loaded()
        if (catalog != null) {
            showEmojiPanel(catalog)
            return
        }
        suggestionThread.execute {
            val loaded = try {
                Emojis.catalog(this)
            } catch (e: Exception) {
                Log.w(TAG, "Could not load emoji", e)
                return@execute
            }
            mainHandler.post { showEmojiPanel(loaded) }
        }
    }

    private fun showEmojiPanel(catalog: EmojiCatalog) {
        val view = keyboardView ?: return
        view.showEmoji(catalog, emojiRecents.emoji, getString(R.string.emoji_recent))
        predictions = emptyList()
        updateStrip()
    }

    private fun closeEmojiPanel() {
        if (keyboardView?.isEmojiOpen != true) return
        keyboardView?.showEmoji(null)
        requestPredictions()
        updateStrip()
    }

    override fun onEmoji(text: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        // NFR-11: no history in password or incognito fields.
        if (mayLearnHistory) {
            emojiRecents.used(text)
            val snapshot = EmojiRecents(emojiRecents.emoji)
            suggestionThread.execute { runCatching { Emojis.saveRecents(this, snapshot) } }
        }
    }

    override fun onEmojiPanelClosed() = closeEmojiPanel()

    /** Recently used emoji are history: never in password or incognito fields (NFR-11). */
    private val mayLearnHistory: Boolean get() = !fieldInfo.noPersonalizedLearning && fieldInfo.type != FieldType.PASSWORD

    override fun onSuggestionPicked(index: Int) {
        if (stripItems.getOrNull(index).isNullOrBlank()) return
        shortcutOffer?.let { selected ->
            ShortcutActivity.save(this, selected)
            return
        }
        shortcutMenu?.let { shortcut ->
            shortcutMenu = null
            when (index) {
                STRIP_EDIT -> ShortcutActivity.edit(this, shortcut.trigger)
                STRIP_DELETE -> {
                    deletedShortcut = shortcut
                    shortcuts = shortcuts.remove(shortcut.trigger)
                    scope.launch { ShortcutStore.get(this@KeyboardImeService).updateData { it.remove(shortcut.trigger) } }
                }
            }
            updateStrip()
            return
        }
        deletedShortcut?.let { shortcut ->
            deletedShortcut = null
            shortcuts = shortcuts.put(shortcut.trigger, shortcut.text)
            scope.launch { ShortcutStore.get(this@KeyboardImeService).updateData { it.put(shortcut.trigger, shortcut.text) } }
            updateStrip()
            return
        }
        if (wordLanguage != null) {
            val text = stripItems.getOrNull(index) ?: return
            val ic = currentInputConnection ?: return
            // Tapping the word as typed, over a correction, means it is a real word.
            if (words.isComposing && text == words.text && words.suggestions?.autocorrected == true) learn(text, now = true)
            // Replaces the composing word, or follows the last one for a prediction.
            ic.commitText("$text ", 1)
            words.clear()
            latestTyped = ""
            undo = null
            autoSpace = true
            requestPredictions()
            updateStrip()
            return
        }
        val c = composer ?: return
        val text = stripItems.getOrNull(index) ?: return
        undo = null
        if (!c.isComposing) {
            // A predicted next word (FR-32).
            currentInputConnection?.commitText("$text ", 1)
            autoSpace = true
            requestPredictions()
            updateStrip()
            return
        }
        // Picking the classic conversion over the suggested word teaches it (FR-33).
        if (text == c.converted && text != c.text) learn(text, now = true)
        c.clear()
        currentInputConnection?.let { ic ->
            ic.commitText(text, 1)
            ic.commitText(" ", 1)
        }
        // As in English, punctuation typed next replaces this space.
        autoSpace = true
        updateStrip()
    }

    /**
     * After a tapped suggestion added a space, punctuation [text] replaces that space and is
     * followed by one, the same in every language: "word" then "," gives "word, ". [shown] is
     * what the key types. Returns false, typing nothing, when that doesn't apply.
     */
    private fun attachPunctuation(text: String, shown: String = text): Boolean {
        if (!autoSpace || text !in ATTACHING_PUNCTUATION) return false
        autoSpace = false
        val ic = currentInputConnection ?: return false
        if (ic.getTextBeforeCursor(1, 0)?.toString() != " ") return false
        ic.deleteSurroundingText(1, 0)
        // In a web address the punctuation joins the word: google + . -> google.
        ic.commitText(if (fieldInfo.type == FieldType.URL) shown else "$shown ", 1)
        undo = null
        predictions = emptyList()
        updateStrip()
        afterCharacter()
        return true
    }

    // --- Languages (FR-10 to FR-13) ---

    private val english: Language get() = requireNotNull(LanguagePacks.find(this, BundledLanguages.ENGLISH))

    /**
     * Text and web-address fields type the active language: a browser's address bar is also
     * where people search, in their own language. Email and password fields always type English.
     */
    private val typesActiveLanguage: Boolean get() = fieldInfo.type == FieldType.TEXT || fieldInfo.type == FieldType.URL

    private val fieldLanguage: Language
        get() = if (typesActiveLanguage) LanguagePacks.find(this, languages.active) ?: english else english

    private fun selectMode() {
        val language = fieldLanguage
        val pack = language.pack
        mode = KeyboardModeSelector.select(fieldInfo, pack.layout, settings?.appearance?.numberRow ?: false)
        composer = if (pack.input == InputMethod.PHONETIC && mode.layoutId == pack.layout) {
            PhoneticComposer(
                LanguagePacks.converter(language, requireNotNull(pack.phoneticRules)),
                pack.alternativeRules.map { LanguagePacks.converter(language, it) },
                // Autocorrect off: the word stays as typed, the best match waits in the strip.
                replacesWithBest = autocorrects,
            )
        } else {
            null
        }
        val newSuggestionLanguage = language.takeIf { pack.suggestions != null && composer != null && languages.phoneticSuggestions }
        if (newSuggestionLanguage?.id != suggestionLanguage?.id) predictions = emptyList()
        suggestionLanguage = newSuggestionLanguage
        val s = settings?.suggestions
        val wantsWords = s == null || s.show || s.autocorrect || s.nextWord || shortcuts.shortcuts.isNotEmpty()
        val newWordLanguage = language.takeIf {
            wantsWords && pack.suggestions != null && composer == null && suggestsWords && mode.layoutId == pack.layout
        }
        if (newWordLanguage?.id != wordLanguage?.id) resetWords()
        wordLanguage = newWordLanguage
        if (newWordLanguage != null || newSuggestionLanguage != null) {
            proximity = KeyProximity.fromLayout(layouts.get(mode.layoutId, language))
            applyLearnedWords()
        }
    }

    /** Looks up candidates for the phonetic word being typed and shows them when ready (FR-23). */
    private fun requestSuggestions() {
        val c = composer ?: return
        val language = suggestionLanguage ?: return
        val roman = c.romanText
        val classic = c.converted
        val context = phoneticContext
        val proximity = proximity
        latestRoman = roman
        if (roman.isEmpty()) return
        val typedAt = SystemClock.uptimeMillis()
        suggestionThread.execute {
            if (roman != latestRoman) return@execute // The word has changed again; skip to the newest.
            val words = try {
                Dictionaries.phonetic(language, proximity).suggest(roman, classic, context)
            } catch (e: Exception) {
                // Bad data must not take typing down; the classic conversion still works.
                Log.w(TAG, "Suggestions failed for ${language.id}", e)
                return@execute
            }
            mainHandler.post {
                showCandidates(c, roman, words)
                PerfLog.log("keyToSuggestions", typedAt)
            }
        }
    }

    private fun showCandidates(c: PhoneticComposer, roman: String, words: List<String>) {
        if (c !== composer) return
        val shown = c.text
        // A conversion the user went back to earlier in this session (Backspace after Space) wins.
        val exact = c.converted
        val ordered = if (exact in keptAsTyped && words.firstOrNull() != exact) listOf(exact) + (words - exact) else words
        if (!c.offerCandidates(roman, ordered)) return
        if (c.text != shown) currentInputConnection?.setComposingText(c.text, 1)
        updateStrip()
    }

    private fun switchLanguage(steps: Int) {
        finishComposing()
        keyboardView?.showEmoji(null)
        languages = languages.switched(steps)
        val active = languages.active
        scope.launch {
            SettingsStore.get(this@KeyboardImeService).updateData {
                it.copy(languages = it.languages.copy(active = active))
            }
        }
        selectMode()
        sheetId = mode.sheetId
        shift.reset()
        updateAutoCaps()
        // The old keyboard fades out while the new one fades in.
        keyboardView?.startLanguageTransition()
        render()
        // The strip is never empty when the keyboard opens: it offers words for where the cursor is.
        requestPredictions()
    }

    /** The space bar name of the language [steps] away, shown while the space bar is swiped. */
    private fun neighbourLabel(steps: Int): String {
        if (languages.enabled.size < 2) return ""
        return LanguagePacks.find(this, languages.switched(steps).active)?.pack?.spaceBarName.orEmpty()
    }

    // --- Helpers ---

    /**
     * Commits the word being composed: for phonetic input the best candidate or the classic
     * conversion; for direct input the word as typed.
     */
    private fun finishComposing() {
        if (words.isComposing) {
            currentInputConnection?.finishComposingText()
            words.clear()
            latestTyped = ""
            updateStrip()
        }
        val c = composer ?: return
        if (!c.isComposing) return
        currentInputConnection?.commitText(c.text, 1)
        // A word the dictionary doesn't have, committed as converted, counts towards learning it.
        if (suggestionLanguage != null && c.text == c.converted) learn(c.text, now = false)
        c.clear()
        updateStrip()
    }

    private fun updateStrip() {
        var primary = 0
        stripItems = when {
            keyboardView?.isEmojiOpen == true -> emptyList()
            // Selected text: the whole strip offers to save it as a shortcut.
            shortcutOffer != null -> listOf(getString(R.string.shortcuts_save_selection))
            shortcutMenu != null -> listOf(
                getString(R.string.shortcuts_strip_edit),
                getString(R.string.shortcuts_strip_delete),
                getString(R.string.cancel),
            ).also { primary = -1 }
            deletedShortcut != null -> listOf(getString(R.string.shortcuts_strip_deleted, deletedShortcut?.trigger))
            composer?.isComposing == true -> requireNotNull(composer).let { c ->
                c.stripChoices().also { primary = it.indexOf(c.text) }
            }
            composer != null -> predictions.also { primary = -1 }
            wordLanguage != null && words.isComposing && shortcuts.expansionFor(words.text) != null -> {
                // A shortcut: Space will type its text, so the strip shows that first.
                val expansion = requireNotNull(shortcuts.expansionFor(words.text))
                val others = words.suggestions?.words.orEmpty().takeIf { settings?.suggestions?.show != false }.orEmpty()
                (listOf(expansion) + others.filter { it != expansion }).take(3).also { primary = 0 }
            }
            wordLanguage != null && words.isComposing -> {
                val result = words.suggestions
                if (result == null || settings?.suggestions?.show == false) {
                    emptyList()
                } else {
                    val commit = if (result.autocorrected && autocorrects && words.text.lowercase() !in keptAsTyped) result.commit else words.text
                    primary = result.words.indexOf(commit)
                    result.words
                }
            }
            wordLanguage != null -> predictions.also { primary = -1 }
            else -> emptyList()
        }
        val view = keyboardView ?: return
        // The strip shows in text and web-address fields, never for passwords or numbers.
        val visible = suggestsWords && layout.kind == LayoutKind.TEXT
        view.setSuggestions(
            visible,
            stripItems,
            primary = if (stripItems.isEmpty()) -1 else primary,
            fullWidth = shortcutOffer != null || deletedShortcut != null,
            // Suggestions are ranked, best in the middle; the shortcut actions read left to right.
            ranked = shortcutMenu == null,
        )
    }

    private fun showSheet(id: String) {
        sheetId = id
        if (id == KeyboardLayout.SHEET_LETTERS) updateAutoCaps()
        render()
    }

    /** With a single language, the globe key moves to the next keyboard app. */
    private fun switchKeyboard() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && shouldOfferSwitchingToNextInputMethod()) {
            switchToNextInputMethod(false)
        } else {
            onKeyboardPickerRequested()
        }
    }

    /**
     * Capitalise at the start of a sentence when the field asks for it. Never for phonetic
     * input, where a capital letter is a different sound (`t` ত, `T` ট).
     */
    private fun updateAutoCaps() {
        val info = currentInputEditorInfo ?: return
        if (sheetId != KeyboardLayout.SHEET_LETTERS || info.inputType == InputType.TYPE_NULL) return
        if (composer != null && !fieldLanguage.pack.capitalizes) {
            shift.setAutoCaps(false)
            return
        }
        val ic = currentInputConnection ?: return
        shift.setAutoCaps(ic.getCursorCapsMode(info.inputType) != 0)
    }

    private fun render() {
        val view = keyboardView ?: return
        val layout = layout
        val otherDigits = otherNumberRows()
        val numberRow = if (shouldShowNumberRow(mode, layout)) NumberRow.withOtherDigits(layout.numberRow, otherDigits) else null
        val rows = SheetRows.build(layout, sheetId, mode.variant, numberRow, otherDigits)
        view.setKeyboard(
            rows = rows,
            // Shift only applies to letters; symbol sheets are never upper-cased.
            shiftState = if (sheetId == KeyboardLayout.SHEET_LETTERS) shift.state else ShiftState.OFF,
            enterAction = fieldInfo.enterAction,
            locale = Locale.forLanguageTag(layout.locale),
            spaceLabel = fieldLanguage.pack.spaceBarName,
            spaceSwitchesLanguage = languages.enabled.size > 1 && typesActiveLanguage,
            numberPad = layout.kind == LayoutKind.NUMERIC || layout.kind == LayoutKind.PHONE,
            nextLanguage = neighbourLabel(1),
            previousLanguage = neighbourLabel(-1),
        )
        updateStrip()
    }

    /** The number rows of the other enabled languages, for the long press on each digit. */
    private fun otherNumberRows(): List<List<KeyDef>> = languages.enabled
        .filter { it != fieldLanguage.id }
        .mapNotNull { id -> LanguagePacks.find(this, id) }
        .mapNotNull { language -> runCatching { layouts.get(language.pack.layout, language).numberRow }.getOrNull() }

    private fun shouldShowNumberRow(mode: KeyboardMode, layout: KeyboardLayout) =
        mode.showNumberRow && layout.kind == LayoutKind.TEXT && layout.numberRow.isNotEmpty()

    private companion object {
        const val TAG = "KeyboardIme"

        /** The shortcut actions in the strip, by cell. */
        const val STRIP_EDIT = 0
        const val STRIP_DELETE = 1

        const val CHANDRABINDU = "\u0981"
        const val AVRO_CHANDRABINDU = "^"
        const val AVRO_BACKTICK = "`"

        /**
         * Punctuation that ends a sentence or clause, in every script the packs use. Typed right
         * after a tapped suggestion, it takes the place of the space the suggestion added.
         */
        val ATTACHING_PUNCTUATION = setOf(
            ".", ",", "!", "?", ";", ":", "…", "।", "॥", "،", "؟", "؛", "۔", "።", "፣", "፤", "፧", "։",
        )

        /** Learning is saved at most this often while typing (and when the keyboard closes). */
        const val LEARNING_SAVE_DELAY_MS = 5_000L
        const val SAVE_ON_STOP_TIMEOUT_MS = 1_000L

        /** Characters read before the cursor to find the previous word. */
        const val CONTEXT_LENGTH = 64
    }
}
