# Licence register (NFR-50)

Every dependency and dataset that ships in the app, its language packs or its build is listed here, with its licence. The app itself is Apache-2.0. GPL code must not be added.

The app shows these licences in **Settings → About → Open-source licences** (`AboutScreen.kt`), with the full texts in `assets/licences/`, the font folder and the emoji folder. Android's build drops the libraries' own licence files from the APK, so this screen is how users get them. Keep the screen's list and this register in step.

## Code dependencies

| Component | Used for | Licence | Ships in APK |
|---|---|---|---|
| Kotlin standard library | Language runtime | Apache-2.0 | Yes |
| kotlinx.serialization | Parsing layout, theme and settings JSON | Apache-2.0 | Yes |
| kotlinx.coroutines | Settings updates in the keyboard | Apache-2.0 | Yes |
| AndroidX Core, Activity | Android support libraries | Apache-2.0 | Yes |
| AndroidX DataStore | Settings storage shared by the keyboard and settings app | Apache-2.0 | Yes |
| Jetpack Compose (UI, Material 3) | Settings app UI | Apache-2.0 | Yes |
| Android Gradle Plugin, Gradle | Build | Apache-2.0 | No |
| JUnit 4 (via kotlin-test-junit) | Unit tests | EPL-1.0 | No |
| Robolectric | Rendering tests on the JVM | MIT | No |
| AndroidX Test Core | Test helpers | Apache-2.0 | No |

## Data

| Dataset | Used for | Licence | Notes |
|---|---|---|---|
| Layout files in `assets/layouts/` | Key layouts | Apache-2.0 | Written for this project |
| Theme files in `assets/themes/` | Built-in themes | Apache-2.0 | Written for this project |
| Hind Siliguri font (`assets/fonts/hind_siliguri.ttf`) | Bangla key labels (FR-44) | OFL-1.1 | Licence text ships next to it in `hind_siliguri_OFL.txt` |
| Noto Sans Bengali font (`assets/fonts/noto_sans_bengali.ttf`) | Bangla key labels (FR-44) | OFL-1.1 | Licence text ships next to it in `noto_sans_bengali_OFL.txt` |
| Avro phonetic rules (`packs/bn/phonetic/avro.json`) | Bangla phonetic input (FR-20) | MPL-2.0 | From [ibus-avro](https://github.com/sarim/ibus-avro) (`avrolib.js`, jsAvroPhonetic by Rifat Nabi, © OmicronLab), converted to JSON. MPL is per file: this file stays MPL-2.0 and its source is the file itself. Licence text ships next to it |
| Avro reference tests (`core/src/test/resources/avro/`) | Phonetic test suite (NFR-61) | MPL-1.1 | From [jsAvroPhonetic](https://github.com/torifat/jsAvroPhonetic) `test/avro-lib.test.js`, converted to JSON. Test only, not in the APK |
| Avro dictionary, suffixes and autocorrect, and search patterns (`core/src/test/resources/avro-port/`, licence text in `dictionary/avro/` and `phonetic/`) | Baseline for the suggestion evaluation (tests only) | MPL-2.0 | From [ibus-avro](https://github.com/sarim/ibus-avro) (`avrodict.js`, `dbsearch.js`, `suffixdict.js`, `autocorrect.js`, `avroregexlib.js`, © OmicronLab), converted to JSON and text files; the words are unchanged. Used with the Avro-port suggester in `core/src/test/.../dictionary/`, which the app no longer ships. Not in the APK |
| Avro rules for Assamese (`packs/as/phonetic/avro_as.json`) | Assamese phonetic input | MPL-2.0 | The Avro rules above with র typed as ৰ, by `tools/phonetic/assamese.py`. Stays MPL-2.0; licence text ships next to it |
| Avro English-word autocorrect list (`packs/bn/suggest/bn/autocorrect.txt`) | Bangla suggestions (FR-23) | MPL-2.0 | The English-word entries of Avro's `autocorrect.js` (above). Licence text ships next to it; attribution in `packs/bn/suggest/bn/NOTICE.txt` |
| Bangla words and next words (`packs/bn/suggest/bn/words.txt`, `next.txt`) | Bangla suggestions (FR-23, FR-32) | CC BY-SA 4.0 | Merged from wordfreq, FrequencyWords (OpenSubtitles 2018) and Bangla Wikipedia, all CC BY-SA 4.0, by `tools/dictionary/bangla.py`. The files stay CC BY-SA 4.0; attribution in `NOTICE.txt` |
| Bangla phonetic keys (`packs/bn/suggest/bn/keys.json`) | Bangla suggestions | Apache-2.0 | Written for this project |

The suggestion data in `app/src/main/suggest/` (English) and in a pack's `suggest/` (Bangla) ships compiled (`words.bin`, `next.bin`, in the APK's `assets/suggest/` or in the pack's zip), with the same content and licence as the text it is compiled from. Each folder's `NOTICE.txt` and licence files ship next to it.
| Held-out Bangla sentences (`core/src/test/resources/eval/bn_heldout.txt`) | Suggestion evaluation (Phase 4) | CC BY-SA 4.0 | 2,000 Bangla Wikipedia sentences; attribution in `eval/NOTICE.txt`. Test only, not in the APK |
| Language pack and layouts (`assets/languages/`, `assets/layouts/`, `packs/bn/languages/`, `packs/bn/layouts/bn_phonetic.json`) | Languages | Apache-2.0 | Written for this project |
| Licence texts (`assets/licences/Apache-2.0.txt`, `MPL-2.0.txt`) | The About screen | The licences' own terms (verbatim copies are allowed) | Copies of the Apache-2.0 and MPL-2.0 texts, shown in the app |
| Website (`website/`) | Homepage and language guides | Apache-2.0 | Written for this project; screenshots are of the app; no third-party fonts, images or scripts |
| Downloadable packs in `packs/`: keyboard layouts for 79 languages and French, German, Spanish; phonetic rules and layouts for the Indian languages, Russian, the Cyrillic languages, Georgian, Amharic and Tigrinya | FR-12 | Apache-2.0 | Written for this project, generated by `tools/languages/` and `tools/phonetic/`. Keyboard layouts follow each country's standard arrangement of keys (a fact, not copied files), and the spellings follow published romanisation conventions; no third-party files are copied. Each pack's licence is listed in the index and shown before download. The Bangla pack is listed as `MPL-2.0 AND CC-BY-SA-4.0`, for its Avro rules and word data (rows above) |
| English word list and misspellings (`app/src/main/suggest/en/words.txt`, `corrections.txt`) | Suggestions (FR-30, FR-31) | Apache-2.0 | From the AOSP LatinIME word list (`dictionaries/en_wordlist.combined.gz`), converted by `tools/dictionary/english.py`. Attribution in `app/src/main/suggest/en/NOTICE.txt` |
| English next words (`app/src/main/suggest/en/next.txt`) | Next-word prediction (FR-32) | CC BY-SA 4.0 | Word pairs counted in Simple English Wikipedia. The file stays CC BY-SA 4.0; attribution in `NOTICE.txt`. The app code is not affected |
| Held-out English sentences (`core/src/test/resources/eval/en_heldout.txt`) | Suggestion evaluation (Phase 4) | CC BY-SA 4.0 | 2,000 Simple English Wikipedia sentences; attribution in `eval/NOTICE.txt`. Test only, not in the APK |
| Icons in `res/drawable/ic_*.xml` (arrow, check, edit, chevron) | Settings app | Apache-2.0 | Material icon paths |
| Quil brand: launcher icon (`res/drawable/ic_launcher_*.xml`, `res/mipmap-anydpi/`), in-app mark (`res/drawable*/ic_quil_mark.xml`), sources and store image (`docs/brand/`) | App icon and branding | The project's own artwork | Provided by the project owner for Quil Keyboard. The vector drawables are the SVG marks converted, unchanged |
| Emoji list (`assets/emoji/emoji.txt`) | Emoji panel (FR-04) | Unicode License v3 | Built from Unicode's `emoji-test.txt` 16.0 by `tools/emoji/emoji.py` (fully-qualified emoji, with skin-tone variants grouped). Licence text ships next to it in `LICENSE-Unicode.txt`. The emoji images come from the phone's own font |

## To add (planned)

| Item | Phase | Licence to confirm |
|---|---|---|
| KLIPY GIF API | Later | Proprietary API terms: review before integrating |
