#!/usr/bin/env bash
# Corre TODAS las pruebas de los servicios `identidad` y `catalogo`. Para `identidad`:
#   1) las del núcleo (dominio + aplicación, Java puro)
#   2) las de persistencia contra PostgreSQL real (Testcontainers)
#   3) las de contrato de la API REST (MockMvc + PostgreSQL real)
#   4) el candado de Java 21 (docs/65): 0 violaciones o falla
#   5) las 10 reglas de arquitectura (docs/67): dependencia + nombres, en modo estricto
#
# Y al final (paso 6) las de `catalogo` (scripts/test-catalogo.sh).
#
# Si Docker está apagado, persistencia y API se saltan con un aviso grande; el
# resumen final dice que quedaron SIN VERIFICAR.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "=============================================================="
echo " 1/6  NÚCLEO: dominio + aplicación (Java puro)"
echo "=============================================================="
./scripts/test-identidad.sh
estado_nucleo=$?

echo
echo "=============================================================="
echo " 2/6  PERSISTENCIA: migración V1 + los 4 repositorios en PostgreSQL real"
echo "=============================================================="
SALIDA_PERSISTENCIA="$(mktemp "${TMPDIR:-/tmp}/identidad-persistencia.XXXXXX")"
./scripts/test-persistencia.sh 2>&1 | tee "$SALIDA_PERSISTENCIA"
estado_persistencia=${PIPESTATUS[0]}

echo
echo "=============================================================="
echo " 3/6  API REST: contrato RFC 7807, traza, CORS y salud"
echo "=============================================================="
SALIDA_API="$(mktemp "${TMPDIR:-/tmp}/identidad-api.XXXXXX")"
./scripts/test-api.sh 2>&1 | tee "$SALIDA_API"
estado_api=${PIPESTATUS[0]}

echo
echo "=============================================================="
echo " 4/6  JAVA 21: que el código no sea Java 8 (docs/65)"
echo "=============================================================="
SALIDA_JAVA21="$(mktemp "${TMPDIR:-/tmp}/identidad-java21.XXXXXX")"
./scripts/check-java21.sh 2>&1 | tee "$SALIDA_JAVA21"
estado_java21=${PIPESTATUS[0]}

echo
echo
echo "=============================================================="
echo " 5/6  ARQUITECTURA: 10 reglas de dependencia y nombres (estricto)"
echo "=============================================================="
./scripts/check-arquitectura.sh --estricto
estado_arquitectura=$?

echo
echo "=============================================================="
echo " 6/6  CATALOGO: núcleo, persistencia, tokens, API y script de infra"
echo "=============================================================="
SALIDA_CATALOGO="$(mktemp "${TMPDIR:-/tmp}/catalogo-pruebas.XXXXXX")"
./scripts/test-catalogo.sh 2>&1 | tee "$SALIDA_CATALOGO"
estado_catalogo=${PIPESTATUS[0]}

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

if [ "$estado_api" -eq 3 ] || grep -q "PRUEBAS DE LA API SALTADAS" "$SALIDA_API"; then
  echo " API REST:      ⚠️  SALTADA: el contrato NO quedó verificado (no cuenta como aprobado)"
elif [ "$estado_api" -ne 0 ]; then
  echo " API REST:      ❌ con fallos"
else
  echo " API REST:      ✅ contrato, traza, CORS y salud verificados"
fi

# check-java21.sh devuelve 3 cuando no encuentra services/: tampoco es un aprobado.
if [ "$estado_java21" -eq 3 ] || grep -q "NO VERIFICADO" "$SALIDA_JAVA21"; then
  echo " Java 21:       ⚠️  NO VERIFICADO: el candado no pudo revisar el código (docs/65)"
elif [ "$estado_java21" -ne 0 ]; then
  echo " Java 21:       ❌ hay código Java 8 (ver docs/65)"
else
  echo " Java 21:       ✅ 0 violaciones (getFirst, text block, orElseThrow)"
fi

if [ "$estado_arquitectura" -eq 0 ]; then
  echo " Arquitectura:  ✅ 10 reglas de dependencia y nombres (docs/67)"
else
  echo " Arquitectura:  ❌ hay violaciones de estructura o nombres (docs/67)"
fi

if [ "$estado_catalogo" -eq 3 ] || grep -q "PRUEBAS DE CATALOGO SALTADAS" "$SALIDA_CATALOGO"; then
  echo " Catalogo:      ⚠️  SALTADO: no quedó verificado (no cuenta como aprobado)"
elif [ "$estado_catalogo" -ne 0 ]; then
  echo " Catalogo:      ❌ con fallos"
else
  echo " Catalogo:      ✅ pruebas del servicio verificadas"
fi

rm -f "$SALIDA_PERSISTENCIA" "$SALIDA_API" "$SALIDA_JAVA21" "$SALIDA_CATALOGO"

# Códigos: 0 = todo verificado · 1 = algo falló · 3 = algo no se pudo verificar
if [ "$estado_nucleo" -ne 0 ] || [ "$estado_arquitectura" -ne 0 ] \
   || { [ "$estado_catalogo" -ne 0 ] && [ "$estado_catalogo" -ne 3 ]; } \
   || { [ "$estado_java21" -ne 0 ] && [ "$estado_java21" -ne 3 ]; }; then
  exit 1
fi
if [ "$estado_persistencia" -eq 3 ] || [ "$estado_api" -eq 3 ] || [ "$estado_java21" -eq 3 ] || [ "$estado_catalogo" -eq 3 ]; then
  exit 3
fi
if [ "$estado_persistencia" -ne 0 ] || [ "$estado_api" -ne 0 ]; then
  exit 1
fi
exit 0
