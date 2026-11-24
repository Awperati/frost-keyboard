#!/usr/bin/env bash
# Starts the emulator only for this command, runs it, and always stops the emulator afterwards (the PC is short of RAM).
# Usage: frost/scripts/emu-run.sh <command...>     e.g.  frost/scripts/emu-run.sh bash frost/scripts/autocorrect.sh 3000 7
set -u
D="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
bash "$D/avd-start.sh" || exit 1
trap '"$SDK/platform-tools/adb" -s emulator-${FROST_EMU_PORT:-5560} emu kill >/dev/null 2>&1' EXIT
"$@"
