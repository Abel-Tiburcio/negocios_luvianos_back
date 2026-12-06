# 28 — Promoción entre entornos y registro de cambios

Decisión del dueño: **desarrollar y probar en su PC (dev), probar en QA y pasar a PROD solo si
cumple**. Y exigencia clave: **llevar registro completo de todo** (scripts, migraciones,
configuración, versiones) para que al mover algo de un entorno a otro **no falte nada**.

## 1. Flujo de promoción

```
 PC del dueño (dev)                 VPS
┌────────────────────┐        ┌──────────────┐        ┌──────────────┐
│ código + tests     │  push  │   QA         │  si    │   PROD       │
│ Docker Compose     │ ─────► │ namespace qa │ cumple │ namespace    │
│ datos falsos       │        │ datos anonim.│ ─────► │ prod         │
└────────────────────┘        └──────────────┘        └──────────────┘
        │                                                      ▲
        └──────────── misma imagen (sha) ──────────────────────┘
```

**Regla de oro: se promueve el MISMO artefacto.** La imagen que se probó en QA es exactamente la
que va a PROD (mismo `sha256`). No se recompila para producción: si se recompila, lo probado ya no
es lo publicado.

## 2. Qué se registra (y dónde)

| Qué cambia | Dónde queda el registro | Quién lo escribe |
|---|---|---|
| Código | Commit + PR en Git | Desarrollador/agente |
| Versión | Tag `vX.Y.Z` + `CHANGELOG.md` | Al cortar release |
| Imagen Docker | `release.yaml` con el **digest** (sha256) | Pipeline |
| Migraciones de base | Carpeta `db/migration` de cada servicio + tabla `flyway_schema_history` | Flyway al aplicar |
| Configuración | `deploy/env/<entorno>.env.example` (sin secretos) | Pipeline/DevOps |
| Secretos | Gestor de secretos (SOPS/Sealed Secrets) + inventario | DevOps |
| **Cada despliegue** | Tabla `despliegue` en la base + `RELEASES.md` | Pipeline (automático) |
| Cambios manuales de emergencia | `RELEASES.md` con motivo + quién + hora | El dueño, inmediatamente después |
| Rollback | Tabla `despliegue` (estado `REVERTIDO`) + nota | Pipeline |

**Nada se hace "por fuera" sin registro.** Si se cambia algo a mano en el servidor, se anota en el
mismo día; si no, en la siguiente promoción no se sabe qué hay allá.

## 3. Estructura de carpetas en el repositorio

```
repo/
├── servicios/
│   ├── identidad/    (pom.xml, src, Dockerfile, db/migration/)
│   ├── catalogo/
│   ├── pedidos/
│   ├── pagos/
│   ├── envios/
│   └── notificaciones/
├── gateway/
├── frontend/         (Angular)
├── deploy/
│   ├── k8s/
│   │   ├── base/            (deployments, services, configmaps)
│   │   └── overlays/
│   │       ├── qa/          (kustomization.yaml, réplicas, recursos)
│   │       └── prod/
│   ├── env/
│   │   ├── qa.env.example
│   │   └── prod.env.example
│   ├── scripts/
│   │   ├── build.sh         (compila imágenes con tag sha)
│   │   ├── promote.sh       (qa → prod, verifica artefacto idéntico)
│   │   ├── verify.sh        (smoke tests post-despliegue)
│   │   ├── rollback.sh      (vuelve a la release anterior)
│   │   ├── migrate.sh       (aplica migraciones de un servicio)
│   │   └── backup-before.sh (respaldo antes de migrar)
│   └── release.yaml         (manifiesto de la versión desplegada)
├── docs/                    (esta documentación)
├── CHANGELOG.md
├── RELEASES.md              (registro histórico legible)
└── AGENTS.md
```

## 4. Manifiesto de release (`deploy/release.yaml`)

Se genera en cada promoción. Es lo que permite **reproducir exactamente** lo que está en cada
entorno:

```yaml
version: 0.3.0
commit: 9f3a1c2
fecha: 2026-12-15T18:30:00Z
entorno: prod
imagenes:
  identidad:      ghcr.io/abel/identidad@sha256:aaaa...
  catalogo:       ghcr.io/abel/catalogo@sha256:bbbb...
  pedidos:        ghcr.io/abel/pedidos@sha256:cccc...
  pagos:          ghcr.io/abel/pagos@sha256:dddd...
  envios:         ghcr.io/abel/envios@sha256:eeee...
  notificaciones: ghcr.io/abel/notificaciones@sha256:ffff...
  gateway:        ghcr.io/abel/gateway@sha256:gggg...
  frontend:       ghcr.io/abel/frontend@sha256:hhhh...
migraciones:
  - servicio: catalogo
    versiones: [V12__atributos_por_categoria.sql, V13__indice_busqueda.sql]
    checksum: 8f2c...
variables_requeridas:
  - DB_URL
  - DB_USER
  - DB_PASSWORD
  - JWT_SECRET
  - PASARELA_API_KEY
aprobado_por: abel
resultado: OK
```

## 5. Tabla `despliegue` (registro automático)

```sql
CREATE TABLE despliegue (
  id            uuid PRIMARY KEY,
  version       text NOT NULL,
  commit_sha    text NOT NULL,
  entorno       text NOT NULL CHECK (entorno IN ('qa','prod')),
  manifiesto    jsonb NOT NULL,          -- release.yaml completo
  aplicado_por  text NOT NULL,           -- usuario del pipeline
  inicio_en     timestamptz NOT NULL,
  fin_en        timestamptz,
  estado        text NOT NULL CHECK (estado IN ('EN_CURSO','OK','FALLIDO','REVERTIDO')),
  detalle       text
);
```

Con eso se responde en segundos: **qué versión está en producción, cuándo se puso, quién la puso y
si falló.**

## 6. Migraciones: reglas que evitan desastres

1. Cada servicio tiene **su propia** carpeta `db/migration` y su propio historial en su esquema.
2. **Una migración aplicada nunca se edita.** Se corrige con una nueva (`V14__fix_...`). Editarla
   cambia el checksum y Flyway se niega a arrancar.
3. Las migraciones deben ser **compatibles hacia atrás** cuando se pueda: primero agregar columna,
   luego llenar, después quitar la vieja en otra release.
4. Antes de migrar en prod: **respaldo** (`backup-before.sh`) y verificación de que el dump existe.
5. Migraciones corren **primero en QA**. Si fallan ahí, no van a prod.
6. Prohibido `ALTER TABLE` manual en cualquier entorno.

## 7. Inventario de configuración (que no falte nada)

Cada servicio declara lo que necesita y **falla al arrancar** si falta algo:

```yaml
# servicios/envios/config-requerida.yaml
- DB_URL
- DB_USER
- DB_PASSWORD
- JWT_SECRET
- CATALOGO_URL
- MAPS_TILES_URL
- OTP_SECRET
```

El pipeline compara este inventario con las variables del entorno destino **antes** de desplegar:
si falta una, **se detiene** en lugar de desplegar un servicio que va a fallar a la primera
petición.

## 8. Scripts: catálogo y regla de uso

| Script | Para qué | Quién lo corre | Cuándo |
|---|---|---|---|
| `build.sh` | Compila todo y etiqueta imágenes con el sha del commit | Pipeline (CI) | Cada push |
| `promote.sh <qa\|prod>` | Verifica manifiesto, compara digests, aplica | Pipeline/CD | Promoción |
| `verify.sh <entorno>` | Smoke tests: salud, login, catálogo, cotizador | Pipeline | Después de desplegar |
| `migrate.sh <servicio>` | Aplica migraciones pendientes | Pipeline | Antes del despliegue |
| `backup-before.sh` | Respaldo obligatorio antes de migrar | Pipeline | Antes de migrar |
| `rollback.sh <entorno>` | Vuelve a la release anterior | Dueño | Si algo falla en prod |

**Regla dura: ningún script se escribe directamente en el servidor.** Todos viven en `deploy/` del
repositorio, versionados y revisados como código. Si un script solo existe en el VPS, no existe.

## 9. Checklist de promoción (obligatorio)

### Antes (QA → PROD)
- [ ] Todos los tests en verde (unitarios, integración, contrato, E2E).
- [ ] `develop` y `release/*` sin conflictos.
- [ ] `CHANGELOG.md` actualizado.
- [ ] Manifiesto `release.yaml` generado con digests.
- [ ] Variables requeridas presentes en prod (inventario §7).
- [ ] Migraciones probadas en QA y **compatibles hacia atrás**.
- [ ] Respaldo de prod verificado.
- [ ] Plan de rollback claro (¿qué hago si falla?).

### Después (en PROD)
- [ ] `verify.sh prod` en verde.
- [ ] Revisar Sentry: sin errores nuevos.
- [ ] Revisar latencia p95 y errores 5xx.
- [ ] Pedido de prueba real (de $1 o de prueba interna) completado.
- [ ] `despliegue` y `RELEASES.md` con estado `OK`.
- [ ] Aviso al dueño con: versión, qué cambió, qué se probó.

## 10. Rollback

| Caso | Acción |
|---|---|
| El servicio falla al arrancar | `kubectl rollout undo` a la release anterior |
| Error funcional detectado | Volver imagen anterior; los datos quedan (migración ya aplicada) |
| Migración destructiva mal aplicada | Restaurar respaldo previo + forward-fix |

Para que el rollback funcione, toda migración debe ser **compatible hacia atrás** o tener plan de
restauración. Esa es la razón de la regla §6.3.

## 11. Lo que NO se hace nunca

1. Copiar archivos al servidor por SSH o `scp` "para arreglar rápido".
2. Cambiar una variable de entorno en el servidor sin registrarla.
3. Editar una migración ya aplicada.
4. Probar en producción.
5. Desplegar en viernes por la tarde sin plan de rollback.
6. Recompilar para producción (siempre se promueve la misma imagen).
7. Dejar un despliegue sin estado final (`OK`/`FALLIDO`/`REVERTIDO`).

## 12. Todo se hace por CI/CD workflows (decisión del dueño)

**Nadie despliega desde su laptop ni por SSH.** Todo pasa por **GitHub Actions**. Esa es también
la forma de que el registro quede solo: GitHub guarda cada ejecución, quién la lanzó y si pasó.

### Los workflows del repositorio

| Archivo | Se dispara con | Qué hace | ¿Toca entornos? |
|---|---|---|---|
| `.github/workflows/ci.yml` | Push y Pull Request | Compila, tests unitarios/integración/contrato, ArchUnit, análisis, build de imágenes **sin publicar** | No |
| `.github/workflows/security.yml` | Semanal + manual | Revisa dependencias vulnerables y secretos filtrados | No |
| `.github/workflows/release.yml` | Push a `release/*` | Publica imágenes al registro y **despliega QA** + E2E (Playwright) | **QA** |
| `.github/workflows/promote-prod.yml` | Tag `v*` (o manual) | **Requiere aprobación** del dueño; respaldo → migraciones → despliegue → `verify.sh` | **PROD** |
| `.github/workflows/rollback.yml` | Manual | Vuelve a una versión anterior registrada | **QA/PROD** |
| `.github/workflows/nightly.yml` | Cron diario | Pruebas de humo contra QA, reporte de estado | **QA** |

### Protecciones que hacen que "por workflow" signifique algo

1. **GitHub Environments** `qa` y `prod` con **required reviewers** en `prod` (tú).
2. **Secretos por entorno**: las llaves de prod **no** están disponibles para jobs de QA.
3. **`main` y `develop` protegidas**: no se empuja directo; PR + CI verde obligatorio.
4. **Permisos mínimos del token** (`permissions: read-all` por defecto, escalar solo lo necesario).
5. **OIDC** si más adelante se conecta a un proveedor cloud (sin llaves de larga vida).
6. **Historial de despliegues en GitHub** = auditoría gratis, además de la tabla `despliegue`.

### ¿Y una emergencia en producción?

Existe, pero **también por workflow**:

```
Acciones → "Hotfix de emergencia" → Run workflow
   ├─ escribe la versión anterior a la que quieres volver
   ├─ requiere tu aprobación (environment prod)
   └─ ejecuta rollback + verify + registra en RELEASES.md
```

No se abre SSH "un minuto" para arreglar: eso es exactamente cómo se pierde el registro.

### Qué se ve cada vez

Cada ejecución deja: quién la lanzó, qué commit, qué versión, qué entorno, resultado y duración.
Con eso, la pregunta **"¿qué está en producción y desde cuándo?"** se responde en 10 segundos.

Documentación: sintaxis de workflows
https://docs.github.com/en/actions/using-workflows/workflow-syntax-for-github-actions ·
eventos que disparan https://docs.github.com/en/actions/using-workflows/events-that-trigger-workflows ·
ambientes y aprobaciones
https://docs.github.com/en/actions/deployment/targeting-different-environments/using-environments-for-deployment ·
ejecución manual https://docs.github.com/en/actions/managing-workflow-runs/manually-running-a-workflow ·
workflows reutilizables https://docs.github.com/en/actions/using-workflows/reusing-workflows ·
endurecimiento y OIDC
https://docs.github.com/en/actions/security-for-github-actions/security-hardening-your-deployments/about-security-hardening-with-openid-connect


aqui nos hace falta validar varios cosas sobre git, para tener una estructura base para las ramas como funcionara cada cosa, es decir explciacion de como se haran las ramas en el readme
tambien quiero una skill especifica para realizar la explicacion de cada cosa que vamos a hacer por ejemplo te comentaba que la tabla de usuarios y un md para la explicacion de esa tabal y todo lo que tiene y porque, y para que es cada anotacion, y lo mismo con las arquitecturas es decir en modelo se crea usuario modelo y se explica porque y tambien con que se referencea en la arquitectura como tal, despues con los demas pero lo vamos a ir mejorando

---

## 🗣️ Comentarios del dueño

> «necesito llevar un control de los scripts… que no falte algo» · «será por CI/CD workflows, no?»

## 🤖 Respuesta del agente (Hermes)

Aplicado: registro en tabla `despliegue` + `RELEASES.md` + manifiesto con digests, inventario de variables y §12 con los seis workflows de GitHub Actions.

## 📌 Pendientes para cerrar este documento

- [ ] Nada: aprobar el flujo cuando se cree el repositorio.
