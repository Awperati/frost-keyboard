#!/usr/bin/env bash
# Runs the autocorrect harness (app/src/debug/.../Harness.kt) inside the keyboard on the hidden emulator and prints the numbers.
# Usage: frost/scripts/autocorrect.sh [words] [seed] [levels]     e.g.  frost/scripts/autocorrect.sh 3000 7 0.24,0.65,0.9
# Output: a summary table, and the full JSON in docs/autocorrect/<tag>.json when a tag is given as the 4th argument.
set -u
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
A="$SDK/platform-tools/adb -s ${FROST_SERIAL:-emulator-${FROST_EMU_PORT:-5560}}"
P="${FROST_PKG:-app.frosttech.keyboard.debug}"
N="${1:-3000}"; SEED="${2:-7}"; LEVELS="${3:-0.24,0.65,0.9}"; TAG="${4:-}"
export MSYS_NO_PATHCONV=1
$A shell ime enable "$P/helium314.keyboard.latin.LatinIME" >/dev/null; $A shell ime set "$P/helium314.keyboard.latin.LatinIME" >/dev/null
$A shell am force-stop app.frosttech.testfield; $A shell am start -n app.frosttech.testfield/.MainActivity >/dev/null
for _ in $(seq 1 20); do $A shell dumpsys input_method 2>/dev/null | grep -q mInputShown=true && break; sleep 1; done
$A shell run-as "$P" rm -f files/harness-result.json
$A shell am broadcast -a app.frosttech.keyboard.HARNESS -n "$P/helium314.keyboard.latin.frost.HarnessReceiver" --ei n "$N" --ei seed "$SEED" --es levels "$LEVELS" --es margins "${FROST_MARGINS:-}" --es slip "${FROST_SLIP:-0}" --es amb "${FROST_AMB:-}" >/dev/null
for _ in $(seq 1 600); do
  out="$($A exec-out run-as "$P" cat files/harness-result.json 2>/dev/null)"
  case "$out" in "{"*) break;; esac
  sleep 2
done
[ -n "${out:-}" ] || { echo "no result"; exit 1; }
echo "$out" | grep -q '"error"' && { echo "$out"; exit 1; }
if [ -n "$TAG" ]; then mkdir -p "$(dirname "$0")/../../docs/autocorrect"; echo "$out" > "$(dirname "$0")/../../docs/autocorrect/$TAG.json"; fi
echo "$out" | node -e '
let s="";process.stdin.on("data",d=>s+=d).on("end",()=>{const j=JSON.parse(s);
console.log("dictionary words:",j.dictionaryWords," typo words per level:",j.levels[0].typoWords," clean words:",j.levels[0].cleanWords);
console.log("Australian words the engine does not know:",(j.auWordsUnknownToEngine||[]).length,(j.auWordsUnknownToEngine||[]).join(" "));
const m=j.marginPercentPerLevel||[];console.log("margin%     confidence  threshold  correct%  miscorrect%  left-alone%  in-bar%  false-correction%");
j.levels.forEach((l,i)=>console.log(String(m[i]).padEnd(11),String(l.confidence).padEnd(11),String(l.threshold.toFixed(3)).padEnd(10),String(l.correctionRatePct).padEnd(9),String(l.miscorrectionRatePct).padEnd(12),String(l.leftAlonePct).padEnd(12),String(l.barHitPct).padEnd(8),l.falseCorrectionRatePct));
if(j.mustCorrect)console.log("must-correct cases (contractions, capital I, common misspellings):",j.mustCorrect.right+"/"+j.mustCorrect.total,"misses:",j.mustCorrect.misses.join(" | "));
j.levels.forEach((l,i)=>{if(l.ambiguousTypos){const a=l.ambiguousTypos,u=l.unambiguousTypos,p=(x,y)=>y?(100*x/y).toFixed(1):"-";console.log("margin",m[i],"amb-margin",(j.ambMarginPerLevel||[])[i],"| ambiguous typos",a.total,"right",p(a.right,a.total)+"%","wrong",p(a.wrong,a.total)+"%","left",p(a.left,a.total)+"% | unambiguous",u.total,"right",p(u.right,u.total)+"%","wrong",p(u.wrong,u.total)+"%","left",p(u.left,u.total)+"%")}});
j.levels.forEach((l,i)=>{if(l.suggestMs)console.log("suggestion query time, level",i,": p50",l.suggestMs.p50,"ms p95",l.suggestMs.p95,"ms max",l.suggestMs.max,"ms ("+l.suggestMs.queries+" queries)")});
const c=j.contextPerLevel||[];c.forEach((x,i)=>console.log("with a previous word, margin",m[i],": typos",x.typos,"| no context right/wrong/left",x.noContext.right,x.noContext.wrong,x.noContext.left,"| with context",x.withContext.right,x.withContext.wrong,x.withContext.left));
});'
