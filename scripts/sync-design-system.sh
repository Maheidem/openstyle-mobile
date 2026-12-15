#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DS_DIR="${OPENSTYLE_DESIGN_SYSTEM_DIR:-$ROOT_DIR/../openstyle-design-system}"

if [[ ! -f "$DS_DIR/tokens/tokens.json" ]]; then
  echo "ERROR: Could not find sibling design system repo at: $DS_DIR" >&2
  echo "Clone Maheidem/openstyle-design-system alongside this repo or set OPENSTYLE_DESIGN_SYSTEM_DIR." >&2
  exit 1
fi

echo "Validating canonical Design System at $DS_DIR..."
node "$DS_DIR/scripts/validate.mjs"

cp "$DS_DIR/tokens/tokens.json" "$ROOT_DIR/design-system.tokens.json"
echo "✓ Synced design-system.tokens.json from $DS_DIR/tokens/tokens.json"
