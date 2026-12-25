# 92 — Servicio `pedidos`: qué es, qué hace y qué se espera de sus pruebas

**Estado:** 🟡 decisiones de §9 aprobadas por el dueño el 24-12-2026 (276 a 280 de `docs/14`); **falta su aprobación final del documento** antes de programar (decisión 99) · **Base:** `docs/81` (estados, aprobado), `docs/06` §`pedido`/`pedido_item`/`reserva_stock`, `docs/04` RF-E01 a RF-E09 y RF-N01 a RF-N06, `docs/20` (programados), `docs/27` §saga, `docs/84` (catálogo, pasos 4 a 8), `docs/89` (flujo de ramas) · **Rama:** `docs/servicio-pedidos`.

> **Para qué sirve.** `pedidos` es el servicio que dueña el **carrito y el pedido** y mueve su máquina de estados. Este documento es el equivalente de `docs/84` para `pedidos`: dice qué es y qué **no** es, sus tablas, sus llamadas, las reglas que las pruebas deben demostrar y el orden de construcción. Se escribió **sin inventar reglas**: todo lo de los estados sale de `docs/81`; lo que falta decidir va marcado 🟡 en §9.

## 0. Glosario

| Palabra | Qué es |
|---|---|
| **Carrito** | Lo que un cliente va juntando; **de un solo negocio** (RF-E02: dos negocios son dos carritos y dos pedidos). |
| **Pedido** | La compra confirmada de un carrito: artículos, cantidades, precios del momento, dirección y total. |
| **Reserva de stock** | Unidades que `catalogo` aparta para un pedido mientras se paga (columna `stock_reservado` del artículo). |
| **Copia (snapshot)** | Nombre, precio y atributos del artículo y la dirección **copiados al crear el pedido**: un cambio posterior no altera un pedido ya hecho. |
| **Llave de idempotencia** | Un código que manda el front para que repetir «crear pedido» o «pagar» **no duplique** nada (RF-E08). |

## 1. Qué es `pedidos` y qué NO es

| `pedidos` **sí** | `pedidos` **no** |
|---|---|
| Es dueño de `carrito`, `pedido`, `pedido_item` y del historial de estados | No guarda productos, precios de lista ni stock: eso es `catalogo` |
| Mueve la máquina del **pedido** de `docs/81` §2 y §3 | No mueve la del **envío** (`envios`) ni la del **pago** (`pagos`) |
| Pide a `catalogo` reservar, liberar y consumir stock | No cobra ni reembolsa: pide a `pagos` |
| Cancela por falta de pago a los 30 min y cierra a las 72 h | No elige repartidor: lo hace el admin en `envios` |
| Guarda la copia de la dirección y de los artículos | No calcula el costo de envío: lo cotiza `envios` y `pedidos` lo congela |

## 2. Reglas ya decididas que aplican a todo `pedidos`

| Regla | Fuente |
|---|---|
| Aislamiento por negocio y por comprador (`negocio_id` + RLS); un comprador ve **solo sus** pedidos, un negocio **solo los suyos** | `AGENTS.md`, `docs/42` |
| Dinero en `DECIMAL(12,2)`, moneda `MXN`; nunca flotantes | `AGENTS.md` |
| Todo cambio de estado, cancelación y reembolso pedido **se audita** con antes y después; nada de datos sensibles en logs | `AGENTS.md`, `docs/83` |
| Un pedido es de **un solo negocio** | RF-E02 (decisión D3) |
| El precio y el nombre se **copian** al crear; el stock se descuenta **al confirmar el pago**, no al agregar al carrito | RF-C07, `docs/06` §regla 1 |
| Sin pago confirmado (o efectivo autorizado) no pasa a `PREPARANDO` | RF-N04 |
| El cliente cancela **solo hasta `PAGADO`**; después necesita que el negocio apruebe | RF-E07, decisión 246 |
| Reintentar «crear pedido» o «pagar» no duplica | RF-E08 |
| `CERRADO` solo a las 72 h sin disputa; la disputa solo desde `ENTREGADO` | `docs/81` §3, decisiones 244 y 245 |
| Un 429 no se audita | decisión 274 |
| Dominio Java puro, sin Spring/JPA/HTTP | `AGENTS.md` |

## 3. Tablas (esquema `pedidos`, un esquema por servicio)

| Tabla | Para qué | Columnas clave |
|---|---|---|
| `carrito` | El carrito vigente de un cliente en un negocio | `id`, `comprador_id`, `negocio_id`, `creado_en`, `actualizado_en`, `version` |
| `carrito_item` | Líneas del carrito | `carrito_id`, `articulo_id`, `cantidad` |
| `pedido` | La compra | `id`, `folio`, `negocio_id`, `comprador_id`, `direccion_entrega_snapshot`, `zona_id`, `estado`, `subtotal`, `descuento`, `costo_envio`, `impuestos`, `total`, `moneda`, `ventana_entrega_desde/hasta`, `programado_para`, `creado_en`, `pagado_en`, `entregado_en`, `cancelado_en`, `idempotency_key` **único**, `version` |
| `pedido_item` | Líneas con copia | `pedido_id`, `producto_id`, `articulo_id`, `nombre_snapshot`, `precio_unitario`, `cantidad`, `descuento`, `total_linea`, `atributos_snapshot` |
| `pedido_estado_historial` | Cada cambio de estado | `pedido_id`, `de`, `a`, `quien` (persona o `SISTEMA`), `motivo`, `en` |
| `evento_saliente` (outbox) | Avisos a otros servicios sin perderlos | `id`, `tipo`, `carga`, `creado_en`, `publicado_en` |
| `auditoria` | Igual que en `identidad` y `catalogo` | inmutable; solo `INSERT` |

La **reserva de stock** la guarda `catalogo` (columna `stock_reservado`, paso 7 de `docs/84`); `pedidos` guarda solo el resultado (🟡 decisión 1: `docs/06` y `docs/27` listan `reserva_stock` dentro de `pedidos`, y `docs/84` ya la puso en `catalogo`; se propone una sola dueña).

## 4. Estados y cambios

Son **exactamente** los de `docs/81` §2 y §3 (13 estados, 17 cambios). Este servicio no agrega ni quita ninguno. Lo que sí define aquí es **quién puede pedir cada cambio por la API**:

| Cambio | Lo pide | Cómo llega |
|---|---|---|
| `CREADO → PAGADO` | `pagos` | Evento `pago.capturado` (o efectivo autorizado) |
| `CREADO → CANCELADO` | Cliente · el sistema a los 30 min | `POST …/cancelar` · tarea programada |
| `PAGADO → PREPARANDO` | Negocio | `POST …/aceptar` |
| `PAGADO → CANCELADO` | Negocio (rechaza, con motivo) · cliente | `POST …/rechazar` · `POST …/cancelar` |
| `PREPARANDO → LISTO` | Negocio | `POST …/listo` |
| `PREPARANDO → CANCELADO` | Cliente **con aprobación del negocio** | `POST …/cancelar` + `POST …/aprobar-cancelacion` |
| `LISTO → ASIGNADO → EN_RUTA → ENTREGADO / FALLIDO` | `envios` | Eventos `envio.aceptado`, `envio.en_ruta`, `envio.entregado`, `envio.fallido` |
| `FALLIDO → LISTO / DEVUELTO` | `envios` | Eventos de reintento o de devolución |
| `ENTREGADO → EN_DISPUTA` | Cliente o negocio, en 72 h | `POST …/disputas` |
| `EN_DISPUTA → CERRADO` | Soporte o admin | `POST /v1/admin/disputas/{id}/resolver` |
| `ENTREGADO → CERRADO` | El sistema a las 72 h | Tarea programada |

## 5. Llamadas (API)

### 5.1 Del cliente

| Llamada | Para qué |
|---|---|
| `POST /v1/carritos` · `PUT /v1/carritos/{id}/items` · `GET /v1/carritos/{id}` | Armar el carrito; al abrirlo se **recalcula** precio, stock y envío (RF-E01) |
| `POST /v1/pedidos` (con `Idempotency-Key`) | Crear el pedido desde el carrito: copia artículos y dirección, **congela la cotización** (15 min, RF-N02) y reserva stock |
| `GET /v1/pedidos?cliente=yo` · `GET /v1/pedidos/{id}` | Mis pedidos y su detalle |
| `POST /v1/pedidos/{id}/cancelar` | Cancelar (solo hasta `PAGADO`; después queda pendiente de aprobación) |
| `GET /v1/pedidos/{id}/codigo-de-entrega` | Ver el código de entrega (lo genera `envios`; `pedidos` solo lo expone al comprador) |
| `POST /v1/pedidos/{id}/disputas` · `…/calificaciones` · `…/devoluciones` | Reclamar, calificar (un empleado puede comprar en su negocio pero **no calificarlo**, decisión 222 de `docs/14`) y devolver |

### 5.2 Del negocio

| Llamada | Para qué |
|---|---|
| `GET /v1/negocios/{id}/pedidos?estado=…` | Su bandeja |
| `POST /v1/pedidos/{id}/aceptar` · `…/rechazar` · `…/listo` · `…/aprobar-cancelacion` | Mover el pedido |

### 5.3 Entre servicios (no las ve el front)

| Dirección | Mensaje | Efecto |
|---|---|---|
| `pedidos → catalogo` | `reservar`, `liberar`, `consumir` stock (síncrona, idempotente) | Si no hay stock, el pedido no se crea |
| `pedidos → pagos` | `cobrar`, `reembolsar` | Pedido en `CREADO` hasta recibir `pago.capturado` |
| `pedidos → envios` | `pedido.listo` | Crea el envío `POR_ASIGNAR` |
| `pagos/envios → pedidos` | `pago.capturado`, `envio.*` | Mueve el pedido (los eventos duplicados no repiten el cambio) |

## 6. Reglas de negocio (las que las pruebas deben demostrar)

| # | Regla | Fuente |
|---|---|---|
| RP1 | Un carrito y un pedido son de **un solo** negocio; mezclar dos es 409 | RF-E02 |
| RP2 | Solo se compra de un negocio **`ACTIVO`** y de artículos **`ACTIVO`** con stock; si cambió el precio, se avisa y se recalcula **antes** de pagar | RF-E01, `docs/84` |
| RP3 | `pedido_item` guarda la **copia** de nombre, precio y atributos; editar el producto después no cambia el pedido | `docs/06` regla 1 |
| RP4 | Un comprador ve solo sus pedidos; un negocio solo los suyos; el resto, **403 idéntico** exista o no | `docs/42`, C23 |
| RP5 | `Idempotency-Key` repetida devuelve **el mismo pedido** (200), no uno nuevo; con el mismo valor y otro cuerpo, 409 | RF-E08 |
| RP6 | El stock se **reserva al crear el pedido** y se **libera** al cancelar o vencer (30 min); se **consume** al pagarse | RF-C07, `docs/27` saga |
| RP7 | Sin pago confirmado o efectivo autorizado **no** hay `PREPARANDO` | RF-N04 |
| RP8 | Solo existen los cambios de estado de `docs/81` §3; cualquier otro es **409** y no deja huella | `docs/81` §3 |
| RP9 | Cada cambio de estado se audita y queda en `pedido_estado_historial` con quién y por qué | `docs/83` |
| RP10 | El pedido solo avanza cuando el **envío** lo confirma (el repartidor no toca el pedido) | `docs/81` §1 |
| RP11 | Un evento repetido de `pagos` o `envios` **no** repite el cambio ni duplica reservas | RF-E08, `docs/27` |
| RP12 | A los 30 min sin pago el sistema cancela y libera stock; a las 72 h de `ENTREGADO` sin disputa pasa a `CERRADO` | `docs/81` §3 |
| RP13 | El total = suma de líneas − descuento + envío (+ impuestos), calculado en `DECIMAL`; nunca se confía en el total que manda el front | RF-N01 |
| RP14 | El cliente no cancela después de `PAGADO` sin que el negocio apruebe | decisión 246 |
| RP15 | Una cotización de envío de más de 15 min responde `COTIZACION_VENCIDA` y no crea el pedido | RF-N02 |

## 7. Qué se espera de las pruebas (`AGENTS.md` 11.1)

Estos casos se escriben **antes** de programar, igual que en `docs/84` §8, `docs/88` y `docs/90`. Cada uno nace de una regla de §6.

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| PE1 | Un carrito con artículos de un negocio `ACTIVO` y stock | El cliente crea el pedido | 201; estado `CREADO`; copia de artículos y dirección; total correcto; stock reservado (RP2, RP3, RP6, RP13) |
| PE2 | Artículos de **dos** negocios en un mismo carrito | Se agrega el segundo | **409** `UN_NEGOCIO_POR_PEDIDO` (RP1) |
| PE3 | `[Abuso]` Un total, un precio o un nombre mandados por el front | Se crea el pedido | Se **ignoran**; vale el calculado en el servidor (RP13, mass assignment) |
| PE4 | La misma `Idempotency-Key` y el mismo cuerpo, 10 veces a la vez | Se envían | **Un solo** pedido; todas devuelven el mismo; stock reservado **una** vez (RP5) |
| PE5 | La misma llave con otro cuerpo | Se envía | **409** (RP5) |
| PE6 | Stock insuficiente, negocio suspendido o artículo pausado | Se crea el pedido | **409** con el motivo; no se reserva nada (RP2) |
| PE7 | Un precio que cambió desde que se armó el carrito | Se crea el pedido | Se avisa y se recalcula; no se cobra el precio viejo (RP2) |
| PE8 | `[Abuso]` Un comprador pide un pedido de otro comprador, o un negocio el de otro negocio | Lo consulta o lo mueve | **403** idéntico exista o no (RP4) |
| PE9 | Un pedido `CREADO` | Llega `pago.capturado` | Pasa a `PAGADO`; el stock reservado se **consume**; queda en el historial (RP6, RP9) |
| PE10 | El mismo `pago.capturado` llega dos veces | Se procesa | Un solo cambio; sin doble consumo (RP11) |
| PE11 | Un pedido `CREADO` sin pago a los 30 min | Corre la tarea del sistema | `CANCELADO`; stock **liberado**; auditado (RP12) |
| PE12 | `[Abuso]` Un pedido `PAGADO` sin pago confirmado (forzado por SQL o evento falso) | El negocio acepta | **409**; no pasa a `PREPARANDO` (RP7) |
| PE13 | Para cada par de estados **no** listados en `docs/81` §3 | Se intenta el cambio | **409** y el estado no cambia (RP8; prueba parametrizada con los 13 × 13) |
| PE14 | Un pedido `PAGADO` | El negocio rechaza con motivo | `CANCELADO`; se pide el **reembolso**; queda el motivo (docs/81 §3) |
| PE15 | Un pedido `PREPARANDO` | El cliente cancela | Queda **pendiente de aprobación**; no cambia hasta que el negocio apruebe (RP14) |
| PE16 | Un pedido `LISTO` | `envios` emite `envio.aceptado`, luego `envio.en_ruta`, luego `envio.entregado` | `ASIGNADO → EN_RUTA → ENTREGADO`; un evento **fuera de orden** no mueve nada (RP10) |
| PE17 | El repartidor intenta cambiar el pedido directamente | Llama a la API del pedido | **403**; solo mueve su envío (RP10) |
| PE18 | Un pedido `ENTREGADO` | Pasan 72 h sin disputa | `CERRADO` por el sistema (RP12) |
| PE19 | Un pedido `ENTREGADO` dentro de 72 h | Cliente o negocio abre una disputa | `EN_DISPUTA`; fuera de las 72 h, o desde otro estado, **409** |
| PE20 | Una cotización de envío de 16 min | Se crea el pedido | **409** `COTIZACION_VENCIDA`; no se crea (RP15) |
| PE21 | `[Abuso]` 20 pedidos a la vez de distintos compradores sobre el último artículo en stock | Corren juntos | **Exactamente uno** gana; los demás 409; stock nunca negativo ni sobrevendido (RP6) |
| PE22 | La auditoría falla | Cualquier cambio de estado | Se **cancela** la operación (como en `catalogo`) |
| PE23 | `catalogo` o `pagos` no responde | Se crea o se cobra | El pedido no queda a medias: se compensa (libera reserva) y el error no revela detalles internos |
| PE24 | Un cliente que también es empleado del negocio donde compró | Califica ese negocio | **403** y su calificación no cuenta (decisión 222) |
| PE25 | La migración inicial sobre una base vacía | Se aplica | Crea las tablas con RLS forzada, índices únicos (`idempotency_key`, folio) y la guardia de arranque falla si falta cualquiera |

## 8. Orden de construcción

| Paso | Qué | Depende de |
|---|---|---|
| 0 | Aprobar este documento y las decisiones 🟡; terminar `catalogo` paso 7 (reservas de stock) | — |
| 1 | Esqueleto del servicio, esquema `pedidos`, RLS y prueba con dos negocios y dos compradores | `identidad` con RS256 |
| 2 | Carrito y recálculo | Paso 1 y `catalogo` |
| 3 | Pedido: crear con copia, idempotencia y reserva | Pasos 1 y 2 |
| 4 | Máquina de estados, historial y auditoría | Paso 3 |
| 5 | Eventos de `pagos` y `envios` (con servidores simulados hasta que existan) y tareas de 30 min y 72 h | Paso 4 |
| 6 | Cancelación, rechazo y aprobación de cancelación | Paso 4 |
| 7 | Disputas, calificación y devolución | Paso 5 |

Cada paso lo hace **un agente desarrollador y lo revisa otro** (`AGENTS.md`), en su rama que sale de `release` (`docs/89`).

## 9. Decisiones del dueño (aprobadas el 24-12-2026: 1 con mi recomendación, 2 a 5 «correcto»)

1. **¿Quién guarda la reserva de stock?** `docs/06` y `docs/27` la ponen en `pedidos`; `docs/84` ya tiene `stock_reservado` en `catalogo`. **Recomiendo `catalogo`** (una sola verdad sobre el stock) y que `pedidos` solo la pida; así no hay dos números que se desajusten.
2. **Cancelación por el cliente en `PREPARANDO`:** el documento dice «con aprobación del negocio» sin plazo. **Propongo** que si el negocio no responde en 15 min, el pedido sigue (no se cancela por silencio).
3. **Comunicación entre servicios en el MVP:** `docs/27` propone Kafka o RabbitMQ después; **propongo** eventos por una tabla de salida (outbox) y entrega por HTTP entre servicios en el MVP, sin broker, hasta que un solo servidor deje de alcanzar.
4. **Servidores simulados de `pagos` y `envios`** para probar `pedidos` antes de que existan (igual que la decisión 🟡 de `docs/91`).
5. **Folio del pedido:** formato propuesto `RL-AAAAMM-NNNNNN` (consecutivo por mes); si prefieres otro, se cambia antes del paso 3.

## 10. Qué sigue

Con tu aprobación de este documento se escribe el equivalente de `docs/88` para el paso 1 y se lanza el desarrollador. Antes: terminar `catalogo` pasos 5 a 8.
