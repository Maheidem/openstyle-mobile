# Implementation Plan — Openstyle Mobile (Android)

This plan is built to **de-risk the hardest part first**: proving that heavyweight local ASR models actually run fast, stay within Android LMK memory limits, and deliver top-tier PT-BR + EN accuracy on the owner's real phone before polishing UI.

---

## Phase 0 — Environment, Spike & Real-Device ASR Benchmark ✅ COMPLETE (2026-12-12)

**Goal:** Prove which heavyweight models run best on the owner's Android phone and lock the default catalog.

1. **Scaffold minimal Android project** in `/Users/maheidem/Documents/dev/apps/openstyle-mobile`: ✅
   - Gradle Kotlin DSL (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, Gradle wrapper `8.11.1`)
   - `local.properties` pointing to `/Users/maheidem/Library/Android/sdk`
   - `compileSdk = 35`, `minSdk = 29`, `targetSdk = 35`, `abiFilters += "arm64-v8a"`, `largeHeap="true"`
   - Jetpack Compose + Material 3 + Coroutines + `BenchmarkService` (`ForegroundService` `dataSync` + `PARTIAL_WAKE_LOCK`)
2. **Integrate `transcribe.cpp` (GGML/GGUF) + Openstyle desktop chunking pipeline**: ✅
   - Cloned `handy-computer/transcribe.cpp` (`0.6.0`, commit `fcdf11c`, pinned in `scripts/fetch-transcribe-cpp.sh`) and compiled natively with NDK `26.1.10909125` (`-O3`, `armv8.2-a+dotprod+fp16`, `GGML_LLAMAFILE=ON`) into `libopenstyle_asr.so` (`app/src/main/cpp/openstyle_asr_jni.cpp`).
   - Chosen over `sherpa-onnx` v2.0.4 because `transcribe.cpp` supports **Cohere Transcribe 2.0 (Full 2.1B)** with native **10 ms word timestamps**, `language=auto`, `clean`/`verbatim` style, and **Silero VAD v6.2** in one C API.
   - Ported Openstyle desktop's chunking lessons (`WavReader`, `AudioSegmenter`, `ChunkedTranscriber`) with 4 passing JVM unit tests (`AudioSegmenterTest`): adaptive noise-floor energy gate, 30 s force-split, ~22.5 s upward merge, Silero VAD v6.2 skip-or-send gate + `voicedMs >= 60 ms` evidence check, global 10 ms word-timestamp offsetting, and decoder-loop collapse.
3. **Run the Real-Device Benchmark Protocol on Samsung `SM-S938B` (Android 17, `SM8750`, 12 GB RAM)**: ✅
   - Benchmarked `cohere-transcribe-2.0-Q8_0.gguf` and `cohere-transcribe-2.0-Q5_K_M.gguf` + `silero-vad-v6.2-F32.gguf` on PT-BR (`25.02 s`), EN (`25.68 s`), and mixed PT-BR+EN long-form (`85.74 s`, `auto` language):
     - **`Q8_0` (`4T`):** `88–94 ms` load, **`0.342×` RTF** on 25 s PT-BR (`8.55 s`), **`0.644×` RTF** on 85.74 s mixed `auto` (`55.19 s`), `~2.28 GiB` Total PSS, `2.57 GiB` Peak VmHWM, 100% stable under `low_power = 1`.
     - **`Q8_0` (`6T`):** `0.290×` RTF burst (`7.25 s`), throttled to `1.324×` on sustained 85.7 s audio → confirms **`4 threads` default**.
     - **`Q5_K_M` (`4T`):** `0.963×` RTF (25 s PT-BR), `3.234×` RTF (85.7 s sustained) → slower than `Q8_0` on ARM CPU due to 5-bit unpacking.
4. **Exit criterion:** Ready for owner sign-off to lock **`Cohere Transcribe 2.0 Q8_0` (`4T`)** as the 12 GB+ quality default (with `Q4_K_M` / `Nano` for 8 GB tier) and proceed to Phase 1.

---

## Phase 1 — Core ASR Engine & Model Manager ✅ COMPLETE (2026-12-12)

**Goal:** Production-grade engine layer with on-demand downloads and safe native memory management.

1. **`ModelCatalog` & `ModelDownloader`**: ✅
   - Verified GGUF catalog (`cohere-transcribe-2.0-Q8_0`, `Q4_K_M`, `nano-Q8_0`, installed `Q5_K_M`, plus automatic helper `silero-vad-v6.2-F32.gguf`) with exact byte sizes, SHA-256 hashes, and RAM-tier defaults (`12 GB+` → `Q8_0`, `8 GB` → `Q4_K_M`).
   - Resumable OkHttp `Range` download into `<filename>.part` → streaming SHA-256 verification → atomic rename, plus automatic recognition of pre-existing GGUFs in `getExternalFilesDir("models")`.
2. **`AsrEngineManager` & `AppPreferences`**: ✅
   - Singleton coordinator over `TranscribeEngine` with `Mutex`, 5-minute idle auto-unload timer, and `ComponentCallbacks2.onTrimMemory` release when idle.
   - Unit tested via `ModelCatalogAndDownloaderTest` (HTTP 206 resume & SHA-256 rejection with `MockWebServer`).

---

## Phase 2 — Import & Share Audio Pipeline ✅ COMPLETE (2026-12-12)

**Goal:** Transcribe any audio file (including WhatsApp voice notes) end-to-end with zero FFmpeg.

1. **`AudioDecoder` (`MediaExtractor` + `MediaCodec`) + `PcmResampler` + `WavWriter`**: ✅
   - Streams `.opus`/`.ogg`, `.m4a`/`.aac`, `.mp3`, `.flac`, and `.wav` into 16 kHz mono PCM16 WAV with constant memory footprint and stateful anti-aliased resampling.
2. **Room DB (`OpenstyleDatabase`) + `TranscriptionService`**: ✅
   - `transcriptions` + `transcript_segments` with compact 10 ms `wordsJson` (`WordTimestampCodec`).
   - Unified `ForegroundService` (`dataSync` / `dataSync|microphone`) + `PARTIAL_WAKE_LOCK` persisting each chunk incrementally, with notification Cancel and **Re-transcribe** support.
3. **Android Share Intent (`ACTION_SEND` for `audio/*`, `application/ogg`, `application/opus`)**: ✅
4. **Verified on `SM-S938B`**: ✅
   - 25.03 s 48 kHz WhatsApp `.ogg` Opus: `379 ms` decode, `0.422×` RTF (`10.56 s`), `46` word timestamps persisted in Room.
   - 85.74 s 44.1 kHz Stereo `.m4a` AAC bilingual (`language=auto`): `1,581 ms` decode, `0.324×` RTF (`27.74 s`), `4` chunks, `123` word timestamps persisted in Room.

---

## Phase 3 — Live Recording (*As It Happens*) ✅ COMPLETE (2026-12-12)

**Goal:** Tap Record, speak, and watch high-accuracy text appear incrementally.

1. **`LiveRecorder` + `OnlineUtteranceDetector`**: ✅
   - `AudioRecord` 16 kHz mono PCM16 inside `TranscriptionService` (`dataSync|microphone`), continuous WAV streaming with 5 s periodic header patching, 36-bar RMS waveform, 300 ms pre-roll, 700 ms silence hangover, 22 s ceiling, Silero VAD v6.2 gate, and Pause/Resume/Stop + queue drain.
2. **Crash recovery**: ✅
   - `TranscriptionRepository.recoverInterruptedOnStartup()` sweeps unfinished rows, repairs truncated WAV headers (`WavWriter.repairHeaderIfTruncated`), and marks them `interrupted` while keeping partial segments and audio.

---

## Phase 4 — Editorial UI Polish (Jetpack Compose + Openstyle Design System) ✅ COMPLETE (2026-12-12)

**Goal:** Editorial, calm, warm daily-driver UI matching Openstyle Desktop in Light (`#F4F0E4`) and Dark (`#16140F`).

1. **Bundled OFL Typography & Theme**: ✅ `Instrument Serif`, `DM Sans`, and `JetBrains Mono` in `res/font/`, Warm Paper / Warm Ink semantic palettes, hairline cards (`14.dp`, zero shadow), olive accent rationing, and `FiveDotMeter`.
2. **All 4 Screens**: ✅
   - **Biblioteca** (`LibraryScreen.kt`): search, status/progress cards, dashed empty/onboarding states, Record & Import bar.
   - **Gravar** (`LiveRecordingScreen.kt`): live timer, 36-bar olive waveform, real-time scrolling transcript, Pause/Stop.
   - **Detalhe** (`TranscriptDetailScreen.kt`): editable title, inline `AudioPlayerController` (`1×/1.5×/2×`), **10 ms word-synced olive highlight & tap-word-to-seek**, free-selection mode, Copy / Share / Export `.md`, Re-transcribe bottom sheet, Delete.
   - **Modelos & Ajustes** (`ModelsSettingsScreen.kt`): hardware RAM/storage diagnostics, Cohere 2.0 catalog cards with download/cancel/select/delete, Silero VAD status, Language / Clean vs Verbatim / Threads / Keep Audio / Theme controls.

---

## Phase 5 — Optional Local LLM Post-Processing (Post-MVP)

**Goal:** One-tap **Cleanup** (fix punctuation/paragraphs) and **Summarize** using a local LLM, without breaking memory limits.

1. Integrate **LiteRT-LM** (`com.google.ai.edge.litert:litert-genai`) with `Backend.NPU` / `Backend.GPU` / `Backend.CPU`.
2. Add **Gemma 4 E2B** (`.litertlm`) to the on-demand Model Manager.
3. Enforce strict sequential memory handoff: unload `sherpa-onnx` ASR → run LiteRT-LM → unload LiteRT-LM.
4. Store `enhancedText` and `summaryText` separately from raw `fullText`.
