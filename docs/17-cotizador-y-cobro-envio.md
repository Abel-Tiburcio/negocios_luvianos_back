# 17 — Cotizador de envío y reglas de cobro

Regla del dueño: **el sistema calcula el envío antes de salir y lo cobra antes**, salvo que el
cliente tenga derecho a pagar en efectivo contra entrega. Cliente y negocio ven **el mismo
número**.

## 1. Qué datos entran al cálculo

| Dato | De dónde sale |
|---|---|
| Origen | Sucursal del negocio (localidad + coordenadas) |
| Destino | Asentamiento elegido + pin de la dirección |
| Distancia | Ruta en moto (km de ida), calculada o medida |
| Peso y medidas | Ficha del producto (obligatorio) |
| Banda de distancia | Tabla de la zona (doc 08) |
| Vehículo | Moto por defecto (10 kg); auto si el admin lo habilitó |
| Modalidad | Domicilio, punto de recogida o retiro en negocio |
| Plan del negocio | Envíos incluidos que le quedan este mes |
| Nivel de confianza del cliente | Si puede pagar en efectivo (doc 10) |

## 2. Fórmula

```
tarifa = base(banda) + (km_extra × precio_km) + recargo_peso + recargo_vehiculo + recargo_horario
```

`recargo_horario` aplica **después de la hora de corte** (ej. 18:00–20:00) y es configurable por
el admin (doc 08 §4 bis). Un envío con recargo **no consume** los envíos incluidos del plan.

Propuesta de bandas para Luvianos (ajustable por el admin):

| Banda | Distancia de ida | Base | Por km extra |
|---|---|---|---|
| A — Cabecera | 0–3 km | $35 | — |
| B — Cercana | 3–8 km | $45 | $4/km |
| C — Media | 8–15 km | $60 | $5/km |
| D — Lejana | 15–25 km | $80 | $6/km |

Recargo por peso en moto: $5 por kg arriba de 5 kg. Arriba de 10 kg: no se cotiza (requiere
auto habilitado).

## 3. Cuánto te queda a ti (fase 0: repartes tú)

La tarifa **es tu pago por el viaje**; el "margen" es tu hora de trabajo.

| Ida | Gasolina | Tiempo | Tarifa | Te queda | Equivale a |
|---|---|---|---|---|---|
| 2 km | $2.86 | 14 min | $35 | $32.14 | $139/h |
| 3 km | $4.29 | 17 min | $35 | $30.71 | $107/h |
| 5 km | $7.14 | 24 min | $53 | $45.86 | $114/h |
| 8 km | $11.43 | 34 min | $65 | $53.57 | $93/h |
| 10 km | $14.29 | 41 min | $70 | $55.71 | $81/h |
| 15 km | $21.43 | 58 min | $95 | $73.57 | $76/h |
| 22 km | $31.43 | 82 min | $122 | $90.57 | $66/h |

[SUPUESTOS: 35 km/L, gasolina $25/L, 35 km/h, 7 min en puerta.]

## 4. Cuándo delegues (fase 1): la tarifa tiene que subir

Si pagas a un repartidor ~$60 por viaje, la misma tabla **no alcanza**:

| Ida | Costo (repartidor + gasolina) | Tarifa necesaria (25% margen) | Entregas/h posibles |
|---|---|---|---|
| 2 km | $62.86 | $84 | 4.3 |
| 5 km | $67.14 | $90 | 2.5 |
| 10 km | $74.29 | $99 | 1.5 |
| 15 km | $81.43 | $109 | 1.0 |

Conclusión: el día que delegues, **o subes la tarifa o subes el volumen por viaje**
(agrupación de entregas, doc 08 §5 bis). No hay una tercera opción.

## 5. Matriz: quién paga y cuándo

| Situación | Paga el cliente | Paga el negocio | Cuándo se cobra |
|---|---|---|---|
| Le quedan **envíos incluidos** del plan y el negocio cubre el envío | $0 | $0 (consume 1 incluido) | No se cobra; se descuenta del cupo |
| Envíos incluidos agotados | **El envío**, en el checkout | $0 | **Antes** de preparar el pedido |
| Negocio subsidia parte | La diferencia | La parte subsidiada | Antes de preparar |
| Cliente **con efectivo habilitado** (reputación OK y bajo el tope) | Todo al recibir | $0 | Al entregar, con OTP y corte de caja |
| Cliente sin efectivo habilitado | Todo por tarjeta/SPEI | $0 | Antes de preparar |
| Anticipo parcial habilitado | Anticipo ahora, resto al recibir | $0 | Anticipo antes; resto al entregar |
| Retiro en el negocio | $0 de envío | $0 | No aplica |

Reglas duras:

1. **Sin envío pagado o aprobado, el pedido no pasa a `PREPARANDO`.**
2. El repartidor **no** negocia ni cambia precios; si el monto no cuadra, no entrega.
3. Si cambia la dirección o el peso después de cotizar, **se recotiza**: si sube, paga la
   diferencia antes de salir; si baja, se devuelve por el mismo medio.
4. El desglose se muestra **siempre** a cliente y negocio (obligación de informar el costo
   total con envío antes de pagar).
5. El efectivo contra entrega **no** exime del OTP: se cobra y se valida el código.

## 5 bis. Descuento por completar los datos de entrega (decisión 48)

| Situación | Precio del envío |
|---|---|
| El cliente solo pone la dirección | **$50** (tarifa base de su banda + $15 por "dirección incompleta") |
| Aporta **foto de fachada + entre qué calles + referencia** | **$35** (tarifa normal) |
| No aporta nada y la dirección falla | Se aplica el flujo de entrega fallida (doc 08 §8) |

Regla: **no** se descuenta por seguir redes sociales ni por dar "me gusta"; solo por datos que
realmente ayudan a entregar. El descuento se muestra como "−$15 por dirección completa".

## 6. La cotización se congela

1. `POST /v1/cotizaciones` devuelve `cotizacion_id`, desglose y `expira_en` (15 min).
2. Al crear el pedido se manda el `cotizacion_id`; el servidor **recalcula y verifica** que
   coincida. Si cambió el precio (tarifa actualizada), responde `COTIZACION_VENCIDA` y se
   vuelve a mostrar.
3. Nunca se acepta un monto enviado por el cliente: el servidor manda.

Respuesta de ejemplo:

```json
{
  "cotizacion_id": "cot_9f3a",
  "desglose": {
    "banda": "C",
    "distancia_km": 9.4,
    "base": 60.00,
    "km_extra": 7.00,
    "recargo_peso": 0.00,
    "recargo_vehiculo": 0.00
  },
  "total": 67.00,
  "moneda": "MXN",
  "cubre_plan": false,
  "quien_paga": "CLIENTE",
  "efectivo_permitido": false,
  "expira_en": "2026-11-29T21:45:00Z"
}
```

## 7. Requisitos

| ID | Requisito | Criterio |
|---|---|---|
| RF-N01 | Cotizar antes de pedir | Cliente y negocio ven el mismo total desglosado antes de pagar |
| RF-N02 | Cotización congelada | Un `cotizacion_id` vale 15 min; al vencer se recotiza |
| RF-N03 | Descuento de envíos incluidos | Si al negocio le quedan incluidos, el cliente paga $0 y se descuenta el cupo al confirmar |
| RF-N04 | Bloqueo sin pago | Sin pago (o efectivo autorizado) el pedido no pasa a `PREPARANDO` |
| RF-N05 | Recotización | Cambio de dirección o peso obliga a recotizar y cobrar diferencia |
| RF-N06 | Efectivo condicionado | El cobro al recibir solo se ofrece si el cliente cumple reputación y topes |
| RF-N07 | Registro | Toda cotización y todo cambio de precio quedan auditados con motivo |

## 8. Lo que falta decidir

- **Subsidio del envío por el negocio**: *pendiente por acuerdo*. Se define **después** de
  cerrar la mecánica del plan (envíos incluidos cubiertos por la mensualidad). Mientras tanto
  la regla vigente es: **hasta el cupo del plan el envío va incluido; al agotarse, lo paga el
  cliente**.
- ¿La tarifa la define el admin por banda y asentamiento, o solo por banda? (recomiendo banda
  + ajuste por localidad)
- ¿Se cobra **propina** al repartidor en la app? (fase 2)

## 9. Glosario para no confundir los papeles

| Término | Quién es |
|---|---|
| **Negocio** | El **vendedor**: tú con tu tienda, o cualquier otro negocio que se registre y pague plan. Es quien publica productos y a quien se le descuenta el cupo de envíos incluidos |
| **Cliente** | El **comprador**: quien pide y paga (o paga al recibir si se lo ganó) |
| **Dueño de la plataforma** | Tú, como administrador; tu tienda es un negocio más (`PROPIO`) |
| **Repartidor** | Quien lleva el pedido (al inicio tú mismo) |

**"Subsidiar el envío"** significa que el **negocio** pague el envío para que el **cliente** lo
vea gratis (ej. promoción "envío gratis en pedidos +$200"). No cambia quién entrega: cambia
quién lo paga.

---

## 🗣️ Comentarios del dueño

> «que le dé el cálculo al cliente y al dueño… que se pague antes o en efectivo si cumple requisitos»

## 🤖 Respuesta del agente (Hermes)

Aplicado: fórmula por banda, congelado de 15 min, matriz de quién paga y cuándo (§5), y glosario negocio/cliente (§9).

## 📌 Pendientes para cerrar este documento

- [ ] Aprobar las tarifas por banda con costos medidos.
