# 76 — Pantallas de la app `cliente` (quien compra)

**Estado:** 🟡 borrador para revisión del dueño (21-12-2026) · X1, X2, X3 y X4 **contestadas** (decisiones 214–216) · **Base:** `dev` en `8ad1d3c` · **Va después de:** `docs/75` (acceso y cuenta, ya aprobado con las decisiones 205–213)

> **Para qué sirve.** Describe cada pantalla que ve **quien compra**, con la misma ficha que el acceso en `docs/75`:
> qué muestra, qué datos pide, qué llamada hace al back, qué mensajes ve la persona y a dónde lleva.
> Solo documentos: no se programa nada hasta que lo apruebes.
>
> **Estado del back:** hoy **no existe** ningún servicio de compra (`catalogo`, `pedidos`, `pagos`, `envios`).
> Todas las pantallas de compra marcadas ❌ dependen de construir esos servicios (roadmap, fases 2 a 4).

---

## 0. Glosario de esta parte

| Palabra | Qué es |
|---|---|
| **Carrito** | Lista de productos que la persona va juntando antes de pagar. Vive en el navegador hasta que paga. |
| **Ventana de entrega** | El rango de horas en que llega el repartidor (ej. «hoy de 4 a 6 pm»). |
| **Código de entrega (OTP)** | Número que el cliente le da al repartidor para confirmar que recibió el pedido. Sin él no se cierra la entrega. |
| **Retracto** | Derecho a devolver una compra hecha a distancia dentro de 5 días hábiles (`docs/18`). |
| **Pedido** | Lo que se compra a **un** negocio (decisión D3: un pedido = un negocio). |

---

## 1. Recorrido del cliente, en la app

```
 C1 Catálogo ──► C2 Buscar / filtrar ──► C4 Ficha del producto ──► C5 Carrito
                                                                    │
     C6 Dirección ◄───────────────────────────────────────────────────┤
        │                                                            │
        ▼                                                            │
     C7 Envío (cuánto cuesta) ──► C8 Ventana de entrega ──► C9 Pago ◄┘
                                                                    │
     C10 Confirmación (folio) ──► C11 Mis pedidos (seguimiento)
                                       │
                                       ▼
                       C12 Mi código de entrega ──► C13 Calificar
```

| Pantalla | Qué es | Dónde vive | Qué hace |
|---|---|---|---|
| **Persona** | El cliente, en su celular | Su celular | Toca, busca y paga |
| **App `cliente`** | Pantallas de la PWA (Angular) | El navegador del celular | Muestra todo y llama al back |
| **Carrito** | Lista temporal | El navegador (memoria o almacenamiento local) | Guarda lo que la persona va eligiendo |
| **Back de compra** (`catalogo`, `pedidos`, `pagos`, `envios`) | Servicios del back | Tu PC (`docs/75` §3) | Precios, stock, envío, cobro y estado del pedido |

---

## 2. Reglas que ya están decididas y aplican a toda la app

| Regla | Fuente |
|---|---|
| **Sin cuenta se puede ver el catálogo y llenar el carrito**; al pagar se pide registrarse **sin perder el carrito** | `docs/04` RF-W01 |
| **Un pedido = un negocio.** Si el carrito tiene productos de dos negocios, son dos pedidos | Decisión D3 (`docs/14`) |
| **Sin código de entrega no hay entrega** | `docs/08` §6 |
| **Retracto de 5 días hábiles** desde la entrega; si el cliente quiere que recojan el producto, él paga la recolección (salvo falla del negocio) | `docs/18` |
| **Datos del cliente:** nunca INE, CURP ni RFC; nunca datos de tarjeta (los tiene la pasarela). Ningún negocio ve el teléfono del cliente salvo que el dueño de la plataforma lo permita | `docs/41` §2.1, `docs/46` |
| **Hasta 5 direcciones**, una principal | Decisión registrada en `docs/41` §5 |
| **Registro y entrada** se hacen como en `docs/75` (correo y contraseña; teléfono al final) | Decisiones 205, 206, 210 |

---

## 3. Pantallas

### C1 — Catálogo (inicio)

```
┌──────────────────────────────────────┐
│ Ruta Luvianos        🔍   🛒 (2)     │
│  Categorías                          │
│  [Abarrotes] [Comida] [Bebidas] ...  │
│  Cerca de ti · Ofertas               │
│  ┌──────┐ ┌──────┐ ┌──────┐          │
│  │ foto │ │ foto │ │ foto │          │
│  │ $32  │ │ $18  │ │ $45  │          │
│  └──────┘ └──────┘ └──────┘          │
└──────────────────────────────────────┘
```

| Campo | Qué muestra |
|---|---|
| Categorías | Las de `docs/05` (abarrotes, comida, bebidas…), con sus atributos |
| Tarjetas de producto | Foto, nombre, precio (con descuento si hay), negocio y calificación |
| Carrito (🛒 2) | Cuántos artículos hay; sin cuenta también se muestra |

**Llamada al back:** ❌ `GET /v1/catalogo/productos` (no existe; `catalogo` no se ha construido).
**Lleva a:** C2 (buscar), C4 (ficha), C5 (carrito).
**Si no hay productos en tu colonia:** «Todavía no llegamos a tu colonia» (`docs/33` §1, texto propuesto).

### C2 — Buscar y filtrar

| Campo | Regla |
|---|---|
| Texto | Búsqueda por nombre de producto o negocio |
| Filtros | Categoría, atributos de la categoría (sabor, tamaño…), precio, negocio |
| Orden | Precio, cercanía o calificación (`docs/02` §4) |

**Llamada:** ❌ `GET /v1/catalogo/busqueda?q=…&filtros=…` (no existe).
**Sin resultados:** «No encontramos eso. Prueba con otra palabra» (texto propuesto).
**Lleva a:** C4.

### C3 — Bot de ayuda (opcional en el MVP)

Un chat que convierte frases («busca refrescos») en filtros de C2. Tiene **cupo de mensajes por día**
(`docs/29`: 10 por día por cliente, configurable) y se bloquea 1 h si hay abuso: 20 mensajes en 5 min (`docs/13` Fase 6).
Solo devuelve productos que existen.

**Llamada:** ❌ no existe. Fase 6 del roadmap (`docs/13`).
**Cuando se agota el cupo:** «Hoy ya usaste tus mensajes de ayuda. Puedes seguir buscando con filtros» (texto propuesto).
**Lleva a:** C2 o C4.

### C4 — Ficha del producto

| Campo | Qué muestra |
|---|---|
| Fotos | Varias; se reducen antes de subir (`docs/23`) |
| Nombre y descripción | Del producto |
| Artículos | Cada presentación (ej. «Refresco 600 ml» y «Refresco 2 L»), con su **precio y stock propios** (`docs/05`, regla de artículo) |
| Negocio | Nombre y calificación; se puede tocar para ver el negocio |
| Calificaciones | Promedio y comentarios publicados (`docs/06`, tabla `calificacion`) |
| Botón | «Agregar al carrito» |

**Reglas:**
- Solo se puede agregar un artículo **con stock**. Sin stock: «Se acabó por ahora» (texto propuesto).
- Si el precio cambió desde que la persona lo vio, se avisa antes de cobrar (`docs/36`, revalidación al confirmar el pedido).

**Llamadas:** ❌ `GET /v1/catalogo/productos/{id}` (no existe).
**Lleva a:** C5 (carrito).

### C5 — Carrito

```
┌──────────────────────────────────────┐
│ Tu carrito · Abarrotes Don Pepe      │
│ Refresco 600 ml   x2     $64         │
│ Pan de caja       x1     $35         │
│ Subtotal                 $99         │
│ Envío             (se calcula en C7) │
│        [ Continuar ]                 │
└──────────────────────────────────────┘
```

| Campo | Regla |
|---|---|
| Cantidad | Entre 1 y el stock disponible |
| Subtotal | Suma de precios de artículos |
| Negocio | Un solo negocio por pedido (D3). Si hay otro negocio: «Tu carrito tiene productos de otro negocio. Haremos un pedido aparte» |

**Sin cuenta:** el carrito se guarda en el navegador. **Al tocar «Continuar»** se pide entrar o crear cuenta
(`docs/75` P2), y el carrito se conserva (RF-W01).
**Llamadas:** ❌ `POST /v1/carritos` (no existe; hoy el carrito vive solo en el navegador).
**Lleva a:** C6 (dirección) o P1 Entrar (si no hay sesión).

### C6 — Dirección de entrega

```
┌──────────────────────────────────────┐
│ ¿A dónde llevamos tu pedido?         │
│ Principal  ● Calle Hidalgo 12, Centro│
│ Otra       ○ Col. Las Flores, 3ª     │
│ [ + Agregar dirección ]              │
│ Referencia (entre calles, fachada)   │
│ [ Foto de fachada (opcional) ]       │
│        [ Usar esta dirección ]       │
└──────────────────────────────────────┘
```

| Campo | Regla |
|---|---|
| Dirección | Se elige en el mapa (`docs/08`: zonas por círculo). Obligatoria |
| Referencia | Recomendada: entre calles, fachada |
| Foto de fachada | Opcional; da descuento de envío (`docs/14` #48: $50 → $35) |
| Direcciones guardadas | Hasta **5**; una principal |

**Si la colonia no está en una zona:** «Todavía no llegamos a tu colonia. Revisa otra dirección» (texto propuesto).
**Llamadas:** ❌ `GET/POST /v1/usuarios/yo/direcciones` (no existe; la tabla `direccion` está en `docs/06`).
**Lleva a:** C7.

### C7 — Envío: cuánto cuesta

Muestra el costo **antes** de pagar. Se calcula por zona y por peso (`docs/08`, `docs/17`; zonas por círculo en `docs/13` Fase 3).

| Dato | Ejemplo |
|---|---|
| Costo de envío | $35 con foto de fachada; $50 sin ella (`docs/14` #48) |
| Límite | Hasta **10 kg** por pedido (`docs/30` §1) |
| Total | Subtotal + envío |

**Si el pedido pesa más:** «Tu pedido pesa más de 10 kg. Divídelo en dos pedidos» (texto propuesto).
**Llamadas:** ❌ `POST /v1/envios/cotizaciones` (no existe; `envios` no se ha construido).
**Lleva a:** C8.

### C8 — Cuándo llega

| Opción | Regla |
|---|---|
| Hoy | Si la ventana de hoy sigue abierta |
| Programado | Otro día; se cobra en el mes de la entrega (`docs/20`) |

**Llamadas:** ❌ `GET /v1/envios/ventanas?direccion=…&negocio=…` (no existe).
**Lleva a:** C9.

### C9 — Pago

| Método | En el MVP | Fuente |
|---|---|---|
| **Transferencia con referencia** | ✅ MVP, para todos (decisión 215) | `docs/09` §1 |
| **Efectivo al recibir** | ✅ MVP, **solo si se lo ganó**: desde el nivel «Confiable» ($1,500 comprados + 5 entregas + 90 días), tope $300 | `docs/09` §1 |
| Tarjeta / SPEI / OXXO (Mercado Pago) | ❌ después del MVP | decisión 215, `docs/57` |

Un cliente **nuevo** solo ve la transferencia; el efectivo aparece cuando lo desbloquea y se le explica: «Puedes pagar en efectivo al recibir» (`docs/09` §1).

Cuando llegue la tarjeta, **nunca pasará por el back**: la pasarela la recibe directamente (`docs/41` §2.1), y su comisión la absorbe el negocio (decisión 44).

**Llamadas:** ❌ `POST /v1/pagos` (no existe; `pagos` no se ha construido).
**Si el pago falla o no hay referencia:** «No pudimos registrar tu pago. Intenta de nuevo» (texto propuesto); el carrito se conserva.
**Lleva a:** C10.

### C10 — Confirmación

```
┌──────────────────────────────────────┐
│ ¡Listo! Tu pedido está confirmado    │
│ Folio  RL-204518                     │
│ Negocio: Abarrotes Don Pepe          │
│ Llega: hoy, de 4 a 6 pm              │
│ Total: $134 (pagado / efectivo)      │
│        [ Ver mi pedido ]             │
└──────────────────────────────────────┘
```

**Regla:** el folio se muestra una sola vez y también llega por correo (propuesta; `docs/13` Fase 3 pide avisos por correo en cada cambio de estado). El folio de la maqueta (`RL-204518`) es solo un ejemplo.
**Llamadas:** ❌ devuelve el pedido creado en `pedidos` (no existe).
**Lleva a:** C11.

### C11 — Mis pedidos y seguimiento

Lista de pedidos con su **estado**, que solo cambia por las transiciones de `docs/06` §5:

| Estado que ve el cliente | Qué significa |
|---|---|
| Pagado / confirmado | El negocio lo recibió |
| Preparando | El negocio lo está armando |
| En camino | Ya salió el repartidor |
| Entregado | Se confirmó con código |
| Cancelado / no entregado | Con motivo |

Se actualiza con avisos por correo y en la app. La última ubicación del repartidor se actualiza cada 60 s (`docs/13` Fase 3).
> 🟡 Mostrar **solo el nombre de pila** del repartidor es propuesta mía, no está escrita en ningún documento.

**Llamadas:** ❌ `GET /v1/pedidos?cliente=yo` y `GET /v1/pedidos/{id}` (no existen).
**Lleva a:** C12 (si está en camino), C13 (si ya se entregó), C14 (devolución).

### C12 — Mi código de entrega

Pantalla que se abre cuando el pedido está **en camino**: muestra el código para dárselo al repartidor.

- Se genera al pasar a `EN_RUTA` (`docs/08` §6).
- Solo se muestra en el celular de la persona que compró.

> 🟡 **Pregunta X1:** `docs/08` dice que el código tiene **4 a 6 dígitos**, y `docs/33` dice **5 dígitos**.
> Hay que decidir uno.

**Llamadas:** ❌ `GET /v1/pedidos/{id}/codigo-de-entrega` (no existe).
**Lleva a:** C13 cuando el repartidor lo marque como entregado.

### C13 — Calificar

| Campo | Regla |
|---|---|
| Estrellas | 1 a 5, para el **producto**, para el **negocio** y para el **repartidor** (tipos de `docs/06`) |
| Comentario | Opcional |
| Publicación | El negocio puede responder (`docs/06`, campo `respuesta`). Que la calificación del repartidor **no** se publique es propuesta mía; hay que confirmarla |

**Calificación anónima** para negocio y repartidor (fase 5, `docs/13`): el cliente no ve quién lo calificó.
**Llamadas:** ❌ `POST /v1/pedidos/{id}/calificaciones` (no existe).

### C14 — Devolver un producto (retracto)

Pantalla que aparece dentro de «Mis pedidos» durante **5 días hábiles** desde la entrega (`docs/18`).

| Campo | Regla |
|---|---|
| Motivo | Lista corta: llegó mal, no era lo pedido, cambié de opinión |
| Quién lleva | El cliente lo lleva al negocio, o paga la recolección |
| Foto | Recomendada |

**Llamadas:** ❌ `POST /v1/pedidos/{id}/devoluciones` (no existe; `docs/18` lo describe pero no hay endpoint).
**Lleva a:** C11.

---

## 4. Lo que no cuadra con otros documentos

| # | Qué dice cada documento | Qué hay que corregir |
|---|---|---|
| **X1** | `docs/08` §6: código de **4 a 6** dígitos · `docs/33` §1: código de **5** dígitos | ✅ **5 dígitos** (decisión 214); `docs/08` corregido |
| **X2** | `docs/02` §4: pago **contra entrega y transferencia**; tarjeta en la fase 2 · `docs/30` §2.1 y `docs/33` §1: el cliente paga con **tarjeta o SPEI** | ✅ Transferencia para todos, efectivo solo a quien se lo ganó, tarjeta después (decisión 215); `docs/02`, `30` y `33` corregidos |
| **X3** | `docs/33` §1 paso 2: «registra tu **teléfono** y confirma el código» · decisiones 205, 206 y 210: el teléfono se confirma al final y el correo con código | ✅ `docs/33` corregido (decisión 216) |
| **X4** | `docs/02` §4: el carrito admite «uno o varios negocios» · decisión D3: **un pedido = un negocio** | ✅ `docs/02` §4 corregido (decisión 216) |

---

## 5. Preguntas para el dueño (contestadas el 21-12-2026)

| # | Pregunta | Opciones | Mi recomendación | Por qué |
|---|---|---|---|---|
| **X1** | ¿Cuántos dígitos tiene el código de entrega? | a) 4 · b) 5 · c) 6 | **b) 5** | Es lo que ya describe `docs/33` para el cliente; 4 se adivina más fácil y 6 es más tedioso al dar en la puerta |
| **X2** | ¿Qué formas de pago entran en el MVP? | a) Solo contra entrega y transferencia · b) Contra entrega, transferencia y tarjeta/SPEI con Mercado Pago · c) Solo tarjeta | **a)** y tarjeta en la fase 4 | Sin cuenta de Mercado Pago ni PAC aún (`docs/58` §4); el efectivo no necesita pasarela |
| **X3** | ¿Autorizas corregir `docs/33` y `docs/02` §4 con lo que ya decidiste? | Sí / no | **Sí** | Son solo cambios de texto, sin decisiones nuevas |

**Respuesta:** aceptaste las tres recomendaciones. Un matiz que se aclaró al aplicarlas: el **efectivo al recibir no es para todos** (`docs/09` §1: cliente nuevo = solo pago anticipado). Quedó en la decisión 215.

---

## 6. Qué sigue

1. ✅ X1, X2 y X3 contestadas y registradas como decisiones **214 a 216** en `docs/14`.
2. ✅ `docs/33`, `docs/30`, `docs/08` y `docs/02` corregidos.
3. Siguiente: las pantallas de la app **`negocios`** (con la misma ficha), y luego `reparto` y `admin`.
4. Más adelante, la auditoría de coherencia de los 76 documentos y el plan maestro.
