#!/usr/bin/env bash
# Escribe el sello de revisión que usa el candado de commit (~/.hermes/agent-hooks/candado-commit.py).
#
# Uso:
#   ./scripts/sellar-revision.sh "APROBADO — entrega 3 (H-01, 137, 138)"
#
# Regla: SOLO se corre cuando el agente revisor ya dio APROBADO sobre el código tal como está.
set -euo pipefail
cd "$(dirname "$0")/.."

veredicto="${1:-APROBADO}"
fecha="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
commit="$(git rev-parse --short HEAD 2>/dev/null || echo 'sin-commit')"

huella=$(python3 - <<'PY'
import hashlib, pathlib
repo = pathlib.Path(".").resolve()
ext = {".java", ".sql", ".kt", ".xml", ".gradle", ".sh"}
h = hashlib.sha256()
archivos = [f for c in ("services",) if (repo/c).exists()
            for f in sorted((repo/c).rglob("*")) if f.is_file() and f.suffix in ext]
for f in sorted(archivos):
    h.update(str(f.relative_to(repo)).encode()); h.update(b"\0")
    h.update(f.read_bytes()); h.update(b"\0")
print(f"{h.hexdigest()} {len(archivos)}")
PY
)
solo_huella="${huella% *}"
cuantos="${huella##* }"

cat > docs/.revision-aprobada.json <<JSON
{
  "veredicto": "${veredicto}",
  "fecha": "${fecha}",
  "commit": "${commit}",
  "huella_codigo": "${solo_huella}",
  "archivos_revisados": ${cuantos},
  "alcance": "services/"
}
JSON

echo "✅ Sello escrito en docs/.revision-aprobada.json"
echo "   veredicto : ${veredicto}"
echo "   commit    : ${commit}"
echo "   archivos  : ${cuantos}"
echo "   huella    : ${solo_huella:0:16}…"
