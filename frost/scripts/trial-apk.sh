#!/usr/bin/env bash
# Builds the debug APK and copies it to dist/ under a name that carries the commit, with its size and SHA-256, ready to hand to the owner for the M8 trial.
# Usage (from the repo root): bash frost/scripts/trial-apk.sh        Nothing is uploaded or sent anywhere.
set -eu
D="$(cd "$(dirname "$0")/../.." && pwd)"
bash "$D/frost/scripts/build.sh" assembleDebug >/dev/null
SHA="$(git -C "$D" rev-parse --short HEAD)"
DIRTY=""; [ -z "$(git -C "$D" status --porcelain -- app testfield)" ] || DIRTY="-dirty"
mkdir -p "$D/dist"
OUT="$D/dist/FrostKeyboard-trial-$SHA$DIRTY.apk"
cp "$D/app/build/outputs/apk/debug/FrostKeyboard_4.2.1-debug.apk" "$OUT"
echo "$OUT"
echo "size: $(du -h "$OUT" | cut -f1)"
echo "sha256: $(sha256sum "$OUT" | cut -d' ' -f1)"
