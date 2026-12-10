# Language packs and phonetic rules (schema version 1)

A language is a small JSON file that names a layout and says how key presses become text, so adding a language needs no code change (FR-14). English is bundled; Bangla and the others are downloadable packs (FR-12) in `packs/`.

```
app/src/main/assets/
  languages/<id>.json     language packs (en, bn)
  layouts/<layout>.json   key layouts (see layout-format.md)
  phonetic/<rules>.json   phonetic rules, e.g. avro.json (MPL-2.0)
```

`BundledLanguagesTest` checks every bundled pack and the files it points to. `AvroReferenceTest` checks the Avro rules against the reference Avro test suite (414 cases). The app build depends on both tests.

Bundled packs live in `assets/`. Downloaded packs (FR-12) use the same files inside a zip, are installed to the app's `files/packs/<id>/`, and may build on bundled files but not replace them; see [language-packs.md](language-packs.md).

## Language pack

```json
{
  "schemaVersion": 1,
  "id": "bn",
  "name": "Bangla",
  "nativeName": "বাংলা",
  "locale": "bn",
  "layout": "bn_phonetic",
  "input": "phonetic",
  "phoneticRules": "avro",
  "suggestions": "bn"
}
```

| Property | Meaning |
|---|---|
| `id` | lower_snake_case; must match the file name |
| `name` | English name, for lists |
| `nativeName` | Name in the language; shown on the space bar (FR-13) |
| `locale` | BCP 47 tag |
| `layout` | ID of a `text` layout in `layouts/` |
| `input` | `direct` (keys type what they show) or `phonetic` |
| `phoneticRules` | Required for `phonetic`, not allowed for `direct`: ID of a file in `phonetic/` |
| `suggestions` | Optional: ID of a folder in `suggest/`, for word suggestions, autocorrect and next-word prediction (FR-23, FR-30 to FR-32) |
| `alternativeRules` | Optional, `phonetic` only: more rule files whose conversions the strip also offers, for scripts where one Roman spelling fits several written forms (Hindi, see [phonetic-schemes.md](phonetic-schemes.md)) |
| `autoCapitalize` | Optional: capitalise the start of sentences. Defaults to `true` for `direct` and `false` for `phonetic`, where case usually changes the letter. Russian sets it to `true` |

## How phonetic typing works

- Letters, digits and punctuation tapped on the letters sheet join the word being composed. The whole word is converted again on every key, because Avro rules depend on neighbouring letters (`k` then `h` gives খ, not ক + হ).
- The word shows underlined in the app, as the classic conversion. With Settings → Text correction → Autocorrect on and suggestion data, it changes to the word Space would commit once the lookup finishes (a few milliseconds after the key).
- The suggestion strip offers three choices (FR-21, FR-23), shown best in the middle, second on the right and third on the left: the best candidate, the second one, and the Roman letters as typed. If the classic conversion is not one of the first two candidates, it takes the second place, so it is always one tap away. Without suggestion data, the second place goes to a different reading from `alternativeRules`, if there is one.
- Space commits the word as shown: the exact conversion, unless Autocorrect is on. With Autocorrect off, tap the suggested word in the middle of the strip to use it. If Space commits a suggested word rather than the exact conversion (`cha` gives the common চা; Avro's rules give ছা), one Backspace straight after puts the exact conversion back. That conversion is then learned, so the same letters give it from then on. After a word and a space, the strip offers likely next words. Word suggestions can be turned off in Settings → Languages; then the classic conversion is always used.
- Space, Enter, picking from the strip, switching language, or moving the cursor ends the word.
- Long-press alternates and keys on the symbol sheets are typed exactly as shown, so `৳`, `।` and the Bangla digits on the symbols sheet always work (FR-24). The exception is chandrabindu. Avro types it as `^` after the vowel (`cha^d` → চাঁদ). Both `^` on the symbols sheet and `ঁ` on a long-press of `n` join the word being typed as that `^`, and the letters come back afterwards. A backtick from the symbols sheet also joins a word being typed, as Avro uses it there (``` t`` ``` → ৎ). The symbols sheet stays for the second one. Typing digits or `.` on the letters sheet also converts them (`1` → ১, `.` → ।). To get a literal `.`, use `` .` `` or long-press `.`.
- Auto-capitalisation is off unless the pack turns it on, because case usually changes the sound (`t` ত, `T` ট).
- Text and web-address fields type the active language, and the space bar switches it there. Email and password fields always type English.

## Phonetic rule file

The format follows Avro's rule data, so the bundled `avro.json` keeps the original rules unchanged (one unreachable duplicate pattern was removed).

| Property | Meaning |
|---|---|
| `licence`, `source` | SPDX licence ID and where the rules came from (NFR-50) |
| `vowels`, `consonants` | Roman letters used by `vowel` and `consonant` conditions. Everything else counts as punctuation |
| `caseSensitive` | Letters whose case matters; all other letters are lower-cased before conversion |
| `patterns` | Tried in order at each position; the first whose `find` matches is used, so longer patterns come first |

A pattern can have `rules`. Each rule's `replace` is used instead of the pattern's own when all of its `matches` hold:

```json
{ "find": "a", "replace": "া",
  "rules": [ { "matches": [ { "type": "prefix", "scope": "!consonant" } ], "replace": "আ" } ] }
```

- `type`: `prefix` looks just before the pattern, `suffix` just after.
- `scope`: `vowel`, `consonant`, `punctuation` (also true at the start or end of the text), or `exact` with a `value`. A leading `!` negates it.

The loader rejects unknown properties, unknown scopes, `exact` without a value, and patterns that can never match.

### Search-pattern files

`ignore` and `afterMatch` make a rule file a search-pattern file: each `replace` is then a regular expression for every spelling the Roman letters could stand for. Only Avro's `avro_regex.json` uses them. It now lives in the tests, with the first Bangla suggester that used it, as the baseline the suggestion evaluation compares against ([suggestions.md](suggestions.md)).

## Suggestion data

`suggest/<id>/`, named by the pack's `suggestions`. The format is in [suggestions.md](suggestions.md):

- `words.txt` is required.
- `next.txt` and `corrections.txt` are optional.
- A phonetic language also needs `keys.json` and may have `autocorrect.txt`.
