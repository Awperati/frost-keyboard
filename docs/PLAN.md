# Frost Keyboard: plan (phase 1, no code yet)

Written 24 Nov 2026 by Builder "bugbust" for Top Dog. Revision 2 (24 Nov 2026): folds in the owner's answer. Status: DRAFT, waiting for the answers in section 11.

## Decisions (24 Nov 2026, relayed by Top Dog; the owner approved building it)

- Base: lean HeliBoard v4.2 fork, confirmed at the M0 gate (docs/BASELINE.md).
- Languages: **English (Australia) first**, then US and UK. The owner is Australian: the dictionary and spellings (colour, mum, arvo, and so on) must come first. Check in M1 whether HeliBoard ships an en-AU dictionary; if not, build one from the US and UK lists plus Australian words.
- Swipe typing: **not part of version 1.** A later milestone after v1 is solid (own decoder, section 4 M7).
- Name "Frost Keyboard", app id `app.frosttech.keyboard`. It is separate from "Frost Keys" (the password manager).
- Clipboard history: off by default.
- Test on the emulator first, then a debug APK by file.
- Keystore: generated on this PC at M9 (the first release), outside any repository, never printed; the path is given to Top Dog then so the owner can back it up.
- Private repo created: `Awperati/frost-keyboard`.

## 0. The owner's words

First ask: a keyboard for his Google Pixel 8 that "functions better than all the currently available keyboard applications", "incredibly functionally similar to the iPhone keyboard layout".

What falls short (his exact words): "auto correct, lack of general functionality and feel such as the ability to access special characters like holding 0 to get the degree symbol. etc. I want a functional copy of the iPhone keyboard layout just ported onto android, make it built with the most optimised and efficient codebase to ensure performance and stability".

So the priorities, in order:

1. **Autocorrect that behaves like iOS** (section 5).
2. **Every long-press special character iOS offers** (section 6).
3. **The iOS layout, proportions and page switching** (section 7).
4. **Performance and stability as hard, measured goals** (section 3).
5. Everything else (swipe typing, trackpad, haptics) after those.

## 1. Hard rules

| # | Rule | How it is enforced |
|---|------|--------------------|
| 1 | Match iPhone behaviour and layout only. Never Apple's art, fonts, icons or sounds. | Own key shapes, own icons, own font (the system font or an open one), own sound samples. A review step lists every asset and its source before a release. |
| 2 | No INTERNET permission. | The manifest declares none. A gate test reads the built APK with `aapt dump permissions` and fails on `INTERNET`, `ACCESS_NETWORK_STATE`, or any permission not on a short allow-list (VIBRATE). |
| 3 | Nothing typed is logged or sent. | No `Log.*` of text from the input path (a test greps for it; a debug-build test types a sentinel string and scans `logcat` and the app's files for it). `allowBackup=false`. No analytics, no crash reporter that carries text. Learned words stay on the phone. |
| 4 | Works as a Pixel 8 input method, Android 14+. | `minSdk 34`, current `targetSdk`. Tested on a Pixel 8 profile emulator (API 35) and on the phone. |
| 5 | Releases need the owner's OK. | No tag, no release, no GitHub repo until Top Dog relays his go. |

Geometry and behaviour are not copyrightable. Apple's artwork, fonts and sounds are. We copy the first and never the second.

## 2. The base: which code, and why (decided by numbers, not taste)

Numbers read from GitHub on 24 Nov 2026.

| | HeliBoard | FlorisBoard | AOSP LatinIME | From scratch |
|---|---|---|---|---|
| Repo | HeliBorg/HeliBoard | florisboard/florisboard | android.googlesource.com | none |
| Licence | GPL-3.0 (fork of OpenBoard, itself a fork of AOSP) | Apache-2.0 | Apache-2.0 | ours |
| Language | Kotlin + Java + native C++ dictionary engine | Kotlin, Jetpack Compose | Java + C++ | Kotlin + our own engine |
| Activity | pushed 15 Nov 2026, release v4.2 (12 Oct 2026) | pushed 18 Nov 2026, newest v0.6.0-alpha02 (Jan 2026) | not a product | n/a |
| Autocorrect engine | The proven AOSP native engine: binary dictionary, key-proximity matching, next-word prediction, personal dictionary, backspace-undo | Own, simpler, younger | The same engine | Must be written or embedded |
| Key rendering | Canvas views, hand-tuned, no layout pass per key (fast) | Compose (slower to tune for touch latency) | Same as HeliBoard | Ours |

### Decision: a LEAN FORK of HeliBoard v4.2, with a measured strip-down

Justification against the owner's two top needs:

- **Autocorrect quality.** The hard part of autocorrect is the dictionary format, the proximity-weighted matching and the ranking. HeliBoard carries the best open engine for that, in native C++ over a memory-mapped dictionary, which is also the fastest design available (no parsing at start, no heap for the word list). iOS-like behaviour is mostly a POLICY layer on top (when to correct, how sure, undo, learning), and that is the part we write and test (section 5). Writing a new engine from scratch would cost months and would be worse and slower for a long time.
- **Performance and stability.** The key view and the native engine are already the optimised hot path. What costs HeliBoard size, start time and surface for bugs is everything around it: dozens of settings screens, many layouts and languages, themes, gesture-data gathering, clipboard history, emoji dictionaries, an old-style preference system. We strip all of that and keep the hot path.

A from-scratch Kotlin build with a native engine would still need the AOSP native engine (so it would reuse the same code), and would rewrite only the view layer, which is the part that is already fast. It would add risk and delay, not speed.

**What "lean" means (the strip list, done in milestone M1, each item removed or switched off only if the numbers allow):**

- Languages and layouts other than English (US, UK) at launch; layouts stay data files so languages return later without code.
- Theme engine reduced to one iOS-like light and dark pair that follows the system.
- Gesture-data gathering, emoji-search dictionary download paths, any code path touching the network, backup/restore of settings, the large settings tree (kept: sound, haptics, one-handed side, swipe typing on/off, autocorrect strength, learned-words list with reset).
- Clipboard history off by default (see question 6); removable if unused.

**Build discipline for "most optimised and efficient":**

- `arm64-v8a` only (the Pixel 8 is arm64); R8 full mode, resource shrinking, no unused dictionaries or locales.
- Baseline Profile and Startup Profile generated and shipped (cuts cold start).
- No Jetpack Compose in the keyboard view path. Settings is a separate small activity, never loaded while typing.
- No allocation in `onDraw` or touch handling (checked with an allocation test); no coroutines or reflection on the hot path.
- One background thread for suggestions, with cancellation: a new key press cancels the previous lookup. The UI thread never waits for it.
- No services, jobs, alarms or wakelocks. When the keyboard is hidden it uses 0 % CPU (checked with `dumpsys cpuinfo`).
- `StrictMode` on in debug builds; any disk or network on the main thread fails the test.

**Decision gate in M0:** before anything is stripped, stock HeliBoard v4.2 is measured on the same Pixel 8 profile emulator (and on the phone when allowed) for every number in section 3. If the stripped fork cannot get within the targets, we replace the module that misses (for example the key painter) and keep the engine. The numbers decide, and they are written into `docs/BASELINE.md`.

The licence stays GPL-3.0 (a fork of a GPL-3.0 project). That is fine for an app we give to one person. FlorisBoard (Apache-2.0) is the fallback only if HeliBoard fails the gate.

## 3. Performance and stability targets (hard)

Reference device: Pixel 8 (Tensor G3, 120 Hz, 1080 x 2400). Targets are for the phone; the emulator gives a rough check and a regression guard. "p95" means 95 % of samples are at or under the number. These are targets set before measuring: M0 replaces them with a measured baseline and we only ever move them down (stricter), never up.

| Measure | Target | How it is measured |
|---|---|---|
| Key press to key popup drawn | p50 <= 8 ms, p95 <= 16 ms (one frame at 60 Hz, two at 120 Hz) | Touch-to-draw timestamps (`MotionEvent.eventTime` to the next frame's present time, via `FrameMetrics`/Perfetto trace) over 500 presses |
| Key press to character in the editor | p95 <= 20 ms | `commitText` timestamp against `eventTime` |
| Suggestion bar updated after a key | p95 <= 30 ms, never on the UI thread | Same trace |
| Dropped frames while typing 10 keys per second for 60 s | 0 frames over 32 ms; under 1 % over 16 ms | `gfxinfo` / `FrameMetrics` |
| Cold start (process dead, first time the keyboard is shown, to first drawn frame) | p95 <= 250 ms | `adb shell am` + trace, 30 runs |
| Warm show (keyboard already loaded) | p95 <= 60 ms | Trace |
| Memory, idle with English loaded | PSS <= 60 MB; peak while typing or swiping <= 90 MB | `dumpsys meminfo` after a typing script |
| APK size (release, arm64 only) | <= 12 MB | File size in the gate; fails the gate if it grows over the number |
| Battery | 0 % CPU hidden; no wakeups | `dumpsys cpuinfo`, `dumpsys batterystats` after an hour idle |
| Stability: input-logic fuzz | 0 crashes in 10 million random events (JVM fuzz of the input logic, seeded and reproducible) | Fuzz test in the gate (smaller seed count), full run nightly |
| Stability: device fuzz and soak | 0 crashes, 0 ANRs in a 1-hour random touch fuzz and a 24-hour scripted typing soak on the emulator; memory growth <= 5 MB over the soak | UiAutomator fuzz, `dumpsys meminfo` delta, `logcat` scan for `FATAL EXCEPTION` and `ANR` |
| Stability: life-cycle churn | 0 crashes while switching apps, field types, rotation, fold of window size, split screen, IME switching, 1,000 times | Scripted test |

Rule: a push that makes any number worse than its recorded baseline by more than 5 % fails the gate.

## 4. Milestones

Each ends with a gate: unit tests, instrumented tests on the hidden emulator, the privacy checks (rules 2 and 3), the performance numbers (section 3) and screenshots in `docs/shots/`. The full test run must be at 0 failed on the exact commit before any push; a flaky test counts as red.

| M | Goal | Done when |
|---|------|-----------|
| M0 | Setup and baseline: private repo (after go), fork at v4.2, our app id and icon, local and CI build, the Pixel 8 profile emulator, hidden test script, `docs/BASELINE.md` with every section 3 number for stock HeliBoard, and the keep-or-replace decision. | `assembleDebug` and `assembleRelease` succeed; the keyboard can be enabled and typed in on the emulator; baseline measured and written down. |
| M1 | Lean and private: strip list (section 2), privacy tests, size and start-time work (profiles, R8). | APK, start time and RAM at or under target; the permission and sentinel-text tests pass. |
| M2 | The autocorrect test harness and its stock baseline (section 5): typo set, clean set, undo and learning scenarios, the owner's real examples. | Harness runs in the gate in under 2 minutes (JVM, calling the engine directly) plus a small end-to-end subset on the emulator; stock numbers recorded. |
| M3 | iOS layout and the full long-press map (sections 6 and 7), light and dark. | Every long-press entry has a passing test; the layout geometry test passes; screenshot set committed. |
| M4 | Autocorrect policy (section 5): conservative correction on space, backspace-undo, learning, the three-slot bar with the quoted as-typed slot, contractions, field-type rules. | Section 5 targets met on the harness, then on the owner's own failure list. |
| M5 | Behaviours: double-space full stop, auto-caps, shift (tap, double tap, slide), 123 slide, backspace repeat, return key variants, hold-space trackpad, one-handed mode, our own haptics and sounds. | One instrumented test per behaviour. |
| M6 | Fuzz and soak (section 3), performance tuning to the targets. | All section 3 numbers met on the emulator, then on the phone. |
| M7 | Swipe typing with our own decoder (question 3: only if the owner wants it). | On recorded swipes the intended word is in the top 3 at least 95 % of the time and decode takes under 50 ms. |
| M8 | Daily-driver trial on the Pixel 8 (after his OK), fix his list. | He says it replaces his keyboard. |
| M9 | Release pipeline: signed arm64 APK, GitHub release, Obtainium. | Needs his OK per release (rule 5). |

Autocorrect (M2, M4) comes before swipe typing. The owner did not ask for swipe typing; it is optional (question 3).

## 5. Autocorrect: behave like iOS, and measure it

### 5.1 The behaviour to build (policy on top of the engine)

1. **Conservative.** A word is changed only when it is not in the dictionary (or is far rarer than a close candidate), the best candidate beats the second by a clear margin, and the edit is a likely typing slip (key-proximity weighted: a neighbouring key, a swap of two letters, one missing or extra letter, a lost double letter, a missing apostrophe). When unsure, leave the word alone and offer the candidates in the bar.
2. **Corrects on space or punctuation, never mid-word.** The word being typed is shown in the bar as the middle slot, with the likely correction on its side; space applies the highlighted one.
3. **Backspace right after a correction undoes it** and puts back exactly what was typed, with the cursor where it was. The undone correction is remembered as a veto: the same typed word is not auto-corrected to the same word again.
4. **Three-slot bar,** with the typed word in quotes when it is not a known word, and next-word prediction after a space.
5. **Learns words you keep.** A word you commit unchanged twice, or one whose correction you undo once, joins the learned words. Learned words are used for ranking and no longer corrected. A list in settings shows them, each deletable, with a reset. Stored in the app's private storage only.
6. **Contractions and capitals.** dont, im, cant, etc. become don't, I'm, can't; a lone "i" becomes "I"; sentence starts are capitalised (auto-caps, section 7).
7. **Never corrects** inside password, email address, URL or numeric fields; words containing digits or `@` or `/`; ALL-CAPS words; capitalised words that look like names when the dictionary does not know them; or anything while the user is in a field that asks for no suggestions (`TYPE_TEXT_FLAG_NO_SUGGESTIONS`, `TYPE_TEXT_VARIATION_PASSWORD`, `VISIBLE_PASSWORD`, `URI`, `EMAIL_ADDRESS`).
8. **Context.** The previous word ranks candidates (the engine's bigram model).

### 5.2 How it is measured: fixed test sets, before and after

Four fixed sets. Their words and seeds are committed, so every run is repeatable.

| Set | What it is | Source |
|---|---|---|
| A. Typo set | About 10,000 words with one typing slip each, in sentences, plus a smaller set with two slips | Clean sentences from a public-domain or permissively licensed corpus; slips generated by a noise model that uses the keyboard's own key geometry (neighbour-key substitution most often, then omission, insertion, swap, lost double letter, missing apostrophe, wrong case). The model's rates are written in the repo. |
| B. Clean set | The same sentences untouched, plus hard clean words: names, brands, slang (gonna, ok, lol), hyphenated words, contractions, numbers with units, URLs, emails, code-like tokens | Same corpus plus a hand-written list |
| C. Scenario tests | Undo exactness, learning (type a new word twice, then it is left alone), veto (undo once, the same correction does not return), mid-sentence edits, field types where nothing may be corrected | Written by us |
| D. The owner's list | Every real failure he sends (typo, what the other keyboard did, what he expected) | The owner, through Top Dog |

Metrics, each reported overall and per error class, for stock HeliBoard v4.2 (BEFORE) and for ours (AFTER):

- **Correction rate (CR):** typo words committed as the intended word, divided by all typo words.
- **Miscorrection rate:** typo words changed to a wrong word.
- **False-correction rate (FCR):** clean words changed (set B). This is the number that makes a keyboard annoying.
- **Bar hit rate:** the intended word is among the three suggestions.
- **Undo exactness:** after a backspace-undo the text is exactly what was typed (must be 100 %).
- **Learning scenarios passed** (must be 100 %).

Targets (set before measuring, then tightened by M2's baseline): FCR at or under 0.3 % on set B and never worse than stock; CR at or above 85 % on single-slip typos and never worse than stock in any class; miscorrection rate under 3 %; undo exactness and scenario tests 100 %; every item on the owner's list (set D) fixed or explained.

Two levels of test: a fast JVM harness that calls the engine and the policy directly (the whole 10,000-word run in under two minutes, in every gate), and a small end-to-end subset typed through the real keyboard on the emulator to prove the wiring.

### 5.3 Australian words (owner is Australian; base dictionary is en-GB)

The stock baseline (docs/BASELINE.md, M2) changed clean words like smoko, ute, esky, tradie, bogan, bottlo and thx. The fix is a shipped list, `app/src/main/assets/frost/au-words.txt` (about 100 words: Australian slang, shop and place names, text-speak, brands). Status: M3 has the list and a format test (`AuWordsTest`); the autocorrect harness already types every word on it as a clean word. M4 loads the list as known words (never corrected, used for ranking and suggestions) and the harness must then report 0 changes on it. Words the owner uses that are missing are added to the list, never to code.

## 6. The long-press map (every key)

Hold a key; a popup shows the options in order; slide to one and release to insert it; release without sliding inserts the key itself. The hold delay is a setting, default 400 ms (to be tuned to feel the same as the owner's iPhone).

The full map lives in one data file, `app/src/main/assets/longpress-en-US.json`, and every row below is a test (section 6.3). **Confidence** says how sure I am the iOS map has that exact entry: H = I am sure, M = I believe so, V = to verify on a real iPhone. Apple does not publish the list, so the owner (or anyone with an iPhone) will tick off the V and M rows in a checklist generated from this table (question 2). Entries that exist on iOS and are missing here are added when found; the test counts rows, so a new row is a new test.

### 6.1 Letters (US English)

| Key | Options in order | Conf. |
|---|---|---|
| a | à á â ä æ ã å ā | H |
| c | ç ć č | H |
| e | è é ê ë ē ė ę | H |
| i | î ï í ī į ì | H |
| l | ł | H |
| n | ñ ń | H |
| o | ô ö ò ó œ ø ō õ | H |
| s | ß ś š | H |
| u | û ü ù ú ū | H |
| y | ÿ | H |
| z | ž ź ż | H |
| all other letters | no popup | H |

On the shifted page, each option is the capital form (À Á ...), and ß becomes ẞ only where iOS does (V).

### 6.2 Numbers and symbols (US English)

| Key (page) | Options in order | Conf. |
|---|---|---|
| 0 (numbers) | ° | H |
| 1 to 9 (numbers) | none (superscripts and fractions: V, add if iOS has them) | V |
| - (numbers) | – — • | H |
| / (numbers) | none | V |
| : ; ( ) | none | V |
| $ (numbers) | ¢ £ € ¥ ₩ ₽ | H (the exact order: V) |
| & (numbers) | § | M |
| @ (numbers) | none | V |
| . (numbers) | … | H |
| , (numbers) | none | V |
| ? (numbers) | ¿ | H |
| ! (numbers) | ¡ | H |
| ' (numbers) | ` ‘ ’ | H (order: V) |
| " (numbers) | „ “ ” » « | H (order: V) |
| % (symbols) | ‰ | M |
| = (symbols) | ≠ ≈ | M |
| + (symbols) | ± | M |
| < (symbols) | ≤ « ‹ | M |
| > (symbols) | ≥ » › | M |
| [ ] { } # ^ * _ \ | ~ € £ ¥ • (symbols page keys) | none unless V says so |
| . on the letters page (when a field asks for a web address) | .com .net .org and similar | V |
| space | hold = trackpad (section 7) | H |
| emoji / globe | tap and hold actions (section 7) | H |
| shift, delete, return | hold delete repeats and speeds up; hold return: none | H |

Smart quotes: typing " or ' in text inserts the curly form by context (opening after a space, closing after a letter), as iOS does, with a setting to turn it off.

### 6.3 Tests for every entry

- **Table test (JVM):** the JSON parses; every key named exists in the layout; no duplicate option on a key; every option is a single Unicode code point sequence; the popup order equals the table row.
- **Per-entry instrumented test (emulator):** for each row and each option, long-press the key, slide to that option, release, and read the editor: it must contain exactly that character. About 140 generated tests from the table. Also: release without sliding inserts the key itself; a quick tap never opens the popup; the popup stays on screen for keys at the left and right edge; the first option is highlighted only when the finger is over it.
- **Shifted-page test:** the same for capitals.
- **Checklist for the owner:** a generated page listing every V and M row for him to confirm on his iPhone; answers become changes to the JSON and the tests follow.

## 7. The layout, proportions and page switching

Key sizes are written in "key units": 1 u = the width of one letter key. All measures are scaled from the real width of the screen so they hold on the Pixel 8 and in landscape. The numbers below are my estimates of the iPhone portrait layout; M3 replaces them with measured values from screenshots of the owner's own iPhone (question 2), then the geometry test locks them in.

| Item | Spec (approximate, to be measured) |
|---|---|
| Letter rows | Row 1: 10 keys. Row 2: 9 keys, centred (half a key of space each side). Row 3: shift, 7 letters, delete; shift and delete are about 1.3 u wide each |
| Key | 1 u wide, about 1.3 u tall, small rounded corners, gap about 0.17 u between keys in a row and about 0.25 u between rows |
| Bottom row | 123 (about 1.3 u), emoji (about 1.3 u), space (fills the rest, about 4.5 u), return (about 2.5 u). A globe key appears next to 123 only when more than one keyboard is enabled (Android's `shouldOfferSwitchingToNextInputMethod`) |
| Suggestion bar | One row above the keys, three equal slots with thin dividers, the middle one the likely word |
| Pop-up on press | The letter enlarged above the key, wider than the finger, disappears on release |
| Pages | Letters (ABC), numbers (123), symbols (#+=), emoji |
| Key colours | Our own, flat: light keys for letters, a darker shade for function keys; dark mode inverted. Follows the system setting |

Page switching:

- On the letters page the bottom-left key says **123**; tap goes to numbers.
- On the numbers page the third row starts with **#+=** (symbols) and the bottom-left key says **ABC** (back to letters).
- On the symbols page the third row starts with **123** (back to numbers).
- Hold **123**, slide to a symbol and release: types that symbol and returns to letters (as on iOS). This is the "123 slide".
- After a space or a return typed from the numbers page, the keyboard returns to letters when iOS does (a setting).
- Emoji key: tap opens the emoji page (categories, recents, skin tones); a key at the bottom switches back to ABC.
- Globe (when shown): tap switches to the next keyboard; hold opens the keyboard picker.
- **Shift:** tap is one capital; double tap is caps lock (the key shows it); hold shift and slide to a letter is one capital then back. **Auto-caps:** at the start, after `. ? !` and a space, after a newline, and for a lone "i".
- **Double space** gives a full stop and a space, and capitalises next.
- **Hold space** turns the keys blank and the finger moves the cursor; release ends it.
- **One-handed:** hold the emoji or globe key to move the keyboard left or right; an arrow on the free side brings it back.
- **Return** shows the label the field asks for (return, go, search, send, done, next).

Layout tests: a geometry test checks every key's size and position against the numbers in the layout file (so the proportions cannot drift); a "typing a sentence on every page" test; a page-switching test for every arrow in the list above; screenshots in light and dark.

## 8. Haptics and sounds

Haptics use `HapticFeedbackConstants.KEYBOARD_TAP` / a light `VibrationEffect` tick (the Pixel 8 motor is good). Sounds are our own short clicks, generated by us or CC0, with three kinds (letter, delete, space/return), off by default as on iOS unless the owner says otherwise. No Apple sounds.

## 9. Test approach

- **Unit tests (JVM):** layouts parse, the long-press table, the decoder, the double-space and auto-caps rules, the autocorrect policy and harness (section 5), the privacy greps. Fast, in every gate.
- **Emulator tests, hidden:** an AVD "Pixel 8" (API 35) started with `-no-window -no-audio -no-boot-anim -gpu swiftshader_indirect`, so it never opens a window or takes focus from the owner's desktop. Instrumented tests (AndroidX Test and UiAutomator) enable the IME, focus a test `EditText`, send touches, and read the text. Screenshots with `adb exec-out screencap`, never of the host screen. This PC already has an Android SDK, emulator and JDK; the plan makes its own AVD and leaves the existing one ("frostnav", another project) alone.
- **Performance and fuzz:** section 3, run on the emulator in the gate (short) and nightly (long), and on the phone before a release.
- **Real device:** USB debugging on the Pixel 8 only when the owner agrees. Otherwise he installs the APK himself.
- **Gate rule:** the full test run at 0 failed on the exact commit before any push; flaky equals red.

## 10. Getting the APK to the owner

1. A private GitHub repository `frost-keyboard` under his account, created only after his go.
2. Release builds are signed with a keystore generated once on this PC, kept outside the repository and never printed. He must back it up: Android refuses an update signed with another key, and Obtainium relies on a stable signature.
3. GitHub Releases hold the APK per version tag. Obtainium on the Pixel 8 points at the private repo (needs a GitHub token with read access to that one repo; he adds it in Obtainium himself, we never see it).
4. Every tag and release needs his OK through Top Dog (rule 5). Debug builds reach his phone by file only until then.

## 11. Questions for the owner (each with my recommendation)

1. **Autocorrect examples.** Send 5 to 10 real cases: what you typed, what the other keyboard did, what you wanted. *Recommendation:* yes; they become set D and decide what is tuned first.
2. **An iPhone to measure and tick off.** The long-press map (section 6) and the proportions (section 7) are from memory and need a check against a real iPhone. Can you send four screenshots (letters, shifted, 123, #+=) and tick the V and M rows in a short checklist? *Recommendation:* yes; without it the map may miss entries and the proportions stay estimates.
3. **Swipe typing (QuickPath).** You did not mention it. Do you want it? It is the most expensive part (our own decoder, M7), because HeliBoard's version needs a closed Google library we cannot ship. *Recommendation:* leave it out of version 1; add it after autocorrect and the layout feel right.
4. **Base = lean HeliBoard fork, decided at the M0 gate.** OK? *Recommendation:* yes (section 2). If the baseline numbers say its view layer cannot meet the targets, I replace that module and keep the engine.
5. **Languages at launch.** *Recommendation:* English (US and UK) only; more later as layout files.
6. **Clipboard history.** *Recommendation:* off by default and removable, since it stores what you copy.
7. **Name and app id.** *Recommendation:* "Frost Keyboard", `app.frosttech.keyboard`. Is this the project the group calls "Frost Keys"?
8. **How to test on the phone.** *Recommendation:* emulator first (M0 to M6), then you install a debug APK by file for the M8 trial; USB debugging only if you want me to.
9. **Keystore.** I generate it here, outside any repository; you keep a backup. OK? *Recommendation:* yes, before the first release.
10. **The private GitHub repo.** *Recommendation:* wait for your go (as instructed); local work in `C:\Users\User\Frost Technology\frost-keyboard` can start at M0 before that.

## 12. What was checked and what was assumed

Checked: licences, activity and release dates from the GitHub API; HeliBoard's README (closed-source glide library, one-handed mode, clipboard, emoji search, GPL-3.0); this PC has an Android SDK, an emulator and a Java 21/25 JDK.

Assumed, not verified:

- The iPhone behaviours and every long-press entry are from general knowledge, which is why section 6 carries a confidence column.
- The iPhone proportions in section 7 are estimates.
- The Pixel 8 screen size and density (1080 x 2400, about 420 dpi).
- All section 3 targets are set before any measurement, as targets, not baselines.
- That HeliBoard v4.2 builds cleanly on this PC with the installed tools, and how large it is stock (M0 proves both).
- That the AOSP engine's undo and personal-dictionary hooks are usable for our policy without changing the native code (M2 will show).
