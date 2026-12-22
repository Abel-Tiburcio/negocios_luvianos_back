#!/usr/bin/env bash
# Corre SOLO las pruebas de la API REST de `identidad` (paquete adapter.in.rest):
#   * ManejadorDeErroresTest  — contrato RFC 7807 de toda la jerarquía de errores
#   * TrazaYCorsTest          — X-Traza y CORS restringido
#   * SesionYPerfilApiTest    — sesión y perfil con JWT (entrega 7b-1)
#   * JwtApiTest              — las pruebas de docs/70 §8 (JWT, refresco, 401/403, preflight)
#   * JwtDelPerfilQaTest      — con perfil qa el acceso dura 12 h
#   * GuardiaDeEntornoTest    — qa no arranca con ENTORNO=produccion
#   * ConfiguracionDeTokensJwtTest — J10/J11: sin clave privada RS256, o con una inválida, no arranca
#   * RefrescoApiTest         — POST /v1/sesiones/refrescar (rotación, reuso) y logout inmediato
#   * SesionesRevocadasEnMemoriaTest — la lista negra de la decisión 194 caduca sola
#   * SaludControladorTest    — /actuador/salud contra PostgreSQL 16 real
#
# Códigos de salida:  0 = verificado · 1 = falló · 3 = no se pudo verificar
#
# SaludControladorTest levanta PostgreSQL con Testcontainers; si Docker no
# responde NO se finge éxito: se avisa y se sale con **3** ("no verificado"),
# igual que scripts/test-persistencia.sh.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

PAQUETE="mx.rutaluvianos.identidad.adapter.in.rest"

aviso_saltadas() {
  cat >&2 <<AVISO

##############################################################################
#                                                                            #
#         PRUEBAS DE LA API SALTADAS — NO SE EJECUTÓ NINGUNA                  #
#                                                                            #
#   $1
#   Las pruebas de contrato de la API NO quedaron verificadas.                 #
#   Esto NO es un aprobado: es una prueba que no corrió.                     #
#                                                                            #
#   Enciende Docker (o revisa su conexión) y vuelve a correr:                #
#       ./scripts/test-api.sh                                                #
#                                                                            #
##############################################################################

AVISO
}

if ! docker info >/dev/null 2>&1; then
  aviso_saltadas "Docker no responde (¿está apagado Docker Desktop?)."
  exit 3
fi

echo "Docker responde; corriendo las pruebas de contrato de la API REST..."
rm -f services/identidad/target/surefire-reports/*ManejadorDeErroresTest.txt \
      services/identidad/target/surefire-reports/*ErroresDelFrameworkTest.txt \
      services/identidad/target/surefire-reports/*ConfiguracionCorsTest.txt \
      services/identidad/target/surefire-reports/*TrazaYCorsTest.txt \
      services/identidad/target/surefire-reports/*RegistroYCodigosApiTest.txt \
      services/identidad/target/surefire-reports/*VerificacionApiTest.txt \
      services/identidad/target/surefire-reports/*SesionYPerfilApiTest.txt \
      services/identidad/target/surefire-reports/*JwtApiTest.txt \
      services/identidad/target/surefire-reports/*JwtDelPerfilQaTest.txt \
      services/identidad/target/surefire-reports/*GuardiaDeEntornoTest.txt \
      services/identidad/target/surefire-reports/*ConfiguracionDeTokensJwtTest.txt \
      services/identidad/target/surefire-reports/*RefrescoApiTest.txt \
      services/identidad/target/surefire-reports/*SesionesRevocadasEnMemoriaTest.txt \
      services/identidad/target/surefire-reports/*ConfiguracionDePuertosTest.txt \
      services/identidad/target/surefire-reports/*SolicitudDeRegistroTest.txt \
      services/identidad/target/surefire-reports/*SolicitudDeVerificacionTest.txt \
      services/identidad/target/surefire-reports/*SaludControladorTest.txt 2>/dev/null

# Solo el paquete rest (y las dos pruebas de adaptadores de seguridad de 7b-2):
# `*Test` acotado con el nombre totalmente calificado.
# -DfailIfNoTests=false: si el filtro no encuentra clases, no se inventa un fallo.
(cd services/identidad && ./mvnw -q test \
  -Dtest="${PAQUETE}.*Test,mx.rutaluvianos.identidad.adapter.out.seguridad.ConfiguracionDeTokensJwtTest,mx.rutaluvianos.identidad.adapter.sesionesrevocadas.SesionesRevocadasEnMemoriaTest" \
  -DfailIfNoTests=false)
estado=$?

INFORMES=$(find services/identidad/target/surefire-reports -type f \
  \( -name '*ManejadorDeErroresTest.txt' -o -name '*ErroresDelFrameworkTest.txt' \
     -o -name '*ConfiguracionCorsTest.txt' -o -name '*TrazaYCorsTest.txt' \
     -o -name '*RegistroYCodigosApiTest.txt' -o -name '*VerificacionApiTest.txt' \
     -o -name '*SesionYPerfilApiTest.txt' -o -name '*JwtApiTest.txt' \
     -o -name '*JwtDelPerfilQaTest.txt' -o -name '*GuardiaDeEntornoTest.txt' \
     -o -name '*ConfiguracionDeTokensJwtTest.txt' -o -name '*RefrescoApiTest.txt' \
     -o -name '*SesionesRevocadasEnMemoriaTest.txt' \
     -o -name '*ConfiguracionDePuertosTest.txt' \
     -o -name '*SolicitudDeRegistroTest.txt' -o -name '*SolicitudDeVerificacionTest.txt' \
     -o -name '*SaludControladorTest.txt' \) 2>/dev/null)
SALTADAS=0
if [ -n "$INFORMES" ]; then
  echo
  echo "== Resumen de las pruebas de la API =="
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
  echo "RESULTADO: las pruebas de la API FALLARON ❌"
  exit "$estado"
fi

if [ "$SALTADAS" -gt 0 ]; then
  aviso_saltadas "Testcontainers se saltó $SALTADAS prueba(s): no pudo conectar con Docker."
  exit 3
fi

echo
echo "RESULTADO: contrato RFC 7807, traza, CORS y salud verificados ✅"
