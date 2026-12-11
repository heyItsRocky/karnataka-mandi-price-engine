#!/usr/bin/env bash
# Compile and run the optional read-only web demo.
#
#   ./serve.sh
#   ./serve.sh --mandi-db agmarknet/karnataka.db
#   ./serve.sh --data data/prepared --port 8080
#
# The console entry point (`./run.sh`) is unchanged.
set -euo pipefail
cd "$(dirname "$0")"

JAVAC="${JAVAC:-javac}"
JAVA="${JAVA:-java}"

if ! command -v "$JAVAC" >/dev/null 2>&1; then
    echo "javac was not found. Install a JDK or set JAVAC/JAVA." >&2
    exit 1
fi

mkdir -p out
find src -name '*.java' -print > out/sources.txt
"$JAVAC" -encoding UTF-8 -Xlint:all -d out @out/sources.txt

has_db=0
for arg in "$@"; do
    if [ "$arg" = "--mandi-db" ]; then
        has_db=1
    fi
done
if [ "$has_db" -eq 0 ] && [ -f agmarknet/karnataka.db ]; then
    set -- --mandi-db agmarknet/karnataka.db "$@"
fi

exec "$JAVA" -Dfile.encoding=UTF-8 --enable-native-access=ALL-UNNAMED \
    -cp "out:lib/*" cropprice.WebMain "$@"
