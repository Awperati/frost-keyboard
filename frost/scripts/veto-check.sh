#!/usr/bin/env bash
# On-device check of autocorrect-on-space and the backspace veto, in the visible test field. Use through emu-run.sh.
# For each margin it sets the margin inside the running keyboard (a tiny harness run does that), then types "teh", presses space,
# backspace, space, and prints the field text after each step. Expected: "Teh" > "The " > "Teh" > "Teh " (the second space does not correct again).
# Usage: frost/scripts/emu-run.sh bash frost/scripts/veto-check.sh [margins...]     default margins: 15 0
set -u
D="$(cd "$(dirname "$0")/../.." && pwd)"
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
A="$SDK/platform-tools/adb -s emulator-${FROST_EMU_PORT:-5560}"
export MSYS_NO_PATHCONV=1
MARGINS=("$@"); [ ${#MARGINS[@]} -gt 0 ] || MARGINS=(15 0)
tap() { $A shell input tap "$1" "$2"; sleep 0.5; }
text() { $A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $A exec-out cat /sdcard/u.xml | grep -o 'text="[^"]*" resource-id="android:id/edit"' | head -1 | sed 's/ resource-id.*//'; }
$A install -r "$(cygpath -w "$D/app/build/outputs/apk/debug/FrostKeyboard_4.2.1-debug.apk")" >/dev/null || { echo "install failed"; exit 1; }
TF="$(find "$D/testfield/build/outputs/apk/debug" -name '*.apk' | head -1)"
[ -n "$TF" ] && $A install -r "$(cygpath -w "$TF")" >/dev/null
for m in "${MARGINS[@]}"; do
  FROST_MARGINS="$m" bash "$D/frost/scripts/autocorrect.sh" 30 7 0.65 >/dev/null 2>&1   # sets the margin in the live keyboard
  $A shell am force-stop app.frosttech.testfield; $A shell am start -n app.frosttech.testfield/.MainActivity >/dev/null; sleep 3
  for _ in 1 2 3 4 5 6 7 8; do tap 1008 2010; done
  echo "margin $m: start '$(text)'"
  tap 486 1692; tap 270 1692; tap 648 1854; sleep 1
  echo "margin $m: typed       $(text)"
  $A exec-out screencap -p > "$D/docs/shots/veto-m$m-typed.png"
  tap 556 2172; sleep 1;  echo "margin $m: after space $(text)"
  tap 1008 2010; sleep 1; echo "margin $m: backspace   $(text)"
  tap 556 2172; sleep 1;  echo "margin $m: space again $(text)"
  $A exec-out screencap -p > "$D/docs/shots/veto-m$m-final.png"
done
