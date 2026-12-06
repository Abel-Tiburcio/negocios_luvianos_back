#!/usr/bin/env bash
# Verifica las REGLAS DE DEPENDENCIA de la arquitectura hexagonal.
# La arquitectura no son carpetas: son reglas de quién puede importar a quién.
set -uo pipefail
cd "$(dirname "$0")/.."
SRC=services/identidad/src/main/java/mx/rutaluvianos/identidad
fallos=0

# Decisión 166: sin el árbol, las reglas de abajo se cumplen "por vacío" y el
# script antes decía "arquitectura respetada" sobre un directorio que no existe.
# Se comprueba primero lo que el script dice vigilar.
if [ ! -d "$SRC/domain" ]; then
  echo "ERROR: no existe $SRC/domain." >&2
  echo "       El verificador no puede aprobar una arquitectura que no encontró;" >&2
  echo "       revisa que estás en el repo y que la ruta de las fuentes es la correcta." >&2
  exit 1
fi

echo "== 1) domain NO puede importar application ni adapter =="
if grep -rn "import mx.rutaluvianos.identidad.\(application\|adapter\)" "$SRC/domain" 2>/dev/null; then
  echo "  ✗ el dominio mira hacia afuera"; fallos=$((fallos+1))
else echo "  ✓ el dominio no conoce capas de afuera"; fi

echo "== 2) application NO puede importar adapter =="
if grep -rn "import mx.rutaluvianos.identidad.adapter" "$SRC/application" 2>/dev/null; then
  echo "  ✗ la aplicación conoce al adaptador"; fallos=$((fallos+1))
else echo "  ✓ la aplicación no conoce al adaptador"; fi

echo "== 3) domain y application sin tecnologia (Spring/JPA/HTTP/SQL) =="
if grep -rn "org.springframework\|jakarta.persistence\|javax.persistence\|java.sql\|java.net.http" "$SRC/domain" "$SRC/application" 2>/dev/null; then
  echo "  ✗ hay tecnologia en el núcleo"; fallos=$((fallos+1))
else echo "  ✓ el núcleo es Java puro"; fi

echo "== 4) las excepciones de negocio solo viven en domain/error =="
fuera=$(grep -rln "extends ErrorDominio" "$SRC" 2>/dev/null | grep -v "/domain/error/" || true)
if [ -n "$fuera" ]; then echo "  ✗ fuera de domain/error: $fuera"; fallos=$((fallos+1))
else echo "  ✓ todas en domain/error"; fi

echo "== 5) los puertos no exponen tipos de tecnologia =="
if grep -rn "org.springframework\|jakarta\|java.sql" "$SRC/application/port" 2>/dev/null; then
  echo "  ✗ un puerto expone tecnologia"; fallos=$((fallos+1))
else echo "  ✓ puertos limpios"; fi

echo "== 6) @Entity/@Table/jakarta.persistence solo dentro de adapter/ =="
# Las entidades JPA son un detalle del adaptador de salida (decisión 97): si
# aparecen en domain/ o application/, el núcleo ya depende de la base de datos.
fuera_jpa=$(grep -rln "@Entity\|@Table\|jakarta\.persistence" "$SRC" 2>/dev/null | grep -v "/adapter/" || true)
if [ -n "$fuera_jpa" ]; then
  echo "  ✗ JPA fuera de adapter/: $fuera_jpa"; fallos=$((fallos+1))
else echo "  ✓ las entidades JPA viven solo en el adaptador"; fi

# El pom es de un solo módulo Maven y no puede limitar dependencias por paquete:
# que Spring/JPA no entren a domain/ ni application/ lo vigilan las reglas 3 y 6.

echo
if [ "$fallos" -eq 0 ]; then
  echo "RESULTADO: arquitectura respetada ✅"
  exit 0
else
  echo "RESULTADO: $fallos violacion(es) ❌"
  exit 1
fi
