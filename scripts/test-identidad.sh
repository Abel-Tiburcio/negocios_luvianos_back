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
# El núcleo (domain + application) se compila con javac pelado. El adaptador
# (adapter/), el arranque (Aplicacion*.java en la raíz) y el cableado (bootstrap/)
# NO: usan Spring y JPA, así que solo los compila Maven. Aquí se vigila que el
# núcleo siga siendo Java puro, y para eso se excluyen las tres cosas.
MAIN_COUNT=$(find "$MAIN" -name '*.java' -not -path '*/adapter/*' -not -path '*/bootstrap/*' -not -name 'Aplicacion*.java' 2>/dev/null | wc -l | tr -d ' ')
[ "$MAIN_COUNT" -gt 0 ] || { echo "No hay fuentes en $MAIN"; exit 1; }
find "$MAIN" -name '*.java' -not -path '*/adapter/*' -not -path '*/bootstrap/*' -not -name 'Aplicacion*.java' -print0 | xargs -0 javac -Xlint:all -d "$OUT"

# Las pruebas de persistencia (src/test/.../persistencia) y las de la API
# (src/test/.../adapter/in/rest) se corren con Maven, no con javac pelado:
# necesitan Spring, Testcontainers o MockMvc. Aquí solo va el núcleo Java puro.
TEST_COUNT=$(find "$TEST" -name '*.java' -not -path '*/persistencia/*' -not -path '*/adapter/*' -not -path '*/bootstrap/*' -not -name 'Aplicacion*.java' 2>/dev/null | wc -l | tr -d ' ')
if [ "$TEST_COUNT" -gt 0 ]; then
  find "$TEST" -name '*.java' -not -path '*/persistencia/*' -not -path '*/adapter/*' -not -path '*/bootstrap/*' -not -name 'Aplicacion*.java' -print0 | xargs -0 javac -Xlint:all -cp "$OUT:$JAR" -d "$OUT"
  java -jar "$JAR" execute --class-path "$OUT" --scan-class-path --details=tree --disable-banner --fail-if-no-tests
else
  echo "Sin pruebas; solo se compiló el dominio."
fi
