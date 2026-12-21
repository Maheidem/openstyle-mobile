# Openstyle Mobile (Android)

[![Google Play](https://img.shields.io/badge/Google_Play-v1.5.0-111317?logo=google-play&logoColor=white)](https://play.google.com/store/apps/details?id=com.openstyle.mobile)
[![GitHub Release](https://img.shields.io/github/v/release/Maheidem/openstyle-mobile?color=2563EB&label=APK%20Release)](https://github.com/Maheidem/openstyle-mobile/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-64748B)](LICENSE)

**Quality-first, 100% local Android audio transcriber** built with Kotlin, Jetpack Compose, and [`transcribe.cpp`](https://github.com/transcribe-cpp/transcribe.cpp) (GGML/GGUF).

No cloud servers. No account or login. No telemetry. Every word is transcribed directly on your Android device — even in airplane mode.

Companion project to [Openstyle Desktop (macOS)](https://github.com/Maheidem/openstyle) and [Openstyle Design System](https://maheidem.github.io/openstyle-design-system/).

---

## Install (v1.5.0)

### Option 1 — Google Play Store (Recommended)

Openstyle Mobile is available worldwide on Google Play (`com.openstyle.mobile`):

- **Google Play Store:** https://play.google.com/store/apps/details?id=com.openstyle.mobile
- *(Optional)* Early beta builds via Closed Testing Alpha: https://play.google.com/apps/testing/com.openstyle.mobile

### Option 2 — Direct Signed APK (`arm64-v8a`, Android 10+, ~7.95 MB)

Download `openstyle-mobile-v1.5.0-arm64-v8a.apk` from [**GitHub Releases**](https://github.com/Maheidem/openstyle-mobile/releases/latest) (SHA-256 checksum included in `SHA256SUMS.txt`).

- **Auto-updates via [Obtainium](https://github.com/ImranR98/Obtainium):** add `https://github.com/Maheidem/openstyle-mobile` as a GitHub source.
- **Hardware requirements:** Android 10+ (`minSdk 29`), 64-bit ARM (`arm64-v8a`), 6–12 GB RAM recommended (8+ GB for Cohere Transcribe 2.0 Full 2.1B; 6–8 GB devices can also run Nano or Q4).

> **Channel note:** Direct GitHub APKs are signed with the developer upload key, while Google Play installs use Google Play App Signing. Switching between GitHub APK and Play Store requires a one-time reinstall.

---

## Highlights

- **Local Folders & Collections**: Organize transcripts 100% locally with color-coded folders (`Pastas ▾` dropdown beside *Library*), search by folder name, combine folder filters with Favorites/Live/Imported, move single or bulk-selected recordings, and safely delete folders without ever losing recordings.
- **On-Demand Local Speaker Diarization (`Nemotron-3`)**: Identify speakers locally (`103.6 MB` GGUF, ~18× faster than real time) using Cohere's 10 ms word timestamps without touching punctuation or casing. Rename any speaker with one tap and export speaker-labeled `.txt`, `.md`, and `.srt` transcripts.
- **Bluetooth & Microphone Routing**: Switch live between Built-in Mic, Wired/USB-C headsets, and Bluetooth SCO/BLE devices directly from Live Recording, Settings, and Openstyle Voice Keyboard (`Openstyle Voz`).
- **Offline Voice Keyboard (`Openstyle Voz`)**: System-wide Android voice keyboard (`InputMethodService`) for dictating in any app 100% offline — live punctuated insertion, quick language switch, smart spacing, undo & hold-word backspace, adaptive Send/Return key, and a dedicated keyboard model selector (**Same as app / Cohere 2.0 Full / Nano**).
- **Live Transcription (*as it happens*)**: Tap Record and watch punctuated text appear incrementally on a distraction-free stage with a continuous live waveform and soft italic draft highlight. Survives screen-off via `ForegroundService` (`microphone` + `dataSync`) and `PARTIAL_WAKE_LOCK`, plus a Home Screen **Record Widget** and **Quick Settings Tile**.
- **Share from WhatsApp / Telegram / Voice Recorder**: Share `.opus`, `.ogg`, `.m4a`, `.mp3`, `.wav`, `.flac`, or `.aac` files directly to Openstyle via Android Share Sheet (`ACTION_SEND`). Decoded natively with Android `MediaExtractor` + `MediaCodec` + stateful anti-aliased resampler (zero FFmpeg bloat).
- **Editorial Waveform Timeline & 10 ms Word Sync**: Flush-left vertical waveform rail with fisheye magnification lens, accelerated edge scrubbing, ±6 s player microscope, and an iOS-style text magnifier ruler. Tap any word to seek to its exact millisecond timestamp — powered by **Cohere Transcribe 2.0**'s native CTC + boundary heads.
- **Inline Editing, Favorites & 30-Day Trash**: Long-press any segment to edit in place under a Single Focus layout (pauses playback and dims surrounding rows), star important recordings, and restore soft-deleted items from the Trash sheet within 30 days.
- **Heavyweight Local Models (Downloaded On-Demand in Background)**:
  - **Cohere Transcribe 2.0 Full (2.1B)** — `Q8_0` (default) & `Q4_K_M`
  - **Cohere Transcribe 2.0 Nano** — `Q8_0` (fast / lighter RAM footprint)
  - **Silero VAD v6.2** — automatic pre-ASR speech gating (`voicedMs >= 60 ms`)
  - Background-proof downloads via `ForegroundService` + automatic `HTTP Range` resume across screen-off or network switches.
  - Supports **Portuguese (PT-BR)**, **English**, `auto` language detection, and 12+ additional languages, plus **Clean** / **Verbatim** transcript style.
- **Export & Share**: Copy text, export Markdown (`.md`) or SubRip subtitles (`.srt`) with millisecond accuracy.
- **Openstyle Design System v1.0**: Unified Light & Dark Editorial UI (`Urbanist`, `DM Sans`, `JetBrains Mono`), WCAG AA contrast, and zero-ratchet token conformance with [`Maheidem/openstyle-design-system`](https://github.com/Maheidem/openstyle-design-system).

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
