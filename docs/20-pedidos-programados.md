# 20 — Pedidos programados (para otro día)

Decisión del dueño: se aceptan pedidos para otro día, pero **primero se paga y después se
entrega**. La entrega se cotiza por el lugar donde el cliente la quiere. Y hay que resolver qué
pasa cuando el negocio **ya agotó sus envíos incluidos del plan**.

## 1. Reglas base

1. **Se paga al crear el pedido**, igual que un pedido normal: sin pago no pasa a preparación.
2. Se elige **día y ventana de entrega** dentro de la capacidad de esa ventana (doc 08).
3. La cotización se calcula con el **destino final** (banda de distancia, doc 17).
4. El dinero queda **retenido** hasta la entrega (escrow), como cualquier pedido.
5. La comisión se genera **al entregar**, no al pagar.
6. Hora límite para programar: configurable por el admin (ver §6).

## 2. ¿Qué mes descuenta el envío incluido? — **el mes de la ENTREGA**

Es la duda que planteaste. Regla: **el cupo de envíos incluidos se descuenta del mes en que se
entrega, no del mes en que se pidió.**

| Caso | Pedido hecho | Se entrega | Descuenta cupo de |
|---|---|---|---|
| Pedido normal | 12 de enero | 12 de enero | **Enero** |
| Programado dentro del mes | 28 de enero | 31 de enero | **Enero** |
| Programado cruzando mes | 30 de enero | 2 de febrero | **Febrero** |

Y si en ese mes **ya no le quedan envíos incluidos**:

```
El sistema avisa ANTES de pagar, a los dos:
  Al negocio:  "Este pedido se entrega el 2 de febrero. Ya usaste tus 5 envíos de febrero.
                El envío cuesta $45 y lo paga el cliente."
  Al cliente:  "Tu envío cuesta $45 y se cobra ahora junto con el pedido."
```

Sin ese aviso, el negocio se entera después y el cliente se siente sorprendido. **Nunca se
cobra un envío sin mostrarlo antes.**

## 3. Estados del pedido programado

```
CREADO ──► PAGADO ──► PROGRAMADO ──(día de entrega)──► PREPARANDO ──► ASIGNADO ──► EN_RUTA ──► ENTREGADO
   │           │            │
   └──────────►CANCELADO◄───┘        (antes de la hora límite: reembolso completo)
```

`PROGRAMADO` es un estado nuevo: el pedido está pagado pero **no** debe aparecer en la lista de
"preparar ahora" del negocio hasta el día que toca.

## 4. Stock: no se aparta por días

- Un pedido programado **no reserva stock** desde que se paga (serían días de stock bloqueado).
- **24 h antes** de la entrega, el sistema valida stock y avisa al negocio.
- Al pasar a `PREPARANDO` se **reserva** (15 min, doc 16) y se descuenta al confirmar.
- Si el producto ya no está: se avisa al cliente con dos salidas → **sustituir** (si el negocio
  propone equivalente y el cliente acepta) o **reembolso completo**.

## 5. Qué se puede programar

| Tipo de producto | Programar | Motivo |
|---|---|---|
| No perecederos (juguetes, regalos, ferretería, abarrotes) | ✅ Hasta 30 días | Sin riesgo |
| Perecederos y comida preparada | ⚠️ Solo **mismo día** o máximo 24 h | Riesgo sanitario y de calidad |
| Flores y pasteles | ✅ Con 24 h de anticipación | Es el caso típico de Día de la Madre |
| Refrigerados | ⚠️ Solo si hay cadena de frío en la ventana | doc 08 |

## 6. Hora límite (configurable)

Propuesta: **hasta las 18:00 para entrega al día siguiente**; después de esa hora, la primera
ventana disponible es pasado mañana. El admin lo ajusta por zona y por negocio (un negocio que
cierra temprano necesita más margen).

## 7. Cancelación y cambios

| Cuándo | Qué pasa |
|---|---|
| Antes de la hora límite | Cancelación gratis, reembolso completo |
| Después de la hora límite, antes de preparar | Cancelación con aviso; reembolso completo si el negocio no compró insumos |
| Ya en `PREPARANDO` (perecederos) | No se reembolsa; para no perecederos, reembolso parcial |
| Cambio de dirección o de día | Se **recotiza**; si sube, paga diferencia antes de salir (doc 17) |

## 8. Requisitos

| ID | Requisito | Criterio |
|---|---|---|
| RF-Q01 | Programar día y ventana | El cliente elige entre las ventanas con capacidad disponible |
| RF-Q02 | Pago anticipado | Sin pago el pedido no entra a `PROGRAMADO` |
| RF-Q03 | Cupo por mes de entrega | El envío incluido se descuenta del mes de la entrega y se avisa antes de pagar |
| RF-Q04 | Aviso al negocio y al cliente | Ambos ven si el envío está incluido o se cobra, antes de pagar |
| RF-Q05 | Validación 24 h antes | Si no hay stock, se ofrece sustitución o reembolso |
| RF-Q06 | Hora límite | Configurable por zona/negocio; se muestra en el checkout |
| RF-Q07 | Recordatorio | El negocio recibe aviso la noche anterior y el cliente el día de la entrega |
| RF-Q08 | Capacidad futura | Un pedido programado ocupa lugar en la ventana elegida |

---

## 🗣️ Comentarios del dueño

> «primero que se pague y después se entregue… ¿qué pasa si el negocio ya no tiene envíos?»

## 🤖 Respuesta del agente (Hermes)

Aplicado: pago anticipado, y el envío incluido **se descuenta del mes de la entrega**; si ya no le quedan, se avisa a negocio y cliente antes de pagar (§2).

## 📌 Pendientes para cerrar este documento

- [ ] Confirmar la hora límite (18:00 propuesta).
