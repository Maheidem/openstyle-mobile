# AGENTS.md — Openstyle Mobile (Android)

## Working rules (read first)

You work for the owner in this repository.
- The owner decides the scope. Do only what he asked in his last message.
- For a feature or a bug: first investigate, read-only. Then reply with what you found, your proposal, and your questions. Then stop and wait for his answer.
- Do not edit any file before he says yes to a proposal.
- Before any step that reaches outside this folder (push, pull request, merge, release) or deletes files, stop and ask him.
- When you are not sure what he wants, ask instead of guessing.

## Product north star

**Openstyle Mobile** is a stripped-down, **quality-first, 100% local Android audio transcriber** inspired by [Openstyle desktop](../openstyle), without desktop complexity (no Electron, no Hono server, no floating dictation pill, no multi-channel system-audio meeting recorder).

Core scope:
1. **Record & transcribe live (*as it happens*)**: tap Record, see text appear incrementally while speaking (works with screen off via `ForegroundService`).
2. **Import & transcribe audio**: pick an audio file or **Share** directly from WhatsApp, Telegram, Voice Recorder, etc.
3. **Quality above everything**: push modern Android hardware (8–12 GB RAM, ARMv8 + NPU/GPU) to run heavyweight, state-of-the-art local ASR models (**Cohere Transcribe 2 / Nano**, **Qwen3-ASR 1.7B / 0.6B INT8**, **Whisper Large v3 Turbo**, plus **Parakeet TDT 0.6B v3** as a fast baseline), with a **Portuguese (PT-BR) + English** quality bar.
4. **Optional Phase 2 local LLM layer**: sequential post-processing (punctuation/cleanup/summary) via **LiteRT-LM** (Gemma 4 E2B / Qwen 3), unloading ASR before loading LLM so Android's LMK never kills the app.

## Architecture & key decisions

- **Stack**: Native Android — **Kotlin + Jetpack Compose + Material 3**, single-module (`app`) Gradle Kotlin DSL project (`compileSdk = 35`, `minSdk = 29`, `targetSdk = 35`, `arm64-v8a` only).
- **Primary ASR Runtime (`transcribe.cpp` / GGML + GGUF)**: Built natively via CMake/NDK (`third_party/transcribe.cpp`, pinned at commit `fcdf11c` via `scripts/fetch-transcribe-cpp.sh`, wrapped by `app/src/main/cpp/openstyle_asr_jni.cpp`). Chosen over `sherpa-onnx` after Phase 0 verification because `transcribe.cpp` runs **Cohere Transcribe 2.0 (Full 2.1B)** from single-file `mmap`-backed GGUFs (`Q8_0`, `Q5_K_M`, `Q4_K_M`) with:
  - **Native 10 ms word timestamps** (CTC + boundary heads in F32, no separate forced aligner needed),
  - **`language=auto`** + explicit language hints (`pt`, `en`, + 12 others),
  - **`clean` / `verbatim` transcript style** toggle,
  - **Silero VAD v6.2** (`silero-vad-v6.2-F32.gguf`) in the same C API, plus Whisper / Parakeet / Qwen3-ASR support if needed later.
  - Note: Always build native code with `-O3` and `-DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16` + `-DGGML_LLAMAFILE=ON` (omitting `+i8mm` keeps tinyBLAS active; `Q8_0` leverages INT8 `dotprod` kernels and runs ~3× faster than `Q5_K_M` on ARM CPU).
- **Audio Chunking Pipeline (ported from Openstyle desktop)**: `WavReader` (streaming `RandomAccessFile` 16 kHz PCM16 slice + RMS scan) → `AudioSegmenter` (adaptive online noise-floor energy gate with hysteresis, 30 s recursive force-split at lowest energy, greedy merge toward ~22.5 s) → `ChunkedTranscriber` (dual pre-ASR gate: Silero VAD v6.2 skip-or-send gate + `voicedMs >= 60 ms` evidence check, always sending full `[startMs, endMs)` slice when speech exists, offsetting 10 ms word timestamps globally, and collapsing >8× decoder loops).
- **Audio decoding (Phase 2)**: Android native **`MediaExtractor` + `MediaCodec`** → 16 kHz mono PCM16 (handles `.m4a`, `.mp3`, `.ogg`/`.opus` from WhatsApp, `.wav` with zero FFmpeg bloat).
- **Background execution**: `ForegroundService` (`dataSync` / `microphone` types) + `PARTIAL_WAKE_LOCK` — verified in Phase 0 as mandatory so Android/Samsung OneUI does not freeze or throttle inference when the screen turns off.
- **Persistence**: **Room (SQLite)** for transcriptions, audio file metadata, and model registry. Models are **downloaded on demand** to app-private external storage (`getExternalFilesDir("models")`), never bundled inside the APK.
- **Memory discipline (critical on Android)**:
  - Keep `android:largeHeap="true"` and strictly manage native handles inside `TranscribeEngine` (`Mutex`, `unloadAsr()` on model switch / idle / before Phase 2 LLM pass).
  - Never hold both a heavyweight ASR model and a local LLM in RAM simultaneously.

## Local dev environment (verified on this Mac)

- **OS**: macOS (Apple Silicon)
- **JDK**: OpenJDK 17 (`/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home` — export `JAVA_HOME` to this path before running `./gradlew`, since system default Java may be newer and incompatible with AGP 8.7)
- **Gradle**: Gradle wrapper `./gradlew` (`8.11.1` configured)
- **Android SDK**: `/Users/maheidem/Library/Android/sdk`
  - Platforms: `android-35`, `android-36`
  - Build Tools: `34.0.0`, `35.0.0`, `36.0.0`
  - NDK: `26.1.10909125`
  - CMake `3.22.1` & `platform-tools` (`adb`) installed
- **Note**: `ANDROID_HOME` is not exported in the default shell; set `sdk.dir=/Users/maheidem/Library/Android/sdk` in `local.properties` (gitignored) or export `ANDROID_HOME=~/Library/Android/sdk`.

## Project docs (read these first)

1. [`specs/research-android-asr.md`](specs/research-android-asr.md) — Deep dive on heavy Android ASR models, `transcribe.cpp` vs `sherpa-onnx` findings, real `SM-S938B` Phase 0 benchmarks, RAM/LMK budgets, and LiteRT-LM for Phase 2 LLM.
2. [`specs/mvp-spec.md`](specs/mvp-spec.md) — Product & technical specification for the MVP.
3. [`specs/implementation-plan.md`](specs/implementation-plan.md) — Phased build plan (Phase 0 → Phase 5) and real-device benchmark protocol.

## Current status & next step

- **Status**: **MVP v0.1 complete (Phases 0–4 verified on Samsung `SM-S938B`, Android 17, `SM8750`, 12 GB RAM)**:
  - **Phase 0**: `transcribe.cpp` (`0.6.0`, commit `fcdf11c`) + Openstyle chunking pipeline benchmarked on `SM-S938B` (`Cohere Transcribe 2.0 Q8_0` at `4 threads` validated as default).
  - **Phase 1**: Verified on-demand `ModelCatalog` (`Cohere 2.0 Q8_0`, `Q4_K_M`, `Nano Q8_0` + auto `Silero VAD v6.2`), resumable HTTP `Range` `ModelDownloader` with SHA-256 verification, `AppPreferences` (DataStore), and `AsrEngineManager` (Mutex + 5 min idle unload + `onTrimMemory`).
  - **Phase 2**: Room SQLite (`transcriptions` + `transcript_segments` with compact 10 ms `wordsJson` via `WordTimestampCodec`), zero-FFmpeg `AudioDecoder` (`MediaExtractor` + `MediaCodec` + stateful anti-aliased `PcmResampler` + `WavWriter`), unified `TranscriptionService` (`ForegroundService` + `PARTIAL_WAKE_LOCK`), and WhatsApp/Telegram `Intent.ACTION_SEND` Share Sheet integration. Verified on device: 25 s 48 kHz `.ogg` Opus decoded in `379 ms` (`0.422×` RTF, 46 word timestamps); 85.7 s 44.1 kHz Stereo `.m4a` decoded in `1,581 ms` (`0.324×` RTF, 4 chunks, 123 word timestamps).
  - **Phase 3**: `LiveRecorder` + `OnlineUtteranceDetector` (`AudioRecord` 16 kHz mono, 300 ms pre-roll, 700 ms silence hangover, 22 s ceiling, Silero VAD v6.2 gate, periodic WAV header patching, and startup crash recovery).
  - **Phase 4**: Openstyle Editorial Design System in Jetpack Compose (Warm Paper `#F4F0E4` / Dark Ink `#16140F`, olive `#6B8F12`/`#8AB62A`, bundled OFL `Instrument Serif`, `DM Sans`, `JetBrains Mono`) across all 4 screens (`Biblioteca`, `Gravar`, `Detalhe` with 10 ms word-synced audio player & tap-word-to-seek + Re-transcribe sheet, and `Modelos`).
  - **Tests**: 17/17 JVM unit tests + 5/5 real-device `SM-S938B` instrumented E2E tests passing.
- **Next step**: Owner dogfooding on `SM-S938B` and approval when ready for optional **Phase 5** (sequential local LLM cleanup/summary via LiteRT-LM / Gemma 4 E2B).
