#!/usr/bin/env bash
# Verifica las REGLAS DE DEPENDENCIA de la arquitectura hexagonal.
# La arquitectura no son carpetas: son reglas de quién puede importar a quién.
set -uo pipefail
cd "$(dirname "$0")/.."
SRC=services/identidad/src/main/java/mx/rutaluvianos/identidad
fallos=0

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

echo
[ "$fallos" -eq 0 ] && echo "RESULTADO: arquitectura respetada ✅" || echo "RESULTADO: $fallos violacion(es) ❌"
