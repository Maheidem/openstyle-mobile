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

## Phase 1 — Core ASR Engine & Model Manager

**Goal:** Production-grade engine layer with on-demand downloads and safe native memory management.

1. **`ModelCatalog` & `ModelDownloader`**:
   - Static catalog of verified models (URLs, file list, SHA-256, min RAM recommendation, quantization preset, `transcribe.cpp` GGUF format).
   - Resumable OkHttp download into `getExternalFilesDir("models")/<id>.tmp` → atomic rename on SHA-256 match.
   - Progress `StateFlow`, cancel download, delete model.
2. **`AsrEngineManager` (Singleton + Mutex)**:
   - Hardens Phase 0's `TranscribeEngine` (`transcribe.cpp` ASR + Silero VAD v6.2).
   - Single loaded recognizer at a time; explicit unload on switch, idle timeout, or `onTrimMemory`.
   - Unit tests for state transitions, model resolution, and VAD chunking bounds.

---

## Phase 2 — Import & Share Audio Pipeline

**Goal:** Transcribe any audio file (including WhatsApp voice notes) end-to-end with zero FFmpeg.

1. **`AudioDecoder` (`MediaExtractor` + `MediaCodec`)**:
   - Streams any supported audio `Uri` (`.m4a`, `.mp3`, `.ogg`/`.opus`, `.wav`, `.flac`, `.aac`) into 16 kHz mono PCM16.
   - Channel downmix (stereo → mono) + high-quality linear/sinc resampling to 16 kHz.
2. **`TranscriptionService` (`ForegroundService`)**:
   - Runs VAD segmentation + sequential chunk transcription.
   - Persistent progress notification + Cancel action.
   - Persists each segment to Room DB as it completes (crash-safe).
3. **Android Share Intent (`ACTION_SEND` for `audio/*`)**:
   - Register intent-filter in `AndroidManifest.xml`.
   - Sharing a WhatsApp audio opens the app directly into the transcription progress view.
4. **Exit criterion:** Share a real 5-minute WhatsApp `.opus` voice note → completes in background with screen off → accurate PT-BR transcript saved in Room.

---

## Phase 3 — Live Recording (*As It Happens*)

**Goal:** Tap Record, speak, and watch high-accuracy text appear incrementally.

1. **`LiveRecorder` (`AudioRecord` inside `ForegroundService` type `microphone`)**:
   - Captures 16 kHz mono PCM16, streams raw audio to `files/audio/<id>.wav`, emits RMS amplitude for live waveform.
   - Feeds frames to Silero VAD; flushes utterances on ~600 ms silence or 20 s max duration into the ASR worker channel.
   - Supports Pause / Resume / Stop (with clean drain of queued chunks).
2. **Crash recovery**:
   - On app startup, sweep any `"recording"` or `"transcribing"` rows left over from a killed process and mark them `"interrupted"` / `"failed"` while keeping their partial segments and audio file.
3. **Exit criterion:** Record a 3-minute continuous monologue with screen locked halfway through → text streams cleanly after each pause → audio plays back cleanly after Stop.

---

## Phase 4 — Clean UI Polish (Jetpack Compose + Material 3)

**Goal:** Minimal, fast, pleasant daily-driver UI with dark/light theme.

1. **Home / Library screen**:
   - Searchable list of transcriptions, prominent **Record** FAB and **Import** button.
   - Empty state guiding the user to download their first model if none installed.
2. **Live Recording screen**:
   - Live scrolling transcript, animated waveform, elapsed timer, active model chip, Pause / Stop controls.
3. **Transcript Detail screen**:
   - Selectable text, Copy / Share / Export `.txt` or `.md`, inline audio player (`MediaPlayer` / `ExoPlayer`), **Re-transcribe** button (choose another installed model or language), Delete.
4. **Models & Settings screen**:
   - Download / select / delete models with RAM tier badges and storage usage.
   - Language selector, thread count selector, keep-audio toggle.

---

## Phase 5 — Optional Local LLM Post-Processing (Post-MVP)

**Goal:** One-tap **Cleanup** (fix punctuation/paragraphs) and **Summarize** using a local LLM, without breaking memory limits.

1. Integrate **LiteRT-LM** (`com.google.ai.edge.litert:litert-genai`) with `Backend.NPU` / `Backend.GPU` / `Backend.CPU`.
2. Add **Gemma 4 E2B** (`.litertlm`) to the on-demand Model Manager.
3. Enforce strict sequential memory handoff: unload `sherpa-onnx` ASR → run LiteRT-LM → unload LiteRT-LM.
4. Store `enhancedText` and `summaryText` separately from raw `fullText`.
