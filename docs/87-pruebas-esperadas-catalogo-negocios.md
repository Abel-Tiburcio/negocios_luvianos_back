# 87 — Qué se espera de las pruebas: `catalogo` paso 3, el negocio (alta, revisión, aprobación y suspensión)

**Estado:** ✅ Construido y revisado el 22-12-2026 (802 pruebas). Escrito el 22-12-2026 antes de programar (`AGENTS.md` 11.1) · **Base:** `docs/84` §3, §4.1, §5.2, §5.3, C1 a C8, C27, K3 · `docs/41` §2.2 · **No es nuevo requisito:** baja a casos lo ya decidido; lo que propongo va con 🟡 y sale en la lista final de dudas.

## 1. Qué entra

Las tablas `negocio` (se completan las columnas de `docs/84` §3), `sucursal` y `negocio_categoria_autorizada`; el ciclo `BORRADOR → EN_REVISION → ACTIVO ⇄ SUSPENDIDO`; las rutas del dueño (`POST/PUT /v1/negocios`, `POST/GET …/solicitud`), del admin (`GET /v1/admin/negocios`, `aprobar`, `rechazar`, `suspender`, `categorias-autorizadas`) y la ficha pública `GET /v1/catalogo/negocios/{id}`. Fuera: productos (paso 4), plan y suscripción (`pagos`), zonas de envío (`envios`: `zona_id` queda suelto), el rol `dueno:<id>` dentro del token (lo asigna `identidad`, ver 🟡 1).

## 2. Casos

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| N1 | Una cuenta con correo verificado (`ver` ≠ pendiente en el token) | `POST /v1/negocios` | 201; queda `BORRADOR`; esa persona queda como dueña **de ese negocio** (C1) |
| N2 | `[Abuso]` Una cuenta sin correo verificado | Crea un negocio | **403** (C2) |
| N3 | Dos negocios con el **mismo nombre** | Se crean | Se permite (C27, decisión 219) |
| N4 | `[Abuso]` Un nombre vacío, de más de 120 caracteres, con NUL, control o invisibles | Se crea o edita | **400** `NOMBRE_INVALIDO`, sin pila en el log (mismas reglas que `NombreDeCatalogo`) |
| N5 | El dueño de un `BORRADOR` | Edita datos, local, teléfono y horario | 200; queda auditado con antes y después |
| N6 | `[Abuso]` Otra persona (no la dueña) | Edita o pide la solicitud de ese negocio | **403** idéntico exista o no el negocio (C23) |
| N7 | Un `BORRADOR` con datos incompletos | `POST …/solicitud` | **400** que dice **qué falta** (nombre, categoría abierta, domicilio con pin, teléfono, horario) (C3) |
| N8 | `[Abuso]` Un dueño | Elige una categoría `CERRADA` sin autorización | **403** (C4); `PROHIBIDA`: **403** siempre, aunque el admin intente autorizarla (C5) |
| N9 | El pin | Está fuera de México o de ±90/±180 | **400** |
| N10 | Un `BORRADOR` completo | `POST …/solicitud` | Pasa a `EN_REVISION`; ya no se edita datos de fondo hasta que el admin responda 🟡 |
| N11 | Un `EN_REVISION` | Admin aprueba | `ACTIVO`, auditado; **ahora sí** sale en la ficha pública (C6) |
| N12 | `[Abuso]` Un dueño, cliente o personal que no es admin | `…/aprobar`, `…/rechazar`, `…/suspender` | **403** (C7) |
| N13 | `[Abuso]` Un admin **sin** segundo paso, o sin `est=ACTIVO` o `sid` | Cualquier ruta admin | 401/403, nunca entra (igual que el paso 2) |
| N14 | Un admin | Rechaza **sin motivo** | **400** (C8); con motivo: vuelve a `BORRADOR` y el dueño ve el motivo |
| N15 | Un `ACTIVO` | Admin suspende con motivo | `SUSPENDIDO`; deja de salir en la ficha pública y en la búsqueda; sin motivo **400** |
| N16 | Un `SUSPENDIDO` | Admin reactiva | `ACTIVO`, auditado |
| N17 | Una transición no permitida (p. ej. `BORRADOR → ACTIVO`) | Se intenta | **409** y no cambia nada |
| N18 | Un `ACTIVO` | El dueño cambia **domicilio** o **categorías** | Vuelve a `EN_REVISION` (K3, decisión 262); un cambio de teléfono u horario **no** |
| N19 | Dos admins | Aprueban y rechazan a la vez | Uno gana; el otro **409** (versión) |
| N20 | Un admin | `POST …/categorias-autorizadas` con una categoría `CERRADA` y su evidencia | Queda ligada al negocio y auditada; con `PROHIBIDA` **409**; con `ABIERTA` **409**; sin evidencia **400** |
| N21 | La ficha pública `GET /v1/catalogo/negocios/{id}` | Se pide | Solo `ACTIVO`; sin teléfono, sin `usuario_dueno_id`, sin motivo de rechazo, sin estado interno; uno que no es `ACTIVO` o no existe da el **mismo 404** (C20) |
| N22 | Dos negocios | Cada dueño lista los suyos | Cada uno ve **solo los suyos**; la RLS sigue forzada (C24) |
| N23 | Un negocio `ACTIVO` | Se consulta quién puede aprobarlo | Solo `admin`; el dueño **no** puede aprobarse a sí mismo aunque sea admin de plataforma 🟡 |
| N24 | Cada cambio de estado, datos o categoría autorizada | Ocurre | Una fila en `catalogo.auditoria` con acción, antes y después; si falla la auditoría, el cambio se cancela |
| N25 | Rechazos repetidos | 1000 intentos de un mismo usuario | Auditoría con tope (igual que el paso 1) y 429 por tasa |
| N26 | La guardia de arranque | Falta una política, trigger, índice o privilegio de las tablas nuevas | **El servicio no arranca**; la lista de privilegios esperados incluye `negocio`, `sucursal` y `negocio_categoria_autorizada` |
| N27 | La migración V3 | Se corre sobre V1+V2 con productos y categorías | Funciona; productos y categorías no cambian |
| N28 | `[Abuso]` Mass assignment | El cuerpo trae `estado`, `usuario_dueno_id`, `motivo_rechazo`, `id` | Se ignoran; el estado solo cambia por las rutas de transición |

## 3. Decisiones 🟡 mías (a confirmar al final)

1. **Quién es el dueño mientras el negocio no está aprobado:** el `usuario_dueno_id` guardado en `catalogo.negocio` (el `sub` del token), sin esperar a que `identidad` ponga `dueno:<id>` en el token; esa asignación necesita la llamada entre servicios (decisión 263) y llega cuando exista. Con el rol `dueno:<id>` en el token también se acepta.
2. En `EN_REVISION` el dueño no edita datos de fondo (sí puede ver el estado).
3. El negocio no se borra; se suspende.
4. Un admin que es dueño de un negocio no puede aprobarlo.
5. La RLS de `negocio` se mantiene por id; para el admin y para la ficha pública de un `ACTIVO` se agregan políticas de lectura propias, y la guardia las reconoce.
