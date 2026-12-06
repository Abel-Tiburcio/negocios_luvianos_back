# 21 — Fiscal y dinero de terceros (SAT)

> **Esto no es asesoría fiscal.** Es el mapa del problema y las preguntas exactas para tu
> contador. Ningún esquema se da por bueno sin que él lo firme. Lo no verificado va `[VERIFICAR]`.

## 1. La confusión de fondo: **el dinero que pasa por tu cuenta no es tu ingreso**

Cuando el cliente paga $155 (producto $120 + envío $35), a tu cuenta entran $155. Pero **tuyo**
solo es una parte:

| Concepto | Importe | ¿Es tu ingreso? |
|---|---|---|
| Producto que le corresponde al negocio | $110.40 | ❌ No: es de un tercero |
| **Tu comisión** (8%) | $9.60 | ✅ Sí |
| **Tu envío** | $35.00 | ✅ Sí (menos gasolina, que es gasto) |

Si declaras los $155 como ingreso, pagas impuestos sobre dinero que no es tuyo. Si no declaras
nada, el SAT ve depósitos que no cuadran. **Las dos formas están mal.**

## 2. Por qué el SAT se va a fijar (y no es por miedo, es por ley)

- Los **bancos están obligados a informar al SAT** los depósitos en efectivo que suman **más de
  $15,000 al mes** por persona. No es una sanción, es un reporte; pero dispara revisiones cuando
  no hay comprobantes que lo expliquen.
- Una **discrepancia fiscal** aparece cuando tus depósitos/gastos no coinciden con los ingresos
  declarados. Ahí es donde llegan las cartas.
- Al operar con plataforma hay además reglas de **CFDI por comisionistas** y de **pago con
  intermediario** (clave 31 del catálogo del SAT), y el **IVA del 16%** sobre tu comisión y tu
  servicio de entrega.

## 2 bis. "Si uso mi cuenta, ¿yo pago los impuestos de todo?"

**Respuesta corta: pagas impuestos por lo que facturas como tuyo, no por lo que pasa por tu
cuenta.** Pero si no puedes demostrar qué parte es ajena, el SAT **te la va a tratar como tuya**.
Ese es el verdadero riesgo: no la ley, sino la falta de pruebas.

### Cómo se ve un mes en tu estado de cuenta

| Movimiento | Importe | Cómo se registra |
|---|---|---|
| Entran cobros de clientes (10 pedidos de $155) | $1,550.00 | **No es ingreso**: es dinero de terceros |
| Sale la liquidación a los negocios (90% del producto) | −$1,104.00 | **Cuenta por pagar** que se paga |
| **Queda tu ingreso** (comisión 8% + envíos) | **$446.00** | **Esto sí es ingreso** y se factura |
| Gastos (gasolina, etc.) | −$42.90 | Deducible si hay comprobante |
| **Utilidad sobre la que pagas ISR** | **$403.10** | ≈26% de lo que entró, no el 100% |

**Conclusión:** si documentas, pagas sobre ~$403. Si no documentas, el SAT puede presumir
$1,550 de ingreso y cobrarte sobre eso (y con recargos).

### Las tres reglas que evitan el problema

1. **Cuenta exclusiva** (aunque sea personal): una cuenta solo para la plataforma, sin gastos
   personales. No es obligatorio tener una cuenta "empresarial", pero sí **no mezclar**.
2. **Contrato + corte mensual**: el negocio acepta que tú cobras por él, y cada mes hay un
   documento con ventas, comisión, envíos y neto transferido.
3. **CFDI por tu comisión y tu envío**; el producto lo factura el negocio.

### El caso que sí te haría pagar impuestos de todo

Si el negocio **no puede facturar** (no tiene RFC, o no quiere), y tú facturas el producto al
cliente, entonces **ese producto sí es tu ingreso** y pagas impuestos por él. Es la trampa más
común de los marketplaces con comercios pequeños.

Opciones (decisión pendiente, ver doc 14):
- **A.** Solo aceptar negocios con RFC y capacidad de facturar.
- **B.** Aceptar sin RFC y la plataforma factura como vendedora (más ingreso, más impuesto, más
  responsabilidad ante PROFECO).
- **C.** Aceptar sin RFC y no facturar al cliente (riesgo fiscal y del propio negocio). **No
  recomendado.**

## 2 ter. Ejemplo exacto de la duda: $3,000 de venta y $30 de comisión

| Concepto | Importe |
|---|---|
| Entra a la cuenta | $3,000.00 |
| Le corresponde al negocio | $2,970.00 |
| **Tuyo (comisión)** | **$30.00** |

**Los $30 son tuyos y pagas impuestos solo sobre esos $30** — siempre que puedas demostrar que
los $2,970 son del negocio.

| Impuesto | Cálculo [EJEMPLO, tasas `[VERIFICAR]` con contador] | Resultado |
|---|---|---|
| IVA 16% de tu comisión | $30 × 16% | $4.80 que **cobras** al negocio (se traslada, no sale de tu bolsillo) |
| ISR RESICO 1% (ingreso anual bajo) | $30 × 1% | **$0.30** |
| ISR RESICO 2% (tramo medio) | $30 × 2% | **$0.60** |

Si **no** puedes demostrar que los $2,970 son del negocio, el SAT puede tratar los $3,000 como
**tu** ingreso: pagarías ISR e IVA sobre $3,000, no sobre $30. La diferencia es 100 veces.

### Cómo se demuestra (esto es todo lo que necesitas)

1. **Contrato de intermediación** firmado/aceptado por el negocio (aunque sea digital).
2. **Corte mensual** con: ventas, tu comisión, envíos y el neto transferido.
3. **Transferencia bancaria** al negocio con referencia del corte.
4. **Registro en el sistema** de cada pedido (quién vendió, cuánto, cuándo) — ya está en el
   modelo de datos (tabla `pedido`, `pago`, `liquidacion`).
5. **Tu CFDI** por comisión + envío.

Con esos cinco elementos, tu ingreso declarado es la comisión, no la venta.

## 2 quater. El problema real de Luvianos: casi nadie tiene RFC

Dijiste que **todos son comercios chicos y no tienen RFC**. Eso no impide operar, pero hay que
elegir el camino:

| Opción | Qué implica | Riesgo |
|---|---|---|
| **A. Acompañarlos a sacar RFC** (recomendado) | El trámite en el SAT es **gratuito**; pueden ser persona física con actividad empresarial o RESICO. Con RFC, ellos facturan el producto y tú solo tu comisión | Bajo. Es la salida limpia |
| **B. Aceptarlos sin RFC y que la plataforma facture** | La venta del producto se vuelve **tu** ingreso: pagas ISR e IVA sobre el total, y cargas con la responsabilidad de vendedor (PROFECO) | Alto costo fiscal |
| **C. Aceptarlos sin RFC y no facturar al cliente** | Nadie factura el producto | Riesgo fiscal para ambos; si el SAT revisa, la venta se te atribuye |

### Plan de regularización recomendado (fase 0 → fase 1)

- **Día 1:** aceptas comercios sin RFC, con contrato de intermediación, corte y expediente
  (nombre, teléfono, dirección, INE del dueño). La plataforma **no** factura el producto porque
  el cliente final no pide factura; tú facturas tu comisión y tu envío.
- **Mes 1–3:** acompañas a cada negocio a su inscripción en el SAT (gratuita) y activas la
  facturación del producto. Meta: el 100% de los negocios con RFC al tercer mes.
- **Beneficio para el negocio:** con RFC puede facturar a sus propios clientes grandes y
  deducir; no es un trámite "para la plataforma".

### Preguntas para el contador sobre este punto
1. En fase 0 (negocios sin RFC), ¿basta el contrato de intermediación para no atribuirme la
   venta? ¿Qué evidencia adicional quiere?
2. ¿Puedo usar el esquema de **comisionista** del SAT (regla 2.7.1.3) para facturar por cuenta
   del negocio cuando tenga RFC?
3. ¿Cómo facturo la comisión si el negocio aún no tiene RFC: a él o al cliente?
4. ¿Qué pasa con los pedidos pagados en efectivo de negocios sin RFC?

## 2 quinquies. Regla del dueño: documentar lo ajeno, declarar lo propio

> **"Todo lo que no es nuestro se documenta; solo lo que es nuestro se declara como ingreso."**

### Qué se documenta en cada operación (evidencia mínima)

| Documento | Se genera | Dónde |
|---|---|---|
| Pedido (qué, cuánto, quién, cuándo) | Al crearse | tabla `pedido` + `pedido_item` (con snapshot) |
| Cobro al cliente (monto, medio, referencia) | Al pagarse | tabla `pago` |
| Aceptación de términos y aviso de privacidad | Al registrarse / primer pedido | registro versionado con IP y fecha |
| Prueba de entrega (OTP + foto + coordenadas) | Al entregarse | tabla `evidencia_entrega` |
| **Liquidación al negocio** (ventas, comisión, envíos, neto) | Al cerrar el mes | tabla `liquidacion` + comprobante de transferencia |
| **CFDI propio** (comisión + envío) | Al facturar | XML/PDF archivado |
| Corte de caja (efectivo) | Diario | tabla `corte_caja` |

### Regla de oro para el SAT

El dinero propio se identifica por **documento**, no por memoria: si un peso no aparece en una
liquidación y una transferencia, ese peso se considera tuyo.



### a) Separar el dinero
| Cuenta | Uso |
|---|---|
| **Cuenta concentradora** (exclusiva de la plataforma) | Recibe el 100% de los cobros de clientes. No se usa para gastos personales |
| **Cuenta de operación** | Recibe tus ingresos (comisión + envío + mensualidades) al hacer el corte |
| **Cuenta del negocio** | Recibe su liquidación, con comprobante y referencia por pedido |

Regla: **nunca mezclar** el dinero de terceros con el tuyo. Es la diferencia entre "intermediario
ordenado" y "persona con depósitos raros".

### b) Documentar cada peso
1. **CFDI por tu comisión** (servicio de intermediación) y **por el envío** (servicio de
   entrega), con IVA del 16% si estás obligado.
2. **CFDI del producto**: lo emite el **negocio** al cliente (si eres intermediario). Si la
   plataforma vende, lo emite la plataforma: eso cambia todo el esquema (doc 09).
3. **Forma de pago "Intermediario pagos" (clave 31)** cuando el negocio facture y tú hayas
   cobrado: se documenta así para que no pierda la deducción. `[VERIFICAR]` con contador cómo
   aplicarlo en tu caso.
4. **Corte mensual** al negocio: ventas, comisión, envíos, neto y referencia de la transferencia.
5. **Expediente por negocio**: RFC, constancia de situación fiscal, contrato aceptado.

### c) Régimen fiscal
- **Persona física con actividad empresarial / RESICO**: RESICO tiene tope de **$3.5 millones de
  ingresos anuales** y tasas bajas; si lo superas, sales del régimen. `[VERIFICAR]` si te conviene
  RESICO al inicio y cuándo dejaría de convenir.
- **Persona moral (S.A. de C.V. o S.A.S.)**: más obligaciones (contabilidad, asambleas), pero
  protege tu patrimonio si la plataforma crece y maneja dinero de terceros.
- **Decisión a tomar con el contador:** empezar como persona física y migrar, o nacer como
  persona moral. Si vas a mover dinero de terceros de forma significativa, la persona moral suele
  ser la respuesta.

### d) Retenciones de plataformas digitales
Existen regímenes de retención de ISR e IVA para operaciones a través de plataformas
tecnológicas; aplican según el tipo de operación y el régimen de cada parte. **`[VERIFICAR]`**
con contador antes de fijar precios finales.

## 4. El efectivo: el punto más delicado

| Riesgo | Mitigación |
|---|---|
| Depósitos en efectivo > $15,000/mes reportados al SAT | Depositar **diario**, con corte de caja y sin acumular |
| "¿De dónde salió este efectivo?" | Corte por repartidor, recibos foliados, conciliación diaria |
| Pagar al negocio en efectivo sin comprobante | Transferencia siempre que se pueda; si es efectivo, recibo firmado |
| Mezclar la caja con dinero personal | Caja separada, arqueo diario |

Con 10–20 entregas al mes el efectivo es pequeño; aun así, el hábito se establece desde el día
uno, no cuando ya hay problema.

## 5. Checklist antes de cobrar el primer peso

- [ ] RFC activo y régimen fiscal elegido con el contador.
- [ ] Cuenta bancaria exclusiva para la plataforma (no la personal).
- [ ] Contrato/tyc que digan claramente que **intermedias** y que el dinero del producto es del
      negocio.
- [ ] Forma de facturar definida: CFDI de comisión + CFDI de envío.
- [ ] Procedimiento de corte y liquidación por escrito (aunque sea de una página).
- [ ] Expediente de cada negocio (RFC + constancia).
- [ ] Opinión de cumplimiento y contraseña de la FIEL al día.
- [ ] Contador contratado **antes** de la primera venta (no después).

## 6. Preguntas para el contador (llevar esta lista)

1. ¿Empiezo como persona física (RESICO) o como persona moral? ¿En qué momento conviene migrar?
2. Si cobro el producto y lo liquido al negocio, ¿cómo se documenta para no pagar ISR sobre
   dinero ajeno? ¿Aplica la clave 31 "Intermediario pagos"?
3. ¿Debo retener ISR/IVA a los negocios? ¿Y a los repartidores?
4. ¿El envío se factura con IVA 16%?
5. ¿Qué hago con el efectivo de los clientes? ¿Límite diario de depósito?
6. ¿Cómo se factura la mensualidad del plan?
7. ¿Qué pasa si un mes supero los $3.5 millones en RESICO?
8. ¿Necesito contabilidad formal desde el día uno?

## 7. Fuentes

- Depósitos en efectivo y reporte al SAT (>$15,000/mes):
  https://www.mibolsillo.com/tips/depositos-en-efectivo-de-15-mil-ante-el-sat-que-reporta-el-banco-en-2026-20261027-0015.html
- Reglas del SAT sobre CFDI de comisionistas (RMF 2.7.1.3):
  https://dof.gob.mx/2025/SHCP/SHCP_281225_01.pdf
- Forma de pago "Intermediario pagos" (clave 31):
  https://idconline.mx/fiscal-contable/2025/06/30/cfdi-que-saber-si-usas-intermediarios-para-cobrar-o-pagar
- RESICO personas físicas 2026 (tope $3.5 M):
  https://fiskal.mx/guias/resico-tope-de-ingresos
- Plataformas de intermediación — disposiciones fiscales (SAT):
  http://omawww.sat.gob.mx/plataformastecnologicas/Paginas/PlataformasTecnologicas_Intermediacion/documentos/DisposicionesFiscales_intermediacion.pdf
- IVA 16% sobre comisión de plataforma:
  https://supply.getyourguide.support/hc/es-es/articles/14148532437661-IVA-para-proveedores-mexicanos

---

## 🗣️ Comentarios del dueño

> «¿qué pasa con el SAT si entra dinero a mi cuenta?» · «si vendo 3000 y gano 30, ¿pago sobre 30?»

## 🤖 Respuesta del agente (Hermes)

Aplicado: los $30 son tuyos y pagas sobre $30; los $2,970 son del negocio y hay que poder demostrarlo (§2 ter). Cuenta concentradora, corte, CFDI y el caso de negocios sin RFC (§2 quater).

## 📌 Pendientes para cerrar este documento

- [ ] Contador antes de la primera venta.
- [ ] Definir régimen (RESICO o persona moral).
