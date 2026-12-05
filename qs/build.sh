#!/bin/bash
# Build IBC.jar for the quantshop fork against the installed IB Gateway jars.
#   qs/build.sh [GATEWAY_JARS_DIR] [OUT_JAR]
# Needs a JDK >= 17 (javac): $JAVA_HOME, or javac on PATH, or ~/.local/share/qs-jdk/*/bin.
set -euo pipefail
cd "$(dirname "$0")/.."
JARS="${1:-$HOME/Jts/ibgateway/1051/jars}"
OUT="${2:-target/IBC.jar}"
VER="$(cat qs/VERSION)"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/javac}"
[[ -x "${JAVAC:-}" ]] || JAVAC="$(command -v javac || true)"
[[ -x "${JAVAC:-}" ]] || JAVAC="$(ls -d "$HOME"/.local/share/qs-jdk/*/bin/javac 2>/dev/null | tail -1)"
[[ -x "${JAVAC:-}" ]] || { echo "qs/build.sh: no javac found (set JAVA_HOME)" >&2; exit 2; }
JAR="$(dirname "$JAVAC")/jar"
ls "$JARS"/*.jar >/dev/null || { echo "qs/build.sh: no jars in $JARS" >&2; exit 2; }
CP="$(ls "$JARS"/*.jar | tr '\n' :)"
rm -rf target/classes && mkdir -p target/classes "$(dirname "$OUT")"
sed "s/IBC_VERSION = \".*\"/IBC_VERSION = \"$VER\"/" src/ibcalpha/ibc/IbcVersionInfo.java > target/IbcVersionInfo.java
SRCS=$(find src -name '*.java' ! -name IbcVersionInfo.java)
"$JAVAC" --release 17 -nowarn -cp "$CP" -d target/classes $SRCS target/IbcVersionInfo.java
"$JAR" cf "$OUT" -C target/classes .
echo "built $OUT ($VER) sha256 $(sha256sum "$OUT" | cut -d' ' -f1)"
