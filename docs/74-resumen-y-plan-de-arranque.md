# 74 — Resumen del proyecto y plan para ir arrancando

**Estado:** 🟡 borrador para revisión del dueño (21-12-2026) · **Base:** `main` en `46339d1` (API 1.5.1)

> Para qué sirve este documento: en una sola página, **qué tenemos hoy** en Ruta Luvianos, **qué falta** y
> **en qué orden conviene avanzar**. No sustituye a `docs/72` (el parte de situación detallado) ni a
> `docs/13` (el roadmap): los resume y los pone en orden de trabajo.
> Si algo de aquí no coincide con el código, manda el código y este documento se corrige.

---

## 0. Glosario mínimo (palabras que aparecen abajo)

| Palabra | Qué es, en una línea |
|---|---|
| **Servicio** | Un programa del back que hace una sola cosa (ej. `identidad` = cuentas y sesiones). Vive en `services/`. |
| **Endpoint** | Una dirección de la API que la app llama, ej. `POST /v1/sesiones` para iniciar sesión. |
| **JWT / token** | El "gafete" que recibe la app al iniciar sesión; se manda en cada llamada para decir quién eres. |
| **Migración** | Un archivo SQL numerado (`V1`, `V2`…) que crea o cambia tablas; Flyway los aplica en orden. |
| **RLS** | *Row Level Security*: candado de PostgreSQL que impide que un negocio vea filas de otro aunque el código se equivoque. |
| **Gateway** | La "puerta de entrada" del back: recibe todas las llamadas y las manda al servicio correcto. |
| **CI** | Integración continua: GitHub compila y corre las pruebas solo, en cada cambio que se sube. |
| **Sello** | Archivo `docs/.revision-aprobada.json` que dice "este código lo revisó otro agente y salió APROBADO". |

---

## 1. Qué es Ruta Luvianos (en dos líneas)

Un mercado en línea para los negocios de **Luvianos, Estado de México**: cada **negocio** sube su catálogo,
el **cliente** pide a domicilio y la plataforma entrega con su reparto. El negocio paga una **mensualidad por
plan** (decisión 43): Gratis $0 · Básico $170 · Intermedio $320 · Pro $520 · Ultra $900. Dominio: `rutaluvianos.com`.

Detalle: `docs/02-vision-y-alcance.md`, `docs/07-monetizacion-y-precios.md`.

---

## 2. Qué tenemos hoy

### 2.1 Documentación — muy avanzada

| Qué | Dónde |
|---|---|
| ~76 documentos numerados: visión, roles, requisitos, modelo de datos, precios, envíos, pagos, legal, arquitectura, roadmap | `docs/` |
| Decisiones cerradas (planes, comisión de pasarela, estructura del proyecto, etc.) | `docs/14` §2 |
| Checklist del revisor y formato del veredicto | `docs/53`, `docs/73` |

### 2.2 Back (`negocios_luvianos_back`) — solo existe el servicio `identidad`, y está completo

| Qué hace | Endpoints / evidencia |
|---|---|
| Registro de cuenta y activación por correo | `docs/58`, `docs/59` |
| Inicio de sesión, perfil propio (`GET /v1/usuarios/yo`) | `docs/55` |
| **JWT** de 15 min (12 h en QA) + **refresco que rota** en cada uso y detecta reuso (si roban un refresco, se cierra toda la familia) | `POST /v1/sesiones/refrescar` · `docs/70`, `docs/71` |
| **Cerrar sesión mata el token en el acto** (no espera 15 min) | `DELETE /v1/sesiones/actual` · decisión 194 |
| **Roles**: asignar, quitar, consultar los míos y los de un negocio | `POST /v1/roles`, `DELETE /v1/roles/{id}`, `GET /v1/usuarios/yo/roles`, `GET /v1/negocios/{id}/roles` · `docs/69` |
| `puedeVender` calculado de los roles reales | decisión 139 |
| **Dar de baja** a un usuario revoca sus roles **y** cierra sus sesiones vivas | API 1.5.1 · decisión 204 · commit `46339d1` |

**Números medidos hoy (21-12-2026, en `main`):**

| Dato | Valor | Cómo se midió |
|---|---|---|
| Archivos Java | 261 (83 de pruebas) | `find services -name '*.java'` |
| Anotaciones `@Test` | 520 | `grep -rho '@Test' services` (las pruebas parametrizadas cuentan más casos: `docs/72` reporta 542) |
| Migraciones | 4 (`V1` identidad · `V2` versión optimista · `V3` refresco rotativo · `V4` roles) | `services/identidad/src/main/resources/db/migration` |
| Versión de la API | **1.5.1** | `CHANGELOG.md` |
| Pruebas corridas en esta sesión | **NO VERIFICADO**: no se levantó Maven ni PostgreSQL aquí | — |

**Dónde vive:** el servicio corre en el puerto **8070** y su base PostgreSQL en el **5423**
(`infra/docker-compose.yml`). Los puertos 5434 y 8080 son de Tortillerías y no se tocan.

### 2.3 Herramientas que ya cuidan la calidad

| Herramienta | Qué hace |
|---|---|
| `scripts/test-todo.sh` | Corre núcleo, persistencia, API, Java 21 y arquitectura |
| `scripts/check-arquitectura.sh --estricto` | Verifica las reglas de la arquitectura hexagonal |
| `scripts/check-java21.sh` | Prohíbe el Java viejo (`.get(0)`, concatenar, `Optional.get()`) |
| `scripts/check-docs.sh` | Encabezados de `docs/` y duplicados |
| Hooks `dev-y-revisor.py` / `candado-commit.py` | Bloquean el commit de código sin revisión APROBADA |
| Hooks `candado-secretos.py` / `protector-de-secretos.py` | Ningún secreto entra al repo ni se imprime |

### 2.4 Front (`negocios_luvianos_front`) — vacío

El repositorio existe en GitHub pero **no tiene ningún commit**. Según `docs/12` y `docs/23`, el front es
**Angular (LTS) + PWA** con áreas de cliente, negocio y admin.

---

## 3. Qué NO existe todavía

| Falta | Por qué importa | Documento |
|---|---|---|
| **CI** (GitHub Actions) | Hoy nadie corre las pruebas automáticamente al subir; un error puede llegar a `main` | `docs/13` Fase 1, `docs/23` |
| **RLS** en la base | Es el candado que impide que un negocio vea datos de otro. La Fase 1 exige **una prueba con dos negocios** que lo demuestre | `docs/13` Fase 1, `AGENTS.md` regla 4 |
| **Gateway** | Puerta de entrada única; sin él cada servicio se expone por separado | `docs/27` |
| **Servicio `catálogo`** | Productos y artículos (precio y stock en el **artículo**) | `docs/05`, `docs/06` |
| **Servicio `negocios`** | Hoy `negocio_id` es un número suelto: se puede dar un rol en un negocio que no existe (decisión 193) | `docs/27` |
| **Pedidos, dinero, confianza, bot, piloto** | Fases 3 a 7 del roadmap | `docs/13` |
| **Estados del pedido** | `AGENTS.md` 12.1: «aún hace falta elegirlos» | `docs/06` |
| **Front** | Nada empezado | `docs/12`, `docs/30`, `docs/41` |

### Documentos que quedaron atrasados

| Documento | Qué dice | La realidad |
|---|---|---|
| `docs/72` §1 | La 7a-3 (baja que cierra sesiones) está «🔴 abierta» | ✅ Corregido el 21-12-2026 (paso 1) |
| `CLAUDE.md` | «Fase de documentación. No existe código» | ✅ Corregido el 21-12-2026 |
| `AGENTS.md` (primera línea) | «Este repositorio aún no tiene código» | ✅ Corregido el 21-12-2026 |
| `docs/55`, `59`, `61`, `67` (y `69`, `70`) | Desfasados respecto al código (entrega 7b-3) | ✅ Reconciliados el 21-12-2026; bitácora en `docs/99` |

---

## 4. Decisiones que esperan al dueño

| # | Tema | Qué falta | Documento |
|---|---|---|---|
| **70** | Entornos en tu PC | 🟡 Casi confirmada: DEV y QA en la PC; PROD en casa solo con los 9 requisitos | `docs/35` §4 y §7 |
| **71** | Varios proyectos en la misma PC | Elegir **Docker + Traefik** (recomendado) o **Proxmox**; faltan 5 datos | `docs/35` §8 |
| — | **Estados del pedido** | Elegirlos (`AGENTS.md` 12.1) antes de la Fase 3 | `docs/06` |
| — | **Pruebas para todo** | `AGENTS.md` 11.1: esta vez sí se prueba todo, pero **primero se escribe qué se espera** de cada función/servicio/controlador | `docs/32`, `docs/49` |
| — | **Front: ¿repo aparte o `web/` en el monorepo?** | La decisión 96 dice `web/` dentro del monorepo, pero existe el repo `negocios_luvianos_front` | `docs/14` #96, `docs/40` |

---

## 5. Plan para ir avanzando (en orden)

Cada paso dice si es **solo documentos** (se puede hacer ya) o **código** (pasa por desarrollador +
revisor + sello + tu autorización para subir).

| Paso | Qué | Tipo | Resultado esperado | Documentos que se tocan |
|---|---|---|---|---|
| **1** ✅ | **7b-3: poner documentos al día** (hecho 21-12-2026) — corregir `docs/72`, `CLAUDE.md`, `AGENTS.md` (primera línea) y reconciliar `55`, `59`, `61`, `67` con el código | Solo documentos | Ningún documento contradice al código | `55`, `59`, `61`, `67`, `72` |
| **2** | **Catálogo de pruebas esperadas de `identidad`** (regla 11.1): por cada endpoint, qué entra, qué sale y cada error posible | Solo documentos | Lista que el dueño revisa antes de escribir más pruebas | `docs/49`, `docs/32` |
| **3** | **8a: documentar el catálogo** — producto, artículo, categorías con atributos, imágenes, límites por plan; endpoints y tablas | Solo documentos | Documento aprobado por el dueño (decisión 99: sin documento no hay código) | `docs/05`, `docs/06`, nuevo doc de API de catálogo |
| **4** | **Cerrar la Fase 1**: CI en GitHub Actions · RLS con prueba de dos negocios · gateway | Código | Cada cambio subido corre las pruebas solo; dos negocios no se ven entre sí (prueba automática) | `docs/13` Fase 1, `docs/27` |
| **5** | **Servicio `negocios`**: alta con aprobación del admin; `negocio_id` pasa a tener FK | Código | Ya no se puede dar un rol en un negocio inexistente (cierra la 193) | `docs/27`, `docs/34` |
| **6** | **Servicio `catálogo`** según el documento del paso 3 | Código | Un negocio sube 5 productos en menos de 30 min (criterio de la Fase 2) | `docs/13` Fase 2 |
| **7** | **Arrancar el front** (Angular + PWA): login, registro y perfil contra `identidad` | Código | Se puede crear cuenta e iniciar sesión desde el navegador | `docs/30`, `docs/41` |

> **Actualización 21-12-2026.** Antes del paso 2, el dueño pidió describir **cómo es, qué se usa, cómo funciona
> y cada pantalla**, empezando por el acceso: está en **`docs/75`**. Sus preguntas (§6) se contestan antes de
> seguir con el resto de pantallas y con los pasos 2 y 3.

> **Respondidas (21-12-2026):** las 9 preguntas de `docs/75` §6 están contestadas y registradas como decisiones
> **205–213** en `docs/14`. Queda cerrado, entre otros, el repositorio del front (aparte) y dónde vive el negocio
> (en `catalogo`, con la suscripción en `pagos`).

**Recomendación:** empezar por **1 → 2 → 3**, que no tocan código y dejan todo listo para que el código
de los pasos 4 a 7 salga sin adivinar requisitos.

---

## 6. Cómo se trabaja cada paso de código (recordatorio)

```
1. Documento aprobado por el dueño         (decisión 99)
2. Agente DESARROLLADOR implementa y prueba (no commitea)
3. Agente REVISOR corre, repite y muta      (checklist docs/73)
4. Sello APROBADO + commit                  (hook dev-y-revisor.py lo exige)
5. Push solo con autorización del dueño     (AGENTS.md regla 10)
```

---

## 📌 Pendientes de este documento

- [ ] El dueño revisa el orden del §5 y lo aprueba o lo cambia.
- [ ] Respuestas a las preguntas del §4 (en especial: repo del front y estados del pedido).
- [ ] Al cerrar cada paso, marcarlo aquí y en `docs/72`.
