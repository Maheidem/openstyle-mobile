# AGENTS.md — Openstyle Mobile (Android)

## Working rules (read first)

You work for the owner in this repository.
- The owner decides the scope. Do only what he asked in his last message.
- For a feature or a bug: first investigate, read-only. Then reply with what you found, your proposal, and your questions. Then stop and wait for his answer.
- Do not edit any file before he says yes to a proposal.
- Before any step that reaches outside this folder (push, pull request, merge, release) or deletes files, stop and ask him.
- When you are not sure what he wants, ask instead of guessing.
- **Public repository hygiene**: `Maheidem/openstyle-mobile` is a **public** MIT repository on GitHub. Never commit personal/corporate PII (CNPJ, D-U-N-S, personal or tester emails, phone numbers, home/fiscal addresses, local LAN IPs) or secrets/keystores (`keystore.properties`, `*.jks`) into this repo or `AGENTS.md` — keep those strictly in Nextcloud / 1Password.
- **Design System enforcement (mandatory on every UI step)**: Before proposing, speccing (including Pulse Specs), or editing any UI under `app/src/main/java/com/openstyle/mobile/ui/`, read [`DESIGN.md`](DESIGN.md) and follow [`.agents/skills/openstyle-design-system/SKILL.md`](.agents/skills/openstyle-design-system/SKILL.md). Source of truth is `Maheidem/openstyle-design-system` (`../openstyle-design-system`, live UI Kit at `https://maheidem.github.io/openstyle-design-system/`). If a token/component/state is missing, define it in `openstyle-design-system` first, run `node scripts/validate.mjs && node scripts/build.mjs`, sync via `./scripts/sync-design-system.sh`, and verify `./scripts/check-design-system.sh` + `./gradlew testDebugUnitTest` (enforced on commit via `.githooks/pre-commit`).

## Product north star

**Openstyle Mobile** is a stripped-down, **quality-first, 100% local Android audio transcriber** inspired by [Openstyle desktop](../openstyle), without desktop complexity (no Electron, no Hono server, no floating dictation pill, no multi-channel system-audio meeting recorder).

Core scope:
1. **Record & transcribe live (*as it happens*)**: tap Record, see text appear incrementally while speaking (works with screen off via `ForegroundService`).
2. **Import & transcribe audio**: pick an audio file or **Share** directly from WhatsApp, Telegram, Voice Recorder, etc.
3. **Quality above everything**: push modern Android hardware (8–12 GB RAM, ARMv8 + NPU/GPU) to run heavyweight, state-of-the-art local ASR models (**Cohere Transcribe 2 / Nano**, **Qwen3-ASR 1.7B / 0.6B INT8**, **Whisper Large v3 Turbo**, plus **Parakeet TDT 0.6B v3** as a fast baseline), with a **Portuguese (PT-BR) + English** quality bar.
4. **Optional Phase 2 local LLM layer**: sequential post-processing (punctuation/cleanup/summary) via **LiteRT-LM** (Gemma 4 E2B / Qwen 3), unloading ASR before loading LLM so Android's LMK never kills the app.

## Architecture & key decisions

- **Stack**: Native Android — **Kotlin + Jetpack Compose + Material 3**, single-module (`app`) Gradle Kotlin DSL project (`compileSdk = 36`, `minSdk = 29`, `targetSdk = 36`, `arm64-v8a` only; currently `versionCode = 11`, `versionName = "1.5.0"`, with R8 + resource shrinking enabled in `release` and parallel Debug `applicationIdSuffix = ".debug"` / `Openstyle Dev`).
- **Primary ASR Runtime (`transcribe.cpp` / GGML + GGUF)**: Built natively via CMake/NDK (`third_party/transcribe.cpp`, pinned at commit `fcdf11c` via `scripts/fetch-transcribe-cpp.sh`, wrapped by `app/src/main/cpp/openstyle_asr_jni.cpp`). Chosen over `sherpa-onnx` after Phase 0 verification because `transcribe.cpp` runs **Cohere Transcribe 2.0 (Full 2.1B)** and **Nano (450M)** from single-file `mmap`-backed GGUFs (`Q8_0`, `Q5_K_M`, `Q4_K_M`) with:
  - **Native 10 ms word timestamps** (CTC + boundary heads in F32, no separate forced aligner needed),
  - **`language=auto`** + explicit language hints (`pt`, `en`, + 12 others),
  - **`clean` / `verbatim` transcript style** toggle (note: in `clean` mode, Nano 450M may collapse repeated clauses in PT-BR, whereas Full 2.1B preserves them faithfully),
  - **Silero VAD v6.2** (`silero-vad-v6.2-F32.gguf`) in the same C API, plus Whisper / Parakeet / Qwen3-ASR support if needed later.
  - **Native build flags (critical)**: Always build with `-O3`, `-DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16`, and `-DGGML_LLAMAFILE=ON` (omitting `+i8mm` keeps tinyBLAS active; `Q8_0` leverages INT8 `dotprod`/`asimddp` kernels and runs faster than `Q4_K_M` / `Q5_K_M` on ARM CPU — verified on both Snapdragon 8 Elite and Exynos 1380).
  - **16 KB page-size & Play Store native packaging (mandatory for Android 15+/API 35+)**: Keep `"-Wl,-z,max-page-size=16384"` on `openstyle_asr` in `app/src/main/cpp/CMakeLists.txt`, `packaging { jniLibs { useLegacyPackaging = false } }`, and `ndk { debugSymbolLevel = "SYMBOL_TABLE" }` in `app/build.gradle.kts`.
- **Model catalog & hardware sizing (verified on 12 GB flagship + 8 GB mid-range)**:
  - Friendly model families default to **`Q8_0`** in the UI; alternative quantizations (`Q4_K_M` / `Q5_K_M`) live behind the model's **Advanced** menu.
  - Auto-recommended default by RAM: **`Cohere 2.0 Nano Q8_0`** (`503 MiB`) on `< 9.5 GB` devices (verified on `SM-X610` Galaxy Tab S9 FE+, Exynos 1380 / 8 GB: `0.11×–0.15×` RTF, `675–892 MiB` PSS), and **`Cohere 2.0 Full Q8_0`** (`2.19 GiB`) on `>= 9.5 GB` devices (verified on `SM-S938B` 12 GB and even sustained on `SM-X610` at `0.456×` RTF / `2.63 GiB` PSS without LMK; `Q4_K_M` at `1.72 GiB` PSS remains the low-memory fallback in Advanced).
- **Audio Chunking Pipeline (ported from Openstyle desktop)**: `WavReader` (streaming `RandomAccessFile` 16 kHz PCM16 slice + RMS scan) → `AudioSegmenter` (adaptive online noise-floor energy gate with hysteresis, 30 s recursive force-split at lowest energy, greedy merge toward ~22.5 s) → `ChunkedTranscriber` (dual pre-ASR gate: Silero VAD v6.2 skip-or-send gate + `voicedMs >= 60 ms` evidence check, always sending full `[startMs, endMs)` slice when speech exists, offsetting 10 ms word timestamps globally, and collapsing >8× decoder loops).
- **Audio decoding (Phase 2)**: Android native **`MediaExtractor` + `MediaCodec`** → 16 kHz mono PCM16 (handles `.m4a`, `.mp3`, `.ogg`/`.opus` from WhatsApp, `.wav` with zero FFmpeg bloat).
- **Background execution & FGS lifecycle**:
  - `ForegroundService` (`dataSync` / `microphone` types) + `PARTIAL_WAKE_LOCK` — mandatory so Android/Samsung OneUI does not freeze or throttle inference when the screen turns off.
  - **Stop-from-notification cleanup (`74d9e7c`)**: When stopping live recording via the system notification Stop action, reliably detach/remove the foreground notification (`stopForeground(STOP_FOREGROUND_REMOVE)` / `cancel`) across async finalization so it never gets stuck on *"Finalizando..."*.
  - **Android 14–16 (SDK 36) FGS restriction**: Calling `startForegroundService()` from `onNewIntent` while the `Activity` is backgrounded with the screen off throws `ForegroundServiceStartNotAllowedException`; FGS launches must originate from a foreground UI interaction (tap Record / Share Sheet).
- **Persistence**: **Room (SQLite)** for transcriptions, audio file metadata, and model registry. Models are **downloaded on demand** to app-private external storage (`getExternalFilesDir("models")`), never bundled inside the APK.
- **Memory discipline (critical on Android)**:
  - Keep `android:largeHeap="true"` and strictly manage native handles inside `TranscribeEngine` (`Mutex`, `unloadAsr()` on model switch / idle / before Phase 2 LLM pass).
  - Never hold both a heavyweight ASR model and a local LLM in RAM simultaneously.
- **Signing, Releases & Distribution**:
  - **Canonical release flow**: **`APK local (adb / GitHub)` → `Teste fechado - Alpha` → `Produção`** (`Teste interno` stays paused). The owner pre-tests locally via signed APK (`adb install -r` or Obtainium / GitHub Releases) for fast iteration, then ships to **`Teste fechado - Alpha`** for external testers, and promotes to **`Produção`** once validated.
  - **Upload signing**: `keystore.properties` (gitignored) configures the release keystore at `~/.android/keystores/openstyle-upload.jks` (backed up in 1Password). Release builds fall back to debug signing only if `keystore.properties` is absent.
  - **GitHub Releases**: Public repo `Maheidem/openstyle-mobile` distributes Obtainium-compatible signed APKs (`openstyle-mobile-vX.Y.Z-arm64-v8a.apk` + `SHA256SUMS.txt`).
  - **Privacy Policy & Landing Page**: `docs/privacy-policy/index.html` is mirrored to `Maheidem/openstyle-privacy` (`https://maheidem.github.io/openstyle-privacy/`), which also hosts the Play Store FGS review demo videos (`fgs-mic.mp4`, `fgs-sync.mp4`).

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
4. **Central Audio/ASR Knowledge Base (Nextcloud MCP)** — `/Documents/Tecnologia/Engenharia de Audio e Transcricao/INDICE.md` (canonical cross-platform reference shared with Openstyle Desktop covering audio capture, VAD/segmentation, ASR models/quantization, diarization, forced alignment, decoder guards, LLM post-processing, and real hardware benchmarks; read it first via the `nextcloud` MCP before changing audio/ASR behavior, and update it in place whenever new benchmarks or lessons are learned).

## Current status & next step

- **Status**: **v1.5.0 (`versionCode = 11`, API 36, 16 KB, R8) submitted directly to Google Play Production (worldwide, 178 countries, `Alterações em análise`, 0 errors / 0 warnings) and published on GitHub Releases (2026-12-21)**:
  - **History**: Phases 0–4 verified on `SM-S938B` and mid-range `SM-X610`; v0.4.0 guided onboarding + friendly model families, live recording v2 + sticky auto-follow player, in-transcript search + SRT export, Mac-style reskin v3.3, FGS stop-notification fix (`74d9e7c`), v1.0.0 release prep (`ef6fc92`), v1.0.1 Library multi-select (`028dcd7` / `81d88fd`), v1.1.0 UX parity P0 bundle (`36abb99`), v1.2.0 Openstyle Design System v1.0 + Editorial Waveform Timeline (`dfe89ea`..`9009549`), v1.3.0 Openstyle Voice Keyboard (IME) + Background Model Downloads (`74f548a`..`2672ce6`), v1.4.0 On-Demand Local Diarization + Bluetooth/Mic Routing + R8 Optimization (`3c14758` / `93340bb`, live on Production), and **v1.5.0 Local Folders & Collections (Option B)** (HEAD).
  - **v1.5.0 highlights (submitted directly to Production)**:
    - **100% Local Folders / Collections (`Room MIGRATION_5_6`)**: `FolderEntity` (`id`, `name`, `colorKey`, `parentId` ready for future Desktop sync, `/` stripped via `sanitizeFolderName`) + `folderId` column & index on `TranscriptionEntity`, atomic `@Transaction deleteFolderAndUnassign` (deleting a folder always preserves recordings), and non-destructive `LibraryFilter` supporting folder filtering, `"Sem pasta"` (`UNASSIGNED_FOLDER_FILTER`), combined `Ao vivo / Importados / Favoritos` filters, and folder-name search.
    - **Editorial Option B UX (`FolderComponents.kt`)**: single compact `FolderFilterPill` (`Pastas (N) ▾` / `● Trabalho (4) ▾`) beside the `Biblioteca` header (zero extra horizontal chip row), shared `FolderPickerSheet` (`FILTER` & `ASSIGN` modes, inline creation with 6 WCAG AA tokens `mutedForeground`/`ring`/`speaker1..4` strictly respecting the Coral Fence, rename/recolor, safe delete confirmation), `FlowRow` card metadata attribution (`● TRABALHO`, zero truncation), multi-select bulk move action, and clickable `FolderInlineChip` + `Mover para pasta` menu item in `TranscriptDetailScreen`.
    - **Dev workflow (`scripts/install-dev.sh`)**: installs `Openstyle Dev` (`com.openstyle.mobile.debug`), copies already-downloaded Production `.gguf` models on-device via ADB (zero network re-download), and supports `--seed` / `--clear-seed` for instant UI testing.
  - **v1.4.0 highlights (LIVE on Production)**:
    - **On-Demand Local Speaker Diarization (`Nemotron-3-Diarization-Q8_0.gguf`, 103.6 MB)**: native `transcribe.cpp` `diarize.h` C API exposed via JNI (`nativeLoadDiarizer`/`nativeRunDiarizer`/`nativeFreeDiarizer`) with strict sequential RAM discipline (`unloadAsr()` before diarizer, `unloadDiarizer()` immediately after); post-ASR 10 ms word-timestamp segment partitioning (`SpeakerDiarizationAssigner`, preserving 100% punctuation/casing per KB `L021`/`L022`); Room `MIGRATION_4_5` (`speakerId`, `speakerNamesJson`), `SpeakerNameCodec`, `ACTION_DIARIZE` FGS job, `SpeakerBadge` (`speaker1..speaker4` WCAG AA tokens) with 1-tap speaker rename, and speaker-aware `.txt`/`.md`/`.srt` exports. Verified on `SM_G985F` (Exynos 990) at `657.6 ms` (`0.055×` RTF / `18×` real time) on 2-speaker audio.
    - **Bluetooth & Microphone Routing (`AudioInputRouter`)**: hot-plug device discovery (`AudioDeviceCallback`) across Built-in Mic, Wired/USB-C, and Bluetooth SCO/BLE (`setCommunicationDevice` API 31+ / SCO fallback API 29–30) with optional `BLUETOOTH_CONNECT` permission (never blocks recording if denied), `AudioInputPill` + `AudioInputSelectorSheet` in `LiveRecordingScreen` & `ModelsSettingsScreen`, honored across both `LiveRecorder` and `VoiceImeController`.
    - **R8 Minification & Resource Shrinking**: `isMinifyEnabled = true` + `isShrinkResources = true` + tailored `proguard-rules.pro` shrunk Release APK `49.9 MB → 7.9 MB` (-84%) and AAB `16.3 MB → 8.5 MB` (-48%) while embedding `proguard.map` (0 Play Console errors & 0 warnings).
  - **v1.3.0 highlights (LIVE on Production)**:
    - **Offline Voice Keyboard (`OpenstyleVoiceImeService`)**: system-wide `InputMethodService` (`BIND_INPUT_METHOD`, zero new dangerous permissions) hosting Compose `VoiceKeyboardPanel` (Design System v1.0 Light/Dark, exact bottom safe-area overlap for gesture/Samsung nav bars + adaptive `isAppearanceLightNavigationBars`), live `setComposingText` + punctuated `commitText`, smart spacing, undo stack, hold-word backspace, adaptive Send/Search/Return key, quick language switch, and configurable model selector (**Mesmo do app / Cohere 2.0 Full / Nano**) in `ModelsSettingsScreen`.
    - **Background-proof model downloads**: model downloads run inside `TranscriptionService` (`dataSync` FGS + `PARTIAL_WAKE_LOCK` + progress notification with Cancel action) with automatic exponential-backoff `HTTP Range` retry in `ModelDownloader` across transient socket/network drops.
    - **Parallel Dev installs**: Debug builds use `applicationIdSuffix = ".debug"` (`Openstyle Dev` / `Openstyle Voz (Dev)`) so local dogfooding never collides with Google Play installs.
  - **v1.2.0 highlights**:
    - **Shared Design System enforcement (`Maheidem/openstyle-design-system`)**: W3C DTCG tokens synced via `./scripts/sync-design-system.sh`, verified by `./scripts/check-design-system.sh` + `DesignSystemConformanceTest` + `.githooks/pre-commit`, with `design-system.baseline.json` locked at **`0`** across all 5 ratchet rules.
    - **Unified visual ethos**: standardized `OpenstyleTopNavBar` (`56.dp` + `1.dp` hairline + generous circular back target), strict Coral Fence (`brandCoral`, `CoralSignalDot`, `CoralStopSquare`, `LiveEqualizer`; removed full-red `EditorialButtonStyle.LIVE`), redesigned unboxed `LiveRecordingScreen` with continuous Blue→Coral waveform and soft draft wash, calm white `LiveRecordingBanner` on `LibraryScreen`, non-destructive `#tags` UI hiding, and `Single Focus Rule` + Dark Mode wash fix in `TranscriptDetailScreen`.
    - **Editorial waveform timeline**: flush-left vertical waveform rail with fisheye magnification lens, accelerated scrubbing, ±6 s player microscope, organic cross-segment transitions, and iOS-style text magnifier ruler.
  - **UX parity P0 bundle (shipped in v1.1.0)**:
    - **Trash & restore** (Room `MIGRATION_1_2` `deletedAt`): soft-delete across single & bulk delete, **Lixeira** bottom sheet with 30-day retention, per-item restore & explicit permanent-delete confirmations, and automatic 30-day startup purge (`OpenstyleApp`).
    - **Inline segment editing** (Room `MIGRATION_2_3` `isEdited`): in-place segment editing in `TranscriptDetailScreen` with `"Editado"` provenance badge, preserving `wordsJson` and recomputing parent `fullText`.
    - **Star, tags & library filter** (Room `MIGRATION_3_4` `isStarred`, `tagsJson`): dependency-free `TagCodec`, non-destructive `LibraryFilter`, **Favoritos** filter chip in `LibraryScreen`, star toggle in `TranscriptDetailScreen` (`#tags` UI hidden non-destructively in v1.2.0 pending Folders/Collections).
    - **Record widget + Quick Settings tile**: `RecordWidgetProvider` (2×1 Editorial widget) and `RecordQuickTileService` sharing `RecordLaunchContract` to open `MainActivity` → `LiveRecordingScreen` + FGS notification with zero new `<uses-permission>` entries.
    - **Accessibility & dynamic-type pass**: PT-BR `AccessibilityLabels` for TalkBack semantics/roles/48dp touch targets, de-crowded `TranscriptDetailScreen` top bar (`Mais ações` overflow menu), `heightIn(min)` + proportional `sp` lineHeights verified up to `font_scale = 2.0`.
  - **Distribution (2026-12-21)**:
    - **Google Play Store (`com.openstyle.mobile`)**: Developer account verified as **Organization**. **`10 (1.4.0)`** is **LIVE** on Production; **`11 (1.5.0)`** (0 errors, 0 warnings, R8 `proguard.map` + native debug symbols, 16 KB aligned, 8.6 MB AAB / 7.95 MB APK) is submitted directly to **Production** (worldwide, 178 countries, `Alterações em análise`). `Teste interno` remains paused.
    - **GitHub**: Public MIT repo `github.com/Maheidem/openstyle-mobile` with signed Obtainium-compatible APK releases (`v1.0.0`, `v1.0.1`, `v1.1.0`, `v1.2.0`, `v1.3.0`, `v1.4.0`, and `v1.5.0`).
  - **Tests**: 99/99 JVM unit tests passing (including `FolderFilterAndRepositoryTest`, `SpeakerDiarizationAssignerTest`, `AudioInputRouterTest`, `VoiceImeTextInserterTest`, `ModelDownloaderTest`, `DesignSystemConformanceTest`, `AccessibilitySemanticsTest`, `OpenstyleMacV33VisualScreenshotTest`, and `WaveformZoomTest`) + live verification on `SM-S938B`.
- **Next step**: **Local Library Backup (Export/Import)**, **Desktop LAN Sync**, and **Phase 5** (sequential local LLM cleanup/summary via LiteRT-LM / Gemma 4 E2B).
