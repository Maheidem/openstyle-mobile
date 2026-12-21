#!/usr/bin/env bash
set -euo pipefail

# Build (optional), install Openstyle Dev (com.openstyle.mobile.debug), sync
# already-downloaded GGUF models from Production (com.openstyle.mobile) on-device
# via ADB, and optionally seed realistic PT-BR folders & transcriptions for UI testing.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROD_PKG="com.openstyle.mobile"
DEV_PKG="com.openstyle.mobile.debug"
DB_NAME="openstyle_mobile.db"
APK_PATH="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
ADB_BIN="${ADB:-$(command -v adb || echo "$HOME/Library/Android/sdk/platform-tools/adb")}"

SERIAL=""
SKIP_BUILD=0
LAUNCH_APP=1
SEED_DATA=0
CLEAR_SEED=0

usage() {
  cat <<EOF
Usage: $(basename "$0") [-s <adb-serial>] [--skip-build] [--seed | --clear-seed] [--no-launch]

Options:
  -s <serial>   Target ADB device serial (required if multiple devices connected)
  --skip-build  Install existing debug APK without running Gradle assembleDebug
  --seed        Populate realistic sample folders & PT-BR transcriptions in Openstyle Dev
                (idempotent; preserves any real recordings you made in Dev)
  --clear-seed  Remove only the sample records created by --seed
  --no-launch   Do not launch Openstyle Dev after installing/syncing
  -h, --help    Show this help
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -s)
      SERIAL="${2:-}"
      shift 2
      ;;
    --skip-build)
      SKIP_BUILD=1
      shift
      ;;
    --seed)
      SEED_DATA=1
      shift
      ;;
    --clear-seed)
      CLEAR_SEED=1
      shift
      ;;
    --no-launch)
      LAUNCH_APP=0
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

if [[ ! -x "$ADB_BIN" ]]; then
  echo "Error: adb not found at '$ADB_BIN'. Set ADB or add platform-tools to PATH." >&2
  exit 1
fi

if [[ -z "$SERIAL" ]]; then
  DEVICES=()
  while IFS= read -r line; do
    [[ -n "$line" ]] && DEVICES+=("$line")
  done < <("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')

  if [[ ${#DEVICES[@]} -eq 0 ]]; then
    echo "Error: no authorized ADB device connected." >&2
    exit 1
  elif [[ ${#DEVICES[@]} -gt 1 ]]; then
    echo "Error: multiple ADB devices connected (${DEVICES[*]}). Pass -s <serial>." >&2
    exit 1
  fi
  SERIAL="${DEVICES[0]}"
fi

adb_cmd() {
  "$ADB_BIN" -s "$SERIAL" "$@"
}

if [[ "$SKIP_BUILD" -eq 0 || ! -f "$APK_PATH" ]]; then
  echo "▸ Building Openstyle Dev APK..."
  if [[ -z "${JAVA_HOME:-}" && -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]]; then
    export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
  fi
  (cd "$ROOT_DIR" && ./gradlew assembleDebug)
fi

echo "▸ Installing Openstyle Dev ($DEV_PKG) on $SERIAL..."
adb_cmd install -r "$APK_PATH"

PROD_MODELS="/sdcard/Android/data/$PROD_PKG/files/models"
DEV_MODELS="/sdcard/Android/data/$DEV_PKG/files/models"

echo "▸ Checking Production models in $PROD_MODELS..."
SYNC_OUTPUT="$(adb_cmd shell "
  if [ ! -d '$PROD_MODELS' ]; then
    echo 'NO_PROD_MODELS'
    exit 0
  fi
  mkdir -p '$DEV_MODELS'
  copied=0
  skipped=0
  for src in '$PROD_MODELS'/*.gguf; do
    [ -f \"\$src\" ] || continue
    name=\$(basename \"\$src\")
    dst='$DEV_MODELS'/\"\$name\"
    src_size=\$(stat -c %s \"\$src\" 2>/dev/null || wc -c < \"\$src\")
    dst_size=0
    if [ -f \"\$dst\" ]; then
      dst_size=\$(stat -c %s \"\$dst\" 2>/dev/null || wc -c < \"\$dst\")
    fi
    if [ -n \"\$src_size\" ] && [ \"\$src_size\" != \"0\" ] && [ \"\$src_size\" = \"\$dst_size\" ]; then
      echo \"SKIP \$name (\$src_size bytes)\"
      skipped=\$((skipped + 1))
    else
      rm -f \"\$dst.part\"
      echo \"COPY \$name (\$src_size bytes)...\"
      cp \"\$src\" \"\$dst\"
      copied=\$((copied + 1))
    fi
  done
  echo \"SUMMARY copied=\$copied skipped=\$skipped\"
")"

echo "$SYNC_OUTPUT"

NEEDS_RESTART=0
if echo "$SYNC_OUTPUT" | grep -q "copied=[1-9]"; then
  NEEDS_RESTART=1
fi

seed_dev_database() {
  if ! command -v sqlite3 >/dev/null 2>&1; then
    echo "Error: sqlite3 is required locally for --seed / --clear-seed." >&2
    exit 1
  fi

  # Ensure Room has created the database schema if this is a brand-new install
  if ! adb_cmd shell "run-as $DEV_PKG test -f databases/$DB_NAME" 2>/dev/null; then
    echo "▸ Initializing fresh Openstyle Dev database..."
    adb_cmd shell monkey -p "$DEV_PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
    sleep 2
  fi

  adb_cmd shell am force-stop "$DEV_PKG"
  NEEDS_RESTART=1

  TMP_DIR="$(mktemp -d)"
  trap 'rm -rf "$TMP_DIR"' RETURN

  adb_cmd exec-out "run-as $DEV_PKG cat databases/$DB_NAME" > "$TMP_DIR/$DB_NAME"
  if adb_cmd shell "run-as $DEV_PKG test -f databases/$DB_NAME-wal" 2>/dev/null; then
    adb_cmd exec-out "run-as $DEV_PKG cat databases/$DB_NAME-wal" > "$TMP_DIR/$DB_NAME-wal"
  fi
  if adb_cmd shell "run-as $DEV_PKG test -f databases/$DB_NAME-shm" 2>/dev/null; then
    adb_cmd exec-out "run-as $DEV_PKG cat databases/$DB_NAME-shm" > "$TMP_DIR/$DB_NAME-shm"
  fi

  NOW_MS="$(python3 -c 'import time; print(int(time.time() * 1000))')"
  H1=$((NOW_MS - 3600000))
  H4=$((NOW_MS - 14400000))
  D1=$((NOW_MS - 86400000))
  D2=$((NOW_MS - 172800000))
  D4=$((NOW_MS - 345600000))
  D6=$((NOW_MS - 518400000))

  if [[ "$CLEAR_SEED" -eq 1 ]]; then
    echo "▸ Clearing dev-seed sample records from $DEV_PKG..."
    sqlite3 "$TMP_DIR/$DB_NAME" <<SQL
PRAGMA foreign_keys = ON;
DELETE FROM transcriptions WHERE id LIKE 'dev-seed-%';
DELETE FROM folders WHERE id LIKE 'dev-seed-folder-%';
PRAGMA wal_checkpoint(TRUNCATE);
SQL
  else
    echo "▸ Seeding sample folders & PT-BR transcriptions into $DEV_PKG..."
    sqlite3 "$TMP_DIR/$DB_NAME" <<SQL
PRAGMA foreign_keys = ON;

DELETE FROM transcript_segments WHERE transcriptionId LIKE 'dev-seed-%';

INSERT OR REPLACE INTO folders (id, name, colorKey, parentId, createdAt, updatedAt) VALUES
  ('dev-seed-folder-work',     'Trabalho', 'indigo', NULL, $D6, $D6),
  ('dev-seed-folder-study',    'Estudos',  'teal',   NULL, $D4, $D4),
  ('dev-seed-folder-personal', 'Pessoal',  'ochre',  NULL, $D2, $D2);

INSERT OR REPLACE INTO transcriptions (
  id, title, source, status, audioPath, durationMs, modelId, modelLabel,
  language, cleanStyle, fullText, completedChunks, totalChunks, rtf,
  errorMessage, createdAt, updatedAt, deletedAt, isStarred, tagsJson,
  speakerNamesJson, folderId
) VALUES
  (
    'dev-seed-1',
    'Revisão de Produto · Pastas e UX Mobile',
    'live', 'done', NULL, 1842000, 'cohere-transcribe-2.0-q8_0', 'COHERE 2.0 Q8_0',
    'pt', 1,
    'A gente decidiu manter a pílula compacta de Pastas ao lado do título Biblioteca para preservar o visual editorial limpo. No modo seleção dá para mover várias gravações de uma vez e excluir uma pasta nunca apaga os áudios.',
    2, 2, 0.31, NULL, $H1, $H1, NULL, 1, '[]', '{"0":"Você","1":"Ana"}', 'dev-seed-folder-work'
  ),
  (
    'dev-seed-2',
    'Áudio do WhatsApp · Roteiro e Logística da Viagem',
    'share', 'done', NULL, 74000, 'cohere-transcribe-2.0-q8_0', 'COHERE 2.0 Q8_0',
    'pt', 1,
    'Oi! Confirmei o horário do voo e deixei as reservas salvas no calendário. Lembra de levar o adaptador universal e o cabo USB-C reserva na mochila de mão.',
    1, 1, 0.24, NULL, $H4, $H4, NULL, 0, '[]', '{}', 'dev-seed-folder-personal'
  ),
  (
    'dev-seed-3',
    'Arquitetura ASR Local · Quantização Q8_0 em ARM',
    'import', 'done', NULL, 2495000, 'cohere-transcribe-2.0-q8_0', 'COHERE 2.0 Q8_0',
    'pt', 1,
    'Em chips ARMv8.2 com dotprod, o Cohere 2.0 em Q8_0 roda mais rápido do que Q4_K_M porque aproveita os kernels INT8 nativos sem desempacotamento extra. O Silero VAD antes da inferência evita alucinação em trechos silenciosos.',
    2, 2, 0.29, NULL, $D1, $D1, NULL, 1, '[]', '{}', 'dev-seed-folder-study'
  ),
  (
    'dev-seed-4',
    'Alinhamento Semanal · Metas do Trimestre',
    'live', 'done', NULL, 965000, 'cohere-transcribe-2.0-q8_0', 'COHERE 2.0 Q8_0',
    'pt', 1,
    'Prioridade desta semana é fechar a experiência local de pastas, validar o fluxo de teclado por voz offline e preparar o terreno para sincronização em rede local com o Openstyle Desktop.',
    2, 2, 0.34, NULL, $D2, $D2, NULL, 0, '[]', '{"0":"Líder","1":"Produto"}', 'dev-seed-folder-work'
  ),
  (
    'dev-seed-5',
    'Nota rápida · Ideias de automação em casa',
    'live', 'done', NULL, 41000, 'cohere-transcribe-2.0-nano-q8_0', 'COHERE 2.0 NANO',
    'pt', 1,
    'Testar rotina noturna para desligar luzes do escritório automaticamente e verificar backup semanal do homelab no domingo à noite.',
    1, 1, 0.14, NULL, $D4, $D4, NULL, 0, '[]', '{}', NULL
  ),
  (
    'dev-seed-6',
    'Áudio do WhatsApp · Consulta e Exames',
    'share', 'done', NULL, 53000, 'cohere-transcribe-2.0-nano-q8_0', 'COHERE 2.0 NANO',
    'pt', 1,
    'O retorno ficou agendado para quinta-feira às 10h30. Basta chegar quinze minutos antes com o documento e o resultado dos exames de sangue.',
    1, 1, 0.16, NULL, $D6, $D6, NULL, 0, '[]', '{}', NULL
  );

INSERT INTO transcript_segments (transcriptionId, chunkIndex, startMs, endMs, text, wordsJson, isEdited, speakerId) VALUES
  ('dev-seed-1', 0, 0, 11800, 'A gente decidiu manter a pílula compacta de Pastas ao lado do título Biblioteca para preservar o visual editorial limpo.', '[]', 0, 0),
  ('dev-seed-1', 1, 12200, 24500, 'No modo seleção dá para mover várias gravações de uma vez e excluir uma pasta nunca apaga os áudios.', '[]', 0, 1),
  ('dev-seed-2', 0, 0, 19400, 'Oi! Confirmei o horário do voo e deixei as reservas salvas no calendário. Lembra de levar o adaptador universal e o cabo USB-C reserva na mochila de mão.', '[]', 0, NULL),
  ('dev-seed-3', 0, 0, 14200, 'Em chips ARMv8.2 com dotprod, o Cohere 2.0 em Q8_0 roda mais rápido do que Q4_K_M porque aproveita os kernels INT8 nativos sem desempacotamento extra.', '[]', 0, NULL),
  ('dev-seed-3', 1, 14800, 26300, 'O Silero VAD antes da inferência evita alucinação em trechos silenciosos.', '[]', 0, NULL),
  ('dev-seed-4', 0, 0, 11500, 'Prioridade desta semana é fechar a experiência local de pastas e validar o fluxo de teclado por voz offline.', '[]', 0, 0),
  ('dev-seed-4', 1, 12100, 22400, 'Depois preparamos o terreno para sincronização em rede local com o Openstyle Desktop.', '[]', 0, 1),
  ('dev-seed-5', 0, 0, 14000, 'Testar rotina noturna para desligar luzes do escritório automaticamente e verificar backup semanal do homelab no domingo à noite.', '[]', 0, NULL),
  ('dev-seed-6', 0, 0, 16500, 'O retorno ficou agendado para quinta-feira às 10h30. Basta chegar quinze minutos antes com o documento e o resultado dos exames de sangue.', '[]', 0, NULL);

PRAGMA wal_checkpoint(TRUNCATE);
SQL
  fi

  # Write checkpointed DB back into the debug sandbox cleanly
  adb_cmd shell "run-as $DEV_PKG rm -f databases/$DB_NAME-wal databases/$DB_NAME-shm"
  adb_cmd shell "run-as $DEV_PKG sh -c 'cat > databases/$DB_NAME'" < "$TMP_DIR/$DB_NAME"
  echo "✓ Database updated."
}

if [[ "$SEED_DATA" -eq 1 || "$CLEAR_SEED" -eq 1 ]]; then
  seed_dev_database
fi

if [[ "$NEEDS_RESTART" -eq 1 ]]; then
  echo "▸ Restarting $DEV_PKG to pick up synced data..."
  adb_cmd shell am force-stop "$DEV_PKG"
fi

if [[ "$LAUNCH_APP" -eq 1 ]]; then
  echo "▸ Launching Openstyle Dev..."
  adb_cmd shell monkey -p "$DEV_PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
fi

echo "✓ Openstyle Dev ready on $SERIAL."
