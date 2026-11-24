#!/usr/bin/env bash
# Measures a keyboard APK on the hidden Pixel 8 emulator: cold start, typing frame times, memory. Prints plain lines "name value unit".
# Usage: frost/scripts/baseline.sh <keyboard package> <ime component>   e.g. helium314.keyboard.debug helium314.keyboard.latin.LatinIME
# EMULATOR NUMBERS ARE ROUGH: software rendering, and each adb call adds some ms. Use them to compare builds with each other, not to judge the phone.
set -u
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
SERIAL="emulator-${FROST_EMU_PORT:-5560}"
A="$SDK/platform-tools/adb -s $SERIAL"
P="$1"; I="$P/$2"
APP=app.frosttech.testfield
now() { date +%s%N; }
shown() { $A shell dumpsys input_method 2>/dev/null | grep -q "mInputShown=true"; }

$A shell settings put secure show_ime_with_hard_keyboard 1
$A shell ime enable "$I" >/dev/null; $A shell ime set "$I" >/dev/null

# cold start: the keyboard process is stopped, then the test app asks for the keyboard; time until the keyboard process is up and shown
for i in 1 2 3 4 5; do
  $A shell am force-stop "$P"; $A shell am force-stop $APP
  $A shell ime enable "$I" >/dev/null; $A shell ime set "$I" >/dev/null; sleep 2
  t0=$(now); $A shell am start -n $APP/.MainActivity >/dev/null
  for _ in $(seq 1 100); do
    if shown && [ -n "$($A shell pidof "$P" | tr -d '\r')" ]; then break; fi
  done
  t1=$(now); echo "cold_start_$i $(( (t1 - t0) / 1000000 )) ms"
done

# typing: 36 taps on letter keys of the stock layout (coordinates are in a 900-wide frame, scaled to 1080)
$A shell dumpsys gfxinfo "$P" reset >/dev/null 2>&1
tap() { $A shell input tap $(( $1 * 12 / 10 )) $(( $2 * 12 / 10 )); }
for r in 1 2 3; do
  for k in "540 1545" "225 1410" "810 1545" "810 1545" "765 1410" "450 1810" "135 1410" "765 1410" "315 1410" "810 1545" "270 1545" "450 1810"; do tap $k; done
done
sleep 1
$A shell dumpsys gfxinfo "$P" 2>/dev/null | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile" | sed 's/^ *//' | tr -d '\r' | sed 's/^/gfx: /'
$A shell dumpsys meminfo "$P" 2>/dev/null | grep -E "^ *TOTAL PSS|^ *TOTAL " | head -1 | tr -d '\r' | sed 's/^ */meminfo: /'
echo "pid $($A shell pidof "$P" | tr -d '\r')"
