# Quil Keyboard: development notes

This page is for developers: what is built, how to build it, and how the code is organised. For using the keyboard, see the [README](../README.md).

An Android keyboard (IME) for English, Bangla and over 90 more languages. Suggestions run on the phone, typed text never leaves the device, and themes are fully customisable. Licensed under Apache-2.0.

The full requirements are in [Android Custom Keyboard — Requirements.pdf](../Android%20Custom%20Keyboard%20—%20Requirements.pdf). Requirement IDs such as FR-01 and NFR-60 are cited in code comments and tests.

## Status

Phases 1 (Foundation) and 2 (Themes and appearance) are built and tested on a Redmi Note 10S running Android 13. Phase 3 (Languages and Bangla phonetic) is built; publishing the downloadable packs waits for a public repository. Phase 4 (Suggestions v1) is built for English and Bangla.

| Requirement | State |
|---|---|
| FR-01 QWERTY, shift and caps lock, space, repeating backspace, Enter that matches the field's action | Done; tested on the phone |
| FR-02 Number and symbol sheets, long-press alternates | Done; tested on the phone. Every key on the letters sheet does something when held: letters offer a symbol by position (`LongPressSymbols`), the comma punctuation, shift caps lock, Enter a new line, ?123 the second symbols page, and the emoji key the settings. Text shortcuts (tnku → Thank you) expand on Space and undo with Backspace (`TextShortcuts`); selecting text offers **+ Save as shortcut** in the strip, and holding a shortcut's text in the strip offers Edit, Delete (with Undo) and Cancel; both open `ShortcutActivity` over the app |
| FR-03 Email, URL, number, phone and password layouts | Done; tested on the phone |
| FR-60 Onboarding: enable, set as default, try in test fields | Done; tested on the phone |
| FR-04 Emoji panel with recently used emoji | Done: the emoji key opens a full-height panel with all Unicode 16.0 emoji the phone can draw: category tabs along the top, recently used first, ABC, space and backspace along the bottom. Hold an emoji for its skin tones, then tap one or slide to it. Tested on the phone and on Android 8 |
| Layout JSON validation fails the build (FR-14, NFR-60) | Done |
| Performance baseline for NFR-01 to NFR-04 | Recorded for one phone ([docs/performance-baseline.md](performance-baseline.md)); NFR-01 target revised in [docs/decisions.md](decisions.md) |
| Typing works in at least 5 common apps | Tested in the app's own fields and in Settings search. The other apps are for the phone's owner to try |
| FR-40, FR-41 Built-in themes (nine, including Quil Light and Quil Dark in the app icon's colours); separate light and dark themes that follow the system | Done; tested on the phone |
| FR-42, FR-46 Theme editor for every colour, key shape and border, with a live preview | Done; tested on the phone |
| FR-43 Background picture with crop and dim | Done; covered by the render test. Picking a photo has not been tried on the phone |
| FR-44 Key label fonts, including two Bangla fonts | Done; tested on the phone |
| FR-45 Import and export of theme files | Not started (a Could). Themes are already plain JSON ([docs/theme-format.md](theme-format.md)) |
| FR-50 to FR-53 Height, number row, key spacing, label size, key preview, one-handed mode | Done; tested on the phone. With the number row on, a digit's long press offers the same digit in the other enabled languages (১ for 1), and the letters no longer offer digits. Key corners are adjustable too |
| FR-54 Keypress sound and vibration, each with a strength setting | Done; vibration tested on the phone |
| FR-10, FR-11 English on by default (Bangla and the rest are offered at setup); languages turned on and off in settings | Done; tested on the phone |
| FR-12 Bundled English pack; other packs, Bangla included, download on demand and can be removed | Done. 109 downloadable packs, 100 languages: Bangla (Avro rules and word data), phonetic twins of ten keyboards (`tools/phonetic/translit.py`, named Abc → Serbian and so on), Amharic and Tigrinya (`ethiopic.py`), Sanskrit, Assamese (`assamese.py`), keyboard layouts for 79 languages (`tools/languages/keyboards.py`), French, German and Spanish, and phonetic packs for 11 Indian languages and Russian ([docs/language-packs.md](language-packs.md)). Published to the `language-packs` GitHub release by a workflow |
| FR-13 Switch language with the globe key or a slide on the space bar; space bar shows the language | Done with the slide: the space bar shows the language between ‹ › marks. The name follows the finger, the next one slides in, and lifting the finger switches, with the keys fading to the new language. There is no globe key (dropped as unnecessary); holding the space bar opens the keyboard picker. Tested on the phone |
| FR-20 Avro phonetic input | Done; all 414 cases of the reference Avro test suite match. Tested on the phone |
| FR-21 Converted word previews in the strip, with the Roman text as an option | Done; tested on the phone |
| FR-22 Conjuncts, hasant, ZWNJ | Conversion checked by tests. Bangla conjuncts draw correctly in the field and the strip on three devices: a Redmi Note 10S (Android 13), a Galaxy SM-S731W (Android 16) and an Android 8.0 emulator (the minimum version) |
| FR-23 Bangla dictionary suggestions | Done, with a suggester of our own. It finds 120,000 Bangla words by loose phonetic keys and ranks them by frequency and context, with completions and typo tolerance. It beats the earlier Avro port on held-out text (below). Tested on the emulator |
| FR-24 Bangla digits and punctuation (০–৯, ।, ৳) | Done; tested on the phone |
| FR-30 Strip with 3 candidates: completion and correction | English: done; tested on the emulator and a phone ([docs/suggestions.md](suggestions.md)). Also in web-address fields (with shortcuts), where autocorrect is off and nothing is learned |
| FR-31 Autocorrect that one Backspace undoes | English: done; tested on the emulator |
| FR-32 Next-word prediction (n-gram) | Done: English bigrams from Simple English Wikipedia, Bangla bigrams from Bangla Wikipedia |
| FR-33 Learns the user's words; view and delete them | Done for English and Bangla (Settings → Text correction); tested on the emulator |
| FR-34 All prediction on the device, offline | Done; no network code in the keyboard |
| NFR-11 No learning in password or incognito fields | Done; `LearnedWordsTest`, and checked in a password field on the emulator |
| Phase 4 validation: accuracy and keystroke savings on held-out text | English: 42.9% keystroke savings, 74% of typos repaired, 0.1% of correct words changed. Bangla: 26% keystroke savings. Space commits the intended word for 98.5% of Avro-spelt and 89.6% of casually spelt words, against 97.9% and 82.1% for the old Avro port. Run `./gradlew :core:evaluateSuggestions` ([docs/suggestions.md](suggestions.md)) |
| Every theme field and appearance option changes the rendered keyboard | Checked by `KeyboardViewRenderTest` (Robolectric, real Android graphics) |

## Build

You need:
- JDK 21
- An Android SDK with platform `android-37.2`. To install it, run `sdkmanager "platforms;android-37.2"`.
- `ANDROID_HOME` set, or a `local.properties` file containing `sdk.dir=...`.

```sh
./gradlew check assembleDebug     # tests, lint, debug APK
./gradlew installDebug            # install on a connected device
./gradlew installProfile          # optimised build with timing logs, for measuring
./gradlew buildLanguagePacks      # downloadable language packs and index.json, in build/packs/
adb logcat -s KeyboardPerf:I      # performance timings (debug and profile builds)
```

`:app:preBuild` depends on `:core:test`, so a layout, theme or language pack file with a missing or misspelled key fails the build.

Builds download languages from the address in `gradle.properties` (`packIndexUrl`, see [docs/language-packs.md](language-packs.md)). Signed release builds need the release key in the environment; the **Release** workflow builds and publishes them ([docs/releasing.md](releasing.md)).

Settings are shared between the settings app (its own `:settings` process) and the keyboard through a multi-process DataStore, so changes reach the keyboard immediately.

## Project layout

```
core/   Pure Kotlin (JVM). Tested without Android.
  layout/    Layout models, JSON loading (LayoutLoader), semantic checks (LayoutValidator)
  input/     Field types, keyboard-mode selection, shift/caps-lock state machine
  theme/     Theme model, colours, JSON loading and checks (ThemeLoader, ThemeValidator)
  settings/  All user settings as one typed model; built-in theme catalogue
  language/  Language pack model and checks
  phonetic/  Avro-format phonetic rules and converter
  pack/      Downloadable pack index and the installer that checks packs
app/    Android app: keyboard service and settings in one APK.
  ime/       KeyboardImeService, KeyFeedback, EditorInfoMapper, LayoutRepository, PerfLog
  keyboard/  KeyboardView (Canvas), KeyboardStyle, KeyIcons
  data/      SettingsStore (multi-process DataStore), built-in themes, background pictures,
             language packs and dictionaries, pack downloads
  settings/  Compose settings app: onboarding, themes, theme editor, size and layout, sound and vibration
  assets/layouts/  Bundled layout files (en_qwerty, numpad, phone)
  assets/themes/   Built-in theme files
  assets/languages/, assets/phonetic/  Language packs and Avro phonetic rules (MPL-2.0)
  assets/fonts/    Bundled Bangla fonts, a theme font choice (OFL-1.1)
  suggest/         Suggestion data as text: English (AOSP, Simple English Wikipedia), Bangla
                   (wordfreq, OpenSubtitles, Bangla Wikipedia). The build compiles it into assets/suggest/
packs/  Sources of the downloadable language packs (FR-12)
tools/phonetic/  Scripts that generate the phonetic packs (Indian languages, Russian)
tools/dictionary/  Scripts that build the suggestion data from word lists and Wikipedia
docs/   Decisions, layout and theme file formats, licence register, performance baseline
```

## Docs

- [docs/decisions.md](decisions.md): answers to the open questions in the requirements
- [docs/language-packs.md](language-packs.md): downloadable language packs: checks, formats, publishing
- [docs/releasing.md](releasing.md): publishing the app, and the signing key
- [docs/phonetic-schemes.md](phonetic-schemes.md): how to type the downloadable phonetic languages
- [docs/suggestions.md](suggestions.md): word suggestions, autocorrect, learning, and how they are measured
- [docs/layout-format.md](layout-format.md): how to write a layout file
- [docs/theme-format.md](theme-format.md): how to write a theme file
- [docs/language-format.md](language-format.md): language packs, phonetic typing and the rule format
- [docs/licence-register.md](licence-register.md): every dependency and dataset with its licence (NFR-50)
- [docs/performance-baseline.md](performance-baseline.md): how to measure NFR-01 to NFR-04, with a table for the results
