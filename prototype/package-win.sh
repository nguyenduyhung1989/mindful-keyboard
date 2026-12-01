#!/usr/bin/env bash
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build-win"
STAGE="$OUT/stage"
PORTABLE_DIR="$OUT/portable/MindfulKey"
EVERYTHING_SRC="/mnt/c/Program Files/Everything/Everything.exe"

if [ ! -f "$OUT/MindfulKey.exe" ]; then
  bash "$ROOT/prototype/build-win.sh"
fi

if [ ! -f "$EVERYTHING_SRC" ]; then
  echo "ERROR: Missing $EVERYTHING_SRC" >&2
  exit 1
fi

rm -rf "$STAGE" "$OUT/portable"
mkdir -p "$STAGE" "$PORTABLE_DIR/everything"

cp "$EVERYTHING_SRC" "$STAGE/Everything.exe"

# 1. Portable ZIP package
cp "$OUT/MindfulKey.exe" "$PORTABLE_DIR/MindfulKey.exe"
cp "$EVERYTHING_SRC" "$PORTABLE_DIR/everything/Everything.exe"
cp "$ROOT/prototype/everything-portable.ini" "$PORTABLE_DIR/everything/Everything.ini"
cp "$ROOT/prototype/everything-LICENSE.txt" "$PORTABLE_DIR/everything/LICENSE.txt"

rm -f "$OUT/MindfulKey-Windows-Portable.zip"
(cd "$OUT/portable" && 7z a -tzip -mx=5 "$OUT/MindfulKey-Windows-Portable.zip" MindfulKey >/dev/null)

# 2. Single-file Windows Setup EXE
cd "$ROOT/prototype"
x86_64-w64-mingw32-windres -DUNICODE -D_UNICODE -O coff installer-win.rc "$OUT/installer_res.o"
x86_64-w64-mingw32-g++ -DUNICODE -D_UNICODE -municode -std=c++14 -O2 \
  installer-win.cpp "$OUT/installer_res.o" \
  -mwindows -static -static-libgcc -static-libstdc++ \
  -lshell32 -lole32 -luuid -luser32 \
  -o "$OUT/MindfulKey-Windows-Setup.exe"

rm -rf "$STAGE" "$OUT/portable" "$OUT/installer_res.o"
echo "OK -> $OUT/MindfulKey-Windows-Setup.exe & $OUT/MindfulKey-Windows-Portable.zip"
