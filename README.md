# Openstyle Mobile (Android)

**Quality-first, 100% local Android audio transcriber** built with Kotlin, Jetpack Compose, and [`transcribe.cpp`](https://github.com/transcribe-cpp/transcribe.cpp) (GGML/GGUF).

No cloud servers. No account or login. No telemetry. Every word is transcribed directly on your Android device — even in airplane mode.

Companion project to [Openstyle Desktop (macOS)](https://github.com/Maheidem/openstyle).

---

## Install (v1.0.0)

### Option 1 — Direct Signed APK (Available Now · `arm64-v8a`, Android 10+)

Download `openstyle-mobile-v1.0.0-arm64-v8a.apk` from [**GitHub Releases**](https://github.com/Maheidem/openstyle-mobile/releases/latest) (SHA-256 checksum included in `SHA256SUMS.txt`).

- **Auto-updates via [Obtainium](https://github.com/ImranR98/Obtainium):** add `https://github.com/Maheidem/openstyle-mobile` as a GitHub source.
- **Hardware requirements:** Android 10+ (`minSdk 29`), 64-bit ARM (`arm64-v8a`), 6–12 GB RAM recommended (8+ GB for Cohere Transcribe 2.0 Full 2.1B; 6–8 GB devices can also run Nano or Q4).

### Option 2 — Google Play Store (Early Access)

Openstyle Mobile is approved on Google Play (`com.openstyle.mobile`) and currently completing Google's mandatory 14-day closed testing window before opening public Production search:

1. Join the public testers group (1-click join): [`openstyle-testers@googlegroups.com`](https://groups.google.com/g/openstyle-testers)
2. Opt in on Google Play:
   - **Web:** https://play.google.com/apps/testing/com.openstyle.mobile
   - **Android Play Store:** https://play.google.com/store/apps/details?id=com.openstyle.mobile

> **Channel note:** Direct GitHub APKs are signed with the developer release key, while Google Play installs use Google Play App Signing. Switching between GitHub APK and Play Store later requires a one-time reinstall.

---

## Highlights

- **Live Transcription (*as it happens*)**: Tap Record and watch punctuated text appear incrementally after each natural pause. Survives screen-off via `ForegroundService` (`microphone` + `dataSync`) and `PARTIAL_WAKE_LOCK`.
- **Share from WhatsApp / Telegram / Voice Recorder**: Share `.opus`, `.ogg`, `.m4a`, `.mp3`, `.wav`, `.flac`, or `.aac` files directly to Openstyle via Android Share Sheet (`ACTION_SEND`). Decoded natively with Android `MediaExtractor` + `MediaCodec` + stateful anti-aliased resampler (zero FFmpeg bloat).
- **10 ms Word-Synced Audio Player**: Tap any word in the transcript to seek playback to its exact millisecond timestamp, with sticky auto-follow and in-transcript search — powered by **Cohere Transcribe 2.0**'s native CTC + boundary heads (no separate forced aligner).
- **Heavyweight Local Models (Downloaded On-Demand)**:
  - **Cohere Transcribe 2.0 Full (2.1B)** — `Q8_0` (default) & `Q4_K_M`
  - **Cohere Transcribe 2.0 Nano** — `Q8_0` (fast / lighter RAM footprint)
  - **Silero VAD v6.2** — automatic pre-ASR speech gating (`voicedMs >= 60 ms`)
  - Supports **Portuguese (PT-BR)**, **English**, `auto` language detection, and 12+ additional languages, plus **Clean** / **Verbatim** transcript style.
- **Export & Share**: Copy text, export Markdown (`.md`) or SubRip subtitles (`.srt`) with millisecond accuracy.
- **Openstyle Editorial Design**: Warm Paper / Dark Ink palette with bundled OFL typography (`Instrument Serif`, `DM Sans`, `JetBrains Mono`).

---

## Screenshots

| Library | Live Recording | 10 ms Word-Synced Player | Local Models |
| :---: | :---: | :---: | :---: |
| ![Library](docs/screenshots/screen_library_light.png) | ![Live Recording](docs/screenshots/screen_record_live_light.png) | ![Word-Synced Detail](docs/screenshots/screen_detail_wordsync_light.png) | ![Models](docs/screenshots/screen_models_settings_light.png) |

---

## Real-Device Benchmarks

Measured cold-process on real Android hardware using the Openstyle chunking pipeline (`WavReader` → `AudioSegmenter` → `Silero VAD v6.2` → `transcribe.cpp` ARMv8.2 `dotprod+fp16` + `GGML_LLAMAFILE=ON`, 4 threads):

| Device | SoC / RAM | Model | Real-Time Factor (RTF) | Notes |
| --- | --- | --- | :---: | --- |
| **Samsung Galaxy S25 Ultra** (`SM-S938B`) | Snapdragon 8 Elite · 12 GB | Cohere 2.0 Full `Q8_0` | `0.32× – 0.42×` | 2.4–3.1× faster than real time; ~46–123 word timestamps verified |
| **Samsung Galaxy Tab S9 FE+** (`SM-X610`) | Exynos 1380 · 8 GB | Cohere 2.0 Nano `Q8_0` | `< 0.5×` | Smooth on mid-range ARM CPU & 8 GB RAM |

---

## Build from Source (macOS / Linux)

Requires **JDK 17**, **Android SDK (API 36)**, **NDK `26.1.10909125`**, and **CMake `3.22.1`**.

```bash
# 1. Fetch pinned native transcribe.cpp dependency
./scripts/fetch-transcribe-cpp.sh

# 2. Point Gradle to JDK 17 (if your system default JDK is newer)
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home

# 3. Run unit tests and build release APK
./gradlew testDebugUnitTest assembleRelease
```

---

## Documentation & Privacy

- **Privacy Policy:** https://maheidem.github.io/openstyle-privacy/ (zero audio or text ever leaves your device; network is used solely for on-demand model downloads from Hugging Face)
- [`specs/research-android-asr.md`](specs/research-android-asr.md) — On-device ASR architecture research & benchmarks
- [`specs/mvp-spec.md`](specs/mvp-spec.md) — Product and technical specification
- [`specs/implementation-plan.md`](specs/implementation-plan.md) — Phased implementation plan

## License

MIT — see [`LICENSE`](LICENSE).
