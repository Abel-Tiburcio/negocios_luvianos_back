# 81 — Estados del pedido, del envío y del pago

**Estado:** 🟡 propuesta para revisión del dueño (22-12-2026) · **Base:** decisión 240 (`docs/80` Q5) · **Cierra, al aprobarse:** `AGENTS.md` 12.1 («aún hace falta elegir los estatus de un pedido»)

> **Para qué sirve.** Hoy los estados están repartidos en `docs/04`, `06`, `20` y `32`, y `ASIGNADO` significa cosas
> distintas según el documento. Este documento los junta en **un solo lugar**: qué estados hay, **quién** hace cada
> cambio, **qué lo dispara** y **qué se ve** en cada pantalla. Cuando lo apruebes, `pedidos`, `envios` y `pagos` se
> construyen sobre esto y los demás documentos lo citan.
>
> **Es una propuesta.** Lo que ya estaba decidido está citado con su fuente; lo que **yo** propongo para cerrar
> huecos va marcado y termina en preguntas (§7).

---

## 0. Glosario

| Palabra | Qué es |
|---|---|
| **Pedido** | La compra de un cliente a **un solo** negocio (decisión D3). Lo ven el cliente y el negocio. |
| **Envío** | El traslado de ese pedido por un repartidor. Lo ven el repartidor y el admin. Un pedido tiene **un envío** (o más, si hubo reintento). |
| **Pago** | El cobro del pedido (tarjeta, transferencia o efectivo). Tiene su propia lista de estados. |
| **Estado terminal** | Un estado del que **ya no se sale** (`CERRADO`, `CANCELADO`, `DEVUELTO`). |
| **Disparador** | Quién o qué provoca el cambio: una persona, o el sistema (por tiempo o por otro cambio). |

---

## 1. Tres máquinas, no una

```
   PEDIDO (cliente y negocio)        ENVÍO (repartidor y admin)        PAGO (cobranza)
   CREADO → PAGADO → PREPARANDO      POR_ASIGNAR → ASIGNADO            PENDIENTE → AUTORIZADO
   → LISTO → ASIGNADO → EN_RUTA      → ACEPTADO → EN_RUTA              → CAPTURADO
   → ENTREGADO → CERRADO             → ENTREGADO | FALLIDO             → REEMBOLSADO | FALLIDO
```

| Máquina | Quién la mueve | Dónde vive |
|---|---|---|
| **Pedido** | Cliente, negocio, sistema | `pedidos` (❌ no existe) |
| **Envío** | Admin, repartidor | `envios` (❌ no existe) |
| **Pago** | Sistema (pasarela), cobranza | `pagos` (❌ no existe) |

**Regla de oro (propuesta):** el **pedido** solo avanza cuando el **envío** lo confirma. Así el cliente nunca ve «en
camino» si el repartidor no ha aceptado ni recogido nada.

---

## 2. Estados del pedido

| Estado | Qué significa | Quién lo ve así | Terminal |
|---|---|---|---|
| `CREADO` | El cliente armó el pedido y falta pagar | Cliente: «Esperando tu pago» | No |
| `PROGRAMADO` | Pagado, pero es para **otro día** (`docs/20`) | Cliente: «Programado para el {día}»; el negocio **no** lo ve en «preparar ahora» | No |
| `PAGADO` | Pago confirmado; espera que el negocio acepte | Negocio: «Por aceptar» | No |
| `PREPARANDO` | El negocio aceptó y lo arma | Cliente: «Preparando» | No |
| `LISTO` | El negocio terminó y espera repartidor (decisión 217) | Cliente: «Listo, buscando repartidor» | No |
| `ASIGNADO` | **Un repartidor aceptó** el viaje (propuesta, §7 E1) | Cliente: «Repartidor asignado» | No |
| `EN_RUTA` | El repartidor recogió y va al cliente | Cliente: «En camino» (ya existe el código de entrega) | No |
| `ENTREGADO` | Entregado con el código correcto y la foto | Cliente: «Entregado»; se abre la ventana de calificar y de disputa | No |
| `FALLIDO` | No se pudo entregar (motivo de una lista) | Cliente y negocio: el motivo | No |
| `DEVUELTO` | El producto regresó al negocio tras un fallo | Cliente y negocio | **Sí** |
| `CANCELADO` | Se canceló antes de entregar | Cliente y negocio: quién y por qué | **Sí** |
| `EN_DISPUTA` | Se abrió un reclamo tras la entrega (`docs/10` §8) | Cliente, negocio y soporte | No |
| `CERRADO` | Terminó todo, sin reclamos | Todos: historial | **Sí** |

---

## 3. Cambios permitidos del pedido

Todo cambio que **no esté en esta tabla no se permite** y el sistema lo rechaza.

| De | A | Quién lo dispara | Condición | Fuente |
|---|---|---|---|---|
| `CREADO` | `PAGADO` | Sistema (pago confirmado) | El pago llegó a `CAPTURADO`, o es efectivo **autorizado** (decisión 215) | `docs/06` §5, RF-N04 |
| `CREADO` | `CANCELADO` | Cliente o sistema | El sistema cancela a los **30 min sin pago** | `docs/06` §5 |
| `PAGADO` | `PROGRAMADO` | Sistema | El pedido es para otro día | `docs/20` §3 |
| `PROGRAMADO` | `PREPARANDO` | Sistema | Llegó el día de entrega; **24 h antes** se valida stock | `docs/20` §3 y §4 |
| `PAGADO` | `PREPARANDO` | Negocio (acepta) | Hay stock; sin pago confirmado **no** pasa | `docs/06` §5, RF-N04 |
| `PAGADO` | `CANCELADO` | Negocio (rechaza, con motivo) | Se **reembolsa** al cliente | `docs/06` §5 |
| `PREPARANDO` | `LISTO` | Negocio | — | decisión 217 |
| `PREPARANDO` | `CANCELADO` | Cliente | **Solo si el negocio aprueba**: ya empezó a armarlo | RF-E07 |
| `LISTO` | `ASIGNADO` | Sistema | El envío pasó a `ACEPTADO` (el repartidor aceptó) | propuesta E1 |
| `ASIGNADO` | `EN_RUTA` | Sistema | El envío pasó a `EN_RUTA` (el repartidor recogió con el código del negocio) | `docs/13` Fase 3 |
| `EN_RUTA` | `ENTREGADO` | Sistema | El repartidor puso el **código de 5 dígitos** correcto y subió la foto | decisiones 214 y 226 |
| `EN_RUTA` | `FALLIDO` | Sistema | El repartidor reportó un motivo de la lista, con evidencia | `docs/08` §8 |
| `FALLIDO` | `LISTO` | Sistema | **Reintento**: el cliente acepta pagar otro envío (propuesta E5) | propuesta E5 |
| `FALLIDO` | `DEVUELTO` | Sistema | No hay reintento: el producto regresó al negocio | `docs/06` §5 |
| `ENTREGADO` | `EN_DISPUTA` | Cliente o negocio | **En las 72 h** siguientes a la entrega | `docs/10` §8 |
| `EN_DISPUTA` | `CERRADO` | Soporte o admin | Se resolvió (reembolso total, parcial o rechazo) | `docs/10` §8 |
| `ENTREGADO` | `CERRADO` | Sistema | Pasaron las 72 h sin disputa (propuesta E2) | `docs/06` §5 |

**Quién no puede hacer qué:** el repartidor **no** cambia el pedido directamente, solo su envío; soporte **no** mueve
estados de un pedido (`docs/46` §7), solo resuelve disputas.

---

## 4. Estados del envío

| Estado | Qué significa | Lo mueve |
|---|---|---|
| `POR_ASIGNAR` | El pedido está `LISTO` y no hay repartidor | Sistema, al llegar el pedido a `LISTO` |
| `ASIGNADO` | El admin eligió un repartidor | Admin (decisión: asignación manual en el MVP, `docs/08` §5) |
| `ACEPTADO` | El repartidor **confirmó** el viaje | Repartidor |
| `EN_RUTA` | Recogió el pedido con el código del negocio y va al cliente | Repartidor |
| `ENTREGADO` | Entregó con el código del cliente y la foto | Repartidor |
| `FALLIDO` | No pudo entregar (motivo de lista, `docs/08` §8) | Repartidor |

| De | A | Condición |
|---|---|---|
| `POR_ASIGNAR` | `ASIGNADO` | El admin eligió a alguien disponible (decisión 224) |
| `ASIGNADO` | `ACEPTADO` | El repartidor acepta |
| `ASIGNADO` | `POR_ASIGNAR` | El repartidor **rechaza** (decisión 223); el admin reasigna |
| `ACEPTADO` | `EN_RUTA` | Código de recolección correcto (3 intentos, decisión 225) |
| `EN_RUTA` | `ENTREGADO` | Código de entrega correcto (3 intentos, decisión 214); foto obligatoria (decisión 226) |
| `EN_RUTA` | `FALLIDO` | Motivo de lista + evidencia |

El envío tiene también, aparte, su **código de entrega**: se genera al pasar a `EN_RUTA`, dura 15 min, se regenera hasta
3 veces y se bloquea al 4.º intento (`docs/08` §6).

---

## 5. Estados del pago

| Estado | Qué significa | Quién lo mueve |
|---|---|---|
| `PENDIENTE` | Se pidió el pago y no ha llegado | Sistema |
| `AUTORIZADO` | La tarjeta aprobó, falta capturar | Pasarela (después del MVP, decisión 215) |
| `CAPTURADO` | El dinero llegó | Pasarela, o cobranza si fue transferencia con referencia |
| `REEMBOLSADO` | Se devolvió (total o parcial) | Admin o sistema (rechazo del negocio, cancelación, disputa) |
| `FALLIDO` | El pago no se pudo completar | Pasarela o vencimiento |

**Efectivo al recibir** (decisión 215, solo para quien se lo ganó): el pago nace `PENDIENTE`, se **autoriza** al crear
el pedido (el cliente cumple el nivel y el tope) y pasa a `CAPTURADO` cuando el repartidor registra el cobro en la
entrega (`docs/09` §10). Si el pedido falla, el efectivo nunca se capturó.

---

## 6. Lo que no cuadra hoy (y cómo queda aquí)

| # | Qué decían los documentos | Cómo queda en esta propuesta |
|---|---|---|
| **E-A** | `ASIGNADO` estaba en el **pedido** y en el **envío**, y `docs/06` listaba `ACEPTADO` solo en el envío | El pedido pasa a `ASIGNADO` **cuando el envío llega a `ACEPTADO`**; los dos nombres no se pisan |
| **E-B** | `docs/04` RF-E06 no tiene `LISTO` ni `PROGRAMADO` | Hay que **corregir RF-E06** con la lista de §2 |
| **E-C** | `docs/06` tabla: `EN_DISPUTA` desde «cualquiera», pero `docs/10` §8 dice que solo en las **72 h tras la entrega** | Solo desde `ENTREGADO` |
| **E-D** | `docs/06`: `CERRADO` a las 72 h **o** «al calificar ambos» ⇒ podría cerrarse antes de que acabe la ventana de disputa | `CERRADO` solo a las 72 h (propuesta E2) |
| **E-E** | `docs/06` diagrama: `REINTENTO` como estado; la tabla de cambios no lo define | `FALLIDO → LISTO` con un envío **nuevo**; no existe estado `REINTENTO` |
| **E-F** | `docs/32` menciona `RECHAZADO` | Es lo mismo que `CANCELADO` por rechazo del negocio; hay que corregir `docs/32` |
| **E-G** | `docs/08` §8 bis habla de que el **cliente recoge** en tienda (`CLIENTE_NO_RECOGIO`) | Fuera de esta propuesta: ver pregunta **E6** |

---

## 7. Preguntas para el dueño

| # | Pregunta | Opciones | Mi recomendación | Por qué |
|---|---|---|---|---|
| **E1** | ¿El pedido pasa a `ASIGNADO` cuando el admin elige repartidor o cuando el repartidor **acepta**? | a) Cuando el repartidor acepta · b) Cuando el admin elige | **a) Cuando acepta** | El repartidor puede rechazar (decisión 223); si el cliente viera «asignado» y luego volviera a «buscando», se sentiría que algo falló |
| **E2** | ¿`CERRADO` ocurre **solo a las 72 h**, aunque ambos ya hayan calificado? | a) Solo a las 72 h · b) Al calificar ambos | **a) Solo a las 72 h** | Si cerrara al calificar, alguien podría perder el derecho a abrir una disputa dentro de su ventana de 72 h |
| **E3** | ¿`EN_DISPUTA` solo se abre desde `ENTREGADO`? | a) Sí · b) También desde `FALLIDO` o `CANCELADO` | **a) Solo desde `ENTREGADO`** | Los fallos y las cancelaciones ya tienen su propia regla de quién paga (`docs/08` §8) y no necesitan una disputa |
| **E4** | ¿Cuándo puede el cliente cancelar solo, sin pedir permiso al negocio? | a) Hasta `PAGADO` y con aprobación del negocio después · b) Hasta `PREPARANDO` | **a) Hasta `PAGADO`** | RF-E07 dice «hasta `PREPARANDO`», pero el negocio ya gastó insumos al aceptar; con `LISTO` ya hay producto armado |
| **E5** | Tras un `FALLIDO`, ¿cuántos reintentos hay? | a) Uno, pagando otro envío · b) Ninguno, se devuelve · c) Sin límite | **a) Uno** | `docs/08` §8 ya habla de «reintento en la misma ventana o la siguiente»; el segundo fallo devuelve el producto para no tener un viaje infinito |
| **E6** | ¿El MVP incluye **recoger en tienda** (sin repartidor)? | a) No, solo a domicilio · b) Sí | **a) No, solo domicilio** | Con `docs/08` §8 bis aparecen estados y reglas propias (`CLIENTE_NO_RECOGIO`); se agrega después sin romper nada porque es otro camino |

---

## 8. Qué sigue

1. Contestas **E1 a E6**.
2. Registro las respuestas como decisiones **243 en adelante** en `docs/14` y corrijo `docs/04` RF-E06, `docs/06` §5 y
   `docs/32` (E-A a E-F).
3. Marco `AGENTS.md` 12.1 como resuelto (esa nota es tuya: **la cierras tú** o me dices que la cierre).
4. Después: el **plan maestro** (servidor, front y back por fase, y la regla para que nada congelado cambie sin tu
   aprobación).
