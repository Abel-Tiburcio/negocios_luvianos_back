# 98 — Control de cifras (qué número es real y cuál es supuesto)

**Por qué existe este documento:** en la conversación se propuso una escalera de precios
($300/$600/$1,200) y después otra ($100/$300/$700) porque la primera no cuadraba con el mercado
de Luvianos. Sin un registro, eso parece que "cambié los números por cambiar". Aquí está **cada
cifra, de dónde salió y si está validada**.

## Estados posibles

| Estado | Significa |
|---|---|
| **[SUPUESTO]** | Número de ejemplo, no medido. **No se puede usar para fijar precios finales** |
| **[CALCULADO]** | Derivado de otros números con una fórmula (se puede reproducir) |
| **[VERIFICADO]** | Confirmado en una fuente pública (se cita) |
| **[MEDIDO]** | Obtenido de la operación real (requiere entregas/ventas reales) |
| **[APROBADO]** | El dueño lo aprobó explícitamente |

## 1. Costos de operación

| Cifra | Valor | Estado | Fuente / cálculo | Dónde se usa |
|---|---|---|---|---|
| Gasolina | $25 / litro | [SUPUESTO] | Precio de la zona, hay que verificarlo en la bomba | doc 07, 08, 17 |
| Rendimiento moto | 35 km / litro | [SUPUESTO] | Hay que medirlo con la moto real | doc 08, 17 |
| Velocidad promedio | 35 km/h | [SUPUESTO] | Caminos rurales; medir con 20 entregas | doc 08 |
| Tiempo en puerta | 7 min | [SUPUESTO] | Medir en las primeras 20 entregas | doc 08 |
| Costo por entrega (solo gasolina) | $4.29 (3 km) a $21.43 (15 km) | [CALCULADO] | Fórmula con los 3 supuestos anteriores | doc 07, 08, 17 |
| Costo por entrega (con tu hora a $100) | $33 (3 km) a $118 (15 km) | [CALCULADO] | Incluye tiempo | doc 07, 08 |
| Hora del repartidor | $100 / hora | [SUPUESTO] | Es tu propia hora; ajústalo | doc 07, 17 |

## 2. Pasarela de pagos

| Cifra | Valor | Estado | Fuente |
|---|---|---|---|
| Comisión tarjeta | 3.6% + $4 por transacción | [SUPUESTO] | **Hay que cotizar la tabla vigente** del proveedor elegido (Mercado Pago / Conekta) |
| Equivalente sobre venta (ticket $160) | **6.1%** | [CALCULADO] | 3.6% + ($4 ÷ $160) | doc 07 §18 |
| Comisión mínima para empatar con tarjeta | 6.1% | [CALCULADO] | Igual al anterior | doc 07 §18 |

> **Hallazgo:** con comisiones de 4% o 2% y la plataforma absorbiendo la tarjeta, se **pierde
> dinero**. Por eso la decisión pendiente 44 (quién paga la pasarela). Este es el tipo de cosa que
> este documento existe para no volver a descubrir tarde.

## 3. Bot (LLM)

| Cifra | Valor | Estado | Fuente |
|---|---|---|---|
| Precio de entrada DeepSeek V4-Flash | $0.14 USD / millón (cache miss); $0.0028 (hit); $0.28 salida | [VERIFICADO] | deepseek.com/en/platform (29-11-2026) |
| Costo por mensaje (1,200 in / 150 out, 70% cache) | $0.0019 MXN | [CALCULADO] | Con tipo de cambio 19.63 |
| Costo por mensaje (4,000 in / 200 out) | $0.0067 MXN | [CALCULADO] | Igual |
| Costo por mensaje (20,000 in: catálogo entero) | $0.0458 MXN | [CALCULADO] | Igual; 24× más caro |
| 500 mensajes/mes (escenario medio) | $3.35 MXN | [CALCULADO] | Igual |
| Tipo de cambio USD/MXN | 19.6279 | [VERIFICADO] | exchangerate-api.com, 29-11-2026 |
| Tipo de cambio EUR/MXN | 21.475 | [VERIFICADO] | exchangerate-api.com, 29-11-2026 |

## 4. Infraestructura

| Cifra | Valor | Estado | Fuente |
|---|---|---|---|
| VPS OVH b3-8 (8 GB / 4 vCPU) | €37.54 ≈ **$806.17 MXN/mes** | [VERIFICADO] | Catálogo OVH (tabulado por el dueño) + EUR/MXN |
| VPS OVH b3-16 | €74.96 ≈ $1,609.77 MXN/mes | [VERIFICADO] | Igual |
| VPS OVH b3-32 | €149.85 ≈ $3,218.03 MXN/mes | [VERIFICADO] | Igual (descartado por sobredimensionado) |
| **VPS-1 2027** (2 vCPU / 4 GB) | €4.49 ≈ **$96.42** | [VERIFICADO] | Rango VPS OVH 2026/2027 |
| **VPS-2** (4 vCores, 8 GB, 75 GB NVMe) | **$8.50/mes ≈ $167–$183 MXN** | **[VERIFICADO]** dato del catálogo OVH que aportó el dueño (moneda a confirmar en el checkout) | Decisión 59 |
| **[DESCARTADO] VPS de $600** | — | ❌ era estimación mía sin fuente | Corregido por el dueño el 04-12-2026 |
| Dominio + correo | $150 / mes | [SUPUESTO] | Estimación |
| Correo transaccional | $100 / mes | [SUPUESTO] | Estimación |
| Respaldos externos | $100 / mes | [SUPUESTO] | Estimación |
| Memoria de un entorno de microservicios | ≈ 4,900 MB | [CALCULADO] | Suma de componentes (doc 27 §6) |
| Negocios que aguanta un VPS de 4 GB (monolito) | 50–100 | [SUPUESTO] | Estimación gruesa, no medición |

## 5. Precios y planes (historial)

### Versión 1 — primera propuesta (descartada)

| Plan | Mensualidad | Comisión |
|---|---|---|
| Gratis | $0 | 8% |
| Básico | $300 | 5% |
| Negocio | $600 | 3% |
| Pro | $1,200 | 0% |

**Por qué se descartó:** el umbral donde conviene subir era **$10,000 de ventas/mes**, imposible
para un comercio de Luvianos. Con ventas de $4,800, el plan Básico costaba **más** que el gratis
($540 vs $384).

### Versión 2 — escalera adaptada a Luvianos (**reemplazada** por la decisión 236; valen los planes de `docs/36` §4)

| Plan | Mensualidad | Comisión | Conviene desde |
|---|---|---|---|
| Gratis | $0 | 8% | — |
| **Básico** | **$100** | **4%** | **$2,500** |
| Negocio | $300 | 2% | $10,000 |
| Pro | $700 | 0% | $20,000 |

**Estado: [SUPUESTO] — propuesta no aprobada.** Falta tu aprobación (decisión 43).

### Límites por plan (propuesta)

| Plan | Productos | Stock total | Envíos incluidos | Bot | Visibilidad |
|---|---|---|---|---|---|
| Gratis | 10 | 10 | 5 (solo 1.er mes) | 10 msgs | No aparece arriba |
| Básico | 50 | 200 | 3 | 200 msgs | Boost bajo |
| Negocio | 200 | 1,000 | 6 | 500 msgs | Boost medio |
| Pro | Sin límite | Sin límite | 12 | 2,000 msgs | Boost alto |

**Estado: [SUPUESTO].** Estos límites los propuse yo; no los aprobaste.

## 6. Tarifas de envío (propuesta)

| Banda | Distancia de ida | Tarifa | Estado |
|---|---|---|---|
| A Cabecera | 0–3 km | $35 | [SUPUESTO] |
| B Cercana | 3–8 km | $45 + $4/km | [SUPUESTO] |
| C Media | 8–15 km | $60 + $5/km | [SUPUESTO] |
| D Lejana | 15–25 km | $80 + $6/km | [SUPUESTO] |
| Recargo fuera de horario | +50% (18:00–20:00) | — | [SUPUESTO] |
| Recargo por peso | $5/kg arriba de 5 kg | — | [SUPUESTO] |
| Flete auto | $120 + $9/km | — | [SUPUESTO] |
| Flete camioneta | $250 + $12/km | — | [SUPUESTO] |
| Flete camión 3.5 t | $600 + $16/km | — | [SUPUESTO] |

**Cómo se convierten en [MEDIDO]:** 20 entregas reales cronometradas + 1 cotización real de
pasarela + precio de gasolina del día. Hasta entonces, son números para conversar, no para
contratar.

## 7. Confianza y límites (propuesta)

| Cifra | Valor | Estado |
|---|---|---|
| Efectivo: monto acumulado para nivel Confiable | $1,500 | [SUPUESTO] |
| Efectivo: monto acumulado para nivel Frecuente | $5,000 | [SUPUESTO] |
| Efectivo: monto acumulado para nivel Preferente | $15,000 | [SUPUESTO] |
| Tope de efectivo por nivel | $300 / $500 / $800 | [SUPUESTO] |
| Cupo del bot para el cliente | 10 mensajes/día | [APROBADO] |
| Envíos de cortesía del plan gratis | 1 (primer mes) | [APROBADO] · decisión 237 (antes decía 5) |
| Peso máximo en moto | 10 kg | [APROBADO] |

## 8. Regla

Ninguna cifra marcada **[SUPUESTO]** puede aparecer en un contrato, en la app publicada o en una
promesa de venta. Antes hay que convertirla en [MEDIDO] o [APROBADO] y anotarlo aquí.


## 9. Cifras agregadas el 04-12-2026

| Cifra | Valor | Estado | Dónde |
|---|---|---|---|
| Envío base con datos incompletos | $50 | **[APROBADO]** | doc 17 §5 bis |
| Envío con datos completos | $35 | **[APROBADO]** | doc 17 §5 bis |
| Costo de los 5 envíos de cortesía (gasolina $20) | $100 | [CALCULADO] | doc 07 §11 |

| Concepto | Cifra | Estado | Nota |
|---|---|---|---|
| PC encendida 24/7 (60 W) | 43 kWh = $65–$173/mes | [SUPUESTO] tarifa $1.5–$4.0/kWh | doc 35 §3 |
| PC encendida 24/7 (100 W) | 72 kWh = $108–$288/mes | [SUPUESTO] | doc 35 §3 |
| PC encendida 24/7 (150 W) | 108 kWh = $162–$432/mes | [SUPUESTO] | doc 35 §3 |
| UPS para PC y módem | $1,200–$2,500 (una vez) | [COTIZAR] | doc 35 §4 |
| Respaldo en la nube (B2/S3) | $50–$100/mes | [COTIZAR] | doc 35 §4 |

| Concepto | Cifra | Estado | Nota |
|---|---|---|---|
| ~~Escalera de planes B~~ | ~~Gratis $0/8% · Básico $100+4% · Negocio $300+2% · Pro $700+0%~~ | **[REEMPLAZADA]** | Valen los de `docs/36` §4: $0 · $170 · $320 · $520 · $900 (decisión 236) |
| ~~Lista con prepago (+25%)~~ | ~~$125 · $375 · $875~~ | **[REEMPLAZADA]** | El +25 % quedó sin efecto (`docs/36` §4); el prepago es −10 % a 6 meses y −20 % a 12 (decisión 236) |
| ~~Prepago 12 meses~~ | ~~$100 · $300 · $700 por mes~~ | **[REEMPLAZADA]** | $136 · $256 · $416 · $720 por mes (`docs/36` §4) |
| Fijos de arranque | **$433/mes** (VPS $180 + dominio $150 + correo $100) | [VERIFICADO salvo dominio/correo] | doc 07 §24 |
| Fijos completos | **$3,083/mes** | [SUPUESTO] | doc 07 §24 |
| Punto de equilibrio | **4 negocios** (infra) · **15** mezcla (todo) · **25** si todos son chicos | calculado | doc 07 §24 |
| Margen por negocio Básico | $121 (vende $2,500) a $210 (vende $4,800) | calculado | doc 07 §24 |
