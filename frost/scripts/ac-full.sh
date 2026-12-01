#!/usr/bin/env bash
# Installs the debug APK on the test emulator and runs the autocorrect harness. Use through emu-run.sh so the emulator stops afterwards.
# Usage: frost/scripts/emu-run.sh bash frost/scripts/ac-full.sh [words] [seed] [levels] [tag]
set -u
D="$(cd "$(dirname "$0")/../.." && pwd)"
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
MSYS_NO_PATHCONV=1 "$SDK/platform-tools/adb" -s emulator-${FROST_EMU_PORT:-5560} install -r "$(cygpath -w "$D/app/build/outputs/apk/debug/FrostKeyboard_4.2.1-debug.apk")" >/dev/null || { echo "install failed"; exit 1; }
bash "$D/frost/scripts/autocorrect.sh" "$@"
