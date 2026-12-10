# Word suggestions (Phase 4)

English and Bangla have word completion, correction, next-word prediction and learned words (FR-23, FR-30 to FR-34). English also has autocorrect. Bangla is typed phonetically, so with autocorrect on, Space chooses between the classic conversion and the dictionary's words instead. Autocorrect is off by default: Space keeps the word as typed.

Everything runs on the phone from bundled data (FR-34). Nothing typed is sent anywhere (NFR-10).

## What the user sees

- **While typing a word**, the strip shows the three best completions and corrections: the best in the middle, the second on the right and the third on the left. The word is composing text (underlined) until it is finished. Tapping a suggestion puts it in.
- **Space** commits the word as typed. With autocorrect on, if it isn't a known word and one correction is clearly best, Space puts the correction in instead (FR-31), and the strip highlights the correction.
- **Backspace straight after an autocorrection** puts back the word as typed, with its space. That word is then left alone for the rest of the session, and is learned.
- **Punctuation** ends a word in the same way as Space. After a tapped suggestion, `.` `,` `!` `?` `;` `:` and their forms in other scripts (`।` `،` `؟` `۔` `።` …) replace the space the suggestion added (`word.` then a space). This works the same in every language, phonetic ones included: in Bangla, a tapped word then `।` gives `শব্দ। `.
- **After a word and a space**, the strip shows likely next words (FR-32).
- **Learned words** (FR-33): a new word typed twice and kept as typed is remembered and suggested. So is a word whose autocorrection was undone, or the word as typed tapped over a correction. Settings → Text correction lists them, and each can be deleted.

Settings → Text correction can turn off suggestions, autocorrect, next-word suggestions and learning separately.

## Privacy (NFR-10, NFR-11)

- Learned words live in `files/datastore/learned_words.json`, in the app's private storage. The app has no cloud backup (`allowBackup` is off).
- At most 2,000 words per language are kept, counting words typed once and not learned yet, so the file stays under about 80 KB and the keyboard's copy under 0.5 MB. When the list is full, the least-used word goes first.
- Changes apply to suggestions at once but are saved in batches: at most every 5 seconds while typing, and when the keyboard closes. Saving merges with the stored list, so a word deleted in Settings meanwhile stays deleted unless it is typed again.
- **Nothing is learned, and no undo history is kept**, in password fields, when the app sets `IME_FLAG_NO_PERSONALIZED_LEARNING` (incognito), in fields that aren't plain text, or when learning is turned off. `LearnedWords.mayLearn` decides, and `LearnedWordsTest` checks every case. Password, email, web address and number fields get no strip at all.
- Words with digits or symbols are never learned, so codes and links aren't kept.

## How it works

The code is in `core/.../suggest/`, so it is tested on the JVM.

| Class | Does |
|---|---|
| `WordList` | The words, sorted by lower-case key, as Latin-1 bytes. Words that start the same lie in one range, so the array works as a trie with no extra memory |
| `WordSearch` | Best-first search over that trie, keeping one edit-distance row per branch. It finds corrections (`teh` → the) and completions (`keyb` → keyboard) in one pass, and stops once the best few are certain |
| `KeyProximity` | Neighbouring keys, from the layout, so a slip onto the next key costs half an edit |
| `NextWords` | Bigrams: P = 0.6·P(next \| previous) + 0.4·P(next) |
| `WordSuggester` | Combines the above, decides autocorrection, and applies the typed capitals |
| `LearnedWords` | The user's words, and the NFR-11 rule |

**Costs.** A word's cost is −10·log10 of how often it is used, so "the" costs about 13 and a rare word 60 or more. A candidate scores its cost after the previous word plus 20 per edit. These edit costs apply:

| Error | Cost in edits |
|---|---|
| Wrong key next to the right one | 0.5 |
| Missed doubled letter (`leter`) | 0.5 |
| Letters swapped | 0.75 |
| Any other wrong, missing or extra letter | 1 |

Apostrophes and accents cost nothing (`dont` finds don't, `cafe` finds café).

**Autocorrect.** It only replaces a word that isn't in the dictionary or learned. These conditions must all hold:
- the best whole-word correction scores 85 or less
- it beats the next correction by at least 4
- no longer word (a completion) scores better

The last condition stops `keyb` becoming "key". There is one exception: a list of common misspellings (`dont`, `im`, `ill` → I'll) fixes even known words, when the fix only adds an apostrophe or capitals. A known word typed in lower case gets its own spelling (`i` → I, `paris` → Paris).

## Bangla

Bangla is typed in Roman letters and converted with the Avro rules ([language-format.md](language-format.md)). The first suggester was a port of Avro's own (still in the tests). It matched only whole words, had no word frequencies, and allowed no typos. The suggester now uses the same search as English.

**Phonetic keys.** `suggest/bn/keys.json` gives every Bangla word a loose Roman key that drops the distinctions people don't type: শ ষ স → `s`, ন ণ → `n`, ি ী → `i`, ু ূ → `u`, ড় ঢ় র → `r`, চ ছ → `ch`. The inherent vowel has no letter: কথা is `ktha`. What the user types is reduced to the same keys (`sh` → s, `bh` → v, `chh` → ch, `ph` → f, `z` → j). So `bhalobashi`, `valobasi` and Avro's `bhalobasi` all find ভালোবাসি. Some letters are "soft" and cost little:
- a typed `o` (0.1 edits; it is usually the inherent vowel, as in `kotha`)
- a dropped `h` or `y`
- a `w` for ব-ফলা

`PhoneticKeys` reads the table in the keyboard and `tools/dictionary/bangla.py` reads it at build time. A test checks that every stored key is the one the keyboard computes.

**What Space commits** (`PhoneticWordSuggester`):

1. A word from Avro's list of English words typed in English spelling (`account` → অ্যাকাউন্ট), when the word is typed in lower case.
2. Otherwise the best whole word whose only differences are soft letters. The classic conversion competes too, with a bonus of 12 when it is a known word. Precise Avro typing (`tuli` → তুলি, not the commoner তুমি) is kept. A misspelling that the corpora contain (জিবনে) loses to the far commoner correct spelling with the same key (জীবনে).
3. Otherwise the classic conversion, so names and new words come out as typed.

**Backspace puts the Avro conversion back.** With autocorrect on, when Space commits a suggested word instead of the exact conversion, one Backspace straight after replaces it with the exact conversion and keeps the space. For example, `cha` gives the common চা, and Backspace gives Avro's ছা. As with an undone English autocorrection, the conversion is then kept for the rest of the session and learned. A learned conversion always wins, so `cha` gives ছা from then on. Settings → Text correction lists it, and deleting it there undoes that.

Completions (`bhalob` → ভালোবাসা) are offered in the strip but never committed by Space. Punctuation typed with the word is converted separately and kept (`bhalobashi.` → ভালোবাসি।). After a word and a space, the strip offers the likely next words.

**Learning.** A word committed as converted twice, when it isn't in the dictionary, is learned. Tapping the classic conversion over a suggested word, or going back to it with Backspace, learns it at once.

## Data

English, `app/src/main/suggest/en/` (see `NOTICE.txt` there):

| File | Contents | Source and licence |
|---|---|---|
| `words.txt` | 165,497 words: `word<TAB>cost[<TAB>h]` (`h` = known, never offered, such as swear words) | AOSP LatinIME `en_wordlist.combined`, Apache-2.0. Its 0–255 frequencies are mapped to costs by fitting them to Wikipedia counts |
| `corrections.txt` | 98 common misspellings | The AOSP word list's whitelist, Apache-2.0 |
| `next.txt` | For the 12,000 commonest words, up to 12 next words each (141,472 pairs) | Counted in Simple English Wikipedia, CC BY-SA 4.0 |

Bangla, `app/src/main/suggest/bn/` (see `NOTICE.txt` there):

| File | Contents | Source and licence |
|---|---|---|
| `words.txt` | 120,000 words: `key<TAB>word<TAB>cost`, sorted by key | wordfreq, FrequencyWords (OpenSubtitles 2018) and Bangla Wikipedia, merged (weights 0.4, 0.35, 0.25), CC BY-SA 4.0 |
| `next.txt` | For the 12,000 commonest words, up to 12 next words each | Counted in Bangla Wikipedia, CC BY-SA 4.0 |
| `keys.json` | The phonetic keys and soft letters | Written for this project, Apache-2.0 |
| `autocorrect.txt` | 1,885 English words in English spelling and Avro's spelling of them | Avro's `autocorrect.js`, MPL-2.0 |

The Bangla words are stored one byte per letter (offset from U+0980) to save memory.

### Compiled files

The text in `app/src/main/suggest/` is the source; the app doesn't parse it at start-up.
- `./gradlew :app:compileSuggestionData` runs `SuggestionCompiler` from `:core`, the same parser the tests use. It compiles `words.txt` and `next.txt` into `words.bin` and `next.bin`, and copies the other files, into the generated `assets/suggest/`. Every build runs it.
- On first use, the keyboard extracts each `.bin` file once to `no_backup/assets/` in its private storage and memory-maps it. `WordList` and `NextWords` read straight from the mapped buffers.
- A downloaded pack may contain the text or the compiled files. Text is parsed, which is slower.

Both files start with a 12-byte header: a 4-byte magic (`KBWL` for words, `KBNW` for next words), a version (1), and the CRC-32 of the rest. The keyboard compares headers to tell whether its extracted copy is still current after an update. `next.bin` also holds the CRC of the `words.bin` it was made for, so a mismatched pair is refused. After the header come little-endian sections, each padded to 4 bytes:

| File | Sections |
|---|---|
| `words.bin` | counts; key offsets (int, n + 1); costs (byte, n); flags (byte, n: capitalised, hidden); key bytes (Latin-1); spellings that aren't the key or the key capitalised (sorted word indexes, offsets, UTF-8); for a phonetic list, the written words (offsets, one byte per letter above the script's base) |
| `next.bin` | the words file's CRC; λ; counts; previous words (sorted word indexes, -1 = sentence start); where each one's followers start; followers (word indexes); their costs (byte) |

`CompiledDataTest` compiles the real data and checks that the compiled files give exactly the same suggestions and predictions as the text.

To rebuild:

```sh
# Wikipedia text: https://dumps.wikimedia.org/other/cirrus_search_index/ (simplewiki_content)
python3 tools/dictionary/wikitext.py simplewiki_content-*.json.bz2 wiki/en
python3 tools/dictionary/english.py en_wordlist.combined.gz wiki/en core/src/test/resources/eval/en_heldout.txt
# Bangla: bnwiki_content dumps, wordfreq's large_bn.msgpack.gz, FrequencyWords' bn_full.txt
python3 tools/dictionary/wikitext.py bnwiki_content-*.json.bz2 wiki/bn
python3 tools/dictionary/bangla.py large_bn.msgpack.gz bn_full.txt wiki/bn core/src/test/resources/eval/bn_heldout.txt
```

Articles whose page ID is a multiple of 50 are held out. They are never counted, and the evaluation types them.

Simple English Wikipedia is encyclopaedic text, not chat. Two filters make it more useful for typing:
- Citation lines ("Retrieved…", "Archived from the original") are skipped.
- A sentence template is counted at most three times. A template is the sentence with names and numbers blanked, so the thousands of near-identical stub articles ("X is a commune in Y, France") are counted at most three times.

The predictions still lean towards encyclopaedic phrasing. Learned words and future learned word pairs adapt them to the user.

## Validation: accuracy and keystroke savings

`./gradlew :core:evaluateSuggestions` types the 2,000 held-out sentences in `core/src/test/resources/eval/en_heldout.txt` as a user would, and writes `core/build/reports/suggestions.md`. `./gradlew check` runs the first 200 sentences and fails if keystroke savings, typo repair or false corrections cross set floors.

The simulated user types each word letter by letter and taps it as soon as it is in the strip, which costs one keystroke and adds the space. Typos are one random slip per word of four or more letters: a neighbouring key, a missed letter, an extra neighbouring letter, or two letters swapped. The first letter is never wrong.

Results of 2 December 2026 (156,623 keystrokes):

| Measure | English |
|---|---|
| Next word in the top 3 before typing | 25.2% |
| Word in the top 3 after 1 / 2 / 3 letters | 43.2% / 45.1% / 55.8% |
| Keystroke savings | 42.9% |
| One-slip typos repaired by Space | 74.3% |
| One-slip typos changed to a wrong word | 3.7% |
| Correctly typed words changed by Space | 0.1% |

The tuning values (20 per edit, completion bonus 0, autocorrect at most 85 with a margin of 4) were chosen on other held-out sentences, not these ones. A smaller margin repairs more typos but changes more of them to the wrong word: margin 0 repairs 80% and gets 5.6% wrong. Wrong changes annoy more than missed ones, so the margin stays at 4.

### Bangla

The 2,000 held-out Bangla Wikipedia sentences in `core/src/test/resources/eval/bn_heldout.txt` are typed by two simulated users (`BanglaTypist`, the first 1,000 sentences):

- **Avro spelling.** Each word in Avro's own spelling (case matters, `T` for ট), kept only where Avro converts it back exactly. This covers 98% of the words.
- **Casual spelling.** Lower case, spelt by sound, as most people text: `bhalobashi`, `kotha`, `chhaya` typed `chaya`. The typed inherent vowel is included between consonants.

Both users go through the keyboard's real strip logic (`PhoneticComposer`). The same words are typed with the Avro port, the suggester the app used before (kept in the tests).

Results of 2 December 2026:

| Typist | Suggester | Space commits the word | Word in the strip | Next word in the top 3 | Keystroke savings |
|---|---|---|---|---|---|
| Avro spelling | New | 98.5% | 100% | 16.4% | 26.2% |
| Avro spelling | Avro port | 97.9% | 100% | — | 0.8% |
| Casual spelling | New | 89.6% | 92.9% | 16.8% | 25.4% |
| Casual spelling | Avro port | 82.1% | 88.0% | — | 0.7% |

The Avro port saves almost no keystrokes, because it can't complete a word or predict the next one.

The tuning values were chosen on other held-out sentences:
- the classic-conversion bonus of 12
- the soft-letter limit of 0.45 for replacing the classic conversion
- the final-vowel costs of 8, and 4 for `o`

A larger bonus helps Avro spelling and hurts casual spelling.

**Limits.** The casual typist is one guess at how people spell. The same person wrote the keys, so these casual results are likely optimistic. Real typing samples from users would be a better test. Some misses are not mistakes: Bangla has accepted spelling variants (গরিব/গরীব, কোনো/কোনও), and the held-out text uses one of them.

## Speed and memory

Measured on the Redmi Note 10S with the profile build:

| Measure | Result |
|---|---|
| Letter typed until its suggestions are in the strip (`keyToSuggestions`, NFR-02 < 50 ms) | English 4–22 ms (typically about 13), Bangla 2–16 ms (typically about 8) |
| Opening the data, once per keyboard process, in the background | English 20 ms, Bangla 33 ms (51 and 82 ms the first time, which includes extracting the files) |
| Lookup on a desktop JVM, median / p95 | 0.13 ms / 4.45 ms |

Before the binary format, parsing the text took 530 ms for English and 744 ms for Bangla. It also left a 20 MB Java heap, against 6 MB now; the data is now in memory-mapped file pages, which Android can drop and reread when memory is short. Memory is in [performance-baseline.md](performance-baseline.md).
