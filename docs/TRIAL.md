# Frost Keyboard: the trial on your Pixel 8 (M8)

This is a debug build for you to try as your daily keyboard. It is **not** signed for release (that is M9). It installs next to your current keyboard and changes nothing else; you can switch back at any moment.

## Privacy, in one line
The app has no internet permission, so nothing you type can leave the phone. Typed text is never written to a log. What it learns (words you use) stays in the app's own storage on the phone.

## Install (about 3 minutes)
1. Get the APK onto the phone (file named `FrostKeyboard-trial-<commit>.apk`; Top Dog gives you the file and its SHA-256 to compare).
2. Open it from Files. Android asks to allow installs from that app: allow it once, install.
3. Settings > System > Keyboard > On-screen keyboard > Manage on-screen keyboards: switch **Frost Keyboard** on.
4. Open any text box, tap the keyboard icon at the bottom right of the screen (or the globe key), choose **Frost Keyboard**.
5. To go back: the same picker, choose Gboard. To remove: uninstall the app like any other.

## Ten things to try (this is the list you asked for)
| # | Try | You should see |
|---|-----|----------------|
| 1 | Hold `0` on the numbers page | `°` |
| 2 | Hold `e`, `a`, `o`, `u`, `n`, `c` | the accents of the iPhone (è é ê ë ē ė ę ...) |
| 3 | Hold `-`, `$`, `.`, `?`, `!`, `"`, `'` | dashes and bullet, currency signs, `…`, `¿ ¡`, quotes |
| 4 | Type `dont`, `im`, `cant`, then space | `don't`, `I'm`, `can't` |
| 5 | Type `teh` then space, press backspace once | `the`, then `teh` back, and it stays `teh` the next time |
| 6 | Type a word with one wrong key (`wprd`) | the right word is in the middle of the bar; the word you typed is shown quoted on the left |
| 7 | Type `arvo`, `servo`, `brekky`, `smoko`, `ute` | left alone, never changed |
| 8 | Two spaces after a word | full stop and one space, next letter capital |
| 9 | Tap shift twice | caps lock; tap once to turn it off |
| 10 | Hold the space bar and drag | the cursor moves |

## When something is wrong
Write down, in a message to Top Dog, for each problem: **what you typed, what you expected, what you got, and in which app**. That is all I need. Please do not screenshot passwords or private messages. Autocorrect failures are the most useful ones: each becomes a permanent test.

## What is not in this build
Swipe typing: the keyboard has a basic swipe setting from the original project, but it is untested and untuned here (you did not ask for it), so do not judge the keyboard by it. Haptics and key sounds are off by default.

## For whoever builds the file
`bash frost/scripts/trial-apk.sh` builds it and writes `dist/FrostKeyboard-trial-<commit>.apk` with its size and SHA-256. Run it only on a green commit. The owner installs it himself; nothing is sent to the phone from here.

## Which test guards each item (for the builders)
| # | Test |
|---|------|
| 1, 2, 3 | `FrostLayoutTest`: `lettersHaveExactlyTheIphonePopups`, `numbersPageHasTheIphoneRowsAndPopups`, `everyMapEntryIsCleanText` |
| 4 | device harness must-correct list (28 cases, `frost/scripts/autocorrect.sh`); the engine cannot load on the JVM |
| 5 | `InputLogicTest`: `revert autocorrect on delete`, `undoing an autocorrect teaches the typed word`; device: `frost/scripts/veto-check.sh` |
| 6 | `FrostBarTest` (quotes), device screenshot `docs/shots/veto-m15-typed.png` |
| 7 | `AuWordsTest` (list format and owner words), device harness (0 clean words changed) |
| 8 | `InputLogicTest`: double-space tests, auto-caps tests |
| 9 | `FrostShiftTest` |
| 10 | `InputLogicTest`: space-bar swipe moves the cursor; device: `frost/scripts/m5-check.sh` |
