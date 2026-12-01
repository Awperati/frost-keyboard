#!/usr/bin/env bash
# Measures Frost Keyboard on a REAL phone over adb (docs/PLAN.md section 3). Run only when the owner has allowed it and plugged the phone in
# (Settings > Developer options > USB debugging on). Nothing is changed on the phone except installing the debug APK and its test field
# (both removable), switching the keyboard to ours for the run, and switching back to the one that was active.
# Usage: FROST_SERIAL=<adb serial> bash frost/scripts/phone-perf.sh [cold-start-runs=30] [taps=600]
# Output: a plain-text report on screen and in docs/phone-perf-<model>-<commit>.txt
# Numbers it gives:  cold start, warm show, key-press-to-draw and frame times (framestats), suggestion query time (engine), memory (PSS), APK size.
# What it cannot give: exact key-press-to-character (needs a Perfetto trace), battery over an hour (use `dumpsys batterystats` yourself).
# adb adds its own delay to every call: the script measures that delay (an empty `adb shell`) and subtracts its median from start times.
set -u
D="$(cd "$(dirname "$0")/../.." && pwd)"
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
SERIAL="${FROST_SERIAL:-}"
[ -n "$SERIAL" ] || { echo "Set FROST_SERIAL to the phone's adb serial (adb devices). Refusing to guess: emulators and other devices may be attached."; exit 1; }
case "$SERIAL" in emulator-*) echo "(note: $SERIAL is an emulator: numbers are only good for comparing builds)";; esac
A="$SDK/platform-tools/adb -s $SERIAL"
export MSYS_NO_PATHCONV=1
RUNS="${1:-30}"; TAPS="${2:-600}"
P=app.frosttech.keyboard.debug; I="$P/helium314.keyboard.latin.LatinIME"; APP=app.frosttech.testfield
now() { date +%s%N; }
MODEL="$($A shell getprop ro.product.model | tr -d '\r' | tr ' ' '_')"; ANDROID="$($A shell getprop ro.build.version.release | tr -d '\r')"
SHA="$(git -C "$D" rev-parse --short HEAD)"
OUT="$D/docs/phone-perf-$MODEL-$SHA.txt"
exec > >(tee "$OUT") 2>&1
echo "Frost Keyboard phone measurement: $MODEL, Android $ANDROID, commit $SHA, $(date -Iseconds)"
echo "screen refresh: $($A shell dumpsys display | grep -o 'renderFrameRate=[0-9.]*' | head -1)"

# keep what the phone had, to put it back at the end
PREV_IME="$($A shell settings get secure default_input_method | tr -d '\r')"
restore() { [ -n "$PREV_IME" ] && [ "$PREV_IME" != "null" ] && $A shell ime set "$PREV_IME" >/dev/null 2>&1; echo "keyboard put back to: $PREV_IME"; }
trap restore EXIT

APK="$D/app/build/outputs/apk/debug/FrostKeyboard_4.2.1-debug.apk"
TF="$(find "$D/testfield/build/outputs/apk/debug" -name '*.apk' | head -1)"
[ -f "$APK" ] && [ -n "$TF" ] || { echo "Build first: bash frost/scripts/build.sh assembleDebug :testfield:assembleDebug"; exit 1; }
$A install -r "$(cygpath -w "$APK")" >/dev/null && $A install -r "$(cygpath -w "$TF")" >/dev/null || { echo "install failed"; exit 1; }
echo "apk_size_debug $(du -k "$APK" | cut -f1) KB"
$A shell ime enable "$I" >/dev/null; $A shell ime set "$I" >/dev/null

# 1. adb's own delay
for i in $(seq 1 15); do t0=$(now); $A shell true; t1=$(now); echo $(( (t1 - t0) / 1000000 )); done | sort -n > /tmp/adb-delay.txt
ADB_MS=$(sed -n 8p /tmp/adb-delay.txt); echo "adb_call_overhead_median $ADB_MS ms (subtracted below)"
shown() { $A shell dumpsys input_method 2>/dev/null | grep -q "mInputShown=true"; }

# 2. cold start: keyboard process dead, then the test field asks for it
for i in $(seq 1 "$RUNS"); do
  $A shell am force-stop "$P"; $A shell am force-stop $APP; sleep 1
  $A shell ime set "$I" >/dev/null; sleep 1
  t0=$(now); $A shell am start -n $APP/.MainActivity >/dev/null
  for _ in $(seq 1 200); do shown && [ -n "$($A shell pidof "$P" | tr -d '\r')" ] && break; done
  t1=$(now); echo $(( (t1 - t0) / 1000000 - ADB_MS ))
done | sort -n > /tmp/cold.txt
n=$(wc -l < /tmp/cold.txt); echo "cold_start p50 $(sed -n "$(( (n + 1) / 2 ))p" /tmp/cold.txt) ms p95 $(sed -n "$(( n * 95 / 100 > 0 ? n * 95 / 100 : 1 ))p" /tmp/cold.txt) ms (n=$n; includes the test app's own start)"

# 3. warm show: the keyboard process is alive; hide and show it
for i in $(seq 1 "$RUNS"); do
  $A shell input keyevent KEYCODE_BACK; sleep 0.5
  t0=$(now); $A shell input tap 540 350
  for _ in $(seq 1 100); do shown && break; done
  t1=$(now); echo $(( (t1 - t0) / 1000000 - 2 * ADB_MS ))
done | sort -n > /tmp/warm.txt
n=$(wc -l < /tmp/warm.txt); echo "warm_show p50 $(sed -n "$(( (n + 1) / 2 ))p" /tmp/warm.txt) ms p95 $(sed -n "$(( n * 95 / 100 > 0 ? n * 95 / 100 : 1 ))p" /tmp/warm.txt) ms (n=$n; rough: includes two adb calls)"

# 4. memory idle, then typing, then memory again
$A shell am force-stop $APP; $A shell am start -n $APP/.MainActivity >/dev/null; sleep 3
echo "memory_idle $($A shell dumpsys meminfo "$P" | grep -E '^ *TOTAL PSS' | head -1 | tr -s ' ' | cut -d' ' -f4) KB PSS (target <= 61440)"
$A shell dumpsys gfxinfo "$P" reset >/dev/null 2>&1

# 5. typing: TAPS taps cycling over letter keys, run on the phone in one shell so adb does not slow each tap. The key positions come from the keyboard's own layout:
#    the screen is 1080 wide; rows are at y = 70, 76, 83 percent of the height for rows 1 to 3 (Pixel 8: 2400 px).
W=$($A shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1); H=$($A shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f2)
$A shell "i=0; while [ \$i -lt $TAPS ]; do x=\$(( (\$i % 9) * $W / 10 + $W / 20 )); y=\$(( $H * (70 + (\$i / 9 % 3) * 6) / 100 )); if [ \$(( \$i % 7 )) -eq 6 ]; then x=\$(( $W / 2 )); y=\$(( $H * 905 / 1000 )); fi; input tap \$x \$y; i=\$((i + 1)); done" >/dev/null 2>&1
sleep 1
$A shell dumpsys gfxinfo "$P" framestats | tr -d '\r' | node "$D/frost/scripts/framestats.js"
echo "memory_after_typing $($A shell dumpsys meminfo "$P" | grep -E '^ *TOTAL PSS' | head -1 | tr -s ' ' | cut -d' ' -f4) KB PSS (target <= 92160)"

# 6. suggestion query time in the engine (the debug build's harness; typed words are dictionary words only)
FROST_SERIAL="$SERIAL" FROST_MARGINS=15 bash "$D/frost/scripts/autocorrect.sh" 400 7 0.65 2>&1 | grep -E "suggestion query time|must-correct|correct%|^15 "
echo "log: $OUT"
