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
#   Las pruebas contra PostgreSQL NO quedaron verificadas.                     #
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
rm -f services/identidad/target/surefire-reports/*MigracionTest.txt \
      services/identidad/target/surefire-reports/*MigracionV3Test.txt \
      services/identidad/target/surefire-reports/*MigracionV4Test.txt \
      services/identidad/target/surefire-reports/*RolesRepositorioTest.txt \
      services/identidad/target/surefire-reports/*UsuarioRepositorioTest.txt \
      services/identidad/target/surefire-reports/*SesionRepositorioTest.txt \
      services/identidad/target/surefire-reports/*CodigoRepositorioTest.txt \
      services/identidad/target/surefire-reports/*IntentoLoginRepositorioTest.txt \
      services/identidad/target/surefire-reports/*RegistroAtomicoTest.txt \
      services/identidad/target/surefire-reports/*SolicitudDeCodigoAtomicaTest.txt \
      services/identidad/target/surefire-reports/*VerificacionAtomicaTest.txt \
      services/identidad/target/surefire-reports/*SesionAtomicaTest.txt 2>/dev/null
(cd services/identidad && ./mvnw -q test -Dtest='MigracionTest,MigracionV3Test,MigracionV4Test,RolesRepositorioTest,UsuarioRepositorioTest,SesionRepositorioTest,CodigoRepositorioTest,IntentoLoginRepositorioTest,RegistroAtomicoTest,SolicitudDeCodigoAtomicaTest,VerificacionAtomicaTest,SesionAtomicaTest')
estado=$?

INFORMES=$(find services/identidad/target/surefire-reports -type f \
  \( -name '*MigracionTest.txt' -o -name '*MigracionV3Test.txt' -o -name '*MigracionV4Test.txt' \
     -o -name '*RolesRepositorioTest.txt' -o -name '*UsuarioRepositorioTest.txt' \
     -o -name '*SesionRepositorioTest.txt' -o -name '*CodigoRepositorioTest.txt' \
     -o -name '*IntentoLoginRepositorioTest.txt' -o -name '*RegistroAtomicoTest.txt' \
     -o -name '*SolicitudDeCodigoAtomicaTest.txt' -o -name '*VerificacionAtomicaTest.txt' \
     -o -name '*SesionAtomicaTest.txt' \) 2>/dev/null)
SALTADAS=0
if [ -n "$INFORMES" ]; then
  echo
  echo "== Resumen de las pruebas de persistencia =="
  echo "$INFORMES" | while read -r informe; do
    LINEA=$(grep -E '^Tests run:' "$informe" | tail -n 1)
    echo "$(basename "$informe"): $LINEA"
  done
  SALTADAS=$(echo "$INFORMES" | xargs grep -hE '^Tests run:' \
    | sed -n 's/.*Skipped: \([0-9][0-9]*\).*/\1/p' \
    | awk '{total += $1} END {print total + 0}')
else
  echo "No se encontró el informe de Surefire; revisa la salida de Maven de arriba." >&2
fi

if [ "$estado" -ne 0 ]; then
  echo
  echo "RESULTADO: las pruebas de persistencia FALLARON contra PostgreSQL ❌"
  exit "$estado"
fi

if [ "$SALTADAS" -gt 0 ]; then
  aviso_saltadas "Testcontainers se saltó $SALTADAS prueba(s): no pudo conectar con Docker."
  exit 3
fi

echo
echo "RESULTADO: migraciones V1 a V4 y los cinco repositorios (usuario, sesión, código, intentos y roles) verificados contra PostgreSQL 16 real ✅"
