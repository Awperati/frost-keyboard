#!/usr/bin/env bash
# Starts the Pixel 8 test emulator HIDDEN (no window, no audio), on its own port so it never touches another running emulator, and waits until it has booted.
# Usage: frost/scripts/avd-start.sh   (prints the adb serial when ready)
# It never takes focus from the desktop: -no-window means no window at all.
set -euo pipefail
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
PORT="${FROST_EMU_PORT:-5560}"
SERIAL="emulator-$PORT"
ADB="$SDK/platform-tools/adb"
if "$ADB" devices | grep -q "^$SERIAL"; then echo "$SERIAL"; exit 0; fi
FREE_GB=$(powershell -NoProfile -c "[math]::Floor((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1MB)" | tr -cd 0-9)
[ "${FREE_GB:-0}" -ge 4 ] || { echo "Only ${FREE_GB:-?} GB RAM free: need 4. Not starting the emulator."; exit 1; }
"$SDK/emulator/emulator" -avd frostkeys-pixel8 -port "$PORT" -no-window -no-audio -no-boot-anim -no-snapshot -memory 2048 -no-metrics -gpu swiftshader_indirect -netdelay none -netspeed full > "${TMPDIR:-/tmp}/frostkeys-emulator.log" 2>&1 &
"$ADB" -s "$SERIAL" wait-for-device
for _ in $(seq 1 120); do
  [ "$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
"$ADB" -s "$SERIAL" shell settings put global window_animation_scale 0
"$ADB" -s "$SERIAL" shell settings put global transition_animation_scale 0
"$ADB" -s "$SERIAL" shell settings put global animator_duration_scale 0
echo "$SERIAL"
