# 18 — Devoluciones, garantías y retracto

Decisión del dueño: la política **tiene que existir, estar en los términos y en el aviso de
privacidad, y ser visible para el vendedor y el cliente antes de comprar/vender**. Además, en
caso de devolución **el cliente lleva el producto**; si quiere que se lo recojan, **él paga**
el viaje de regreso.

## 1. Los tres casos (no son lo mismo)

| Caso | Qué es | Quién paga el regreso | Plazo |
|---|---|---|---|
| **Producto en mal estado / equivocado / incompleto** | El negocio falló | **El negocio** (o la plataforma y se le descuenta al negocio) | 24–48 h desde la entrega, con evidencia |
| **Retracto (arrepentimiento)** | Compra a distancia sin ver el producto | **El cliente** | 5 días hábiles desde la entrega (LFPC art. 56) |
| **Garantía (falla posterior)** | El producto falla después | **El negocio**, con garantía mínima de 90 días según la ley | Según garantía |

> Base legal: ver `11-legal-mexico.md`. El retracto y la garantía no son opcionales en compras a
> distancia; lo que se decide aquí es **quién paga el traslado** y **cómo se prueba**.

## 2. Regla de traslado (decisión del dueño)

1. **Por defecto, el cliente lleva el producto** al negocio o al punto que el admin defina.
2. Si el cliente **quiere que se lo recojan**, puede pedirlo **por la plataforma**: se cotiza
   el viaje de regreso como un envío normal (mismas bandas de distancia, doc 17) y **lo paga
   el cliente**.
3. Si la devolución es por **falla del negocio**, el costo del traslado lo absorbe el negocio
   (se le descuenta de su liquidación) y al cliente no se le cobra.
4. El reembolso se hace **después** de que el producto llega y se revisa (no antes).
5. Productos **perecederos o preparados**: no aplica retracto si ya fueron abiertos o
   consumidos; sí aplica si llegaron en mal estado (con foto y hora).

## 3. Flujo completo

```
Cliente solicita devolución (≤ plazo)
   ├─ Sube evidencia (foto, descripción)
   ├─ Elige: lo llevo yo  |  que lo recojan (se cotiza y paga)
   └─ Se abre un caso con folio
Negocio recibe y revisa (≤48 h)
   ├─ Acepta → reembolso o cambio
   └─ Rechaza → el cliente puede escalar a disputa (soporte/admin)
Reembolso
   ├─ Mismo medio de pago cuando sea posible
   ├─ Si fue efectivo: devolución en efectivo con comprobante
   └─ Si fue transferencia: misma cuenta (validar titularidad)
Cierre
   ├─ Stock se repone (si el producto sirve)
   └─ Calificación y métricas de devolución se actualizan
```

## 4. Lo que debe decir en los términos (visible antes de comprar)

Para el **cliente**:
- Cómo devolver, en qué plazo y quién paga el traslado.
- Que el retracto aplica 5 días hábiles en compras a distancia, con las excepciones
  (perecederos, productos abiertos, personalizados).
- Que el reembolso se procesa tras la revisión.

Para el **negocio**:
- Que la garantía mínima es de 90 días y cómo hacerla efectiva.
- Que si el producto sale mal, el traslado se le descuenta.
- Que las devoluciones afectan su calificación y pueden limitar zonas o visibilidad.

Para **ambos**:
- Que la plataforma **intermedia**: la responsabilidad del producto es del negocio, y la
  plataforma resuelve la disputa con evidencia.

## 5. Requisitos

| ID | Requisito | Criterio |
|---|---|---|
| RF-O01 | Solicitud de devolución | Con folio, motivo tipificado, evidencia y plazo visible |
| RF-O02 | Elección del traslado | "Lo llevo yo" o "que lo recojan" (con cotización y cobro al cliente) |
| RF-O03 | Revisión del negocio | Acepta/rechaza en ≤48 h; si no responde, se resuelve a favor del cliente |
| RF-O04 | Reembolso | Mismo medio cuando sea posible; comprobante y registro |
| RF-O05 | Reposición de stock | Al aceptar la devolución, el stock vuelve si el producto sirve |
| RF-O06 | Visibilidad | La política se muestra antes de pagar y en la ficha del producto |
| RF-O07 | Métricas | Tasa de devolución por negocio y por producto |

---

## 🗣️ Comentarios del dueño

> «en caso de devolución el usuario deberá llevarlo; si quiere que se lo recojan, él paga»

## 🤖 Respuesta del agente (Hermes)

Aplicado: cliente lleva el producto; si pide recolección, la paga; si el negocio falló, el traslado se le descuenta. Debe estar en términos y aviso de privacidad (§4).

## 📌 Pendientes para cerrar este documento

- [ ] Revisión legal de la redacción final de los términos.
