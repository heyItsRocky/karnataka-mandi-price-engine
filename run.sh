#!/usr/bin/env bash
# Compile and run the Crop Price Console.
#
#   ./run.sh                      interactive menu on data/prepared
#   ./run.sh --demo               scripted demonstration on data/prepared
#   ./run.sh --data data/testdata --demo
#   ./run.sh --data data/prepared --min-weeks 30
#
# Point JAVAC/JAVA at a specific JDK if javac is not on PATH:
#   JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java ./run.sh --demo
set -euo pipefail
cd "$(dirname "$0")"

JAVAC="${JAVAC:-javac}"
JAVA="${JAVA:-java}"

if ! command -v "$JAVAC" >/dev/null 2>&1; then
    cat >&2 <<'EOF'
javac was not found, so the program cannot be compiled.

Install a JDK, for example:
  sudo pacman -S jdk25-openjdk

Or point the script at an existing JDK:
  JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java ./run.sh --demo
EOF
    exit 1
fi

mkdir -p out
find src -name '*.java' -print > out/sources.txt
"$JAVAC" -encoding UTF-8 -Xlint:all -d out @out/sources.txt

exec "$JAVA" -Dfile.encoding=UTF-8 --enable-native-access=ALL-UNNAMED -cp "out:lib/*" cropprice.Main "$@"
