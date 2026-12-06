#!/usr/bin/env bash
# check-java21.sh — vigila que el código use Java 21 y no Java 8.
# Reglas: docs/65-reglas-java-21.md (decisión 181).
# Devuelve 0 si está limpio, 1 si hay violaciones. 3 = no verificado.
set -uo pipefail

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC="$REPO/services"
[ -d "$SRC" ] || { echo "no encuentro services/ — NO VERIFICADO"; exit 3; }

fallos=0
avisos=0

informe() { # informe <regla> <descripción> <comando grep...>
  local regla="$1" desc="$2"; shift 2
  local salida
  salida=$("$@" 2>/dev/null | grep -v "/target/" || true)
  if [ -n "$salida" ]; then
    local n; n=$(printf '%s\n' "$salida" | wc -l | tr -d ' ')
    echo "❌ $regla — $desc ($n)"
    printf '%s\n' "$salida" | head -8 | sed 's/^/     /'
    fallos=$((fallos + n))
  else
    echo "✅ $regla — $desc"
  fi
}

echo "=============================================="
echo " Java 21 (docs/65)"
echo "=============================================="

# R1: switch clásico (case X: con dos puntos). Se excluye "default:" y los ternarios.
informe R1 "switch clásico (usa -> y patrones)" \
  bash -c "grep -rnE '^[[:space:]]*case .+:[[:space:]]*$' --include='*.java' '$SRC'"

# R2: .get(0) y .get(size()-1) → getFirst()/getLast() (Sequenced Collections, Java 21).
#     OJO: .get(1) NO se marca: en Java 21 no hay sustituto para el índice 1.
informe R2 ".get(0)/.get(size()-1) → getFirst()/getLast()" \
  bash -c "grep -rnE '\.get\((0|size\(\)[[:space:]]*-[[:space:]]*1)\)' --include='*.java' '$SRC'"

# R3: Collectors.toList() → .toList()
informe R3 "Collectors.toList() → .toList()" \
  bash -c "grep -rn 'Collectors.toList' --include='*.java' '$SRC'"

# R4: concatenación multilínea de cadenas → text block
informe R4 "concatenación multilínea de cadenas → text block" \
  bash -c "grep -rnE '^[[:space:]]*\+[[:space:]]*\"' --include='*.java' '$SRC'"

# R5: Optional.get() sin comprobar → orElseThrow/orElse
informe R5 "Optional.get() sin comprobar → orElseThrow/orElse" \
  bash -c "grep -rnE '\b(opt|opcional|resultado|encontrado)[A-Za-z0-9_]*\.get\(\)' --include='*.java' '$SRC'"

# Aviso (no falla): String.format sin Locale → .formatted()
aviso=$(grep -rn 'String\.format(' --include='*.java' "$SRC" 2>/dev/null | grep -v "/target/" | grep -vc 'Locale' || true)
if [ "${aviso:-0}" -gt 0 ]; then
  echo "⚠️  AVISO — $aviso usos de String.format sin Locale (prefiere .formatted())"
  avisos=$aviso
else
  echo "✅ AVISO — sin String.format sin Locale"
fi

echo "----------------------------------------------"
if [ "$fallos" -gt 0 ]; then
  echo "RESULTADO: $fallos violaciones de Java 21 ❌"
  echo "Reglas y ejemplos: docs/65-reglas-java-21.md"
  exit 1
fi
echo "RESULTADO: Java 21 respetado ✅ (avisos: $avisos)"
exit 0
