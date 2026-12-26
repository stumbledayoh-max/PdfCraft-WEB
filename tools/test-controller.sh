#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${TMPDIR:-/tmp}/boardcraft-controller-test"
: "${ANDROID_JAR:?set ANDROID_JAR to the API android.jar}"
rm -rf "$WORK"
mkdir -p "$WORK"
if command -v javac >/dev/null 2>&1; then
  javac -encoding UTF-8 -classpath "$ANDROID_JAR" -d "$WORK" \
    "$ROOT/app/src/main/java/com/fkxstudios/boardcraft/pojlib/ControllerState.java" \
    "$ROOT/app/src/main/java/com/fkxstudios/boardcraft/pojlib/ControllerManager.java" \
    "$ROOT/tests/ControllerMappingTest.java"
  java -cp "$WORK:$ANDROID_JAR" com.fkxstudios.boardcraft.pojlib.ControllerMappingTest
elif [[ -n "${JAVAC_TOOLS_JAR:-}" && -n "${JAVA:-}" ]]; then
  "$JAVA" -cp "$JAVAC_TOOLS_JAR" com.sun.tools.javac.Main -encoding UTF-8 \
    -source 1.8 -target 1.8 -bootclasspath "$ANDROID_JAR" -d "$WORK" \
    "$ROOT/app/src/main/java/com/fkxstudios/boardcraft/pojlib/ControllerState.java" \
    "$ROOT/app/src/main/java/com/fkxstudios/boardcraft/pojlib/ControllerManager.java" \
    "$ROOT/tests/ControllerMappingTest.java"
  "$JAVA" -cp "$WORK:$ANDROID_JAR" com.fkxstudios.boardcraft.pojlib.ControllerMappingTest
else
  echo "Set JAVA, JAVAC_TOOLS_JAR and ANDROID_JAR, or install a JDK." >&2
  exit 2
fi
