#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${TMPDIR:-/tmp}/boardcraft-parser-test"
rm -rf "$WORK"
mkdir -p "$WORK"
if command -v javac >/dev/null 2>&1; then
  javac -encoding UTF-8 -d "$WORK" \
    "$ROOT/app/src/main/java/com/fkxstudios/boardcraft/pojlib/ControllerState.java" \
    "$ROOT/app/src/main/java/com/fkxstudios/boardcraft/pojlib/JoyConReportParser.java" \
    "$ROOT/tests/JoyConReportParserTest.java"
  java -cp "$WORK" com.fkxstudios.boardcraft.pojlib.JoyConReportParserTest
elif [[ -n "${JAVAC_TOOLS_JAR:-}" && -n "${ANDROID_JAR:-}" && -n "${JAVA:-}" ]]; then
  "$JAVA" -cp "$JAVAC_TOOLS_JAR" com.sun.tools.javac.Main -encoding UTF-8 \
    -source 1.8 -target 1.8 -bootclasspath "$ANDROID_JAR" -d "$WORK" \
    "$ROOT/app/src/main/java/com/fkxstudios/boardcraft/pojlib/ControllerState.java" \
    "$ROOT/app/src/main/java/com/fkxstudios/boardcraft/pojlib/JoyConReportParser.java" \
    "$ROOT/tests/JoyConReportParserTest.java"
  "$JAVA" -cp "$WORK" com.fkxstudios.boardcraft.pojlib.JoyConReportParserTest
else
  echo "Set JAVA, JAVAC_TOOLS_JAR and ANDROID_JAR, or install a JDK." >&2
  exit 2
fi
