#!/usr/bin/env bash
# Build harness test_engine trên WSL (Linux). Engine cần cờ -DLINUX.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
ENGINE="$HERE/../OpenKey/Sources/OpenKey/engine"
ENGINE_SRC=("$ENGINE/Engine.cpp" "$ENGINE/Vietnamese.cpp" "$ENGINE/Macro.cpp" "$ENGINE/SmartSwitchKey.cpp" "$ENGINE/ConvertTool.cpp")

g++ -DLINUX -std=c++14 -I "$ENGINE" "$HERE/test_engine.cpp" "${ENGINE_SRC[@]}" -o "$HERE/test_engine"
echo "OK -> $HERE/test_engine"

g++ -DLINUX -std=c++14 -I "$ENGINE" "$HERE/mood_demo.cpp" "${ENGINE_SRC[@]}" -o "$HERE/mood_demo"
echo "OK -> $HERE/mood_demo"

# mood_journal + mindful_bell: nửa "app chính" — KHÔNG cần engine (đồ app thường)
g++ -std=c++14 "$HERE/mood_journal.cpp" -o "$HERE/mood_journal"
echo "OK -> $HERE/mood_journal"

g++ -std=c++14 "$HERE/mindful_bell.cpp" -o "$HERE/mindful_bell"
echo "OK -> $HERE/mindful_bell"
