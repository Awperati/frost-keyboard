#!/usr/bin/env bash
# Frost Keyboard gate (privacy + size). Exit 1 on any failure. Needs a built release APK; with FROST_EMU=1 also runs the on-emulator sentinel-text test.
# Rule 2: no INTERNET (or any permission outside the allow-list). Rule 3: allowBackup=false, nothing typed reaches logcat. Size: release APK <= 12 MB.
set -u
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
AAPT="$(ls -d "$SDK"/build-tools/*/ | sort -V | tail -1)aapt2"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
REL="${1:-$ROOT/app/build/outputs/apk/release/FrostKeyboard_4.2-release.apk}"
MAX_MB=12
ALLOWED_PERMS="android.permission.VIBRATE"
fail=0
bad() { echo "FAIL: $*"; fail=1; }
ok() { echo "ok:   $*"; }

[ -f "$REL" ] || { echo "FAIL: no APK at $REL"; exit 1; }

# permissions: only the allow-list (plus the app's own signature-level receiver permission)
perms="$("$AAPT" dump permissions "$REL" | tr -d '\r' | sed -n "s/^uses-permission: name='\(.*\)'/\1/p")"
for p in $perms; do
  case " $ALLOWED_PERMS app.frosttech.keyboard.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION " in *" $p "*) ;; *) bad "permission $p is not on the allow-list";; esac
done
echo "$perms" | grep -q "INTERNET" && bad "INTERNET permission present"
[ "$fail" = 0 ] && ok "permissions: $(echo $perms | tr '\n' ' ')"

# backup off
"$AAPT" dump xmltree --file AndroidManifest.xml "$REL" | tr -d '\r' | grep -q "allowBackup(0x01010280)=false" && ok "allowBackup=false" || bad "allowBackup is not false"

# size
bytes=$(stat -c %s "$REL"); mb=$(awk "BEGIN{printf \"%.1f\", $bytes/1000000}")
awk "BEGIN{exit !($bytes <= $MAX_MB*1000000)}" && ok "APK ${mb} MB <= ${MAX_MB} MB" || bad "APK ${mb} MB is over ${MAX_MB} MB"


# the autocorrect test harness is debug-only: the release APK must not contain its receiver
unzip -p "$REL" classes*.dex 2>/dev/null | grep -aq "HarnessReceiver" && bad "the test harness is inside the release APK" || ok "no test harness in the release APK"
# only the phone's ABI in the release build
abis="$(unzip -l "$REL" | awk '/lib\/[^\/]+\//{split($4,a,"/"); print a[2]}' | sort -u | tr '\n' ' ')"
[ "$abis" = "arm64-v8a " ] && ok "native code: arm64-v8a only" || bad "native code ABIs: $abis"

# no network-capable code path in the manifest (no INTERNET means none, but make a stray exported provider/receiver visible)
# on-emulator: type a sentinel and make sure it is not in logcat (the debug build is the one on the emulator)
if [ "${FROST_EMU:-0}" = "1" ]; then
  A="$SDK/platform-tools/adb -s emulator-${FROST_EMU_PORT:-5560}"
  $A logcat -c
  $A shell am force-stop app.frosttech.testfield; $A shell am start -n app.frosttech.testfield/.MainActivity >/dev/null; sleep 4
  for _ in 1 2 3 4 5 6 7 8 9 10; do $A shell dumpsys input_method 2>/dev/null | grep -q mInputShown=true && break; sleep 1; done
  tap() { $A shell input tap $(( $1 * 12 / 10 )) $(( $2 * 12 / 10 )); }
  for k in "45 1410" "180 1680" "270 1680" "630 1545" "45 1410" "180 1680" "270 1680" "630 1545"; do tap $k; done # q z x j q z x j
  sleep 2
  field="$(MSYS_NO_PATHCONV=1 $A exec-out uiautomator dump /dev/tty 2>/dev/null)"
  echo "$field" | grep -qi "qzxjqzxj" && ok "the sentinel really reached the text field (so the log check below means something)" || bad "the sentinel did not reach the text field: the test typed nothing"
  log="$($A logcat -d 2>/dev/null)"
  echo "$log" | grep -qi "qzxjqzxj" && bad "the typed sentinel appears in logcat" || ok "typed sentinel not in logcat"
  echo "$log" | grep -q "FATAL EXCEPTION" && bad "a crash in logcat" || ok "no crash in logcat"
fi
[ "$fail" = 0 ] && echo "GATE PASSED" || echo "GATE FAILED"
exit $fail
