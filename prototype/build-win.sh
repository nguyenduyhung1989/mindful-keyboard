#!/usr/bin/env bash
# Cross-compile OpenKey (Win32) -> OpenKey.exe TỪ WSL bằng MinGW-w64.
# Không sửa code gốc: dùng thư mục "shim" để vá header hoa/thường + SDKDDKVer giả.
set -e
ROOT=/root/projects/mindful-keyboard
WIN="$ROOT/OpenKey/Sources/OpenKey/win32/OpenKey/OpenKey"
ENGINE="$ROOT/OpenKey/Sources/OpenKey/engine"
OUT="$ROOT/build-win"
SHIM="$OUT/shim"
CXX=x86_64-w64-mingw32-g++
WINDRES=x86_64-w64-mingw32-windres

mkdir -p "$OUT"
cd "$WIN"

echo "== [1/2] resource (icon/manifest) =="
$WINDRES -DUNICODE -D_UNICODE -I"$SHIM" -I. -O coff OpenKey.rc "$OUT/openkey_res.o"

echo "== [2/2] compile + link =="
$CXX -DUNICODE -D_UNICODE -municode -std=c++14 -O2 \
  -fpermissive -w -include algorithm -finput-charset=UTF-8 -fwide-exec-charset=UTF-16LE \
  -DGetTempPath2=GetTempPath -DGetTempPath2W=GetTempPathW \
  -I"$SHIM" -I. -I"$ENGINE" \
  *.cpp \
  "$ENGINE/Engine.cpp" "$ENGINE/Vietnamese.cpp" "$ENGINE/Macro.cpp" \
  "$ENGINE/SmartSwitchKey.cpp" "$ENGINE/ConvertTool.cpp" \
  "$OUT/openkey_res.o" \
  -mwindows -static -static-libgcc -static-libstdc++ \
  -lurlmon -luxtheme -limm32 -lversion -lcomctl32 -lpsapi \
  -lshell32 -lole32 -loleaut32 -lshlwapi -luser32 -lgdi32 -ladvapi32 -lgdiplus -luuid \
  -o "$OUT/OpenKey.exe"

echo "OK -> $OUT/OpenKey.exe"
