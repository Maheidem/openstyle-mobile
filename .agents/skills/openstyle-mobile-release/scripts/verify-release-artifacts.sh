#!/usr/bin/env bash
set -euo pipefail

# Verify Openstyle Mobile release AAB and APK before Play Store / GitHub upload.
# Usage:
#   ./.agents/skills/openstyle-mobile-release/scripts/verify-release-artifacts.sh \
#     --version-code 6 --version-name 1.0.1 [--expected-cert-sha256 <hex>]

EXPECTED_VERSION_CODE=""
EXPECTED_VERSION_NAME=""
EXPECTED_CERT_SHA256="${EXPECTED_CERT_SHA256:-}"
AAB_PATH="app/build/outputs/bundle/release/app-release.aab"
APK_PATH="app/build/outputs/apk/release/app-release.apk"
META_PATH="app/build/outputs/apk/release/output-metadata.json"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --version-code) EXPECTED_VERSION_CODE="$2"; shift 2 ;;
    --version-name) EXPECTED_VERSION_NAME="$2"; shift 2 ;;
    --expected-cert-sha256) EXPECTED_CERT_SHA256="$2"; shift 2 ;;
    --aab) AAB_PATH="$2"; shift 2 ;;
    --apk) APK_PATH="$2"; shift 2 ;;
    --meta) META_PATH="$2"; shift 2 ;;
    *) echo "Unknown argument: $1" >&2; exit 2 ;;
  esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LOCAL_ENV_FILE="$SCRIPT_DIR/../references/local-env.md"

# Load optional EXPECTED_CERT_SHA256 from gitignored local-env.md if not provided
if [[ -z "$EXPECTED_CERT_SHA256" && -f "$LOCAL_ENV_FILE" ]]; then
  EXPECTED_CERT_SHA256="$(grep -E 'EXPECTED_CERT_SHA256=' "$LOCAL_ENV_FILE" | head -n 1 | sed -E 's/.*EXPECTED_CERT_SHA256=([0-9a-fA-F]+).*/\1/' || true)"
fi

# Resolve JDK 17 jarsigner
JDK17_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
JARSIGNER="$JDK17_HOME/bin/jarsigner"
if [[ ! -x "$JARSIGNER" ]]; then
  JARSIGNER="$(command -v jarsigner)"
fi

# Resolve Android SDK tools
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
APKSIGNER="$(ls -1 "$SDK_DIR"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -n 1 || true)"
LLVM_READELF="$(ls -1 "$SDK_DIR"/ndk/*/toolchains/llvm/prebuilt/*/bin/llvm-readelf 2>/dev/null | sort -V | tail -n 1 || true)"

fail() { echo "FAIL: $*" >&2; exit 1; }
ok()   { echo "OK:   $*"; }

[[ -f "$AAB_PATH" ]]  || fail "Missing AAB at $AAB_PATH"
[[ -f "$APK_PATH" ]]  || fail "Missing APK at $APK_PATH"
[[ -f "$META_PATH" ]] || fail "Missing metadata at $META_PATH"
[[ -x "$JARSIGNER" ]] || fail "jarsigner not found (set JAVA_HOME to JDK 17)"
[[ -x "$APKSIGNER" ]] || fail "apksigner not found under $SDK_DIR/build-tools"
[[ -x "$LLVM_READELF" ]] || fail "llvm-readelf not found under $SDK_DIR/ndk"

echo "==> 1. Checking output-metadata.json"
ACTUAL_CODE="$(node -e "const m=JSON.parse(require('fs').readFileSync(process.argv[1],'utf8')); console.log(m.elements[0].versionCode);" "$META_PATH")"
ACTUAL_NAME="$(node -e "const m=JSON.parse(require('fs').readFileSync(process.argv[1],'utf8')); console.log(m.elements[0].versionName);" "$META_PATH")"
if [[ -n "$EXPECTED_VERSION_CODE" && "$ACTUAL_CODE" != "$EXPECTED_VERSION_CODE" ]]; then
  fail "versionCode mismatch: got $ACTUAL_CODE, expected $EXPECTED_VERSION_CODE"
fi
if [[ -n "$EXPECTED_VERSION_NAME" && "$ACTUAL_NAME" != "$EXPECTED_VERSION_NAME" ]]; then
  fail "versionName mismatch: got $ACTUAL_NAME, expected $EXPECTED_VERSION_NAME"
fi
ok "Metadata matches: versionCode=$ACTUAL_CODE, versionName=$ACTUAL_NAME"

echo "==> 2. Verifying AAB signature and native debug symbols"
JARSIGNER_OUT="$("$JARSIGNER" -verify "$AAB_PATH" 2>&1)"
echo "$JARSIGNER_OUT" | grep -q "jar verified." || fail "AAB jarsigner verification failed"
AAB_LISTING="$(unzip -l "$AAB_PATH")"
if echo "$AAB_LISTING" | grep -q "BUNDLE-METADATA/com.android.tools.build.debugsymbols/arm64-v8a/libopenstyle_asr.so.sym"; then
  ok "AAB verified + native debug symbols embedded (libopenstyle_asr.so.sym)"
else
  fail "Native debug symbols missing from AAB (check ndk.debugSymbolLevel = SYMBOL_TABLE)"
fi

echo "==> 3. Verifying 16 KB page-size ELF alignment on libopenstyle_asr.so"
TMP_SO="$(mktemp /tmp/openstyle_asr_check.XXXXXX.so)"
trap 'rm -f "$TMP_SO"' EXIT
unzip -p "$AAB_PATH" base/lib/arm64-v8a/libopenstyle_asr.so > "$TMP_SO"
LOAD_LINES="$("$LLVM_READELF" -l "$TMP_SO" | grep -E '^\s*LOAD\s')"
[[ -n "$LOAD_LINES" ]] || fail "No ELF LOAD segments found in libopenstyle_asr.so"
BAD_ALIGN="$(echo "$LOAD_LINES" | awk '{ if ($NF != "0x4000" && $NF != "0x10000") print $0 }')"
if [[ -n "$BAD_ALIGN" ]]; then
  echo "$LOAD_LINES" >&2
  fail "Found non-16KB-aligned LOAD segment in libopenstyle_asr.so"
fi
ok "All ELF LOAD segments in libopenstyle_asr.so are 16 KB aligned (0x4000)"

echo "==> 4. Verifying APK signature and upload certificate fingerprint"
CERT_OUT="$("$APKSIGNER" verify --print-certs "$APK_PATH")"
CERT_DN="$(echo "$CERT_OUT" | grep 'Signer #1 certificate DN:' | sed 's/.*DN: //')"
CERT_SHA256="$(echo "$CERT_OUT" | grep 'Signer #1 certificate SHA-256 digest:' | awk '{print $NF}')"
if echo "$CERT_DN" | grep -qi "Android Debug"; then
  fail "APK is signed with Android Debug key! Check keystore.properties"
fi
if [[ -n "$EXPECTED_CERT_SHA256" ]]; then
  ACTUAL_LOWER="$(echo "$CERT_SHA256" | tr '[:upper:]' '[:lower:]')"
  EXPECTED_LOWER="$(echo "$EXPECTED_CERT_SHA256" | tr '[:upper:]' '[:lower:]')"
  if [[ "$ACTUAL_LOWER" != "$EXPECTED_LOWER" ]]; then
    fail "Certificate SHA-256 mismatch: got $CERT_SHA256, expected $EXPECTED_CERT_SHA256"
  fi
fi
ok "APK verified · DN: $CERT_DN · Cert SHA-256: $CERT_SHA256"

echo "==> 5. Computing release artifact sizes and SHA-256 digests"
AAB_SHA256="$(shasum -a 256 "$AAB_PATH" | awk '{print $1}')"
APK_SHA256="$(shasum -a 256 "$APK_PATH" | awk '{print $1}')"
AAB_SIZE="$(stat -f%z "$AAB_PATH" 2>/dev/null || stat -c%s "$AAB_PATH")"
APK_SIZE="$(stat -f%z "$APK_PATH" 2>/dev/null || stat -c%s "$APK_PATH")"
ok "AAB: $AAB_SIZE bytes · SHA-256: $AAB_SHA256"
ok "APK: $APK_SIZE bytes · SHA-256: $APK_SHA256"
