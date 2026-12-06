#!/usr/bin/env bash
# Corre la prueba de migración contra un PostgreSQL 16 real (Testcontainers).
#
# Códigos de salida:  0 = verificado · 1 = falló · 3 = no se pudo verificar
# Si Docker no responde —o Testcontainers no puede hablar con él—, NO se finge
# éxito: se avisa en grande y se sale con **3**, que significa "no verificado".
# Un 3 nunca debe leerse como aprobado ni como fallo del código.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

aviso_saltadas() {
  cat >&2 <<AVISO

##############################################################################
#                                                                            #
#        PRUEBAS DE PERSISTENCIA SALTADAS — NO SE EJECUTÓ NINGUNA            #
#                                                                            #
#   $1
#   La migración V1 NO quedó verificada contra PostgreSQL real.              #
#   Esto NO es un aprobado: es una prueba que no corrió.                     #
#                                                                            #
#   Enciende Docker (o revisa su conexión) y vuelve a correr:                #
#       ./scripts/test-persistencia.sh                                       #
#                                                                            #
##############################################################################

AVISO
}

if ! docker info >/dev/null 2>&1; then
  aviso_saltadas "Docker no responde (¿está apagado Docker Desktop?)."
  exit 3
fi

echo "Docker responde; levantando PostgreSQL 16 desechable con Testcontainers..."
rm -f services/identidad/target/surefire-reports/*MigracionTest.txt 2>/dev/null
(cd services/identidad && ./mvnw -q test -Dtest='MigracionTest')
estado=$?

INFORME=$(find services/identidad/target/surefire-reports -name '*MigracionTest.txt' 2>/dev/null | head -n 1)
SALTADAS=0
if [ -n "$INFORME" ]; then
  echo
  echo "== Resumen de la prueba de migración =="
  LINEA=$(grep -E '^Tests run:' "$INFORME" | tail -n 1)
  echo "$LINEA"
  SALTADAS=$(echo "$LINEA" | sed -n 's/.*Skipped: \([0-9][0-9]*\).*/\1/p')
  SALTADAS=${SALTADAS:-0}
else
  echo "No se encontró el informe de Surefire; revisa la salida de Maven de arriba." >&2
fi

if [ "$estado" -ne 0 ]; then
  echo
  echo "RESULTADO: la migración FALLÓ contra PostgreSQL ❌"
  exit "$estado"
fi

if [ "$SALTADAS" -gt 0 ]; then
  aviso_saltadas "Testcontainers se saltó $SALTADAS prueba(s): no pudo conectar con Docker."
  exit 3
fi

echo
echo "RESULTADO: migración V1 verificada contra PostgreSQL 16 real ✅"
