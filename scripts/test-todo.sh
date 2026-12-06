#!/usr/bin/env bash
# Corre TODAS las pruebas del servicio `identidad`:
#   1) las 232 del núcleo (dominio + aplicación, Java puro)
#   2) las de persistencia contra PostgreSQL real (Testcontainers)
#
# Si Docker está apagado, la parte de persistencia se salta con un aviso
# grande; el resumen final dice que quedó SIN VERIFICAR.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "=============================================================="
echo " 1/2  NÚCLEO: dominio + aplicación (Java puro)"
echo "=============================================================="
./scripts/test-identidad.sh
estado_nucleo=$?

echo
echo "=============================================================="
echo " 2/2  PERSISTENCIA: migración V1 + repositorio de usuarios en PostgreSQL real"
echo "=============================================================="
SALIDA_PERSISTENCIA="$(mktemp "${TMPDIR:-/tmp}/identidad-persistencia.XXXXXX")"
./scripts/test-persistencia.sh 2>&1 | tee "$SALIDA_PERSISTENCIA"
estado_persistencia=${PIPESTATUS[0]}

echo
echo "=============================================================="
echo " RESUMEN"
echo "=============================================================="
if [ "$estado_nucleo" -eq 0 ]; then
  echo " Núcleo:        ✅ verde"
else
  echo " Núcleo:        ❌ con fallos"
fi

# El código 3 significa "no se pudo verificar" (Docker apagado o pruebas saltadas): NO es un fallo.
if [ "$estado_persistencia" -eq 3 ] || grep -q "PRUEBAS DE PERSISTENCIA SALTADAS" "$SALIDA_PERSISTENCIA"; then
  echo " Persistencia:  ⚠️  SALTADA: la migración NO quedó verificada (no cuenta como aprobada)"
elif [ "$estado_persistencia" -ne 0 ]; then
  echo " Persistencia:  ❌ con fallos"
else
  echo " Persistencia:  ✅ migración verificada contra PostgreSQL real"
fi

rm -f "$SALIDA_PERSISTENCIA"

# Códigos: 0 = todo verificado · 1 = algo falló · 3 = no se pudo verificar la persistencia
if [ "$estado_nucleo" -ne 0 ]; then
  exit 1
fi
if [ "$estado_persistencia" -eq 3 ]; then
  exit 3
fi
if [ "$estado_persistencia" -ne 0 ]; then
  exit 1
fi
exit 0
