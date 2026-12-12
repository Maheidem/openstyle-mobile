#!/usr/bin/env bash
set -euo pipefail

# Pinned commit of handy-computer/transcribe.cpp validated for Phase 0.
TRANSCRIBE_CPP_REPO="https://github.com/handy-computer/transcribe.cpp.git"
TRANSCRIBE_CPP_COMMIT="fcdf11ce393741db1bf7a84c9d3b6d74c6684866"

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET_DIR="${ROOT_DIR}/third_party/transcribe.cpp"

if [[ -d "${TARGET_DIR}/.git" ]]; then
  CURRENT_SHA="$(git -C "${TARGET_DIR}" rev-parse HEAD)"
  if [[ "${CURRENT_SHA}" == "${TRANSCRIBE_CPP_COMMIT}" ]]; then
    echo "transcribe.cpp already checked out at ${TRANSCRIBE_CPP_COMMIT}"
    exit 0
  fi
  echo "Updating existing transcribe.cpp checkout (${CURRENT_SHA} -> ${TRANSCRIBE_CPP_COMMIT})..."
  git -C "${TARGET_DIR}" fetch --depth 1 origin "${TRANSCRIBE_CPP_COMMIT}"
  git -C "${TARGET_DIR}" checkout --detach "${TRANSCRIBE_CPP_COMMIT}"
  exit 0
fi

mkdir -p "$(dirname "${TARGET_DIR}")"
echo "Cloning transcribe.cpp into ${TARGET_DIR}..."
git clone --depth 1 "${TRANSCRIBE_CPP_REPO}" "${TARGET_DIR}"
CURRENT_SHA="$(git -C "${TARGET_DIR}" rev-parse HEAD)"
if [[ "${CURRENT_SHA}" != "${TRANSCRIBE_CPP_COMMIT}" ]]; then
  git -C "${TARGET_DIR}" fetch --depth 1 origin "${TRANSCRIBE_CPP_COMMIT}"
  git -C "${TARGET_DIR}" checkout --detach "${TRANSCRIBE_CPP_COMMIT}"
fi
echo "Ready: transcribe.cpp @ ${TRANSCRIBE_CPP_COMMIT}"
