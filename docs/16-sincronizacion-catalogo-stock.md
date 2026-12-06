# 16 — Sincronización de catálogo y stock con sistemas existentes

Caso concreto: el negocio del dueño **ya existe** con sus productos en otro sistema. Quiere
(a) pasarlos a la plataforma y (b) que cuando se venda en la plataforma **se descuente el
stock en el sistema original**. Esto es una integración de **doble sentido** y es donde se
pierden ventas si no se define bien.

## 1. Qué datos necesita la plataforma para "enviar correctamente"

Una importación que solo trae nombre y precio **no sirve**: sin peso y medidas no se puede
cotizar el envío ni validar si es enviable.

| Grupo | Campos | Obligatorio |
|---|---|---|
| Identificación | `SKU` (clave de sincronización), nombre, categoría, subcategoría | Sí |
| Descripción | descripción corta y larga | Sí |
| Atributos de categoría | los de la plantilla (sabor, porciones, material…) | Según categoría |
| Precio | precio de lista, precio con descuento, vigencia | Sí (lista) |
| **Logística** | **peso en kg, alto, ancho, largo en cm** | **Sí** |
| Stock | cantidad disponible, unidad (pieza, kg, caja) | Sí |
| Imágenes | URL pública o archivo (mín. 1) | Sí |
| Manipulación | frágil, refrigerado, perecedero, caducidad | No |
| Restricciones | edad mínima, zonas donde se vende | No |

## 2. Migración: primero un "ensayo en seco"

Antes de escribir nada en la base:

1. El negocio sube su archivo (CSV/Excel) o llama a la API de importación.
2. El sistema valida **todo** y devuelve un reporte: filas válidas, filas con error y el
   motivo por fila (peso faltante, categoría inexistente, precio en texto, SKU duplicado).
3. El negocio corrige y reintenta. Nada se publica hasta que el ensayo salga limpio.
4. La importación real es **idempotente por SKU**: reintentar no duplica productos.

Mapeo típico desde un sistema viejo:

| Columna origen (ejemplo) | Destino | Regla |
|---|---|---|
| `CODIGO` | `sku` | Único por negocio |
| `DESCRIPCION` | `nombre` | Recortar a 120 caracteres |
| `PRECIO` | `precio_lista` | Convertir a `DECIMAL(12,2)` |
| `PESO_G` | `peso_kg` | Dividir entre 1000 |
| `MEDIDAS` ("20x15x10") | alto/ancho/largo | Separar por `x`, validar números |
| `EXISTENCIA` | `stock` | Entero ≥ 0 |
| `FAMILIA` | categoría | Mapear contra el árbol existente o marcarla para revisión |
| `FOTO` | imagen | Debe ser URL pública accesible |

## 3. Quién manda en el stock: elige UNO por SKU

| Modelo | Cómo funciona | Ventaja | Riesgo |
|---|---|---|---|
| **A. Plataforma maestra** | El sistema del negocio **empuja** el stock; la plataforma lo descuenta al vender | Simple | Desfase si el negocio vende por otro canal (mostrador) |
| **B. Sistema del negocio maestro** | La plataforma **consulta** el stock en tiempo real (API del negocio) al mostrar y al confirmar | Preciso | Depende de que su sistema esté disponible |
| **C. Híbrido** | La plataforma guarda una copia + consulta al confirmar + **avisa** cada venta para que el otro sistema descuente | Buen equilibrio | Requiere reconciliación |

**Regla de oro: una sola fuente de verdad por SKU.** Dos sistemas descontando a la vez sin
reconciliación siempre termina en sobreventa o en stock fantasma.

## 4. Reserva y sobreventa (la parte que casi todos olvidan)

```
Cliente agrega al carrito        → no reserva nada (solo valida)
Cliente confirma pedido          → RESERVA unidades por 15 min (stock_reservado)
Pago confirmado                  → descuenta stock real, libera la reserva
Pago falla / expira / cancela    → libera la reserva
Entrega confirmada               → estado final, sin efecto en stock
```

- Dos canales vendiendo la última unidad: **gana quien confirme primero**; el segundo recibe
  `SIN_STOCK` y se le ofrecen alternativas. Nunca se vende sin stock confirmado.
- La sobreventa es una **decisión de negocio** (configurable), no un accidente: por defecto
  **no se permite**.
- Las reservas se barren con un job cada minuto (liberar expiradas).

## 5. Avisar al otro sistema (para que descuente)

Eventos que la plataforma **emite** (webhooks firmados, ver `15-api-publica.md`):

| Evento | Cuándo | Qué lleva |
|---|---|---|
| `pedido.creado` | Al confirmar el pedido | SKUs, cantidades, folio, estado |
| `pedido.pagado` | Al confirmar el pago | igual |
| `pedido.cancelado` | Al cancelar | igual, para reponer stock |
| `producto.stock_bajo` | Bajo el umbral configurado | SKU, stock actual |
| `producto.agotado` | Al llegar a 0 | SKU |

Eventos que la plataforma **recibe**: `PUT /productos/{sku}/stock` (valor absoluto) o
`POST /productos/{sku}/stock/ajustes` (+/-, con motivo). Ambos idempotentes.

## 6. Reconciliación: el trabajo aburrido que salva el negocio

- Tabla `stock_sync`: `sku`, `stock_plataforma`, `stock_externo`, `ultima_sync`, `diferencia`,
  `origen_ultimo_cambio`.
- Job diario que reporta SKUs con diferencia ≠ 0 y los marca para revisión.
- Reporte semanal al negocio: "tu stock coincide / estos 4 productos no".
- Si hay un conflicto, gana la fuente de verdad elegida en la sección 3; el otro lado se
  corrige con el valor ganador y queda registrado.

## 7. Si el sistema del negocio no tiene API

Opciones, de mejor a peor:

1. **El negocio usa el panel** para el stock (la plataforma es maestra). Sirve para casi todos.
2. **Archivo periódico** (CSV por correo o carpeta compartida) con carga cada hora; la última
   fila gana según `timestamp`, y la importación es idempotente por SKU.
3. **Captura manual** en la plataforma y ajuste periódico. Es lo que hoy hace la mayoría.

Lo que **no** se debe hacer: prometer sincronización en tiempo real con un sistema que no
expone API ni base de datos accesible.

## 8. Requisitos

| ID | Requisito | Criterio de aceptación |
|---|---|---|
| RF-M01 | Importación con ensayo en seco | Devuelve reporte por fila; no escribe nada si hay errores |
| RF-M02 | Idempotencia por SKU | Importar dos veces el mismo archivo no duplica productos |
| RF-M03 | Clave de sincronización | El `SKU` es obligatorio y único por negocio |
| RF-M04 | Reserva con TTL | Una reserva expirada libera el stock automáticamente |
| RF-M05 | Sin sobreventa por defecto | Dos pedidos simultáneos del último artículo: solo uno se confirma |
| RF-M06 | Aviso de venta | El webhook `pedido.pagado` llega firmado en < 5 s (reintentos si falla) |
| RF-M07 | Entrada de stock | `PUT` de stock absoluto es idempotente y auditable |
| RF-M08 | Reconciliación | Reporte diario de diferencias por SKU |
| RF-M09 | Ajustes con motivo | Todo ajuste manual de stock queda con usuario, motivo y fecha |

---

## 9. Caso concreto: Plataforma 1 ↔ Plataforma 2 (definición genérica)

> Estado: **genérico por acuerdo**. Aquí quedan solo las reglas que no pueden cambiar; el
> detalle (endpoints, campos exactos, frecuencias) se define en la fase técnica.

**Nombres:** *Plataforma 1* = la que ya existe. *Plataforma 2* = la que se va a construir.

### Reglas invariables

1. **Plataforma 2 define el contrato.** Todo producto que llegue desde la Plataforma 1 debe
   cumplir el esquema de la Plataforma 2 (categoría, atributos, peso, medidas, imágenes). Lo
   que no cumpla se rechaza en la importación con el motivo por fila: la 2 no se adapta a los
   datos sucios de la 1.
2. **La sincronización es de doble sentido.** Si la 1 vende, avisa a la 2; si la 2 vende,
   avisa a la 1. Ningún lado se entera "consultando cada rato".
3. **Un SKU, un dueño del dato.** La Plataforma 2 es la base del **catálogo** (contrato de
   producto); el stock se reconcilia con la regla que se elija en la sección 3. Si ambos
   cambian el mismo SKU, gana el que tenga el cambio más reciente y queda registrado.
4. **Todo aviso es idempotente y firmado.** Un reintento no duplica ventas ni descuenta dos
   veces; un mensaje sin firma válida se descarta.
5. **Nada se sincroniza sin `SKU`.** Es la llave compartida entre las dos plataformas.
6. **Cada venta cruzada es un evento auditable**: folio, SKU, cantidad, plataforma de origen,
   hora y resultado de la entrega del aviso.

### Flujos genéricos

| Flujo | Origen → Destino | Resultado |
|---|---|---|
| Migración de catálogo | P1 → P2 | Productos creados/actualizados en P2, con reporte de rechazos por contrato |
| Venta en P1 | P1 → P2 | P2 descuenta/reserva stock y registra la venta espejo |
| Venta en P2 | P2 → P1 | P1 descuenta stock en su sistema |
| Cancelación/devolución | Ambos sentidos | Repone stock en el otro lado |
| Reconciliación | Ambos | Reporte diario de diferencias por SKU |

### Lo que queda para la fase técnica
- ¿Las dos plataformas comparten base de datos o se hablan solo por API? (recomendado: API)
- ¿Quién es el dueño del precio: P1 o P2?
- Frecuencia del aviso y política ante caída del otro lado (cola de reintentos).

## 10. Preguntas abiertas

1. ¿Qué sistema usa hoy el negocio (POS, Excel, Shopify, otra app) y **tiene API**?
2. ¿Quién manda en el stock: la plataforma o el sistema del negocio? (sección 3)
3. ¿Cuánto desfase es aceptable: segundos, minutos u horas?
4. ¿El negocio vende también en mostrador (otro canal) al mismo tiempo?


## 🗣️ Comentarios del dueño

> «plataforma 1 es la que ya tengo… si vende en la plataforma 1 debe avisar a la 2 y al revés»

## 🤖 Respuesta del agente (Hermes)

Aplicado en §9: P2 define el contrato, migración validada, avisos en ambos sentidos, idempotencia y reconciliación diaria. Modo genérico por acuerdo.

## 📌 Pendientes para cerrar este documento

- [ ] Definir quién es dueño del precio (P1 o P2).
- [ ] Definir qué sistema usa tu negocio hoy y si tiene API.

---

## 12. Caso concreto con los datos del dueño (04-12-2026)

El dueño aclaró: **P1 es suya** (la que ya tiene) y **P2 también** (la que se va a construir). P1 hoy
corre con **Angular + Spring Boot + MySQL**, y **también vende en mostrador**.

### 12.1 La migración es por API REST con JSON

Sí: **JSON sobre HTTPS**, con el contrato de la **Plataforma 2** (P2). No se copian tablas ni se
comparten bases (P1 es MySQL, P2 es PostgreSQL: son motores distintos y esa es la razón principal de
hablar por API).

**Ejemplo real de un producto con sus artículos:**

```json
{
  "sku_producto": "REF-COLA-01",
  "nombre": "Refresco de cola",
  "categoria": "bebidas/refrescos",
  "descripcion": "Refresco de cola, varias presentaciones",
  "peso_kg": 2.15,
  "alto_cm": 32, "ancho_cm": 9, "largo_cm": 9,
  "es_fragil": false, "requiere_refrigeracion": false,
  "imagenes": ["https://cdn.minegocio.mx/refresco-cola.jpg"],
  "articulos": [
    { "sku": "REF-COLA-6L",  "presentacion": "600 ml", "precio_lista": 18.00, "stock": 24, "unidad": "PIEZA" },
    { "sku": "REF-COLA-2L",  "presentacion": "2 L",    "precio_lista": 32.00, "stock": 12, "unidad": "PIEZA" }
  ]
}
```

Reglas de la migración:

1. **Un producto con sus artículos va en un solo objeto** (no filas sueltas): así no se crea un
   producto por cada presentación.
2. **El `SKU` de cada artículo** es la llave de sincronización de stock; el `sku_producto` es la llave
   del catálogo.
3. **El ensayo en seco** (§2) corre igual: si falta `peso_kg` o una medida, la fila se rechaza con su
   motivo y **no se publica nada**.
4. **La importación es idempotente por SKU**: reintentar no duplica.
5. Lo que P1 no tenga (peso, medidas, categoría) **se captura en P2** al importar; el reporte le dice
   al negocio exactamente qué falta.

### 12.2 Venta en mostrador: la que rompe el stock si no se registra

El problema real: el negocio vende en su local y **no lo anota**; al rato la plataforma cree que hay
12 refrescos y solo hay 7.

Regla decidida: **toda venta de mostrador se registra en el sistema**, aunque no lleve reparto.

| Aspecto | Cómo queda |
|---|---|
| Quién la registra | El negocio desde su panel (botón "venta en mostrador") o desde P1 si ahí está la caja |
| Qué descuenta | **Stock del artículo**, como cualquier venta |
| Qué **no** genera | Envío, zona, repartidor, código de entrega ni comisión de reparto |
| Comisión de plataforma | **No se cobra** por venta de mostrador (la venta no pasó por la plataforma); solo se registra |
| Para qué sirve | Reportes reales del negocio y stock confiable (evita sobreventa en la app) |
| Cómo se sincroniza | Evento `venta.mostrador` (SKU, cantidad, hora, origen) |

Y al revés: si la venta se hace en la plataforma, **P1 debe descontar su stock** con el evento
`pedido.pagado`. Si P1 no se entera, la caja del local vende algo ya vendido.

### 12.3 Quién manda en qué dato (cerrado)

| Dato | Manda | Por qué |
|---|---|---|
| **Precio** de SKUs nacidos en P1 | **P1** | Ahí está la caja y el precio que cobra al público |
| **Stock** de SKUs nacidos en P1 | **P1** | Es donde se vende también en mostrador |
| **Peso, medidas, categoría, imágenes** | **P2** | P1 probablemente no los tiene; son requisito del envío |
| **Precio y stock** de SKUs creados en P2 | **P2** | Nacieron aquí |
| **Pedidos y entregas** | **P2** | Es la única que reparte |
| **Ventas de mostrador** | **P1** (origen) y se espeja en P2 | Para reportes y stock |

Regla de oro: **por cada SKU hay un solo dueño del precio y del stock**, y está anotado en la tabla
`stock_sync` (columna `origen_ultimo_cambio`).

## 🗣️ Comentarios del dueño (ronda 2)

**1) «P1 es mía y la que estamos haciendo también. ¿La migración es con JSON con los datos de la P2,
pasando productos y artículos con el contrato completo?»**
→ **Sí**: JSON por API REST, con el contrato de P2, y los **artículos van dentro de su producto**
(§12.1). P1 y P2 son motores distintos (MySQL vs PostgreSQL), así que no se comparten bases.

**2) «P1 es un software con Angular y Spring Boot y MySQL.»**
→ Anotado. Consecuencia: **P1 necesita exponer (o tener) una API REST** con esos endpoints. Como P1 es
tuyo, si hoy no la tiene, se le agrega — es más barato que intentar leer su MySQL desde P2.

**3) «Sí puede vender en mostrador, pero hay que registrarlo en la aplicación para que no venda sin
anotar, y para los reportes del negocio.»**
→ **§12.2**: toda venta de mostrador se registra, descuenta stock, **no genera envío ni comisión** y
sirve para los reportes. Es la única forma de que el stock de la app sea confiable.

## 📌 Pendientes para cerrar este documento

- [ ] Confirmar si **P1 ya tiene API REST** o hay que agregársela (es lo único que bloquea la
      integración real).
- [ ] Definir en la fase técnica la **cola de reintentos** si un lado está caído (propuesta: 5
      intentos con espera creciente y aviso al admin).

**Estado: ✅ CERRADO** (visto bueno final pendiente) — el detalle fino de endpoints va en la fase
técnica, como se acordó.
