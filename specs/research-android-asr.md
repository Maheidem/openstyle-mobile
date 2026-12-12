# Research: Heavyweight Local ASR & LLM on Android (Quality-First)

**Date:** 2026-12-12  
**Goal:** Identify the highest-quality open-weight speech recognition models and runtimes that can realistically run **100% locally on modern Android phones (8–12 GB RAM)**, prioritizing **transcription accuracy (especially Portuguese PT-BR + English)** over lightweight/toy speed compromises.

---

## 1. Executive Summary

1. **You do NOT need TensorFlow Lite (`.tflite`) for ASR.** The Android offline ASR ecosystem has consolidated around **`sherpa-onnx`** (C++ / ONNX Runtime with official Kotlin/JNI bindings). A single `sherpa-onnx` AAR unlocks **all** of today's top open-weight ASR models AND **Silero VAD** without maintaining separate C++ engines.
2. **Heavyweight models CAN run on 8–12 GB Android phones** — *if* quantized (INT8 / Q5–Q8) and managed carefully against Android's Low Memory Killer (LMK).
3. **Top quality contenders for PT-BR + EN on Android:**
   - **#1 Quality target: Cohere Transcribe 2 (Nano 450M & Full 2B)** — 2.99% avg WER across 14 languages including Portuguese on FLEURS, built-in word timestamps, noisy-audio resilience. `sherpa-onnx` has added `cohere_transcribe` support (verify exact Android AAR release & ONNX export sizes in Phase 0).
   - **#2 Quality / Scaling target: Qwen3-ASR (0.6B INT8 & 1.7B INT8)** — Apache 2.0, 52 languages/dialects, natively supported in `sherpa-onnx` via 3-stage ONNX (`conv_frontend.onnx`, `encoder.onnx`, `decoder.onnx`). `0.6B INT8` (~0.8–1.0 GB) fits 8 GB phones comfortably; `1.7B INT8` (~2.0–2.5 GB) pushes 12 GB phones to near-desktop quality.
   - **#3 Proven PT-BR fallback: Whisper Large v3 Turbo (INT8 ONNX or `whisper.cpp` Q5_0/Q8_0)** — Battle-tested Brazilian Portuguese accuracy, ~600–900 MB disk, ~1.2–1.8 GB RAM.
   - **#4 Speed/efficiency baseline: NVIDIA Parakeet TDT 0.6B v3 (INT8 ONNX)** — Very fast and low RAM (~650 MB), supports 25 European languages including `pt`, *caveat*: trained heavily on European Portuguese, so PT-BR slang/accents must be benchmarked against Cohere/Qwen3/Whisper.
4. **Optional Phase 2 Local LLM (cleanup / summary):** **LiteRT-LM** (`com.google.ai.edge.litert:litert-genai`, the modern successor to TFLite for GenAI) running **Gemma 4 E2B** (~1.5–2.0 GB quantized) or **Qwen 3** on **Qualcomm QNN (Snapdragon NPU)** or **Vulkan/OpenCL GPU**. Must run **sequentially** after unloading the ASR model.

---

## 2. The Real Hardware Constraint: Android RAM & LMK

Even on a flagship phone with **8 GB or 12 GB of physical RAM**, Android does **not** give one app 8 GB:

| Device Total RAM | Typical Free / Available to Foreground App | Safe Native Memory Ceiling (ASR Peak) | Realistic Model Tier |
|---|---|---|---|
| **8 GB** | ~2.5 – 3.5 GB before LMK pressure | **~2.0 – 2.5 GB** | Cohere Transcribe 2 Nano (INT8), Qwen3-ASR 0.6B (INT8), Whisper Large v3 Turbo (Q5/INT8), Parakeet TDT v3 (INT8) |
| **12 GB** | ~4.5 – 6.0 GB before LMK pressure | **~3.5 – 4.5 GB** | Everything above **plus** Qwen3-ASR 1.7B (INT8) and potentially Cohere Transcribe 2 Full (INT8/4-bit if exported) |
| **16 GB** | ~7.0 – 9.0 GB | **~6.0+ GB** | Full desktop-class quantized models without sweat |

**Key Android engineering rules derived from this:**
- **Native heap (`malloc`/ONNX Runtime) is separate from Dalvik/ART heap**, so `OutOfMemoryError` doesn't catch it — the kernel's **LMK (`lmkd`) silently kills the process** when RSS climbs too high.
- **Process isolation / ForegroundService**: Running heavy inference inside a `ForegroundService` gives the process a much higher OOM survival priority (`oom_score_adj`), preventing background kills when the user switches apps or turns off the screen.
- **Explicit lifecycle**: Always call `.release()` on `OfflineRecognizer` when switching models or before loading a local LLM. Never hold ASR + LLM resident in RAM at the same time.
- **Chunking is mandatory**: Even if a model supports long windows, feeding 30–60 min of raw audio in one pass explodes attention/activation RAM. **Silero VAD** splits speech into bounded chunks (e.g. 15–30 s) so RAM stays flat regardless of whether the recording is 1 minute or 2 hours.

---

## 3. Runtime Comparison on Android

| Runtime | Format | ASR Support | Hardware Accel (Android) | Integration Effort | Verdict |
|---|---|---|---|---|---|
| **`transcribe.cpp`** | `.gguf` (`Q8_0`, `Q5_K_M`, `Q4_K_M`) | **Cohere Transcribe 2.0 (Full 2.1B & Nano) w/ native 10 ms word timestamps, Whisper, Parakeet, Qwen3-ASR, Silero VAD v6.2** | CPU (ARMv8.2 `+dotprod` / `tinyBLAS`) + optional Vulkan | Medium (NDK CMake + JNI, already integrated in Phase 0) | **PRIMARY ENGINE (Phase 0 verified)** |
| **`sherpa-onnx`** | `.onnx` (INT8/FP16) | Cohere Transcribe (no v2 word timestamps / no `auto` lang / broken style toggle in v2.0.4 `#4492`), Qwen3-ASR, Parakeet, Whisper, Silero VAD | CPU (XNNPACK) + optional NNAPI/QNN | Low (official AAR) | **Deferred** (missing Cohere 2.0 word alignment heads & auto-lang) |
| **`whisper.cpp`** | `.bin` (GGML Q5/Q8) | Whisper family only (incl. Large v3 Turbo) | CPU + Vulkan/OpenCL/QNN | Medium (NDK CMake build + JNI wrapper) | **Superseded by `transcribe.cpp`** |
| **`ExecuTorch`** | `.pte` | General PyTorch (custom export needed per model) | CPU (XNNPACK), Qualcomm QNN, Vulkan | High (manual tokenizer, audio frontend, KV-cache loop) | **Skip for MVP** — too much custom glue |
| **`LiteRT-LM`** | `.litertlm` / `.task` | GenAI LLMs (Gemma 4 E2B, Qwen 3) + emerging multimodal | **Snapdragon QNN (NPU)**, **Vulkan/OpenCL (GPU)**, CPU | Low (Maven `com.google.ai.edge.litert:litert-genai`) | **PRIMARY ENGINE for Phase 2 LLM** |
| **`llama.cpp`** | `.gguf` | Text LLMs (experimental multimodal `mtmd`) | CPU + Vulkan/OpenCL | Medium-High (NDK + thermal tuning) | Secondary option for Phase 2 if custom GGUFs needed |

---

## 4. Deep Dive: Candidate ASR Models & Phase 0 Real-Device Benchmarks

### Why `transcribe.cpp` won for Cohere Transcribe 2.0
Inspection in Phase 0 revealed critical gaps in `sherpa-onnx` v2.0.4 for Cohere Transcribe 2.0:
- `sherpa-onnx` does **not** run Cohere 2.0's CTC + boundary word-timestamp heads, rejects `language=auto`, and ignores `clean`/`verbatim` mode (`k2-fsa/sherpa-onnx#4492`).
- **`handy-computer/transcribe.cpp`** (`0.6.0`, commit `fcdf11c`) loads official single-file `CohereLabs/cohere-transcribe-2.0` GGUFs (`handy-computer/cohere-transcribe-2.0-gguf`) via `mmap`, computes **10 ms word timestamps** (F32 alignment heads), supports **`language=auto`** and **`clean`/`verbatim`** prompt tokens, and bundles **Silero VAD v6.2** (`1.24 MB` GGUF) in the same C API.

### Phase 0 Real-Device Benchmark Results (2026-12-12)
**Test device:** Samsung `SM-S938B` (`pa3q`), Qualcomm `SM8750`, Android 17 (SDK 37), `11,379,704 kB` kernel RAM (~10.85 GiB / 12 GB class), `arm64-v8a`, Battery Saver (`low_power = 1`) active during tests.  
**Build & pipeline:** `Release` (`-O3`/`-O2`, `armv8.2-a+dotprod+fp16`, `GGML_LLAMAFILE=ON`), `ForegroundService` + `PARTIAL_WAKE_LOCK`, `clean` style, native 10 ms word timestamps ON, Openstyle `AudioSegmenter` + `Silero VAD v6.2` gate ON.

| Model (`Cohere Transcribe 2.0` 2.1B) | Audio Sample | Lang | Threads | Cold Load | Tx Wall | RTF | Total PSS | Peak VmHWM | Notes |
|---|---|---|---|---:|---:|---:|---:|---:|---|
| **`Q8_0`** (2.35 GB) | `pt_br-1829` (25.02 s PT-BR) | `pt` | 4 | 88 ms | **8.55 s** | **0.342×** | 2,309 MiB | 2,550 MiB | 46 words + 10 ms timestamps; `7.99 s` enc + `0.51 s` dec+align |
| **`Q8_0`** (2.35 GB) | `pt_br-1829` (25.02 s PT-BR) | `pt` | 6 | 64 ms | **7.25 s** | **0.290×** | 2,308 MiB | 2,550 MiB | Fastest burst (`3.45×` realtime); `6.06 s` enc + `1.14 s` dec+align |
| **`Q8_0`** (2.35 GB) | `long_pt_en_75s` (85.74 s mixed) | `auto` | 4 | 94 ms | **55.19 s** | **0.644×** | 2,279 MiB | 2,570 MiB | 4/4 chunks, 123 words, seamless PT-BR ↔ EN auto-switch |
| **`Q8_0`** (2.35 GB) | `long_pt_en_75s` (85.74 s mixed) | `auto` | 6 | 79 ms | 113.55 s | 1.324× | 2,305 MiB | 2,570 MiB | Thermally throttled under 6T sustained load (`2.4 GHz` cap) |
| **`Q5_K_M`** (1.66 GB) | `pt_br-1829` (25.02 s PT-BR) | `pt` | 4 | 113 ms | 24.09 s | 0.963× | 1,672 MiB | 1,933 MiB | ~2.8× slower than `Q8_0` due to 5-bit unpacking vs INT8 `dotprod` |
| **`Q5_K_M`** (1.66 GB) | `pt_br-1829` (25.02 s PT-BR) | `pt` | 6 | 99 ms | 15.37 s | 0.614× | 1,650 MiB | 1,895 MiB | 46 words |
| **`Q5_K_M`** (1.66 GB) | `en_us-1852` (25.68 s EN) | `en` | 4 | 149 ms | 32.41 s | 1.262× | 1,654 MiB | 1,914 MiB | 41 words |
| **`Q5_K_M`** (1.66 GB) | `long_pt_en_75s` (85.74 s mixed) | `auto` | 4 | 0 ms | 277.30 s | 3.234× | 1,160 MiB | 1,914 MiB | Heavy thermal throttle (`1.55–1.69 GHz`) + mmap page churn |

**Key Phase 0 engineering takeaways:**
1. **`Q8_0` (`4 threads`) is the clear default winner on 12 GB+ devices:** It runs **~2.8× faster than `Q5_K_M`** on short audio (`0.342×` vs `0.963×`) and **~5× faster on multi-chunk long audio (`0.644×` vs `3.234×`)** because `Q8_0` hits ARMv8.2 `sdot` / `tinyBLAS` fast paths cleanly without 5-bit unpacking, finishing before thermal throttling kicks in. Peak PSS (`~2.3 GiB`) and VmHWM (`~2.57 GiB`) stay safely within 12 GB LMK budgets.
2. **4 threads beats 6 threads on sustained audio:** `6T` wins short 25 s bursts (`0.290×`) but triggers thermal throttling twice as hard on 85.7 s continuous inference (`1.324×` vs `0.644×` on `4T`). Default remains **`4 threads`**.
3. **`ForegroundService` + `PARTIAL_WAKE_LOCK` is non-negotiable:** Without a `ForegroundService`, Android 17 / Samsung OneUI froze/throttled backgrounded `Activity` inference when the screen turned off (turning a `24 s` run into `135.5 s` / timeout).
4. **Native `-O3` optimization is critical:** Android NDK `Debug` builds default to `-O0`, slowing GGML by >10×; `app/build.gradle.kts` forces `-O3` via `cFlags`/`cppFlags` and CMake flags.
5. **For 8 GB phones (or as an optional Vulkan GPU path later):** `cohere-transcribe-2.0-Q4_K_M.gguf` (`1.40 GB`) or `cohere-transcribe-2.0-nano-Q8_0.gguf` (`528 MB`) in `transcribe.cpp` provide lower-RAM tiers, and `ggml-vulkan` against Adreno GPUs (`vulkan.adreno.so`) remains an attractive future speedup/memory win (~90–290 MB process RSS).

---

## 5. How to Achieve "As It Happens" Live Transcription with Heavy Offline Models

Heavyweight accuracy-first models (Cohere Transcribe 2, Qwen3-ASR, Whisper Large v3 Turbo) are **offline/non-streaming** architectures (they attend over a full audio window). There are two proven patterns to make them feel live on Android without sacrificing quality:

### Pattern A — VAD-Driven Incremental Transcription (Recommended for MVP)
1. `AudioRecord` captures 16 kHz mono PCM16 continuously while writing the full raw audio to disk (`recording.wav` or `.pcm`).
2. **Silero VAD** (tiny, ~2 MB, <1% CPU) runs continuously on the mic stream.
3. Whenever the user pauses for ~500–800 ms (or a speech segment hits 12–15 s), that utterance is immediately queued to the heavyweight `OfflineRecognizer` on a dedicated background dispatcher.
4. Text appears on screen **sentence-by-sentence within ~1–3 seconds of each pause**, with full heavyweight accuracy — no garbled streaming draft text jumping around.
5. **Optional "Re-transcribe with full context" button** (or automatic polish): since the full audio is saved on disk, the user can always re-run with another model (e.g., record fast with Qwen3-0.6B, re-run later with Qwen3-1.7B or Cohere 2).

### Pattern B — Dual-Pass (Fast Preview + Heavy Polish) *(Optional future enhancement)*
- Show instant word-by-word preview with a tiny streaming Zipformer/Parakeet while speaking, then replace each finalized paragraph with the heavyweight model.
- *Downside:* Uses extra RAM (two models loaded) and battery. **Not recommended for MVP** — Pattern A gives much better quality per watt and keeps all RAM for the heavyweight model.

---

## 6. Audio Decoding on Android Without FFmpeg Bloat

For **Import / Share Audio** (WhatsApp `.opus`/`.ogg`, Telegram `.ogg`, Voice Recorder `.m4a`, `.mp3`, `.wav`, `.flac`, `.aac`):
- Android's built-in **`MediaExtractor` + `MediaCodec`** decodes all of these natively on API 29+ (Android 10+), including **Opus inside OGG** (standard WhatsApp voice notes since Android 10!).
- Output PCM is downmixed to **mono** and resampled to **16 kHz** (simple linear/sinc resampler in Kotlin/C++ or `AudioTrack`/Oboe utility) and streamed directly to a temp PCM/WAV file on disk — **zero full-file RAM buffering**, **zero 30 MB FFmpeg binary**.
- Edge-case formats (rare `.wma` or exotic containers) can show a clean error message in MVP; FFmpeg can always be added later only if real usage demands it.

---

## 7. Hardware Acceleration & Thermal Reality

- **CPU (`XNNPACK` / ARMv8.2+ `i8mm` & `dotprod`)**: Modern Android flagships (Snapdragon 8 Gen 2/3/Elite, Dimensity 9300/9400, Tensor G4/G5) have very fast INT8 matrix instructions on the big CPU cores. With `numThreads = 4` (pinned to performance cores, avoiding efficiency-core stalls), `sherpa-onnx` INT8 models often achieve **0.2x–0.6x RTF** (faster than real time!).
- **Thread count sweet spot**: Using all 8 cores on Android usually *hurts* speed and causes rapid thermal throttling because slow efficiency cores bottleneck thread barriers. Default to **4 threads** (configurable in Settings: 2 / 4 / 6).
- **NPU (QNN) / GPU (Vulkan)**:
  - For **ASR (`sherpa-onnx`)**: CPU INT8 is the most reliable baseline across all Android devices; test `nnapi`/`qnn` execution providers in Phase 0 only as an opt-in accelerator (NNAPI often degrades or crashes on dynamic decoder shapes).
  - For **Phase 2 LLM (`LiteRT-LM`)**: GPU (Vulkan/OpenCL) and Snapdragon NPU (QNN) are first-class and make Gemma 4 E2B genuinely fast (~15–30 tok/s) with low heat.
