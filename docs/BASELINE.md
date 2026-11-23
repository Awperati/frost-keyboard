# Baseline: stock HeliBoard v4.2 (M0)

Measured 24 Nov 2026 on this PC. Stock = upstream tag v4.2 built unchanged with `./gradlew assembleDebug assembleRelease`, JDK 21, NDK 28.0.13004108, compileSdk 37.

How to reproduce: `frost/scripts/avd-start.sh` (hidden Pixel 8 emulator "frostkeys-pixel8", API 35, port 5560), install the debug APK and `testfield`, then `frost/scripts/baseline.sh helium314.keyboard.debug helium314.keyboard.latin.LatinIME`.

## Numbers

| Measure | Stock HeliBoard v4.2 | Target (PLAN section 3) | Note |
|---|---|---|---|
| Release APK, all four ABIs | 22.4 MB (21.3 MiB) | - | one APK for armeabi-v7a, arm64-v8a, x86, x86_64 |
| Release APK, arm64 only, English only | not built yet (M1) | <= 12 MB | Parts inside the stock APK (uncompressed): 33.4 MB of dictionaries for 18+ languages, 4.5 MB of code (dex), 3.1 MB resources, 1.4 MB native library for arm64. The English dictionary is 3.0 MB. So the 12 MB target looks reachable by dropping languages and ABIs; it is not proven until M1. |
| Permissions | READ_USER_DICTIONARY, WRITE_USER_DICTIONARY, READ_CONTACTS, RECEIVE_BOOT_COMPLETED, VIBRATE (plus its own internal one). **No INTERNET.** | VIBRATE only | The rule-2 check passes for INTERNET already. Strip the other four in M1. |
| Cold start (keyboard process stopped, then shown), emulator | 1.2 to 1.6 s over 5 runs (1628, 1580, 1589, 1312, 1202 ms) | p95 <= 250 ms on the phone | Includes `am start` and adb polling overhead (about 100 to 300 ms) and software rendering. Rough: only good for comparing builds on this emulator. The phone number comes later. |
| Frame times while typing 36 taps, emulator | median 42 ms, p90 97 ms, p95 105 ms, p99 1050 ms, 68 of 79 frames "janky" | 0 frames > 32 ms on the phone | The emulator draws in software (swiftshader), so this is not the phone. It is a regression guard only. |
| Memory (PSS) after typing, debug build | 72.8 MB total PSS | idle <= 60 MB, peak <= 90 MB | Debug build with all languages loaded lazily. The release build will be a bit lower; M1 measures it. |
| Crashes while measuring | none | 0 | |

## What the stock keyboard looks like (screenshot)

`docs/shots/baseline-stock-heliboard.png`: Material look, number hints on the top row, ?123 key, comma and period keys, no emoji key on the bottom row, a suggestion strip with three slots. Quite far from the iPhone layout, as expected.

## Findings that change the plan

1. **Spaces in a Windows path break `ndk-build`.** The repo lives in `C:\Users\User\Frost Technology\frost-keyboard`. The build only works through a drive letter without spaces. Use `subst K: "C:\Users\User\Frost Technology\frost-keyboard"` and build from `K:\` (`frost/scripts/build.sh` does this). The subst mapping is lost at reboot and is recreated by the script.
2. **`am force-stop` on the keyboard package switches the phone back to another keyboard.** The scripts enable and select the keyboard again after a stop.
3. **The emulator shows no on-screen keyboard while it believes a hardware keyboard exists.** The script sets `show_ime_with_hard_keyboard 1`.
4. **The push token cannot write `.github/workflows`.** Upstream's workflows were removed from this fork; builds run locally, as in the main Frost AI repository.
5. **HeliBoard asks that AI-written contributions are not sent upstream** (AI_USAGE.md). This is a private fork and nothing goes upstream, so the request does not bind us, and we respect it by not contributing back.

## Decision at the M0 gate

Keep the lean-fork plan. Evidence: the stock build is healthy (builds clean in under 4 minutes, no INTERNET permission, one 1.4 MB native engine), and the bulk of its size and startup cost sits in languages, dictionaries, extra permissions and a large settings tree, all strippable. The numbers that matter (frame time, latency, cold start) cannot be judged on a software-rendered emulator, so the first real reading on the Pixel 8 decides whether any module (for example the key painter) must be replaced. Until then nothing is replaced.
