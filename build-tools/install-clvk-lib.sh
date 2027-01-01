#!/usr/bin/env bash
# Install clvk libOpenCL.so into jniLibs
# Usage:
#   ./install-clvk-lib.sh /path/to/libOpenCL-clvk-arm64-v8a.zip
#   ./install-clvk-lib.sh /path/to/libOpenCL.so
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
# support both KataGO_Android and legacy kataA
if [ -d "$ROOT/KataGO_Android" ]; then DEST="$ROOT/KataGO_Android/app/src/main/jniLibs/arm64-v8a/libOpenCL.so"
else DEST="$ROOT/kataA/app/src/main/jniLibs/arm64-v8a/libOpenCL.so"; fi

usage() {
    echo "usage: $0 <artifact.zip | libOpenCL.so>" >&2
    exit 1
}

[ $# -eq 1 ] || usage
SRC="$1"
[ -e "$SRC" ] || { echo "not found: $SRC" >&2; exit 1; }

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

if [[ "$SRC" == *.zip ]]; then
    unzip -q -o "$SRC" -d "$TMP"
    SO="${TMP%/}/libOpenCL.so"
    [ -e "$SO" ] || { echo "artifact zip does not contain libOpenCL.so" >&2; exit 1; }
else
    SO="$SRC"
fi

# basic ELF check
if ! head -c4 "$SO" | grep -q $'\x7fELF'; then
    echo "not an ELF file: $SO" >&2
    exit 1
fi

# Android 15/16+ devices can use 16 KB pages, which requires every PT_LOAD segment to be
# 16 KB aligned/congruent. Reject old 4 KB clvk artifacts at install time instead of failing later
# inside the dynamic linker.
if command -v python3 >/dev/null 2>&1; then
    if ! python3 "$ROOT/build-tools/realign-elf-16k.py" --check-only "$SO"; then
        echo "libOpenCL.so is not 16 KB page-size compatible; rebuild clvk with -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384" >&2
        exit 1
    fi
fi

mkdir -p "$(dirname "$DEST")"
cp -f "$SO" "$DEST"
echo "installed: $DEST"
size() { ls -l "$1" | awk '{print $5}'; }
echo "size: $(size "$DEST") bytes"

echo
if [ -d "$ROOT/KataGO_Android" ]; then echo "next: cd $ROOT/KataGO_Android && ./gradlew assembleDebug"
else echo "next: cd $ROOT/KataGO_Android && ./gradlew assembleDebug"; fi
