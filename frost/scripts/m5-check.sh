#!/usr/bin/env bash
# On-device M5 checks in the visible test field (Pixel 8 geometry, 1080x2400). Use through emu-run.sh.
#  1. a lone "i" and space becomes "I " (the iPhone does this)
#  2. holding backspace repeats: ten letters typed, backspace held 2 s, the text must be shorter than after one tap
#  3. hold space then drag: the cursor moves (trackpad); checked by the text before the cursor changing
# Usage: frost/scripts/emu-run.sh bash frost/scripts/m5-check.sh
set -u
D="$(cd "$(dirname "$0")/../.." && pwd)"
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
A="$SDK/platform-tools/adb -s emulator-${FROST_EMU_PORT:-5560}"
export MSYS_NO_PATHCONV=1
tap() { $A shell input tap "$1" "$2"; sleep 0.4; }
text() { $A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $A exec-out cat /sdcard/u.xml | grep -o 'text="[^"]*" resource-id="android:id/edit"' | head -1 | sed 's/ resource-id.*//'; }
clear_field() { for _ in $(seq 1 14); do tap 1008 2010; done; }
$A install -r "$(cygpath -w "$D/app/build/outputs/apk/debug/FrostKeyboard_4.2.1-debug.apk")" >/dev/null || { echo "install failed"; exit 1; }
TF="$(find "$D/testfield/build/outputs/apk/debug" -name '*.apk' | head -1)"; [ -n "$TF" ] && $A install -r "$(cygpath -w "$TF")" >/dev/null
P=app.frosttech.keyboard.debug
$A shell ime enable "$P/helium314.keyboard.latin.LatinIME" >/dev/null; $A shell ime set "$P/helium314.keyboard.latin.LatinIME" >/dev/null
$A shell am force-stop app.frosttech.testfield; $A shell am start -n app.frosttech.testfield/.MainActivity >/dev/null; sleep 4
clear_field
echo "start: $(text)"
# 1. lone i
tap 810 1692; tap 556 2172; sleep 1
echo "1 lone i + space (want 'I '): $(text)"
clear_field
# 2. key repeat: type "abcdefghij" with one tap each on the first row/second row keys, then hold backspace
for xy in "90 1692" "270 1692" "450 1692" "630 1692" "810 1692" "990 1692" "108 1854" "216 1854" "324 1854" "432 1854"; do tap $xy; done
echo "2 typed: $(text)"
$A shell input swipe 1008 2010 1008 2010 2500; sleep 1
echo "2 after holding backspace 2.5 s (want shorter by several letters, ideally empty): $(text)"
# 3. trackpad: type text, hold space and drag left, then type X where the cursor ended up
clear_field
for xy in "90 1692" "270 1692" "450 1692" "630 1692" "810 1692"; do tap $xy; done
$A shell input swipe 556 2172 156 2172 1500; sleep 1
tap 990 1692 # types 'p'
echo "3 hold space + drag left, then 'p' (want p NOT at the end): $(text)"
$A exec-out screencap -p > "$D/docs/shots/m5-check-final.png"
