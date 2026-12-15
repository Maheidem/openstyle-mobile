---
name: openstyle-mobile-release
description: >-
  End-to-end release workflow for Openstyle Mobile (Android). Use this skill
  whenever the user asks to cut, build, verify, or publish a new version of
  Openstyle Mobile to Google Play Store (Production or Closed Testing Alpha)
  and/or GitHub Releases (Obtainium-compatible APK).
---

# Openstyle Mobile — Release Workflow

Runbook for cutting and publishing a new signed release of **Openstyle Mobile** (`com.openstyle.mobile`) across **local APK pre-test**, **Google Play Store** (via `browser` MCP), and **GitHub Releases** (Obtainium-compatible `arm64-v8a` APK + `SHA256SUMS.txt`).

## Canonical Release Pipeline

1. **Owner pre-test (`APK local`)**: install the signed `app-release.apk` directly on the owner's device (`adb install -r` or Obtainium / GitHub Releases) for fast iteration before any Play Console submission.
2. **Closed beta (`Teste fechado - Alpha`)**: default Play Console entry track for external testers. (`Teste interno` remains paused — do not activate it unless explicitly requested.)
3. **General availability (`Produção`)**: promote from `Teste fechado - Alpha` (or publish directly when the owner approves).

> **Local config:** Before running build or browser steps, read [local-env.md](./references/local-env.md) (gitignored; copy from [local-env.example.md](./references/local-env.example.md) if absent on a new machine). Never copy LAN IPs, numeric Play Console account/app IDs, emails, or keystore secrets into tracked repo files.

## Step 1 — Pre-flight Inspection & Owner Confirmation

1. Inspect repository and current version (read-only):
   - `git status --short`
   - `git fetch origin --tags`
   - `git log --oneline --graph --decorate --all -n 10` (catch divergence with `origin/main`, e.g. docs/README updates)
   - Read `versionCode` and `versionName` in `app/build.gradle.kts`
   - Check `test -f keystore.properties` — **abort if missing** (never ship a debug-signed release).
   - Check `gh release list --limit 5` to see the latest published GitHub tag.
2. Confirm release scope with the owner using `ask_question` before modifying files or publishing:
   - Target `versionCode` (strictly `current + 1`) and `versionName` (`X.Y.Z`),
   - Whether to install `app-release.apk` on the owner's device for local pre-test first,
   - Target Google Play track (`Teste fechado - Alpha` default per canonical pipeline, `Produção`, or skip Play Console during local pre-test),
   - Whether to also publish the signed APK on GitHub Releases (`--latest`),
   - Release notes summary (`pt-BR` <= 500 chars for Play Store + Markdown notes for GitHub).

## Step 2 — Version Bump & Pre-Release Tests

1. Edit `app/build.gradle.kts` to set the new `versionCode` and `versionName` (skip if `HEAD` is already bumped and clean for this exact release).
2. Verify native packaging guards are still intact in `app/build.gradle.kts` and `app/src/main/cpp/CMakeLists.txt`:
   - `compileSdk = 36`, `targetSdk = 36`
   - `"-Wl,-z,max-page-size=16384"` on `openstyle_asr`
   - `jniLibs { useLegacyPackaging = false }`
   - `ndk { debugSymbolLevel = "SYMBOL_TABLE" }`
   - `"-DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16"` and `"-DGGML_LLAMAFILE=ON"` (no `+i8mm`)
3. Run JVM unit tests using JDK 17 from `local-env.md`:
   ```bash
   export JAVA_HOME="<jdk17_home>"
   ./gradlew testDebugUnitTest
   ```
   Do not continue if any test fails.

## Step 3 — Build Signed Release AAB & APK

Build both Play Store bundle and direct GitHub APK in one pass:

```bash
export JAVA_HOME="<jdk17_home>"
./gradlew bundleRelease assembleRelease
```

Expected outputs:
- `app/build/outputs/bundle/release/app-release.aab`
- `app/build/outputs/apk/release/app-release.apk`
- `app/build/outputs/apk/release/output-metadata.json`

## Step 4 — Verify Artifacts (Mandatory Gate)

Run [verify-release-artifacts.sh](./scripts/verify-release-artifacts.sh) before uploading anything:

```bash
./.agents/skills/openstyle-mobile-release/scripts/verify-release-artifacts.sh \
  --version-code <N> \
  --version-name <X.Y.Z>
```

This script verifies:
1. `output-metadata.json` matches `<N>` and `<X.Y.Z>`.
2. `app-release.aab` passes `jarsigner -verify` with the official upload certificate (`CN=Openstyle Mobile`) and embeds native debug symbols (`BUNDLE-METADATA/com.android.tools.build.debugsymbols/arm64-v8a/libopenstyle_asr.so.sym`).
3. `libopenstyle_asr.so` inside the AAB has all ELF `LOAD` segments aligned to `0x4000` (16 KB page size).
4. `app-release.apk` passes `apksigner verify --print-certs` and matches the expected certificate SHA-256 (ensuring seamless in-place upgrades on user devices).
5. Prints the APK SHA-256 digest for `SHA256SUMS.txt`.

## Step 4b — Owner Local Pre-Test (Optional / First Stage)

If the owner wants to test the signed APK locally before Play Console submission:

```bash
adb -s <owner_device_serial> install -r app/build/outputs/apk/release/app-release.apk
```

- If `INSTALL_FAILED_UPDATE_INCOMPATIBLE` occurs (e.g. a debug build is currently installed on the device), **do not uninstall** without explicit owner approval because uninstalling wipes app-private DB and downloaded models. Offer to either back up `models/` first or install the debug build instead.

## Step 5 — Upload & Submit on Google Play Console (`browser` MCP)

Follow the exact browser automation runbook in [play-console-browser.md](./references/play-console-browser.md):

1. Stage `app-release.aab` to the `browser` MCP file server (`curl -fsS -T ...`) and capture `file_id`.
2. Open the target Play Console track URL from `local-env.md` (`PLAY_TRACK_ALPHA_URL` by default for new releases, or `PLAY_TRACK_PRODUCTION_URL` when promoting/shipping directly; keep `Teste interno` paused).
3. Click **Criar nova versão** → attach AAB via `put_file(target='input[type="file"][accept=".aab"]')` (or **Adicionar da biblioteca** if `<versionCode>` was already uploaded).
4. Wait until optimization completes (`gone_text: "otimizado para distribuição"`).
5. Fill `<pt-BR>...</pt-BR>` release notes (<= 500 chars) → **Avançar**.
6. Inspect validation results (**0 errors** required; R8 deobfuscation warning is expected while `isMinifyEnabled = false`).
7. Click **Salvar** → **Ir para a visão geral** (*Visão geral da publicação*) → **Enviar mudanças para revisão** → confirm modal → verify **Alterações em análise**.
   - **Active review guard**: if another release is already under active review and the confirmation dialog offers **Reiniciar análise** instead of submitting cleanly, **stop and ask the owner** before restarting the active review queue.
8. **Always close the browser session** with `finish(session=...)`, even if an error occurred.

## Step 6 — Update Docs, Sync Git & Publish GitHub Release

1. Update `AGENTS.md` with the new `versionCode`, `versionName`, and release status (strictly no PII, emails, LAN IPs, or console IDs).
2. Commit the version bump + `AGENTS.md`.
3. If `origin/main` is ahead (e.g. README/docs), run `git merge --no-edit origin/main` (never force-push `main`).
4. Create an annotated tag and push:
   ```bash
   git tag -a "v<X.Y.Z>" -m "Openstyle Mobile v<X.Y.Z> (versionCode <N>)"
   git push origin main "v<X.Y.Z>"
   ```
5. Stage the Obtainium-compatible APK and checksum in a temporary scratch directory (never inside the repo working tree) and publish the GitHub Release:
   ```bash
   STAGE="<scratch_dir>/release-v<X.Y.Z>"
   mkdir -p "$STAGE"
   cp app/build/outputs/apk/release/app-release.apk "$STAGE/openstyle-mobile-v<X.Y.Z>-arm64-v8a.apk"
   (cd "$STAGE" && shasum -a 256 "openstyle-mobile-v<X.Y.Z>-arm64-v8a.apk" > SHA256SUMS.txt)
   gh release create "v<X.Y.Z>" \
     "$STAGE/openstyle-mobile-v<X.Y.Z>-arm64-v8a.apk" \
     "$STAGE/SHA256SUMS.txt" \
     --latest \
     --title "Openstyle Mobile v<X.Y.Z> — <short highlight>" \
     --notes "<release notes>"
   ```

## Step 7 — Final Report & Optional Follow-ups

Report concisely to the owner:
- Google Play track status (`Alterações em análise`, version, countries),
- GitHub Release URL and APK SHA-256,
- Git commit + tag pushed,
- Optional follow-up via `ask_question` if testers should be notified or the privacy/landing page (`openstyle-privacy`) needs an update.
