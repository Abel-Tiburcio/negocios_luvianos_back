# 00 — Plan de documentación

**Estado:** ✅ **CERRADO** (04-12-2026) — pendiente solo confirmar la lista de documentos futuros (35–39), que no bloquea nada.
**No contiene dudas de negocio:** contiene el mapa y las reglas para saber dónde está cada cosa.

Objetivo: llegar al primer commit de código con **todas las decisiones cerradas**, para no rehacer
módulos a medio camino. Cada documento tiene un dueño de decisión (Abel) y un responsable de
redacción (Hermes).

**Estado real a hoy:** 33 documentos + este plan. Código: **0 líneas** (por acuerdo).

## 1. Etapas y qué documentos cubren (actualizado)

| Etapa | Qué define | Documentos | Estado |
|---|---|---|---|
| **A — Entender** | Problema, alcance, huecos | 01, 02, 30 | ✅ Cerrada |
| **B — Producto** | Roles, requisitos, catálogo, campañas | 03, 04, 05, 19, 29 | ✅ Cerrada |
| **C — Negocio** | Dinero, envíos, pagos, fiscal | 07, 08, 09, 17, 18, 20, 21, 22 | 🟡 Cifras por validar |
| **D — Sistema** | Datos, seguridad, legal, arquitectura | 06, 10, 11, 12, 27, 31 | ✅ Cerrada (12 es histórico) |
| **E — Ejecución** | Roadmap, promoción, operación, pruebas | 13, 23, 24, 25, 26, 28, 32 | 🟡 Falta aprobar VPS y flujo |

## 2. Índice por función

| Grupo | Documentos |
|---|---|
| **Entender el proyecto** | 01 revisión · 02 visión · 30 guía de la aplicación |
| **Producto** | 03 roles · 04 requisitos · 05 catálogo · 19 calendario · 29 configuración/campañas |
| **Negocio** | 07 precios · 08 envíos · 09 pagos · 17 cotizador · 18 devoluciones · 20 programados · 21 fiscal · 22 fletes |
| **Sistema** | 06 datos · 10 seguridad · 11 legal · 12 arquitectura (histórico) · 27 microservicios · 31 errores |
| **Ejecución** | 13 roadmap · 23 stack · 24 herramientas · 25 operación · 26 seguridad servidor · 28 promoción · 32 pruebas |
| **Integración** | 15 API pública · 16 sincronización P1↔P2 |
| **Control** | 14 decisiones · 98 control de cifras · 99 registro de revisiones |

## 3. Orden recomendado de lectura para ti

1. **30** (guía de la aplicación) — el más corto, explica el conjunto.
2. **01** (revisión de tu idea) — qué se corrigió de lo que pediste.
3. **07** (precios) — es donde están las cifras que hay que validar.
4. **14** (decisiones) — lo decidido y lo que falta.
5. El resto, por tema, cuando lo necesites.

## 4. Documentos que faltan de verdad (y cuándo se escriben)

| Documento | Se escribe cuando | Prioridad |
|---|---|---|
| **33 — Guía del usuario final** | ✅ Ya escrito (base para el centro de ayuda y para un skill) | — |
| **34 — Venta y onboarding de negocios** | ✅ Ya escrito (qué necesitas para vender mensualidades) | — |
| **35 — Manual operativo del reparto** | Exista la operación real (protocolo, horarios, qué hacer si…) | Alta |
| **36 — Contratos base** | Haya abogado revisando (TyC cliente, TyC negocio, repartidor) | Alta (bloquea abrir) |
| **37 — Manual de marca** | Haya logo y colores definidos | Media |
| **38 — Centro de ayuda / FAQ** | Haya usuarios reales preguntando | Media |
| **39 — Plan de lanzamiento del piloto** | 30 días antes de abrir | Alta |

> Los antiguos "15–19" que aparecían aquí eran una lista provisional: ya se cubrieron con los
> documentos reales (32 es el plan de pruebas, 25–26 la operación y seguridad).

## 4 bis. Revisión final del dueño (acuerdo del 04-12-2026)

Cuando terminemos de revisar **todos** los documentos, el dueño hará **una pasada final** con
"visto bueno" sobre cada uno. Mientras tanto, los documentos cerrados se marcan ✅ **CERRADO
(visto bueno final pendiente)**.

Estado de avance de la revisión archivo por archivo:

| Doc | Estado |
|---|---|
| 00 | ✅ cerrado |
| 01 | ✅ cerrado (visto bueno pendiente) |
| 02 | ✅ cerrado (visto bueno pendiente) |
| 03 | ✅ cerrado (visto bueno pendiente) |
| 04 | ✅ cerrado (visto bueno pendiente) |
| 05 → 14 | ✅ cerrados (07 y 11 con pendientes de cifras/abogado; 14 ordenado) |
| 15 → 38 | 🟡 por revisar (35 a 38 son nuevos) |
| 39 · 41 · 43 · 44 · 45 · 46 · 47 · 49 · 50 | ✅ **revisados por el dueño (05-12-2026)**: "lo veo bien" |
| 39 | ✅ ficha de `usuario` aprobada |
| 40 | 🟡 estructura del proyecto + estrategia de pruebas (para aprobar) |
| 41 | 🟡 datos por rol y pantallas de identidad (para aprobar) |
| 42 | 🟡 jerarquía de permisos, datos sensibles y menú configurable (para aprobar) |
| 43 | 🟡 **especificación operativa** (roles, 40 acciones, 18 operaciones, reglas) — para aprobar |
| 44 | 🟡 perfiles configurables (plantillas + ajustes por persona) — para aprobar |
| 45 | 🟡 detalle perfil por perfil (**Dueño** en revisión) |
| 46 | 🟡 **fichas por perfil** (formato del proyecto de la tortillería, adaptado) |
| 47 | 🟡 **jerarquía + auditoría + acceso con código/orden** (mismo formato) |
| 48 | ✅ pantalla de precios configurables |
| 49 | ✅ casos de prueba por funcionalidad (+ `casos/01-identidad-usuario.md`) |
| 50 | ✅ modelo de dominio de `Usuario` — **implementado y aprobado por el revisor** (123 pruebas) |
| 51 | ✅ recorrido: cómo se decide el rol |
| 52 | ✅ cómo entra el admin (primer admin por script, 2 pasos) |
| 53 | ✅ lista de verificación del agente revisor |

## 5. Regla de cambios (obligatoria)

Cuando una decisión o una cifra cambie:

1. Se actualiza el documento del tema.
2. Se anota en **`99-registro-de-revisiones.md`**: fecha, documento, qué cambió y por qué.
3. Si es una **cifra**, además se actualiza **`98-control-de-cifras.md`** con su estado
   (SUPUESTO / CALCULADO / VERIFICADO / MEDIDO / APROBADO).
4. Nunca se cambia un número sin dejar el anterior y el motivo. Así no se repite lo que pasó con
   la escalera de precios (dos versiones sin rastro).

## 6. Cierre de la etapa de documentación

La documentación se considera **cerrada** cuando:

- [ ] Todos los pendientes de los 34 documentos están resueltos o marcados como "no aplica".
- [ ] `14-decisiones-pendientes.md` no tiene decisiones **críticas** abiertas (las pospuestas
      quedan con fecha de revisión).
- [ ] Las cifras de `98-control-de-cifras.md` no tienen ningún **[SUPUESTO]** que afecte precios.
- [ ] Leíste los documentos 30 (guía), 31 (errores) y 32 (pruebas).
- [ ] Contador y abogado identificados (aunque no contratados).

### Qué se desbloquea al cerrar

| Antes de cerrar | Después de cerrar |
|---|---|
| Solo documentación | Se crea el repositorio de código |
| Nada de `pom.xml` ni migraciones | Esqueleto: gateway + identidad + catalogo (doc 27) |
| Precios "por definir" | Precios cargados en `configuracion` (sin tocar código) |
| Sin VPS | Se contrata el VPS de 8 GB y se corre el checklist del doc 26 |

### Los primeros 10 pasos al cerrar

1. Crear el repositorio privado con `main` y `develop` protegidas.
2. Copiar `AGENTS.md`, `CLAUDE.md` y `docs/` al repo.
3. Configurar los 6 workflows de GitHub Actions (doc 28 §12).
4. Contratar el VPS (8 GB) y ejecutar el checklist de seguridad (doc 26 §8).
5. Esqueleto de `gateway` + `identidad` + `catalogo` con hexagonal.
6. Base: esquemas por servicio + Flyway + RLS (doc 27 §4).
7. Login y roles con JWT + pruebas de aislamiento (obligatorias).
8. Catálogo mínimo + imágenes con el pipeline del doc 23 §4 bis.
9. Desplegar a QA y correr el plan de pruebas del doc 32 (usuarios y catálogo).
10. Después: pedidos → envíos → pagos, en ese orden.

### Lo que NO se hace al cerrar

- No se levantan los siete servicios el primer día (doc 27 §1).
- No se cargan precios definitivos sin medir costos reales (doc 07 §5).
- No se abre al público sin aviso de privacidad y términos (doc 11).

---

## 🗣️ Comentarios del dueño

> «Aquí nos haría falta generar el documento que es para ver cómo funciona o cómo funcionará para
> iniciar a generar un skill para rehacer la guía para el usuario, ¿no? Hace falta documentar qué
> necesitamos para, digamos, venderlo por mensualidad.»

## 🤖 Respuesta del agente (Hermes)

**1) Documento de funcionamiento para el usuario → `33-guia-del-usuario-final.md`.**
Escrito en lenguaje de usuario (no técnico), con los pasos exactos de cliente, negocio y
repartidor. Sirve para tres cosas: base del centro de ayuda, guion para un skill de soporte, y
prueba de que el producto se entiende sin explicación.

**2) Qué necesitas para venderlo por mensualidad → `34-venta-y-onboarding-de-negocios.md`.**
Incluye precio y qué incluye, guion de venta, objeciones, contrato, datos que hay que capturar,
capacitación de 30 minutos, cobro y facturación, y el checklist de alta.

**3) Lo que estaba mal en este documento (corregido):**
- Decía "nada pendiente" cuando sí tenías un comentario abierto.
- La lista de "documentos que faltan" (15–19) estaba desactualizada: se contradecía con los
  documentos reales que ya existen (32 es el plan de pruebas, 25–26 operación y seguridad).
- Las etapas A–E no mencionaban los documentos 15–32 creados después.

## 📌 Pendientes para cerrar este documento

- [ ] Confirmar que la lista de documentos faltantes (35–39) es la correcta.
- [ ] Leer el doc 33 y decir si el lenguaje sirve para el usuario real de Luvianos.
- [ ] Revisar el doc 34 antes de vender la primera mensualidad.
