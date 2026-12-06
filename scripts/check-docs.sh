#!/usr/bin/env bash
# Verifica la integridad de docs/: que el encabezado (# NN) coincida con el nombre del archivo
# y que no haya dos documentos con el mismo contenido (copias cruzadas).
set -uo pipefail
cd "$(dirname "$0")/.."
fallos=0

echo "== 1) encabezado vs nombre de archivo =="
for f in docs/*.md; do
  num_archivo=$(basename "$f" | grep -oE '^[0-9]+')
  num_head=$(head -1 "$f" | grep -oE '^# [0-9]+' | grep -oE '[0-9]+')
  if [ "$num_archivo" != "${num_head:-}" ]; then
    echo "  ✗ $f  → encabezado: ${num_head:-ninguno} (esperado $num_archivo)"
    fallos=$((fallos+1))
  fi
done
[ "$fallos" -eq 0 ] && echo "  ✓ todos coinciden"

echo "== 2) documentos con contenido duplicado =="
dups=$(md5 -q docs/*.md | sort | uniq -d)
if [ -n "$dups" ]; then
  for d in $dups; do
    echo "  ✗ contenido idéntico en:"
    for f in docs/*.md; do [ "$(md5 -q "$f")" = "$d" ] && echo "      $f"; done
  done
  fallos=$((fallos+1))
else
  echo "  ✓ sin duplicados"
fi

echo "== 3) enlaces internos a docs/NN que no existen =="
rotos=0
for f in docs/*.md; do
  # el índice de casos (49) lista archivos PLANEADOS que aún no se escriben: no son enlaces rotos
  case "$f" in docs/49-*) continue;; esac
  # se ignoran las citas a docs de OTROS proyectos (p. ej. la tortillería)
  refs=$(grep -v 'tortill' "$f" | grep -oE '\b(0[0-9]|[1-9][0-9])-[a-z0-9-]+\.md' | sort -u)
  for ref in $refs; do
    if [ ! -f "docs/$ref" ] && [ ! -f "docs/casos/$ref" ]; then
      echo "  ✗ $f cita $ref (no existe en docs/ ni en docs/casos/)"; rotos=$((rotos+1))
    fi
  done
done
[ "$rotos" -eq 0 ] && echo "  ✓ sin enlaces rotos"

echo
if [ "$fallos" -eq 0 ] && [ "$rotos" -eq 0 ]; then echo "RESULTADO: docs íntegros ✅"; else echo "RESULTADO: $fallos problema(s) de integridad y $rotos enlace(s) roto(s) ❌"; fi
