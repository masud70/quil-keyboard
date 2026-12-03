# Downloadable language packs (FR-12)

Only English is bundled. Every other language, Bangla included, is downloaded when the user asks for it, from Settings → Languages → More languages or the setup screen, and can be removed. This is the app's only network use (NFR-12).

## How a download works

1. The user taps **Find languages**. The screen first says which host the list comes from.
2. The settings app fetches `index.json` over https.
3. The user taps **Download**. The settings app downloads the pack's zip file, checks it, and installs it into the app's private storage at `files/packs/<id>/`.
4. The language is turned on, and `languages.packsRevision` in the settings changes. The keyboard runs in its own process and watches the settings, so it reloads its languages straight away.

Removing a pack turns the language off first, then deletes its files.

Requests carry no cookies and no account details. The User-Agent is only `QuilKeyboard/<version>`, so the device model is not sent. Nothing typed is ever sent. The keyboard service has no network code; downloads happen only in the settings app.

## What is checked before a pack is installed

The pack is not trusted, so all of these must pass. A pack that fails any of them is not installed, and the version already installed keeps working.

- **Size and hash.** The file's size and SHA-256 must match the index.
- **Allowed files only.** The zip may contain only these paths:
  - `languages/<id>.json`
  - `layouts/*.json`
  - `phonetic/*.json`
  - `suggest/<name>/words.txt`, `next.txt`, `corrections.txt`, `autocorrect.txt`, `NOTICE.txt` and `keys.json`, and the compiled `words.bin` and `next.bin`
  - `LICENSE*.txt` files, at the top level or in those folders

  Paths with `..` or a leading `/`, and upper-case file names, are rejected. The unpacked path is also checked against the target folder.
- **Size limits.** At most 4,096 files and 256 MB unpacked. The download itself may not exceed the size in the index, or 64 MB.
- **Valid content.** Every file is loaded with the same loaders and checks as the bundled files. The pack's layout must be a `text` layout. Its phonetic rules and suggestion data, if any, must load.
- **No replacing bundled files.** A pack may use bundled files, such as `layouts/en_qwerty.json` or the Avro rules, but may not contain a file with the same path as a bundled one.
- **No half-installed packs.** The pack is unpacked into a staging folder and then swapped in with a single rename.
- **https only.** Release builds allow https only, including after redirects (GitHub sends release files to another host). Debug builds also allow `http://127.0.0.1` and `http://localhost`, for a local test server.

## Index format

`index.json`:

```json
{
  "schemaVersion": 1,
  "packs": [
    {
      "id": "fr",
      "name": "French",
      "nativeName": "Français",
      "version": 1,
      "url": "fr-1.zip",
      "size": 1192,
      "sha256": "…64 hex digits…",
      "licence": "Apache-2.0"
    }
  ]
}
```

| Property | Meaning |
|---|---|
| `url` | Absolute, or relative to the index's own URL |
| `version` | A higher version than the installed one is offered as **Update** |
| `licence` | SPDX ID of the pack's licence (NFR-50); shown before downloading |
| `input` | `phonetic` or `direct`, from the pack's language file; phonetic packs are marked in the list. Optional, `direct` when missing |

Unknown properties are ignored, so a newer index can still be read by older apps. An entry with a problem (bad hash format, not https, a repeated ID) is skipped, and the rest of the list still works. Bundled languages are never offered.

## Making a pack

Each pack's source is a folder in [`packs/`](../packs). It uses the same file formats as the bundled assets ([language-format.md](language-format.md), [layout-format.md](layout-format.md)), plus a `release.json` that is not shipped:

```
packs/fr/
  release.json            {"version": 1, "licence": "Apache-2.0"}
  languages/fr.json
  layouts/fr_azerty.json
```

`:core:test` installs every pack in `packs/` with the real installer, so a broken pack fails the build. Increase `version` in `release.json` whenever the pack changes.

There are 109 packs:

- **Bangla**: Avro Phonetic rules (MPL-2.0) and over 100,000 words with next-word data (CC BY-SA 4.0), a 1.4 MB download. Its `suggest/bn/` holds the text sources; `buildLanguagePacks` compiles them to `words.bin` and `next.bin`, which the phone memory-maps, so a downloaded Bangla is as fast as a bundled one was.

The others were written for this project and are licensed Apache-2.0:

- **Keyboard layouts** for 79 languages, from Afrikaans to Welsh, including Arabic, Persian, Urdu and Hebrew, Greek, Armenian and Georgian, and the Cyrillic languages. `tools/languages/keyboards.py` writes them from one table: rows of keys and long-press letters per language. It also writes each language's website guide and the list the website shows (`website/_data/languages.yml`). Change the table and run the script, never the files.
- **French (AZERTY), German (QWERTZ) and Spanish**, written by hand.
- **Phonetic packs** for Hindi, Marathi, Nepali, Konkani, Gujarati, Punjabi, Odia, Telugu, Kannada, Malayalam, Tamil and Russian ([phonetic-schemes.md](phonetic-schemes.md)), generated by `tools/phonetic/`: `indic.py` writes the Indian packs (rules, language file, layout, and `release.json` for a new pack), and `russian.py` the Russian rules.
- **Phonetic twins of keyboards**: Georgian, Serbian, Macedonian, Bulgarian, Ukrainian, Belarusian, Kazakh, Kyrgyz, Tajik and Mongolian, as `<code>_phonetic` packs next to the keyboard packs `<code>`. `tools/phonetic/translit.py` writes them and their guides from one table of Latin spellings per language.
- **Amharic and Tigrinya**, typed as Ethiopic syllables (`selam` → ሰላም), written with their guides by `tools/phonetic/ethiopic.py`.
- **Sanskrit**, from `indic.py`, with the virama at the end of a word (`jagat` → जगत्).
- **Assamese**, from `tools/phonetic/assamese.py`: Bangla's Avro rules with ৰ for র. Its rules are a changed copy of an MPL-2.0 file, so the pack is MPL-2.0.

A phonetic language is named **Abc → Language** everywhere: "Abc → Serbian" in lists (the index carries each pack's `input`, so the download list knows before installing) and "Abc → Српски" on the space bar (`phoneticName`, `LanguagePack.spaceBarName`). That keeps a keyboard and its phonetic twin apart.

Every language needs a guide in `website/languages/`; `LanguageGuidesTest` fails without one.

## Publishing

The **Language packs** workflow ([`.github/workflows/packs.yml`](../.github/workflows/packs.yml)) publishes the packs. It runs when `packs/` changes on `main`, and can be started by hand from the **Actions** tab. It:

1. runs the core tests, which install every pack with the real installer;
2. builds the packs with `./gradlew buildLanguagePacks`, which writes `build/packs/`: one `<id>-<version>.zip` per pack and `index.json`;
3. uploads them to the GitHub release tagged `language-packs`, creating it the first time, and removes packs the index no longer lists.

The app reads the index from the fixed address in `gradle.properties`:

```
packIndexUrl=https://github.com/masud70/quil-keyboard/releases/download/language-packs/index.json
```

The pack URLs in the index are relative, so they resolve to the same release. The app resolves them against this address, not against the host GitHub redirects the download to.

The pack release always keeps the same tag and is never marked **latest**, so the app's own releases stay the latest release and the README's download link keeps pointing at the APK. Don't point `packIndexUrl` at `releases/latest/download/...`: the first app release would break language downloads.

The zip files are reproducible: the same input always gives the same bytes, so the hashes in the index don't change unless a pack does. To update a pack, change its files, raise `version` in its `release.json`, and push. Phones that have it installed are offered **Update**.

If `packIndexUrl` is empty, the app shows "This build of the app has no download source for languages."

## Testing on a phone

To try packs before publishing them, serve them from this computer:

```sh
./gradlew buildLanguagePacks
python3 -m http.server 8765 --bind 127.0.0.1 --directory build/packs
adb reverse tcp:8765 tcp:8765
./gradlew installDebug -PpackIndexUrl=http://127.0.0.1:8765/index.json
```

Then open Settings → Languages → Find languages on the phone. Only debug builds accept this local `http` address.
