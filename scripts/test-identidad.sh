#!/usr/bin/env bash
# Compila y corre las pruebas del dominio y de la aplicación de identidad
# (sin Maven, con javac + JUnit 5). Incluye los casos de uso con puertos falsos.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JAR="$ROOT/.tools/junit-console.jar"
OUT="$ROOT/.build/identidad"
MAIN="$ROOT/services/identidad/src/main/java"
TEST="$ROOT/services/identidad/src/test/java"

[ -f "$JAR" ] || { echo "Falta $JAR"; exit 1; }
rm -rf "$OUT"; mkdir -p "$OUT"

# macOS trae bash 3.2 (sin mapfile): se usa find + xargs, que funciona en las dos versiones.
MAIN_COUNT=$(find "$MAIN" -name '*.java' 2>/dev/null | wc -l | tr -d ' ')
[ "$MAIN_COUNT" -gt 0 ] || { echo "No hay fuentes en $MAIN"; exit 1; }
find "$MAIN" -name '*.java' -print0 | xargs -0 javac -Xlint:all -d "$OUT"

TEST_COUNT=$(find "$TEST" -name '*.java' 2>/dev/null | wc -l | tr -d ' ')
if [ "$TEST_COUNT" -gt 0 ]; then
  find "$TEST" -name '*.java' -print0 | xargs -0 javac -Xlint:all -cp "$OUT:$JAR" -d "$OUT"
  java -jar "$JAR" execute --class-path "$OUT" --scan-class-path --details=tree --disable-banner --fail-if-no-tests
else
  echo "Sin pruebas; solo se compiló el dominio."
fi
