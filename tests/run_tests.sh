#!/usr/bin/env bash
# Lightweight, reproducible tests for the Market Insight Summary.
# Compiles the application and the test program, then runs every scenario.
set -euo pipefail
cd "$(dirname "$0")/.."

mkdir -p out tests/build
find src -name '*.java' -print > out/sources.txt

echo "== compiling application =="
javac -encoding UTF-8 -Xlint:all -d out @out/sources.txt

echo "== compiling tests =="
javac -encoding UTF-8 -Xlint:all -cp out -d tests/build tests/MarketInsightTest.java

echo "== running Market Insight Summary tests =="
exec java -Dfile.encoding=UTF-8 -cp "out:tests/build" MarketInsightTest
