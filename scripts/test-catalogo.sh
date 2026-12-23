#!/usr/bin/env bash
# Corre TODAS las pruebas del servicio `catalogo` con Maven (siempre `clean`): núcleo, persistencia contra PostgreSQL 16
# real (Testcontainers), seguridad de tokens, API y el script infra/scripts/preparar-catalogo.sh.
#
# Códigos de salida:  0 = verificado · 1 = falló · 3 = no se pudo verificar (Docker apagado o Maven no encontrado).
# Si Docker no responde NO se finge éxito: las pruebas necesitan Testcontainers.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/services/catalogo" || exit 3

if ! docker ps >/dev/null 2>&1; then
  echo "PRUEBAS DE CATALOGO SALTADAS: Docker no responde. Esto NO es un aprobado." >&2
  exit 3
fi
MVN="${MVN:-}"
if [ -z "$MVN" ]; then
  if command -v mvn >/dev/null 2>&1; then MVN="mvn"; elif [ -x /opt/maven/bin/mvn ]; then MVN="/opt/maven/bin/mvn"; else MVN="./mvnw"; fi
fi
"$MVN" -B clean test
