# Decisions

These are the answers to the open questions in the requirements. They were decided on 2 December 2026.

| Question | Decision | Why |
|---|---|---|
| Minimum Android version | API 26 (Android 8.0) | Adds `IME_FLAG_NO_PERSONALIZED_LEARNING`, which NFR-11 needs |
| Keyboard UI | Custom Canvas `View`. Compose is used for the settings app only | Lowest startup time and memory in the IME process (NFR-01, NFR-03, NFR-04). Theme settings map directly to draw calls. To be confirmed by the Phase 1 latency measurements |
| Licence | Open source, Apache-2.0 | Users can check the privacy promise in the code. Apache-2.0 is compatible with the MPL Avro phonetic rules (MPL 1.1 is not GPL-compatible). GPL code such as HeliBoard and OpenBangla Keyboard must not be copied |
| Language-pack hosting | GitHub Releases on a public repo, plus an `index.json` that lists each pack's version, size and SHA-256 | Costs nothing. Moving to another host (e.g. Cloudflare R2) later only changes one URL |
| Dictionary data | English: AOSP wordlists, topped up from Wikipedia. Bangla: Wikipedia, wordfreq and OpenSubtitles FrequencyWords, merged and cleaned | Every source is recorded in the licence register. CC BY-SA applies to the dictionary files, not the app code |
| Voice typing | Out of scope | — |
| GIFs and stickers | In scope. Offline sticker packs first. GIF search later, through KLIPY, opt-in | Google shut down the Tenor API on 30 June 2026. KLIPY has a free production tier |
| App name | Quil Keyboard, with the Quil mark (a ring and a pen nib; `docs/brand/`) | Chosen by the project owner. The package ID stays `com.masud.keyboard`: changing it later would make phones treat the app as a new one |
| Monetisation | Free, with donations | No billing or ad SDKs, which keeps the privacy promise simple |

## Requirement changes

- **FR-13 without a globe key.** The globe key was dropped as unnecessary. Sliding on the space bar switches language, and the bar shows ‹ › when there is more than one. Holding the space bar opens the system keyboard picker, which the globe's long press used to do. Layouts may still contain a `language` key (an older downloaded pack); it keeps working.
- **FR-05 and FR-13 both want the space bar.** Phase 3 gives a sideways slide on the space bar to language switching (FR-13), and holding it opens the keyboard picker. When cursor movement (FR-05) is built, it should start with a hold and then a slide; a hold released without sliding still opens the picker.
- **Phonetic input only in plain text fields.** Email, web address and password fields always type English, whatever the active language.
- **FR-23: Bangla suggestions no longer copy Avro.** The first version ported Avro's suggestion builder. Avro matches only whole words, has no word frequencies, and allows no typos. The keyboard now finds Bangla words by loose phonetic keys with the English search engine, and ranks them by frequency and the previous word. That adds completions, typo tolerance and next-word prediction ([suggestions.md](suggestions.md)).
  - Space commits the classic conversion when it is a common enough word, so precise Avro typing is kept.
  - Otherwise Space commits the best close word, and failing that the classic conversion.
  - The classic conversion and the Roman letters stay in the strip.
  - On held-out text the new suggester is as good as the Avro port for precise Avro spelling, and better for casual spelling. The port stays in the tests as the baseline.

- **NFR-01** (decided after the Phase 1 and 2 measurements): "a key press is drawn within one frame" becomes **p95 key-down-to-draw ≤ 33 ms (two frames at 60 Hz), median ≤ 16 ms**, measured with the profile build as in [performance-baseline.md](performance-baseline.md). The time includes waiting for the next frame, so a press that just misses a frame reads 17–33 ms even when the keyboard does no extra work. Measured on the Redmi Note 10S: median 12–14 ms, p95 21–22 ms. Re-check on a low-end phone before release.

- **FR-12 adds the INTERNET permission.** Android grants permissions to the whole app, so the keyboard's process could technically use the network too. It has no network code: downloads live only in the settings app (`data/PackDownloads.kt`), run only when the user taps, and send nothing typed. The setup screen now says "The app goes online only to download languages you choose" instead of "no internet access". The privacy policy (Phase 7) must say the same.
- **Phonetic Hindi offers two readings.** Written Hindi keeps vowels that speakers skip (सकता is typed `sakta`), so rules alone can't decide whether consonants typed together join. The keyboard commits the joined reading (नमस्ते) and offers the other (सकता) in the strip, through the language pack's `alternativeRules`. A Hindi dictionary, like FR-23's for Bangla, would choose better. That needs a licensed Hindi word list; see the dictionary row above. Marathi and Gujarati work the same way.
- **More Indian languages as phonetic packs:** Marathi, Gujarati, Punjabi, Telugu, Kannada, Malayalam and Tamil, generated from one table by `tools/phonetic/indic.py`. The schemes were written for this project and checked against common spellings, not reviewed by native speakers. Each language should get a native speaker's review before the packs are published. Odia, Assamese and Urdu are not done yet. Odia and Assamese could reuse much of the Bangla approach, and Urdu needs right-to-left support.
- **English next-word data comes from Simple English Wikipedia,** not the full English Wikipedia (about 0.6 GB of dump, against more than 20 GB). Its sentences are simpler and closer to everyday writing. The AOSP word list supplies the words and how common they are ([suggestions.md](suggestions.md)).
- **Autocorrect favours not changing words.** On held-out text it repairs 74% of one-slip typos and changes 3.7% to the wrong word. A looser setting repairs 80% but gets 5.6% wrong.
- **Pack hosting is not set up yet.** The repo has no public GitHub remote, so release builds have no index URL and show that downloads aren't available. Once the packs are uploaded to a release, build with `-PpackIndexUrl=...` ([language-packs.md](language-packs.md)).
- **NFR-12** currently says the network is used only for downloading language packs. When GIF search ships, change it to also cover opt-in GIF search queries sent to KLIPY. Only the GIF panel's own search box is sent, never the text in the app's field, and GIF search is off in password and incognito fields. The privacy policy needs the same change.
- **New requirements:** GIF search and sticker packs need FR IDs. The Emoji section (FR-04) is a natural place for them.
- **KLIPY ads:** KLIPY earns money by showing ads in GIF results. Monetisation is donations only, so check whether KLIPY offers an ad-free mode before integrating it.
