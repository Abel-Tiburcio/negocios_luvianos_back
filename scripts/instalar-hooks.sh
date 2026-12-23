#!/usr/bin/env bash
# Activa los hooks del flujo de ramas (docs/89) en esta copia del repositorio. No toca producción ni sube nada.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
chmod +x scripts/hooks/*
git config core.hooksPath scripts/hooks
echo "Hooks activos: $(git config core.hooksPath)"
