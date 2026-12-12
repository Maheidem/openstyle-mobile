# Openstyle Mobile (Android)

A quality-first, **100% local Android audio transcriber** built with Kotlin, Jetpack Compose, and `transcribe.cpp` (GGML/GGUF).

- **Record live (*as it happens*)**: tap Record and watch punctuated text appear incrementally after each pause (survives screen-off via `ForegroundService` + `PARTIAL_WAKE_LOCK`).
- **Import or Share any audio**: share WhatsApp/Telegram `.opus`/`.ogg` voice notes directly via Android Share Sheet (`ACTION_SEND`) or pick `.m4a`, `.mp3`, `.wav`, `.flac`, `.aac` files — decoded natively with `MediaExtractor` + `MediaCodec` (zero FFmpeg bloat).
- **10 ms Word-Synced Playback**: tap any word in the transcript to seek the audio player to its exact millisecond timestamp, powered by **Cohere Transcribe 2.0**'s native CTC + boundary heads.
- **No cloud, no account, no telemetry**: runs **Cohere Transcribe 2.0** (`Full 2.1B Q8_0`, `Q4_K_M`, `Nano Q8_0`) + **Silero VAD v6.2** completely on-device, styled with Openstyle's editorial Warm Paper / Warm Ink design system.

## Quick Build (macOS / Linux)

```bash
./scripts/fetch-transcribe-cpp.sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew testDebugUnitTest assembleRelease
```

## Documentation

- [`AGENTS.md`](AGENTS.md) — Working rules, verified architecture, and local Android SDK setup.
- [`specs/research-android-asr.md`](specs/research-android-asr.md) — Technical research & real `SM-S938B` benchmarks (`transcribe.cpp` vs `sherpa-onnx`, RAM/LMK budgets, LiteRT-LM for Phase 5).
- [`specs/mvp-spec.md`](specs/mvp-spec.md) — MVP product and technical specification.
- [`specs/implementation-plan.md`](specs/implementation-plan.md) — Phased build plan (Phase 0–4 complete; Phase 5 post-MVP local LLM).
