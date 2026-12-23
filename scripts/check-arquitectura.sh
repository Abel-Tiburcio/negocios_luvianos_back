#!/usr/bin/env bash
# Verifica las REGLAS DE DEPENDENCIA y de NOMBRES de la arquitectura hexagonal.
# La arquitectura no son carpetas: son reglas de quién puede importar a quién y cómo se llama cada cosa.
#
# Modos:
#   ./scripts/check-arquitectura.sh            → reglas 1-6 bloqueantes, 7-10 en AVISO (útil durante la migración)
#   ./scripts/check-arquitectura.sh --estricto → las 10 bloqueantes (es lo que corre test-todo.sh)
set -uo pipefail
cd "$(dirname "$0")/.."

# Sin SERVICIO definido, se verifican TODOS los servicios (cada uno con su salida) y falla si falla alguno.
# `SERVICIO=catalogo ./scripts/check-arquitectura.sh --estricto` verifica solo uno.
SERVICIOS="identidad catalogo"
if [ -z "${SERVICIO:-}" ]; then
  rc=0
  for s in $SERVICIOS; do
    echo "################ servicio: $s"
    SERVICIO="$s" "$0" "$@" || rc=1
  done
  exit $rc
fi
SRC=services/$SERVICIO/src/main/java/mx/rutaluvianos/$SERVICIO
fallos=0
avisos=0

MODO="aviso"
[ "${1:-}" = "--estricto" ] && MODO="estricto"
[ "${ARQ_ESTRICTO:-0}" = "1" ] && MODO="estricto"

# Decisión 166: sin el árbol, las reglas de abajo se cumplen "por vacío" y el
# script antes decía "arquitectura respetada" sobre un directorio que no existe.
if [ ! -d "$SRC/domain" ]; then
  echo "ERROR: no existe $SRC/domain." >&2
  echo "       El verificador no puede aprobar una arquitectura que no encontró;" >&2
  echo "       revisa que estás en el repo y que la ruta de las fuentes es la correcta." >&2
  exit 1
fi

bloqueante() { fallos=$((fallos+1)); }
aviso() {
  if [ "$MODO" = "estricto" ]; then fallos=$((fallos+1)); else avisos=$((avisos+1)); fi
}

echo "== 1) domain NO puede importar application ni adapter =="
if grep -rn "import mx.rutaluvianos.$SERVICIO.\(application\|adapter\)" "$SRC/domain" 2>/dev/null; then
  echo "  ✗ el dominio mira hacia afuera"; bloqueante
else echo "  ✓ el dominio no conoce capas de afuera"; fi

echo "== 2) application NO puede importar adapter =="
if grep -rn "import mx.rutaluvianos.$SERVICIO.adapter" "$SRC/application" 2>/dev/null; then
  echo "  ✗ la aplicación conoce al adaptador"; bloqueante
else echo "  ✓ la aplicación no conoce al adaptador"; fi

echo "== 3) domain y application sin tecnologia (Spring/JPA/HTTP/SQL) =="
if grep -rn "org.springframework\|jakarta.persistence\|javax.persistence\|java.sql\|java.net.http" "$SRC/domain" "$SRC/application" 2>/dev/null; then
  echo "  ✗ hay tecnologia en el núcleo"; bloqueante
else echo "  ✓ el núcleo es Java puro"; fi

echo "== 4) las excepciones de negocio solo viven en domain/error =="
fuera=$(grep -rln "extends ErrorDominio" "$SRC" 2>/dev/null | grep -v "/domain/error/" || true)
if [ -n "$fuera" ]; then echo "  ✗ fuera de domain/error: $fuera"; bloqueante
else echo "  ✓ todas en domain/error"; fi

echo "== 5) los puertos no exponen tipos de tecnologia =="
if grep -rn "org.springframework\|jakarta\|java.sql" "$SRC/application/port" 2>/dev/null; then
  echo "  ✗ un puerto expone tecnologia"; bloqueante
else echo "  ✓ puertos limpios"; fi

echo "== 6) @Entity/@Table/jakarta.persistence solo dentro de adapter/ =="
fuera_jpa=$(grep -rlE "^[[:space:]]*@(Entity|Table)([[:space:](]|$)|jakarta\.persistence" "$SRC" 2>/dev/null | grep -v "/adapter/" || true)
if [ -n "$fuera_jpa" ]; then
  echo "  ✗ JPA fuera de adapter/: $fuera_jpa"; bloqueante
else echo "  ✓ las entidades JPA viven solo en el adaptador"; fi

echo "== 7) la entidad JPA se llama …Fila y vive en persistencia/entidad/ (decisión 187) =="
mal_nombre=$(grep -rlE "^[[:space:]]*@Entity([[:space:]]|$)" "$SRC" 2>/dev/null | grep -vE "/(entidad)/[A-Za-z]*Fila\.java$" || true)
if [ -n "$mal_nombre" ]; then
  echo "  ✗ entidades con nombre o carpeta incorrecta (deben ser …/persistencia/entidad/*Fila.java):"
  printf '%s\n' "$mal_nombre" | sed 's/^/     /'
  aviso
else echo "  ✓ las entidades son …Fila y viven en entidad/"; fi

echo "== 8) sin vocabulario de base de datos en el núcleo (decisión 188) =="
vocabulario=$(grep -rniE "tabla|columna|persistid|\bRow\b|\bEntity\b" "$SRC/domain" 2>/dev/null || true)
if [ -n "$vocabulario" ]; then
  echo "  ✗ el dominio habla de base de datos:"
  printf '%s\n' "$vocabulario" | head -6 | sed 's/^/     /'
  aviso
else echo "  ✓ el dominio no usa vocabulario de persistencia"; fi

echo "== 9) arranque y cableado viven en bootstrap/ (decisión 187) =="
# La clase de arranque va en la RAÍZ del paquete (convención de Spring Boot: el component scan
# empieza en su paquete y baja). El cableado, en bootstrap/.
sueltos=$(find "$SRC" -name "ConfiguracionDeCasosDeUso.java" 2>/dev/null | grep -v "/bootstrap/" || true)
arranque_mal=$(find "$SRC" -name "Aplicacion*.java" 2>/dev/null | grep -vE "^$SRC/Aplicacion[A-Za-z]*\.java$" || true)
sueltos="$sueltos${arranque_mal:+$arranque_mal}"
if [ -n "$sueltos" ]; then
  echo "  ✗ arranque/cableado fuera de bootstrap/:"
  printf '%s\n' "$sueltos" | sed 's/^/     /'
  aviso
else echo "  ✓ arranque y cableado en bootstrap/"; fi

echo "== 10) los puertos de entrada viven en port/entrada/ (decisión 192) =="
# Un puerto de ENTRADA lo implementa el núcleo (application/caso) y lo llama el borde.
# Si una interfaz de port/salida la implementa un caso de uso, está en el lado equivocado.
mal_puerto=""
for iface in $(find "$SRC/application/port" -name "*.java" 2>/dev/null); do
  nombre=$(basename "$iface" .java)
  if grep -rqlZ "implements .*\\b$nombre\\b" "$SRC/application/caso" 2>/dev/null; then
    case "$iface" in
      */port/entrada/*) ;;
      *) mal_puerto="$mal_puerto\n     $iface  (la implementa un caso de uso → es de ENTRADA)";;
    esac
  fi
done
if [ -n "$mal_puerto" ]; then
  echo -e "  ✗ puertos de entrada fuera de port/entrada/:$mal_puerto"
  aviso
else echo "  ✓ los puertos de entrada están en port/entrada/"; fi

# El pom es de un solo módulo Maven y no puede limitar dependencias por paquete:
# que Spring/JPA no entren a domain/ ni application/ lo vigilan las reglas 3 y 6.

echo
if [ "$fallos" -eq 0 ]; then
  if [ "$avisos" -gt 0 ]; then
    echo "RESULTADO: arquitectura respetada ✅ ($avisos aviso(s) de nombres/carpetas — modo $MODO)"
  else
    echo "RESULTADO: arquitectura respetada ✅ (modo $MODO)"
  fi
  exit 0
else
  echo "RESULTADO: $fallos violacion(es) ❌ (modo $MODO)"
  exit 1
fi
