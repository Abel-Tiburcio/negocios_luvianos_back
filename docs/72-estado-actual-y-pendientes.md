# 72 — Estado del proyecto: lo hecho, lo que está en curso y lo que falta

**Actualizado:** 22-12-2026 · **Pruebas:** 1015 de `identidad` y 802 de `catalogo`, todas verdes, 1 saltada (`shellcheck` no instalado) (corridas por el coordinador el 22-12) · **Último commit de código:** `46339d1`

> Este documento es **el parte de situación**. Se actualiza cada vez que se cierra una entrega.
> Si algo de aquí no coincide con el código, manda el código y este documento está mal: se corrige.

---

## 1. Lo que está en curso AHORA

| Entrega | Qué | Estado |
|---|---|---|
| **7a-3** | `DarDeBajaUsuario` **mata las sesiones vivas** (decisión 204) | ✅ cerrada: commit `46339d1`, API **1.5.1** |
| **7b-3** | Reconciliar `docs/55`, `59`, `61`, `67` (y `69`, `70`) con lo que ya hace el código | ✅ cerrada el 21-12-2026 (solo documentos; bitácora en `docs/99`) |
| **76** | Pantallas de la app `cliente` (14 pantallas) | ✅ X1 a X3 contestadas (decisiones 214–216). Siguiente: pantallas de `reparto` |
| **77** | Pantallas de la app `negocios` (13 pantallas) | ✅ N1 a N5 contestadas (decisiones 217–222) |
| **78** | Pantallas de la app `reparto` (11 pantallas) | ✅ R1 a R6 contestadas (decisiones 223–229) |
| **79** | Pantallas de la app `admin` (13 pantallas) | ✅ A1 a A6 contestadas (decisiones 230–235) |
| **80** | Auditoría de coherencia de los documentos (8 hallazgos) | ✅ Q1 a Q7 contestadas (decisiones 236–242) |
| **81** | Estados del pedido, del envío y del pago | ✅ E1 a E6 contestadas (decisiones 243–248) |
| **82** | Plan maestro: línea base, regla de cambio, servidor, back y front por fase | ✅ P1 a P4 contestadas (decisiones 249–252). Siguiente: los 4 cambios de `identidad` y el documento de `catalogo` |
| **84** | Servicio `catalogo`: tablas, estados, llamadas, reglas y pruebas esperadas | 🟡 Por revisar: faltan K1 a K7 |
| **83** | Qué se espera de cada prueba: los 4 cambios de `identidad` + la auditoría | ✅ Q1 a Q7 contestadas (decisiones 253–259). Siguiente: aprobar la lista y programar, empezando por la auditoría |
| **83a** | Cambios de `identidad` ya hechos y revisados: **U** auditoría (V5), **J** RS256 (V6, API 1.6.0) y **S** segundo paso (V7, API 1.7.0); **A** `infra/scripts/crear-admin.sh` (sin migración, API 1.7.1); e **I** invitaciones (V8, API 1.8.0) | ✅ Los cuatro cambios de `docs/83` están hechos y revisados |
| **84a** | Servicio `catalogo`, paso 1 de `docs/84` §9: esqueleto, tokens RS256 de `identidad`, RLS forzada, auditoría propia, límite de tasa y la prueba con dos negocios (C24, C23) | ✅ Hecho y revisado en 2 rondas (222 pruebas, 67 mutaciones propias). Sigue en commit local. Faltan los pasos 2 a 8 |
| **84b** | Servicio `catalogo`, paso 2 de `docs/84` §9: categorías y atributos (`docs/86`, K1 a K18): árbol de 2 niveles con 22 abiertas, 4 cerradas y 6 prohibidas, lectura pública solo de las abiertas y administración solo por admin con segundo paso | ✅ Hecho y revisado en 2 rondas (479 pruebas). Sigue en commit local. Faltan los pasos 3 a 8 |
| **84c** | Servicio `catalogo`, paso 3 de `docs/84` §9: el negocio (`docs/87`, N1 a N28): alta, solicitud de revisión, aprobar, rechazar, suspender, reactivar, categorías autorizadas y ficha pública | ✅ Hecho y revisado en 2 rondas (802 pruebas). Sigue en commit local. Faltan los pasos 4 a 8 |
| **84d** | Servicio `catalogo`, paso 4 de `docs/84` §9: productos, artículos, stock y límites del plan (`docs/88`, P1 a P30): crear, publicar, pausar, ajustar stock con versión, límites cargados por el admin, costo guardado y nunca devuelto | ✅ Hecho y revisado en 3 rondas, aprobado en la tercera (998 pruebas). Siguen los pasos 5 a 8 (fotos, búsqueda pública, reservas, costo y ganancia) |
| **84e** | Servicio `catalogo`, paso 5 de `docs/84` §9: fotos del producto (`docs/90`, F1 a F25): subir, listar, borrar, reordenar, marcar principal, ficha pública y archivos públicos; WebP en 3 tamaños sin EXIF | ✅ Hecho (23 a 25-12-2026) · 1132 pruebas · revisor independiente en 2 rondas (CAMBIOS NECESARIOS, APROBADO) · API 0.5.0 |
| **84f** | Servicio `catalogo`, paso 6 de `docs/84` §9: búsqueda pública de productos (`docs/93`, B1 a B25): texto sin acentos ni mayúsculas, categoría, atributos, precio, zona, orden y paginación, con límite de tasa y de búsquedas simultáneas | ✅ Hecho (25-12-2026) · 1264 pruebas · revisor independiente en 2 rondas (CAMBIOS NECESARIOS, APROBADO) · API 0.6.0 |
| **84g** | Servicio `catalogo`, paso 7 de `docs/84` §9: reservas de stock (`docs/94`, RV1 a RV27): reservar, consumir y liberar por rutas internas solo para servicios, caducidad automática por minuto, con límite de tasa por servicio y guardia de arranque ampliada | ✅ Hecho (25-12-2026) · 1433 pruebas · revisor independiente en 2 rondas (CAMBIOS NECESARIOS menores, APROBADO) · API 0.7.0 |
| **83b** | **P**: restablecer y cambiar la contraseña, contraseña temporal de un solo uso y límite de tasa (V9, API 1.9.0; `docs/85`, decisiones 267 a 274) | ✅ Hecho y revisado (1015 pruebas). Cierra el caso A7 de `docs/83`. Sigue en commit local, sin subir a `dev` |
| **75** | Descripción de cómo es y cómo funciona, con las pantallas de acceso al detalle | ✅ 9 preguntas contestadas (decisiones 205–213). Siguiente: pantallas de la app `cliente` |
| **8a** | Catálogo: producto / artículo (nunca «variante»), precio y stock en el artículo | ⏳ después de `docs/75`, **documentar antes de codificar** (decisión 99). Plan de arranque: `docs/74` |

**7a quedó cerrada** (decisiones 200–202): verificación propia → revisión de Hermes con `docs/73` → sello → commit
(`ba5fa31` para 7a-1; 7a-2 en el commit que cierra la entrega). Nada pasa a commit sin sello con huella del código actual.

---

## 2. Lo que ya está hecho y commiteado

### Servicio `identidad` (542 pruebas)

| Bloque | Qué quedó | Evidencia |
|---|---|---|
| **6a–6d** | Registro, activación, login, sesiones, perfil. `FiltroDeToken` con rutas públicas por método + ruta | 421 pruebas al cerrar |
| **Arquitectura** | Migración a hexagonal: `domain/{modelo,valor,estado,politica,instantanea}`, `application/{port/salida,caso,dto,soporte}`, `adapter/{in,out}`, `bootstrap/` | 10/10 reglas estrictas |
| **Java 21** | 0 violaciones (R2 `.get(0)`, R4 concatenación, R5 `Optional.get()`) | `check-java21.sh` |
| **7b-1** | **JWT HS256** + Spring Security: 15 min prod / 12 h qa, claims sin PII, CORS en la cadena, 401/403 en RFC 7807, guardia de entorno, refresco hasheado | `docs/70` |
| **7b-2** | **`POST /v1/sesiones/refrescar`** con rotación y detección de reuso (familia revocada), **logout inmediato** (lista negra de `sid`), **cierre idempotente 204** | commit `2f99e21` · `docs/71` |
| **7a** | **Roles con endpoints**: `POST /v1/roles` 201, `DELETE /v1/roles/{id}` 204 (revoca y **mata las sesiones**), `GET /v1/usuarios/yo/roles`, `GET /v1/negocios/{negocioId}/roles`. `puedeVender` **real** (cierra la 139). Baja que revoca roles **y cierra las sesiones vivas** en la misma transacción (7a-3) | `docs/69` §11 · API **1.5.0** y **1.5.1** |

### Documentación

76 documentos en `docs/`. Los nuevos de esta racha: `62` (convenciones para cualquier proyecto),
`64` (acceso a datos), `65` (Java 21), `66` (cómo se guarda un usuario), `67` (revisión de
arquitectura), `68` (guía + prompt para otros proyectos), `69` (roles — el de 7a), `70` (JWT),
`71` (cierre JWT), `72` (este).

### Herramientas (`scripts/`)

| Script | Qué hace |
|---|---|
| `test-todo.sh` | 5 pasos: núcleo, persistencia, API, Java 21, arquitectura estricta |
| `check-arquitectura.sh` | 10 reglas de dependencia y nombres · `--estricto` bloquea |
| `check-java21.sh` | R2/R4/R5 sobre todo el código |
| `check-docs.sh` | enlaces internos rotos |
| `sellar-revision.sh` | sello SHA-256 de `services/` en `docs/.revision-aprobada.json` |

### Hooks activos (6)

| Hook | Qué impide |
|---|---|
| **`dev-y-revisor.py`** | **que se commitee código sin una revisión posterior de otro agente** |
| `candado-commit.py` | commit si el código cambió después del sello |
| `candado-secretos.py` | secretos en el repositorio |
| `protector-de-secretos.py` | imprimir secretos en terminal |
| `interfaces-primero.py` | clases nuevas del núcleo sin interfaz/puerto |
| `bot-dark-tab-guard.py` | (de otro proyecto) |

---

## 3. Lo que falta, en orden

| # | Qué | Documento | Nota |
|---|---|---|---|
| ~~1~~ | ~~**7a-1**~~ | `docs/69` §4–§5 | ✅ `ba5fa31` |
| ~~2~~ | ~~**7a-2**~~ — casos de uso, 4 endpoints, `puedeVender` real, quitar un rol mata la sesión | `docs/69` §7 · §9 bis | ✅ `bf8235a` |
| ~~3~~ | ~~**7b-3**~~ — reconciliar documentos desfasados | `docs/71` Parte 3 | ✅ 21-12-2026 |
| 4 | **Servicio `catálogo`** — productos y artículos (precio y stock en el artículo) | `docs/06`, `docs/39` | no empezado |
| 5 | **Servicio `negocios`** — hoy `negocio_id` es referencia suelta sin FK | `docs/27` | deuda asumida |
| 6 | **Precios y planes** — siguen sin definir (Escalera B aprobada, falta el cierre) | `docs/07` §25 | espera al dueño |

### Deudas abiertas (medidas, no escondidas)

| Deuda | Dónde se anotó | Cuándo se paga |
|---|---|---|
| Lista negra de sesiones **en memoria** → Redis con más de una instancia | decisión 194 | al escalar a 2 instancias |
| `negocio_id` **sin FK**: se puede dar rol en un negocio inexistente | decisión 193 | al existir el servicio `negocios` |
| 403 de CORS en **texto plano** (no RFC 7807) | decisión 195 (d) | inocuo; se corrige con el resto |
| Decisión **177**: `@PersistenceContext` vs inyección por constructor | `docs/14` | cuando se toque ese repositorio |
| Decisión **185**: si el 429 dice `requiereCaptcha` o la app lo deduce | `docs/14` | antes de exponer el captcha |
| El término «rehidratar» (el dueño no lo acepta) | `docs/50` | ya se usa `reconstruir` en el código nuevo |
| Cobertura de líneas no medida (solo mutaciones dirigidas) | — | si se pide |

---

## 4. Cómo se trabaja aquí (regla del dueño, 06-12-2026)

> «Siempre que desarrolles, **1 agente desarrollando y otro revisando** lo que desarrolle, sí o sí.»

```
1. Documento aprobado          (nada de código sin documento: decisión 99)
2. Agente DESARROLLADOR        (subagente) contexto limpio; implementa, prueba, sonda; NO commitea
3. HERMES revisa               ← el revisor soy yo: corre las pruebas, repite los comandos y MUTA el
                               código para ver si las pruebas lo cazan (checklist: docs/73)
4. Sello + commit              sellar-revision.sh solo si el veredicto es APROBADO
```

**Y ahora está forzado por el hook `dev-y-revisor.py`:** si el commit toca
`services/**/*.java|sql` y (a) no hay sello, (b) el sello no dice **APROBADO** o (c) el código cambió
después de revisarlo, el commit se **bloquea** con el mensaje que dice qué falta.

**El checklist con el que se revisa y el formato fijo del veredicto están en [`docs/73`](73-revision-de-entregas.md).**

**Lo que el hook NO garantiza:** que la revisión sea buena — el hook solo comprueba que existe, que
dice APROBADO y que corresponde al código que se va a commitear. La calidad la pone el checklist de
`docs/73`, y por eso el revisor tiene que **correr y mutar**, no leer el reporte del agente.

---

## 5. Cómo se levanta (3 comandos)

```bash
docker compose -f infra/docker-compose.yml up -d          # PostgreSQL 5423
cd services/identidad && ./mvnw spring-boot:run           # API 8070
curl http://localhost:8070/actuador/salud
```

Verificación completa: `./scripts/test-todo.sh` (445 pruebas + 3 verificadores).

---

## 8. Modelo local (Ollama en pc2): probado y descartado

Medido el 07-12-2026 (decisión **203**). `qwen3:4b` y `qwen2.5-coder:3b` con 2,3 GB en VRAM:
5 tokens en 12 s · una línea de código en 67 s (y sin obedecer) · la tarea de la baja: **232 s,
1 800 tokens, 141 líneas de razonamiento en bucle, 0 de Java**. Con herramientas ni arranca: Hermes
pide ≥64 000 de contexto y con 65 536 muere a los 420 s.

**Mientras no haya GPU ≥ 12 GB en pc2, no se usa para desarrollar.** El perfil `dev_ollama` se eliminó.
