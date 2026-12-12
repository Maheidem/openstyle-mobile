# MVP Specification — Openstyle Mobile (Android)

**Status:** MVP v0.1 Implemented & Verified on `SM-S938B` (2026-12-12)  
**Platform:** Android (minSdk 29 / Android 10+, targetSdk 35/36, arm64-v8a only)  
**Philosophy:** Minimal UI, zero cloud dependencies, **maximum local transcription quality**.

---

## 1. Scope

### In Scope (MVP — v0.1)
1. **Live Recording & Transcription (*As It Happens*)**
   - One-tap Record / Pause / Stop.
   - Live waveform / audio level indicator + elapsed timer.
   - **Silero VAD** segments speech in real time and feeds utterances to the active heavyweight ASR model; transcribed paragraphs appear live on screen as you finish speaking each phrase.
   - Survives screen-off and app switching via an Android `ForegroundService` with a persistent notification (showing recording duration + Stop button).
   - Saves the raw audio file (16 kHz mono WAV/M4A) alongside the transcript so the user can replay or re-transcribe with another model later.
2. **Import & Share Audio Transcription**
   - **In-app Import**: system file picker (`ACTION_OPEN_DOCUMENT`) supporting `.m4a`, `.mp3`, `.wav`, `.ogg`, `.opus`, `.aac`, `.flac`.
   - **Android Share Sheet (`ACTION_SEND`)**: share any voice note directly from WhatsApp, Telegram, Files, or Voice Recorder into Openstyle Mobile to immediately queue and transcribe it.
   - Streaming decode via Android native `MediaExtractor` + `MediaCodec` → 16 kHz mono PCM16, segmented by Silero VAD into bounded chunks with progress bar (`chunk X / Y`, elapsed time, Cancel button).
3. **Quality-First Model Manager**
   - On-demand downloads from Hugging Face / GitHub Releases with resumable HTTP download, SHA-256 verification, progress bar, disk usage display, and Delete button.
   - Model cards clearly show **Quality tier**, **Disk size**, **Recommended RAM (8 GB vs 12 GB+)**, and **Portuguese (PT-BR) rating**.
   - Initial catalog (exact defaults finalized after Phase 0 device benchmark):
     - **Cohere Transcribe 2 Nano (INT8)** — High accuracy, 8 GB+ phones
     - **Qwen3-ASR 0.6B (INT8)** — High accuracy, 52 languages, 8 GB+ phones
     - **Qwen3-ASR 1.7B (INT8)** — Heavyweight accuracy, 12 GB+ phones
     - **Whisper Large v3 Turbo (INT8)** — Battle-tested PT-BR, 8 GB+ phones
     - **Parakeet TDT 0.6B v3 (INT8)** — Fast / low-battery option, 8 GB+ phones
     - *(Stretch in Phase 0: Cohere Transcribe 2 Full INT8/4-bit for 12 GB+ phones if ONNX export fits within LMK limits)*
4. **Library & Transcript Detail**
   - Simple reverse-chronological list of transcriptions (title, date, duration, model badge, snippet, search).
   - Transcript detail screen:
     - Full selectable text + **Copy all** + **Share text** + **Export `.txt` / `.md`**.
     - Audio playback bar (play/pause/seek) synced with saved audio.
     - **Re-transcribe** with a different installed model or language setting (keeps original audio).
     - Delete (removes DB row + audio file).
5. **Minimal Settings**
   - Active ASR model picker (opens Model Manager).
   - Language preference: `Auto`, `Portuguese (PT-BR)`, `English`, `Spanish` (explicit language improves WER on Whisper/Cohere/Qwen3).
   - Inference threads: `Auto (4)` / `2` / `4` / `6`.
   - Keep audio files after transcription: `On` (default) / `Off` (saves storage).

### Out of Scope for MVP (Explicitly Deferred)
- System-audio / phone-call recording (Android blocks call/internal audio capture for most apps without root/accessibility hacks).
- Speaker diarization (single-stream transcription first; `sherpa-onnx` has offline diarization if wanted later).
- Floating keyboard / global dictation overlay.
- Cloud API keys, accounts, sync, or telemetry.
- **Local LLM post-processing (Phase 2)** — architected cleanly as an optional post-pass (LiteRT-LM + Gemma 4 E2B / Qwen 3) after ASR MVP is rock-solid.

---

## 2. Architecture

```
┌──────────────────────────────────────────────────────────┐
│                Jetpack Compose UI (Material 3)           │
│  [Home/Library]  [Record Live]  [Detail]  [Models/Opts]  │
└──────────────┬───────────────────────────┬───────────────┘
               │ StateFlow / Events        │ Intents (ACTION_SEND)
┌──────────────▼───────────────────────────▼───────────────┐
│              ForegroundService (TranscriptionService)     │
│  • Live mode: AudioRecord (16kHz PCM) → RingBuffer + WAV │
│  • Import mode: MediaExtractor/MediaCodec → 16kHz PCM    │
│  • Notification: progress / live duration / Stop-Cancel  │
└──────────────────────────┬───────────────────────────────┘
                           │ FloatArray chunks (16 kHz)
┌──────────────────────────▼───────────────────────────────┐
│                ASR Engine Layer (core-asr)               │
│  1. Silero VAD (sherpa-onnx) → speech segments (≤25s)    │
│  2. ModelManager (singleton, explicit load/release)      │
│  3. OfflineRecognizer (sherpa-onnx JNI / ONNX Runtime)   │
│     • Cohere Transcribe / Qwen3-ASR / Whisper / Parakeet │
└──────────────────────────┬───────────────────────────────┘
                           │ Segments + full text
┌──────────────────────────▼───────────────────────────────┐
│             Room DB (SQLite) + App Private Files         │
│  • recordings table (metadata, status, text, model_id)   │
│  • segments table (start_ms, end_ms, text)               │
│  • files/audio/<id>.wav  |  files/models/<model_id>/     │
└──────────────────────────────────────────────────────────┘
```

### Data Model (Room)

**`transcriptions` table:**
- `id: String` (UUID)
- `title: String` (default: date/time or imported filename)
- `source: String` (`"live"` | `"import"` | `"share"`)
- `status: String` (`"recording"` | `"transcribing"` | `"done"` | `"failed"` | `"cancelled"`)
- `audioPath: String?` (nullable if user deletes audio)
- `durationMs: Long`
- `modelId: String`
- `language: String` (`"auto"` | `"pt"` | `"en"` | `"es"`)
- `fullText: String`
- `errorMessage: String?`
- `createdAt: Long`
- `updatedAt: Long`

**`transcript_segments` table:**
- `id: Long` (auto-increment)
- `transcriptionId: String` (FK cascade delete)
- `index: Int`
- `startMs: Long`
- `endMs: Long`
- `text: String`

---

## 3. Critical Technical Details

### 3.1 Live Recording Pipeline (*As It Happens*)
- `AudioRecord` configured at `16000 Hz`, `CHANNEL_IN_MONO`, `ENCODING_PCM_16BIT`.
- Every audio frame is simultaneously:
  1. Appended to `files/audio/<id>.wav` (streamed to disk; WAV header updated on Stop/Crash-recovery).
  2. Converted to `FloatArray` (`[-1.0, 1.0]`) and pushed into `SileroVad` (`sherpa-onnx`).
- **VAD parameters** (tunable):
  - `minSilenceDuration = 0.6f` (600 ms pause triggers utterance flush)
  - `minSpeechDuration = 0.25f`
  - `maxSpeechDuration = 20.0f` (hard cap so long monologues still emit text live every ~20 s)
- Flushed speech segments go into a **bounded `Channel<SpeechSegment>`** consumed sequentially by a single-threaded ASR coroutine (`Dispatchers.Default.limitedParallelism(1)`).
- As each segment finishes, it is persisted to `transcript_segments`, appended to `fullText`, and emitted to the Compose UI via `StateFlow`.
- On **Stop**: flush any remaining buffered speech in VAD, wait for queued segments to finish (UI shows "Finalizando..."), finalize WAV header, mark status `"done"`.

### 3.2 Import / Share Pipeline
- Accepts `Uri` via `ACTION_OPEN_DOCUMENT` or `ACTION_SEND` (`audio/*`).
- Copies/decodes via `MediaExtractor` + `MediaCodec` directly into a 16 kHz mono PCM stream (never loads the entire compressed/decoded file into heap).
- Runs **Silero VAD** over the PCM stream to build speech chunks (up to 25 s each, respecting silence boundaries).
- Transcribes chunks sequentially inside `TranscriptionService` (`ForegroundService`), persisting each segment as it completes (so a crash or cancel keeps partial progress).
- Updates notification + UI progress (`"Transcrevendo 4 / 12..."`).

### 3.3 Memory & Thermal Safety
- Only **one** `OfflineRecognizer` instance may exist at a time (enforced by `AsrEngineManager` mutex).
- Switching models explicitly calls `currentRecognizer.release()` + `System.gc()` hint before allocating the next model.
- When idle for 5 minutes with no active recording/job (or on `onTrimMemory(TRIM_MEMORY_RUNNING_LOW)`), release the loaded recognizer from RAM so the OS doesn't kill the app in the background; reload on next job (takes ~1–3 s).
- App manifest declares `android:largeHeap="true"` and builds **arm64-v8a only** (`abiFilters += "arm64-v8a"`) to keep APK small and avoid obsolete 32-bit memory ceilings.

---

## 4. Phase 2 Preview — Optional Local LLM Post-Processing

Once the ASR MVP is solid, add a single **"Melhorar / Resumir"** action on the Transcript Detail screen:
- Engine: **LiteRT-LM** (`com.google.ai.edge.litert:litert-genai`) with `Backend.NPU` / `Backend.GPU` fallback to `Backend.CPU`.
- Model: **Gemma 4 E2B** (`.litertlm`, ~1.5–2 GB, downloaded on demand).
- Strict sequential lifecycle:
  1. `asrEngineManager.unload()` (frees 1.5–3.5 GB native RAM).
  2. Load LiteRT-LM session.
  3. Run prompt (Cleanup punctuation/paragraphs **or** Bullet Summary) preserving the original raw ASR text in a separate column (`enhancedText` / `summaryText` — never overwrite `fullText`).
  4. Close LiteRT-LM session to release GPU/NPU buffers.
