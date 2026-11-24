#!/usr/bin/env bash
# Builds from a drive letter without spaces (ndk-build fails when the path has a space, as in "Frost Technology").
# The letter exists only during the build: it is created here and removed on exit, even when the build fails.
# Usage: frost/scripts/build.sh [gradle tasks]   default: assembleDebug assembleRelease :testfield:assembleDebug
set -euo pipefail
REPO_WIN='C:\Users\User\Frost Technology\frost-keyboard'
LETTER="${FROST_BUILD_DRIVE:-K}"
MADE=0
if [ -e "/${LETTER,,}/" ]; then
  # the letter is taken: fine only if it is already this repo (another build running), never clobber a real drive
  [ -f "/${LETTER,,}/frost/scripts/build.sh" ] || { echo "Drive $LETTER: is in use by something else. Set FROST_BUILD_DRIVE to a free letter."; exit 1; }
else
  MSYS_NO_PATHCONV=1 subst.exe "$LETTER:" "$REPO_WIN" >/dev/null
  MADE=1
fi
cleanup() { cd /c; if [ "$MADE" = 1 ]; then MSYS_NO_PATHCONV=1 subst.exe "$LETTER:" /D >/dev/null 2>&1 || true; fi; }
trap cleanup EXIT
export JAVA_HOME="${JAVA_HOME:-C:/Users/User/scoop/apps/temurin21-jdk/current}"
export ANDROID_HOME="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
cd "/${LETTER,,}"
if [ "$#" -eq 0 ]; then set -- assembleDebug assembleRelease :testfield:assembleDebug; fi
./gradlew --no-daemon "$@"
