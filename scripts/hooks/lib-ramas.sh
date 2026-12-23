#!/usr/bin/env bash
# Funciones comunes de los hooks del flujo de ramas (docs/89).
# Flujo: la rama de trabajo sale de `release`, se une a `release`; `release` completa se une a `dev`;
# `dev` con todo probado se une a `main` (producción).

RAMAS_PROTEGIDAS="main dev release"
# Prefijos permitidos para ramas de trabajo (`claude/` es la rama que asigna el entorno de Claude Code).
PATRON_RAMA_DE_TRABAJO='^(feat|fix|docs|chore|test|claude)/[A-Za-z0-9._-]+$'

rama_actual() { git symbolic-ref --quiet --short HEAD 2>/dev/null || true; }

es_protegida() {
  local r="$1" p
  for p in $RAMAS_PROTEGIDAS; do [ "$r" = "$p" ] && return 0; done
  return 1
}

fallar() { echo "BLOQUEADO (flujo de ramas, docs/89): $*" >&2; exit 1; }
