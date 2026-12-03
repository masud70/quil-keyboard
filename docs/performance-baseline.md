# Performance baseline (NFR-01 to NFR-04)

Phase 1 records a baseline on real devices. The targets are then confirmed or adjusted.

## How to measure

Use the **profile** build. It is optimised like a release build but signed with the debug key, and it logs timings. A debug build runs unoptimised and reads 1.5–2× slower.

```sh
./gradlew installProfile
adb logcat -s KeyboardPerf:I
```

Timings are logged at info level, because some phones (MIUI, for example) hide debug-level logs from apps that aren't debuggable.

| Log line | Requirement | Measures |
|---|---|---|
| `keyDownToDraw` | NFR-01 (within one frame) | From the touch event's timestamp until the pressed key has been drawn. This includes waiting for the next frame (up to ~16.7 ms at 60 Hz) |
| `startInputToDraw` | NFR-03 | From the keyboard being asked to show until it has drawn |
| `createInputViewToDraw` | NFR-03 cold start (< 300 ms) | From the keyboard view being created until its first draw. This includes building the view and loading the layout. It happens on the first show in a new keyboard process, and after a configuration change |

**Cold starts:** Android keeps the default keyboard's process alive, so you can't easily kill it on demand.
- `am kill` doesn't stop it.
- `am force-stop` can make Android switch the default keyboard (it did on MIUI).
- Reinstalling restarts the process (`./gradlew installProfile`). The next show is then a cold first show.

Measuring memory (NFR-04): open the keyboard, then run:

```sh
adb shell dumpsys meminfo com.masud.keyboard | grep -E "TOTAL PSS|Java Heap:|Native Heap:|Graphics:"
```

The settings app runs in its own process (`com.masud.keyboard:settings`), so this figure is the keyboard alone. To see frame timing in detail, record a Perfetto trace. The `KeyboardView.onDraw` trace section marks every keyboard draw.

## Results

Key presses were made with `adb shell input tap`, letters spread across the keyboard. Profile build, version 0.1.0.

| Device | Android | Display | keyDownToDraw p50 / p95 / max | Within 16 ms | startInputToDraw | Cold first show | Keyboard PSS |
|---|---|---|---|---|---|---|---|
| Xiaomi Redmi Note 10S (M2101K7BNY) | 13 (API 33) | 60 Hz | 12 / 22 / 33 ms (n = 93) | 70% | 11–33 ms (n = 8) | 84 ms | 43 MB (Java heap 4 MB, graphics 10 MB) |

For comparison, the debug build on the same phone gave keyDownToDraw p50 21 ms and a first show of 144 ms.

### After Phase 2 (themes and settings)

Same phone and method. Phase 2 adds DataStore, coroutines and the themed drawing (borders, background picture, key preview) to the keyboard process.

| Device | keyDownToDraw p50 / p95 / max | Cold first show | Keyboard PSS | Profile APK |
|---|---|---|---|---|
| Xiaomi Redmi Note 10S | 14 / 21 / 27 ms (n = 60) | 84 ms | 45 MB | 2.1 MB (the two Bangla fonts add 0.7 MB) |

Latency and cold start are unchanged within measurement noise. Memory grew by about 2 MB.

### After Phase 4 (English suggestions)

Same phone and method, with the English suggestion data loaded (see [suggestions.md](suggestions.md) for suggestion timings).

| Device | keyDownToDraw max | Keyboard PSS | Profile APK |
|---|---|---|---|
| Xiaomi Redmi Note 10S | 26 ms (n = 150, while suggestions update) | 64 MB (Java heap 8.5 MB, native 18 MB, graphics 24 MB) | 3.9 MB (the English data adds 1.7 MB) |

The Java heap grew by about 4.5 MB, which is the word list and word pairs. Graphics memory is 24 MB against 10 MB before; the suggestion data doesn't use graphics memory, so that needs looking into (window buffers, or the phone's state) before setting the NFR-04 cap. The total is now above the suggested 60 MB cap.

### After Phase 4 (Bangla suggestions)

Same phone, with the English and Bangla data loaded, after typing in both languages. The Avro word tables are no longer in the app.

| Device | keyDownToDraw max | Keyboard PSS | Profile APK |
|---|---|---|---|
| Xiaomi Redmi Note 10S | 23 ms (n = 91) | 67 MB (Java heap 20 MB, native 16 MB, graphics 17 MB) | 5.0 MB |

The Java heap includes garbage left from reading the data files, which a later collection frees.

### After the binary suggestion data

Same phone and method. The suggestion data is compiled at build time and memory-mapped instead of parsed ([suggestions.md](suggestions.md)).

| Device | Keyboard PSS | Java heap | Mapped data (clean, Android can drop it) | Profile APK |
|---|---|---|---|---|
| Xiaomi Redmi Note 10S | 63 MB | 5.9 MB (was 20 MB) | 6.3 MB | 4.75 MB (was 5.0 MB) |

Opening the data fell from 530 / 744 ms (English / Bangla) to 20 / 33 ms. NFR-04's cap is still to be set.

### Graphics memory

Graphics memory (17 MB of the keyboard's PSS) was looked into with `dumpsys meminfo`, `dumpsys gfxinfo` and SurfaceFlinger's buffer list.

| Part | Size | What it is |
|---|---|---|
| GL mtrack | 11.2 MB | The GPU driver's memory for the process's rendering context. It stays the same while the keyboard is hidden, when the renderer's texture caches are empty, so it isn't the keyboard's drawing |
| EGL mtrack | 5.5 MB, while shown | The keyboard window's buffers (two of 1080 × 946 px, 4.1 MB each, compressed). Freed when the keyboard hides |

- **The GL part can't be avoided.** Android forces hardware rendering for keyboard windows: turning it off for the window, or for the whole app in the manifest, was tried and is ignored. It is a fixed cost of any keyboard on this phone.
- **The window is now shorter.** Above the keys there was 1.25 rows of transparent headroom, so the top row's key previews and long-press popups have room. They may cover the suggestion strip, so the headroom now only covers what a preview needs beyond the strip. The window is 1080 × 793 px (buffers 3.45 MB each), and the window buffers take 4.3–4.6 MB instead of 5.5 MB. The keyboard also no longer changes height when the strip appears or hides.
- **No texture of our own.** The keyboard draws straight to its canvas, with no offscreen layers or bitmaps (except a theme's background picture). The renderer's own texture caches, a glyph atlas and a scratch target (about 8 MB together), are freed when the keyboard hides.

## What the results mean

- **NFR-03, met.** Cold first show is 84 ms against the 300 ms target, and later shows take 11–33 ms.
- **NFR-01, met under the revised target** (p95 ≤ 33 ms, median ≤ 16 ms; see [decisions.md](decisions.md)). The original analysis:
- **NFR-01, close.** The median press is drawn within one frame (12 ms), but 30% of presses take more than 16 ms. This figure includes waiting for the next frame, so a press that just misses a frame reads 17–33 ms. Suggestions:
  - Change the target to "p95 within two frames (≤ 33 ms)", or measure to the frame on screen with Perfetto before deciding.
  - Measure on a low-end phone too.
- **NFR-04, set a cap.** 43 MB PSS on a mid-range phone. A suggested cap is 60 MB PSS, leaving room for dictionaries (Phase 3–4) and the AI model (Phase 5, to be loaded lazily).
