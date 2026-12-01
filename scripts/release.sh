#!/usr/bin/env bash
# Builds the signed release APK, checks who signed it, and (only with --publish) puts it on GitHub for Obtainium.
#
# Usage (from anywhere):  scripts/release.sh [versionName [versionCode]] [--publish] [--notes "text"]
#   no version given    the version in app/build.gradle.kts if it has no tag yet, otherwise versionCode +1 and the last number of versionName +1
#   versionName given   versionCode is bumped by 1 unless given too
#   --publish           commits the version change, pushes the branch, tags v<versionName>, creates the GitHub release with the APK
# Needs ~/.config/frost-keyboard/signing.properties. If ~/.config/frost-keyboard/cert-sha256.txt exists the APK must match it
# (--publish refuses to run without that file). Passwords are read by Gradle only; this script never reads or prints them.
set -euo pipefail

REPO=Awperati/frost-keyboard
CONF="$HOME/.config/frost-keyboard"
GRADLE_FILE=app/build.gradle.kts
die() { echo "release.sh: $*" >&2; exit 1; }

NAME="" CODE="" PUBLISH=0 NOTES=""
while [ $# -gt 0 ]; do
  case "$1" in
    --publish) PUBLISH=1 ;;
    --notes) [ $# -ge 2 ] || die "--notes needs a text"; NOTES="$2"; shift ;;
    -h|--help) sed -n '2,10p' "$0"; exit 0 ;;
    -*) die "unknown option $1" ;;
    *) if [ -z "$NAME" ]; then NAME="${1#v}"; elif [ -z "$CODE" ]; then CODE="$1"; else die "too many arguments"; fi ;;
  esac
  shift
done

cd "$(dirname "$0")/.."
[ -f "$CONF/signing.properties" ] || die "signing.properties missing: expected $CONF/signing.properties"
if [ -f "$HOME/.local/android/env.sh" ]; then . "$HOME/.local/android/env.sh"; fi
[ -n "${ANDROID_HOME:-}" ] || die "ANDROID_HOME is not set"
APKSIGNER="$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1)"
[ -n "$APKSIGNER" ] || die "apksigner not found under $ANDROID_HOME/build-tools"

# versions
read_code() { sed -n 's/^ *versionCode = \([0-9][0-9]*\).*/\1/p' | head -1; }
read_name() { sed -n 's/^ *versionName = "\([^"]*\)".*/\1/p' | head -1; }
OLD_CODE="$(read_code < "$GRADLE_FILE")"; OLD_NAME="$(read_name < "$GRADLE_FILE")"
[ -n "$OLD_CODE" ] && [ -n "$OLD_NAME" ] || die "cannot read the version from $GRADLE_FILE"

git fetch --quiet --tags origin || die "cannot fetch tags from origin"
tagged() { git rev-parse -q --verify "refs/tags/v$1" >/dev/null; }
# highest versionCode of any released (tagged) version
RELEASED_CODE=0
for t in $(git tag -l 'v*'); do
  # upstream HeliBoard tags are in this history too; only tags of our app count
  src="$(git show "$t:$GRADLE_FILE" 2>/dev/null || true)"
  case "$src" in *'applicationId = "app.frosttech.keyboard"'*) ;; *) continue ;; esac
  c="$(printf '%s\n' "$src" | read_code)"
  if [ -n "$c" ] && [ "$c" -gt "$RELEASED_CODE" ]; then RELEASED_CODE="$c"; fi
done

if [ -z "$NAME" ]; then
  if tagged "$OLD_NAME"; then
    last="${OLD_NAME##*.}"
    case "$last" in ''|*[!0-9]*) die "cannot bump versionName $OLD_NAME, give the new one" ;; esac
    NAME="${OLD_NAME%"$last"}$((10#$last + 1))"
  else
    NAME="$OLD_NAME"
  fi
fi
if [ -z "$CODE" ]; then
  if [ "$NAME" = "$OLD_NAME" ] && [ "$OLD_CODE" -gt "$RELEASED_CODE" ]; then CODE="$OLD_CODE"; else CODE=$((OLD_CODE + 1)); fi
fi
[[ "$NAME" =~ ^[0-9]+(\.[0-9]+)*(-[A-Za-z0-9.]+)?$ ]] || die "bad versionName: $NAME"
[[ "$CODE" =~ ^[1-9][0-9]*$ ]] || die "bad versionCode: $CODE"
[ "$CODE" -gt "$RELEASED_CODE" ] || die "versionCode $CODE is not above the released $RELEASED_CODE"
[ "$CODE" -ge "$OLD_CODE" ] || die "versionCode $CODE is below the current $OLD_CODE"
tagged "$NAME" && die "tag v$NAME already exists"

if [ "$PUBLISH" = 1 ]; then
  [ -f "$CONF/cert-sha256.txt" ] || die "--publish needs $CONF/cert-sha256.txt (the expected certificate)"
  BRANCH="$(git symbolic-ref --short -q HEAD)" || die "--publish needs a branch, not a detached HEAD"
  command -v gh >/dev/null || PATH="$HOME/.local/bin:$PATH"
  gh auth status >/dev/null 2>&1 || die "gh is not logged in"
  # the only change allowed in the tree is the version itself (left by an earlier run without --publish)
  [ -z "$(git status --porcelain -- . ":!$GRADLE_FILE")" ] || die "uncommitted changes, commit them first"
  other="$(git diff HEAD -U0 -- "$GRADLE_FILE" | grep -E '^[+-]' | grep -vE '^(\+\+\+|---)|^[+-] *version(Code|Name) = ' || true)"
  [ -z "$other" ] || die "uncommitted changes in $GRADLE_FILE besides the version"
fi

sed -i -e "s/^\( *\)versionCode = [0-9][0-9]*/\1versionCode = $CODE/" -e "s/^\( *\)versionName = \"[^\"]*\"/\1versionName = \"$NAME\"/" "$GRADLE_FILE"
echo "version $NAME ($CODE), was $OLD_NAME ($OLD_CODE)"

APK="app/build/outputs/apk/release/FrostKeyboard-$NAME.apk"
rm -f app/build/outputs/apk/release/*.apk
# no configuration cache: it would keep a copy of the signing settings in the project folder
./gradlew --no-daemon --no-configuration-cache :app:assembleRelease
[ -f "$APK" ] || die "no APK at $APK"

CERTS="$("$APKSIGNER" verify --print-certs "$APK")" || die "apksigner: the APK does not verify"
case "$CERTS" in *"CN=Android Debug"*) die "the APK is signed with a debug key" ;; esac
GOT="$(printf '%s\n' "$CERTS" | sed -n 's/.*certificate SHA-256 digest: *\([0-9a-fA-F]\{64\}\).*/\1/p' | tr 'A-F' 'a-f' | sort -u)"
[ "$(printf '%s' "$GOT" | grep -c .)" = 1 ] || die "expected exactly one signing certificate"
if [ -f "$CONF/cert-sha256.txt" ]; then
  # accepts plain hex or keytool's AA:BB:... form, with or without a label
  WANT="$(tr -d ': \r' < "$CONF/cert-sha256.txt" | tr 'A-F' 'a-f' | grep -oE '[0-9a-f]{64}' | head -1 || true)"
  [ -n "$WANT" ] || die "no SHA-256 fingerprint found in $CONF/cert-sha256.txt"
  [ "$GOT" = "$WANT" ] || die "WRONG SIGNING CERTIFICATE: got $GOT, expected $WANT"
  echo "certificate matches: $GOT"
else
  echo "certificate SHA-256 (NOT CHECKED, no $CONF/cert-sha256.txt): $GOT"
fi
echo "apk: $PWD/$APK"
echo "size: $(stat -c %s "$APK") bytes"
echo "sha256: $(sha256sum "$APK" | cut -d' ' -f1)"

if [ "$PUBLISH" != 1 ]; then
  echo "not published (run again with --publish)"
  exit 0
fi
# a machine with no git identity: commit and tag as the author of the last commit
if ! git config user.email >/dev/null; then
  GIT_AUTHOR_NAME="$(git log -1 --format=%an)"; GIT_AUTHOR_EMAIL="$(git log -1 --format=%ae)"
  export GIT_AUTHOR_NAME GIT_AUTHOR_EMAIL GIT_COMMITTER_NAME="$GIT_AUTHOR_NAME" GIT_COMMITTER_EMAIL="$GIT_AUTHOR_EMAIL"
fi
if ! git diff --quiet HEAD -- "$GRADLE_FILE"; then
  git commit -q -m "Release $NAME ($CODE)" -- "$GRADLE_FILE"
fi
git push origin "HEAD:refs/heads/$BRANCH"
git tag -a "v$NAME" -m "Frost Keyboard $NAME ($CODE)"
git push origin "refs/tags/v$NAME"
gh release create "v$NAME" "$APK" --repo "$REPO" --verify-tag --title "Frost Keyboard $NAME" \
  --notes "${NOTES:-Frost Keyboard $NAME (versionCode $CODE), arm64.}"
echo "published v$NAME"
