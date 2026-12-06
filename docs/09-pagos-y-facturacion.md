# 09 — Pagos y facturación

## 0. Resumen: quién paga qué y cómo

| Quién paga | Qué paga | Formas | Regla especial |
|---|---|---|---|
| Cliente | Producto + envío | Tarjeta, SPEI, efectivo contra entrega | **Efectivo solo si se lo ganó** por reputación (`10-seguridad-y-confianza.md`) |
| Negocio | Mensualidad del plan | Transferencia, tarjeta, efectivo | **Efectivo solo con historial de pago puntual** (§11) |
| Negocio | Envíos extra, productos extra, API | Igual que la mensualidad | Se cobran en el mismo ciclo |

Nadie paga "a crédito" por defecto: la confianza se gana y se retira con incidentes.

## 0 bis. El dinero que entra no es tuyo (ver `21-fiscal-y-dinero-de-terceros.md`)

El cobro del producto le pertenece al **negocio**; tú solo te quedas comisión y envío. Por eso
el dinero de clientes entra en una **cuenta concentradora** separada y se liquida al negocio con
corte y comprobante. Mezclar esa cuenta con gastos personales es el error que convierte un
negocio ordenado en un problema con el SAT.

## 1. Medios de pago del MVP

| Medio | Cuándo | Ventaja | Riesgo |
|---|---|---|---|
| **Efectivo contra entrega** | MVP | No requiere pasarela; mucha gente en México paga así | No pago, robo al repartidor, sin rastro |
| **Transferencia SPEI** | MVP | Barato, conciliable con referencia | Conciliación manual al inicio |
| **Tarjeta (pasarela)** | Fase 2 | Cobro garantizado, menos fricción | Comisión, contracargos, PCI |
| **Pago en tienda (OXXO)** | Fase 3 | Efectivo en comercio | Comisión fija alta por transacción |

### Reglas del efectivo (importante)
- Límite máximo por pedido [EJEMPLO]: $800. Arriba de eso, solo transferencia o tarjeta.
- El repartidor registra en la app el monto recibido y el cambio entregado.
- El repartidor no lleva más de $X en efectivo; se hacen "cortes" de caja.
- Si el repartidor es subcontratado, la responsabilidad del efectivo es del proveedor.

## 1 bis. Regla del dueño: **primero se paga, después se envía**

Decisión del dueño: el pedido **se paga antes** de salir a reparto. Si no, el riesgo de "no me
pagó" o "no llegó el producto" cae sobre la plataforma, que es la que responde.

**Excepción controlada — efectivo contra entrega como privilegio de reputación:**

| Nivel del cliente | Requisito (por **monto acumulado**, doc 10) | Efectivo contra entrega |
|---|---|---|
| Nuevo | $0 | **No**: solo pago anticipado |
| Confiable | $1,500 comprados + 5 entregas + 90 días sin incidentes | Sí, hasta **$300** |
| Frecuente | $5,000 + 15 entregas + 180 días | Hasta **$500** |
| Preferente | $15,000 + 30 entregas + 365 días | Hasta **$800** |



Reglas de la excepción:
1. Al desbloquearla se le **explica** al cliente: "puedes pagar en efectivo al recibir; si no
   pagas, pierdes este beneficio y baja tu calificación".
2. Tope de monto **y** de pedidos en efectivo por mes.
3. El repartidor **cobra y registra** en la app; el dinero se entrega en el **corte de caja** y
   la plataforma lo liquida al negocio (menos su comisión).
4. Si el cliente no paga: el pedido queda `FALLIDO`, se registra el incidente, baja la
   calificación y se le retira el efectivo.
5. El negocio puede **desactivar** el efectivo para sus productos (ej. perecederos).
6. Se puede pedir **anticipo parcial** (ej. el envío) para reducir el riesgo.

**Por qué es importante el tope (números con supuestos):** con ticket de $250 y un margen de
$25 por envío, una tasa de no-pago del 2% cuesta $5 por pedido (aguantable); al 10% cuesta $25,
que es **todo** el margen de la entrega. El tope de monto y la reputación son lo que mantienen
ese riesgo pequeño.

**El monto del envío se cotiza con el motor del doc 17** (banda de distancia + km + peso +
vehículo), se congela 15 minutos y se cobra **antes** de preparar, salvo efectivo autorizado.

**Obligación legal que acompaña:** si el cliente paga antes de recibir, la información del
costo total (producto + envío) debe estar visible antes de pagar. Ver `11-legal-mexico.md`.

## 2. Flujo del dinero (secuencia correcta)

```
Cliente paga  ──►  Plataforma retiene  ──►  Entrega con OTP  ──►  Se libera al negocio
                                          └─►  (menos comisión de plataforma)
                       │
                       └── Si hay disputa: se congela hasta resolver
```

Puntos clave:

1. **No se libera el dinero antes de la entrega.** Es lo que protege al cliente.
2. **No se libera el dinero sin OTP o resolución auditada.** Es lo que protege al negocio.
3. El reembolso se hace por el mismo medio cuando sea posible; si fue efectivo, se registra
   como devolución en efectivo con comprobante.
4. La comisión de la plataforma se descuenta en la liberación, no al recibir el pago.

## 3. Marketplace y split de pagos

Si se usa una pasarela con **split payments**, el importe se reparte automáticamente entre
vendedor y plataforma sin que el negocio haga nada: el cliente paga en la cuenta de la
plataforma y la pasarela divide. Documentación de referencia de Mercado Pago para el modelo
de marketplace y el split está en `11-legal-mexico.md`.

**Decidido:** la plataforma es **intermediaria** (doc 02). El negocio es el proveedor del producto; la
plataforma cobra comisión y vende el servicio de reparto. Eso define:
- Quién aparece como proveedor frente al consumidor (responsabilidad PROFECO).
- Quién emite el CFDI al cliente final.
- Quién responde por garantías y devoluciones.

## 4. Comisiones de pasarela (a consultar, no a inventar)

Cada proveedor publica su tabla vigente: porcentaje por transacción, importe fijo, 3D Secure,
meses sin intereses, contracargos y plazos de liberación. **Hay que leer la tabla del
proveedor elegido el día de la integración** y recalcular los precios del doc 07 con esa
cifra. En esta documentación se usa 3.6% + $4 solo como [SUPUESTO] ilustrativo.

## 5. Seguridad de pagos (regla dura)

- **Nunca** se almacenan datos de tarjeta (número completo, CVV, banda) en nuestra base: los
  captura la pasarela en su formulario (iframe/redirect).
- Se cumple PCI DSS 4.0 como **comerciante**: los requisitos del estándar son obligatorios
  para quien procesa pagos con tarjeta desde 2025; usar formularios alojados por la pasarela
  reduce drásticamente el alcance de la auditoría (SAQ A).
- 3D Secure obligatorio cuando la pasarela lo permita.
- Registro de cada intento de pago, incluido el fallido (para detectar patrones de fraude).

## 6. Contracargos

- Guardar evidencia: pedido, aceptación de términos, prueba de entrega (OTP + foto + GPS),
  comunicaciones.
- Ventana típica para responder un contracargo: días, no semanas. Hay que tener el expediente
  listo.
- Umbral de contracargos por negocio o cliente → revisión manual.

## 7. Facturación (CFDI 4.0)

- Quien realiza actividades económicas en México debe emitir CFDI; el CFDI 4.0 es la versión
  vigente (desde 2023 es la única válida).
- **En el MVP, lo mínimo obligatorio**: factura de la **mensualidad** que cobras a cada negocio,
  con sus datos fiscales (RFC, razón social, régimen fiscal, CP, uso del CFDI).
- **Fase 2**: factura del pedido al cliente final, si el modelo es que la plataforma vende.
  Si es marketplace y el negocio vende, el CFDI del producto lo emite el negocio (o se le
  facilita la emisión desde la plataforma).
- **Retenciones de plataformas digitales**: existen regímenes de retención de ISR e IVA para
  operaciones realizadas a través de plataformas tecnológicas. Si aplican a tu caso depende
  del régimen y del tipo de operación: **confirmarlo con un contador antes de facturar**,
  no asumirlo desde este documento.
- Se requiere un PAC (Proveedor Autorizado de Certificación) o un servicio que timbre.
- Los CFDI se guardan y se pueden descargar por el negocio; se conservan los XML y PDF.

## 8. Conciliación

- SPEI: referencia única por pedido (folio) para identificar el pago.
- Efectivo: corte diario por repartidor, con diferencia registrada.
- Tarjeta: conciliación automática por `referencia_externa` + reporte diario de la pasarela.
- Reporte de "pagos sin pedido" y "pedidos sin pago" todos los días. Sin esto, el dinero se
  pierde en silencio.

## 9. Qué construir primero (orden)

1. Registro de pago contra entrega + confirmación de cobro (sin pasarela).
2. Transferencia con referencia y conciliación manual asistida.
3. Pasarela con split y 3D Secure.
4. Facturación de mensualidades.
5. Facturación de pedidos y notas de crédito.


## 10. Corte de caja y liquidación al negocio (efectivo)

1. El repartidor registra cada cobro en la app al entregar (monto, cambio, folio).
2. Al cerrar el día se genera un **corte**: cobrado, comisión de la plataforma, monto a
   liquidar, efectivo en mano y diferencia.
3. La plataforma transfiere al negocio en un plazo fijo (ej. 24–48 h) y guarda el comprobante.
4. Cualquier diferencia (faltante/sobrante) se registra con responsable y motivo; no se
   "ajusta" en silencio.
5. El efectivo de los clientes **no es dinero de la plataforma**: se maneja en una cuenta o
   caja separada y se concilia todos los días.

Ejemplo de un día con tres entregas en efectivo [EJEMPLO]:

| Concepto | Importe |
|---|---|
| Cobrado al cliente | $740.00 |
| Comisión de plataforma (8%, plan Gratis) | $59.20 |
| A liquidar al negocio | $680.80 |


## 11. Cómo paga el negocio su mensualidad

Decisión del dueño: **varias formas** (transferencia, tarjeta o efectivo), con la misma lógica
de confianza que los clientes: **el efectivo se gana**.

| Forma | Quién puede usarla | Cómo se registra |
|---|---|---|
| **Transferencia SPEI** | Todos, desde el primer mes | Referencia única por suscripción; se marca pagado al conciliar |
| **Tarjeta** | Todos | Pasarela; puede ser pago manual cada mes o cobro automático (fase 2) |
| **Efectivo** | Negocios con **historial de pago puntual** (ej. 3 meses consecutivos sin atraso) | Recibo foliado + registro en el sistema; el efectivo se entrega en el corte |

Reglas:

1. El efectivo para la mensualidad **no se ofrece de entrada**: se desbloquea con historial
   (misma escalera de confianza que los clientes, ver `10-seguridad-y-confianza.md`).
2. Un mes de atraso retira el efectivo y obliga a **prepago** del siguiente ciclo.
3. Todo pago (de cualquier forma) genera **comprobante** y se refleja en el estado de la
   suscripción; el negocio lo ve en su panel.
4. La factura (CFDI) se emite al confirmar el pago, sea cual sea la forma.
5. El sistema **no** debe permitir marcar "pagado" sin evidencia: transferencia conciliada,
   cargo aprobado por la pasarela o recibo de efectivo firmado.
6. Rechazo de tarjeta o transferencia no reconocida → el plan entra en `POR_VENCER` con aviso,
   y `SUSPENDIDA` al cumplirse el plazo configurado.

**Por qué así:** el efectivo para la mensualidad te da flexibilidad con negocios pequeños (que
es tu mercado), pero sin historial se convierte en cobranza difícil. Ganarlo con 3 meses de
pago puntual filtra a los buenos pagadores sin cerrarte la puerta.

---

## 🗣️ Comentarios del dueño

> «primero tuvo que haber pagado» · «para pagar en efectivo se lo tiene que ganar» · «qué pasa con el SAT»

## 🤖 Respuesta del agente (Hermes)

Aplicado: pago anticipado por defecto, efectivo como privilegio por reputación (§1 bis), corte de caja y liquidación (§10) y el tema fiscal completo en el doc 21.

## 📌 Pendientes para cerrar este documento

- [ ] Definir si el negocio puede subsidiar el envío.

---

## 12. Seguimiento del repartidor ("que se esté moviendo")

Petición del dueño: *"hay que tener claro al repartidor que se está moviendo"*. Se resuelve en dos
capas:

| Fase | Qué ve el cliente | Cómo se hace | Costo |
|---|---|---|---|
| **MVP** | Estados: *aceptado → recogido → en ruta → llegó*, más **última ubicación** actualizada cada 60 s | La app del repartidor manda su posición cada minuto **solo mientras el pedido está `EN_RUTA`** | Bajo (sin WebSocket) |
| **Fase 2** | Mapa con el punto moviéndose en vivo | WebSocket / SSE por pedido | Medio |

Reglas de privacidad y control:

1. La ubicación se comparte **solo** con el cliente de ese pedido y con el admin. **No** es un mapa
   público ni se guarda el historial del repartidor.
2. Se apaga en el momento en que el pedido pasa a `ENTREGADO` o `FALLIDO`.
3. Los puntos se guardan como máximo **30 días** (para disputas) y luego se borran.
4. El repartidor puede ver que está siendo compartida (ícono visible en su app): nada oculto.
5. Si el repartidor pierde señal, el último punto conocido queda marcado con su hora ("visto a las
   17:42").

## 13. Quién califica a quién, quién lo ve y por qué es anónimo

Regla del dueño (04-12-2026): **la calificación es anónima para el calificado**. Se ve el promedio y
el comentario, nunca **quién** lo puso.

| Quién califica | A quién | ¿Se muestra en la tienda o perfil? | Quién la ve |
|---|---|---|---|
| **Cliente** | **Negocio** | ✅ **Pública**: promedio + comentarios anónimos | Todos |
| **Repartidor** | **Negocio** | ✅ Cuenta en el promedio (peso 20%, mínimo 3 votos) | Todos |
| **Cliente** | **Repartidor** | ❌ **No pública** | Solo el **admin**; el repartidor ve **solo su promedio**, nunca quién ni qué pedido |
| **Negocio** | **Repartidor** | ❌ **No pública** | Solo el admin |
| **Repartidor** | **Cliente** | ❌ **No pública** | Solo el admin (alimenta el nivel de confianza) |
| **Negocio** | **Cliente** | ❌ **No pública** | Solo el admin |
| **Cliente o negocio** | **Transportista** (fletes) | ❌ **No pública** | Solo el admin |

**Para qué sirve la calificación del repartidor:** para que **tú decidas a quién le das los
paquetes**. Un repartidor con notas bajas repetidas no recibe pedidos caros (o no recibe pedidos),
sin que nadie del pueblo se entere del motivo.

**El negocio sí es público**, porque el cliente necesita saber si esa tienda cumple antes de comprar.
Y lo califican **las dos partes**: el cliente (que compró) y el repartidor (que fue a recoger).

Reglas para que el anonimato aguante en un pueblo chico:

1. **Solo califica quien participó** en ese pedido: el cliente que compró o el repartidor que lo llevó.
2. **Una calificación por pedido**; se puede editar dentro de **48 horas**.
3. **No se muestra el autor** nunca: ni nombre, ni iniciales, ni "cliente frecuente", ni fecha exacta
   (solo el mes).
4. **No se publica un comentario si hay menos de 3 calificaciones** del negocio; se muestra solo el
   promedio. Así nadie puede deducir quién escribió qué.
5. **Doble ciego 7 días**: si en 7 días el otro no calificó, tu calificación se publica igual.
6. El admin **sí** sabe quién calificó — para detectar chantaje, cuentas falsas o campañas contra un
   negocio — pero ese dato no sale del panel de administración.
7. Prohibido ofrecer beneficios a cambio de cambiar una calificación: se detecta y se sanciona.
8. Los comentarios ofensivos se ocultan, pero **la nota sigue contando** (no se borra la calificación).

## 🗣️ Comentarios del dueño (ronda 2)

**«Hay que tener claro al repartidor que se está moviendo, e igual que cada uno pueda calificar cada
cosa que le corresponda».**
→ **§12** seguimiento del repartidor (MVP: estados + última ubicación cada 60 s; fase 2: mapa en vivo).

**«El cliente califica al trabajador pero eso no lo ve nadie, solo la plataforma para ver a quién le
dan paquetes. Al negocio lo califican el repartidor y el cliente, pero anónimo. Y el cliente califica
al repartidor, también anónimo.»**
→ Aplicado en **§13**: **el negocio es público** (lo califican cliente y repartidor); **el repartidor
y el cliente son internos** (solo el admin los ve, para asignar paquetes y dar privilegios); **todo
anónimo** y solo califica quien tuvo el pedido.

## 📌 Pendientes para cerrar este documento

- [ ] **Decisión 44**: ¿quién absorbe la comisión de la pasarela (3.6% + $4)? → se define con las
      cifras finales (doc 07, al final).
- [ ] Definir si el negocio puede subsidiar el envío → **pospuesto por el dueño** hasta cerrar planes.

**Estado: 🟡 ABIERTO** — solo por la decisión 44 (cifras), que va al final con el doc 07.
