# 89 — Flujo de ramas: de la rama de trabajo a producción

**Estado:** ✅ Pedido por el dueño y aprobado el 23-12-2026 · **Aplica a:** `negocios_luvianos_back` y `negocios_luvianos_front` · **Hooks:** `scripts/hooks/` (se activan con `./scripts/instalar-hooks.sh`) · **Registro:** decisión 275 de `docs/14`.

## 1. Las ramas

| Rama | Qué es | Quién escribe en ella |
|---|---|---|
| `main` | **Producción.** Solo lo que ya pasó todas las pruebas | Solo se une `dev` |
| `dev` | **Desarrollo.** Lo que ya está completo y validado | Solo se une `release` |
| `release` | **Todo lo que se va a liberar.** Aquí se juntan las ramas de trabajo y se corren las pruebas del conjunto | Solo se unen ramas de trabajo |
| `feat/…`, `fix/…`, `docs/…`, `chore/…`, `test/…` | **Una rama por punto de desarrollo** (ej. `feat/identidad-cambio-de-correo`) | Aquí sí se hace commit |

Nadie hace commit directo en `main`, `dev` ni `release`. El nombre de una rama de trabajo va en minúsculas con guiones.

## 2. El recorrido

```
dev ──► release ──► feat/x ──┐            (la rama de trabajo SALE de release)
                    feat/y ──┼──► release ──► dev ──► main
                    fix/z  ──┘     (pruebas)   (release completa)   (todo probado)
```

1. Una rama de trabajo se crea **desde `release`** y lleva **su documentación y sus pruebas** (se escribe primero lo que se espera, `AGENTS.md` 11.1).
2. Cuando la rama está lista y revisada se une a `release` con `git merge --no-ff`.
3. En `release` se corren **las pruebas del conjunto**. Si falla algo que viene de una rama, **se corrige en esa rama** (nunca directo en `release`) y se vuelve a unir.
4. Cuando `release` está **completa**, se une a `dev`.
5. Cuando todo lo de `dev` pasó las pruebas, `dev` se une a `main` (producción).
6. Todo esto vale para el back y para el front (dos repositorios, el mismo flujo).

**Arranque (23-12-2026):** todo lo hecho hasta hoy ya estaba en `dev`; `release` se crea a partir de `dev` y de ahí salen las ramas nuevas.

## 3. Qué hacen los hooks

| Hook | Qué impide |
|---|---|
| `pre-commit` | Commit directo en `main`, `dev` o `release`; ramas de trabajo con un nombre que no sigue el patrón |
| `pre-merge-commit` | A `main` solo entra `dev`; a `dev` solo entra lo que ya está en `release`; a `release` solo entran ramas de trabajo, y si tocan `services/` o `web/` deben traer cambios en `docs/` **y** pruebas |

Límites: Git no corre hooks en un avance rápido (*fast-forward*); por eso las uniones se hacen **siempre con `--no-ff`**. Con `--no-verify` se saltan; hacerlo a propósito es violar el proceso. Los hooks se activan una vez por copia del repositorio con `./scripts/instalar-hooks.sh`. Siguen vigentes el candado de revisión y la regla 10 de `AGENTS.md`: **`git push` solo con autorización explícita del dueño.**
