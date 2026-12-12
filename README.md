# Openstyle Mobile

A quality-first, 100% local Android audio transcriber.

- **Record live** and see text appear as you speak.
- **Import or Share** any audio file (including WhatsApp voice notes) and transcribe locally.
- **No cloud, no account, no telemetry** — runs heavyweight open-weight ASR models directly on-device via `sherpa-onnx` (Cohere Transcribe 2 / Nano, Qwen3-ASR 0.6B/1.7B, Whisper Large v3 Turbo, Parakeet TDT v3).

## Documentation

- [`AGENTS.md`](AGENTS.md) — Working rules, architecture summary, and local Android SDK setup.
- [`specs/research-android-asr.md`](specs/research-android-asr.md) — Technical research on heavy on-device ASR & LLM runtimes for Android.
- [`specs/mvp-spec.md`](specs/mvp-spec.md) — MVP product and technical specification.
- [`specs/implementation-plan.md`](specs/implementation-plan.md) — Phased implementation plan and device benchmark protocol.
