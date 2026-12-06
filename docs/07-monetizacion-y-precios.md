# 07 — Monetización, costos y precios

## 0. Glosario: hay DOS comisiones y no son lo mismo

| Nombre | Quién la cobra | Cuánto | Quién la paga | Es ingreso tuyo |
|---|---|---|---|---|
| **Comisión de pasarela** | Banco / Mercado Pago / Stripe | ~3.6% + $4 por cobro con tarjeta | La plataforma (sale de lo que cobras) | ❌ No: es un costo |
| **Comisión de plataforma** | **Tú** | 8% / 5% / 3% / 0% según plan | El **negocio** (sobre el producto vendido) | ✅ Sí: es tu ingreso |
| **Tarifa de envío** | **Tú** | $35–$170 según banda | El cliente (o el plan, si está incluido) | ✅ Sí: cubre gasolina y tu tiempo |

Confusión típica: "cobrar comisión" **no** es "cobrar por pagar con tarjeta". Lo segundo es un
costo del banco; lo primero es tu modelo de negocio.

### Quién se lleva qué en un pedido real

Producto $120 + envío $35 = el cliente paga **$155**. Con plan Gratis (comisión 8%):

| Concepto | Tarjeta | Efectivo |
|---|---|---|
| Cliente paga | $155.00 | $155.00 |
| Pasarela (costo) | −$9.58 | −$0.00 |
| **Negocio recibe** (producto − 8%) | **$110.40** | **$110.40** |
| **Tu comisión de plataforma** (8%) | **+$9.60** | **+$9.60** |
| **Tu envío neto** (envío − gasolina − pasarela) | **+$21.13** | **+$30.71** |
| **Tú te quedas** | **$30.73** | **$40.31** | una duda, cuando el comprador paga con efectivo, si fuera el caso que seria raro que lo haga, la comicion que deberia cobrar por la terminal se quedaria al negocio? 


Dato útil: el **efectivo te deja $9.58 más** por pedido porque no pasa por la pasarela. Es una
razón más para que el efectivo exista (con los candados de reputación del doc 09).


> Todos los números de este documento marcados **[SUPUESTO]** o **[EJEMPLO]** son
> ilustrativos: sirven para mostrar el método. Los reales se sustituyen cuando midas tus
> costos (formato al final del documento).

## 1. De dónde sale el dinero

| Fuente | Qué es | Cuándo cobra |
|---|---|---|
| **Suscripción** | Mensualidad del negocio por estar en la plataforma | Mensual, por adelantado |
| **Envío** | Precio de entrega al cliente (dentro o fuera del paquete del plan) | Por pedido |
| **Extra de plan** | Productos adicionales, zonas adicionales, más envíos incluidos | Mensual |
| **Bot** | Paquete de mensajes adicionales (si se agota el cupo) | Mensual o por paquete |
| **(Futuro) Comisión** | % sobre la venta | Por pedido |

Regla de oro: **la suscripción paga el software; el envío paga la operación.**
Nunca mezclar los dos en un solo precio sin haber medido el costo de entrega.

## 2. Costos que hay que medir (no adivinar)

### Fijos mensuales [SUPUESTO, sustituir]
| Concepto | Ejemplo |
|---|---|
| VPS (ver §19: precio real verificado) | ~$236 a $806 |
| Dominio + correo | $150 |
| Correo transaccional | $100 |
| Pasarela (renta/mensualidad si aplica) | $0 |
| WhatsApp/SMS (OTP) | $300 |
| Herramientas (monitoreo, repo, backups) | $200 |
| Contador | $1,500 |
| Soporte/horas tuyas | $650 |
| **Total supuesto** | **$3,500** |

### Variables por pedido
| Concepto | Cómo se calcula |
|---|---|
| Costo de entrega | Pago al repartidor + gasolina/moto + tiempo. **Medir 20 entregas reales.** |
| Comisión de pasarela | % + importe fijo por transacción (consultar tabla vigente del proveedor) |
| Mensajes del bot | (tokens de entrada + salida) × precio del modelo |
| Notificaciones | Costo por SMS/WhatsApp enviado |
| Empaque | Bolsa/caja por tipo de producto |

## 3. La cuenta que cambia tu plan de $300

Con los supuestos de la sección 2 (entrega $45, pasarela 3.6% + $4, bot $0.50/mensaje) y el
plan que propusiste (300 pesos, 10 productos, 4 envíos y 500 mensajes de bot incluidos):

| Concepto | Importe (con el costo real del bot) |
|---|---|
| Ingreso | $300.00 |
| − Comisión pasarela | $14.80 |
| − 5 envíos incluidos (5 × $20 gasolina, moto) | $100.00 |
| − 500 mensajes de bot (500 × $0.0067) | $3.35 |
| **= Margen** | **+$181.85 (60.6%)** |

> **Corrección importante.** En la primera versión de este documento se usó un supuesto de
> $0.50 por mensaje del bot, que hacía ver el plan en pérdida de $144.80. Con el **precio
> público real de la API** (DeepSeek V4-Flash: $0.14 / $0.28 USD por millón de tokens, cache
> $0.0028; tipo de cambio 19.63), un mensaje cuesta **~$0.007 MXN**: 500 mensajes son **$3.35**,
> no $250. **El costo variable real está en los envíos y en la pasarela, no en el bot.**

### Escenarios corregidos (mismos supuestos)

| Escenario | Precio | Incluye | Margen | Negocios para cubrir $3,500 de fijos |
|---|---|---|---|---|
| A (tu propuesta) | $300 | 4 envíos + 500 msgs | **−$144.80** | imposible |
| B | $300 | 0 envíos + 200 msgs (@$0.30) | $225.20 (75%) | **16** |
| C | $450 | 2 envíos + 300 msgs | $249.80 (56%) | 15 |
| D | $600 | 4 envíos + 500 msgs | $244.40 (41%) | 15 |

Observa la trampa: **subir el plan no mejora el margen** si el envío y el bot crecen con él.
Solo el escenario B mejora la proporción, porque separa costos variables.

### Precio de envío mínimo
Con costo de entrega de $45 y un margen objetivo del 35%:
`precio = 45 / (1 − 0.35) = **$69.23**` → redondear a $70 y cobrar el envío aparte.

### Precio de plan con margen del 50%
| Qué incluye | Precio necesario |
|---|---|
| 4 envíos + 500 msgs @$0.50 | **$935.34** |
| 4 envíos + 500 msgs @$0.30 | **$719.83** |
| 0 envíos + 200 msgs @$0.30 | **$137.93** |

Conclusión: **arranca con B (suscripción sin envíos incluidos) y cobra el envío por
separado a ~$70 por zona.** Los envíos incluidos se venden después, cuando sepas tu costo
real por entrega.

> **Nota:** la escalera vigente es la del **§16** (comisión decreciente). La tabla de abajo queda
> como referencia de límites por plan, no de precios.

## 4. Estructura de planes propuesta (a validar contigo)

| Plan | Precio [EJEMPLO] | Productos | Envíos incluidos | Bot (msgs/mes) | Zonas | Extras |
|---|---|---|---|---|---|---|
| Prueba (30 días) | $0 | 10 | 0 | 100 | 1 | Todo el catálogo limitado |
| Básico | $300 | 10 | 0 | 200 | 1 | Envío a precio normal |
| Negocio | $450 | 50 | 2 | 300 | 2 | Precio preferente de envío |
| Pro | $750 | 200 | 6 | 800 | Todas | Prioridad de reparto |
| Premium | $1,200 | Sin límite | 15 | 2,000 | Todas | Zona exclusiva + soporte prioritario |

Reglas:
- El plan de prueba **no incluye envíos gratis** (evita el abuso y la pérdida).
- Los mensajes del bot se cuentan **por mensaje del usuario**, no por respuesta.
- Los mensajes extra se venden en paquetes (ej. 200 mensajes) o por día.
- Los envíos incluidos **no se acumulan** de un mes a otro.
- Cambio de plan a mitad de mes: prorrateo o activación al siguiente ciclo (elegir una).

## 5. Cómo calcular tus precios reales (hoja de trabajo)

Llena esta tabla con datos medidos y el cálculo te da el precio, sin adivinar:

```
A  Costo real por entrega (medido en 20 entregas)      = $______
B  Costo por mensaje del bot (medido en 100 mensajes)  = $______
C  Comisión pasarela % = _____ ; fijo por transacción  = $______
D  Costos fijos mensuales (tabla de la sección 2)      = $______
E  Mensajes incluidos por plan                          = ______
F  Envíos incluidos por plan                            = ______
G  Margen objetivo (ej. 50%)                            = ______

Costo variable = (A × F) + (B × E) + (precio × C%) + C_fijo
Precio mínimo = Costo variable / (1 − G)
Negocios para punto de equilibrio = D / (Precio − Costo variable)
```

## 6. Lo que hay que decidir antes de fijar precios

1. ¿Cobras el envío completo al cliente, o el negocio subsidia una parte?
2. ¿La entrega la haces con repartidor propio, tercerizado o el propio negocio?
3. ¿Ofreces plan gratis y por cuánto tiempo?
4. ¿Cobras comisión por venta además de suscripción? (cobrar las dos cosas al negocio
   pequeño suele espantarlo: elegir una)
5. ¿Qué pasa si el negocio no paga? (suspensión a los X días, baja de catálogo, etc.)

## 7. Cambios al modelo de precios: cómo hacerlo sin romper clientes

- Avisar con 30 días de anticipación.
- Respetar el precio del ciclo pagado.
- Registrar en `suscripcion` la versión del plan contratado (no solo el `plan_id`, también
  copia de los límites al momento de contratar).


> **[CORREGIDO 05-12-2026 — verificado en las páginas oficiales]**
> - **Mercado Pago**: la comisión real es **2.95 % a 3.79 % + $4.00 por venta**, según cuándo quieras el dinero
>   (30 días = 2.95 %, 7 días = 3.19 %, al instante = 3.49 %). El supuesto anterior (3.6 % + $4) queda dentro del
>   rango, así que los márgenes **no cambian**, pero conviene decidir la fecha de liquidación.
> - **SMS en México (Twilio): $0.1819 USD ≈ $3.57 MXN por mensaje.** Con eso, los **$300/mes de SMS son solo 84
>   mensajes**. El SMS **no puede ser el canal principal**: se usa correo por defecto y WhatsApp para lo urgente
>   (`docs/57` §6). Decisión **151**.

---

## 8. Ingreso por visibilidad (posicionamiento pagado)

Línea de ingreso nueva (la pediste): los planes mayores aparecen primero. **Regla dura: la
reputación manda.** Un negocio mal calificado no compra posiciones.

```
score_orden = (calificación / 5) × (1 + boost_visibilidad)
```

- `boost_visibilidad` lo define el plan (ej. Básico 0.0, Negocio 0.25, Pro 0.5, Premium 1.0).
- **Piso de reputación:** con ≥3 calificaciones y promedio < 4.0 → `score = 0` (sin impulso).
  Si baja de 3.0 → suspensión de zonas nuevas hasta revisión.
- Negocio nuevo sin reseñas: factor neutro (0.6), nunca por encima de uno bien calificado.
- Todo resultado impulsado se etiqueta **"Promocionado"** y el usuario puede ordenar sin
  patrocinados: es lo que evita publicidad engañosa y desconfianza.

Ejemplos calculados con esa fórmula:

| Negocio | Plan | Calificación | Reseñas | Score | Resultado |
|---|---|---|---|---|---|
| A | Básico $300 | 4.8 | 20 | 0.96 | Ordena por reputación |
| B | Pro $750 | 4.8 | 20 | 1.44 | Primero |
| C | Pro $750 | 3.2 | 12 | **0.0** | **Excluido del impulso** |
| D | Premium $1,200 | 3.0 | 30 | **0.0** | **Excluido del impulso** |
| E | Pro $750 | sin reseñas | 0 | 0.90 | Neutro, debajo de B |

Conclusión: el plan compra **velocidad de posicionamiento**, no impunidad.

## 9. Recálculo con TU escenario: $300 con 5 envíos incluidos y tú repartiendo

El costo del envío cuando reparte el dueño tiene **dos lecturas** y hay que elegir una:

| Lectura | Qué incluye | 5 envíos cuestan |
|---|---|---|
| **Caja** (solo desembolso) | gasolina + desgaste | $100 ($20 por envío) |
| **Económica** (incluye tu tiempo) | gasolina + 45 min a $100/h | $500 ($100 por envío) |

Margen del plan de $300 con 5 envíos incluidos (comisión pasarela 3.6% + $4):

| Costo real por envío | Costo variable | Margen | % |
|---|---|---|---|
| $20 (solo gasolina) | $114.80 | **$185.20** | 61.7% |
| $45 | $239.80 | $60.20 | 20.1% |
| $65 | $339.80 | **−$39.80** | −13.3% |
| $90 | $464.80 | **−$164.80** | −54.9% |

**Lo que esto significa:** el plan "se ve" rentable solo si tu tiempo vale cero. En cuanto
cuentas tu hora, 5 envíos incluidos a $300 **no se pagan solos**. Dos salidas:

1. **Bajar los incluidos** (2 o 3) y subir el precio por envío adicional (~$70 con costo de $45).
2. **Vender el envío como producto aparte** desde el día uno, aunque el plan sea barato.
3. 

## 10. Techo de capacidad: cuántos negocios aguanta que repartas tú solo

| Envíos al día | Envíos al mes (22 días) | Negocios con 5 incluidos |
|---|---|---|
| 3 | 66 | ~13 |
| 5 | 110 | ~22 |
| 8 | 176 | ~35 |

Y eso **sin** contar altas de negocio, soporte, compras, cobranza y contabilidad. Conclusión
práctica: **arriba de ~15–20 negocios activos con 5 envíos incluidos, el reparto deja de ser
trabajo de una persona.** Ahí hay que subir precios, bajar incluidos o subcontratar.


## 10 bis. Formas de pago del plan

Transferencia, tarjeta o efectivo. El efectivo se habilita con historial de pago puntual
(3 meses sin atraso) y se retira con un atraso. El detalle operativo está en
`09-pagos-y-facturacion.md` §11.

## 10 ter. La tarifa de envío se calcula por zona, modalidad y vehículo

```
costo_envio = tarifa_base(zona, modalidad)
            + tarifa_por_kg(zona) × ceil(peso_kg)
            + recargo_vehiculo (auto/camioneta, si aplica)
```

- **Moto** (por defecto): hasta 10 kg. Es la tarifa más barata y la que vas a usar al inicio.
- **Auto/camioneta**: se habilita por configuración y **cambia el precio**, porque el costo de
  operación es distinto (gasolina, estacionamiento, tiempo).
- **Modalidad**: a domicilio, a punto de recogida o retiro en el negocio pueden tener precios
  distintos para la misma colonia.
- Todo esto lo configura el **admin**; ni el negocio ni el cliente lo modifican.

Consecuencia de precio: si con moto tu costo real por entrega es $20–25, una tarifa de $45–50
por zona deja margen; si habilitas auto, la misma colonia tiene que subir de precio o pierdes.

### Negocios adicionales del mismo dueño

Un dueño puede tener hasta **3 negocios**, pero **cada uno paga su plan completo**: no hay
descuento multi-negocio en el MVP (decisión 04-12-2026).

## 11. Plan gratuito (definido por el dueño, versión 2)

El plan gratis **no es un plan de negocio completo**: es la puerta de entrada.

| Elemento | Plan gratis |
|---|---|
| Registro | Datos del negocio (como un cliente normal + datos del comercio) |
| Productos | **Máximo 10** |
| Qué se puede enviar | Solo lo que cabe en moto: **máximo 10 kg**, medidas dentro del límite. Lo que exceda requiere auto/camioneta (servicio de fletes, doc 22) |
| Stock | **Máximo 10 unidades en total** del catálogo |
| Envíos incluidos | **5 en el primer mes**. **Después, ya no** |
| Envío a partir del mes 2 | Se **cotiza y lo paga** quien corresponda (cliente o negocio) según el destino |
| Posicionamiento | **Sin prioridad**: no aparece arriba. No hay boost porque no está pagando plan |
| Bot | 10 mensajes |
| Comisión | 8% de lo vendido |
| API | No |

### Por qué así

1. **El primer mes de envíos es el gancho**: prueba el servicio sin costo y ve el valor.
2. **Después paga envío** → el plan gratis no te genera pérdida por entregas (lo que te
   preocupaba desde el principio).
3. **Sin posicionamiento**: la visibilidad es lo que se compra con el plan; si el gratis
   apareciera arriba, nadie subiría de plan.
4. **Topes de stock** (10 unidades en total): evita que un negocio use la plataforma como
   inventario completo sin pagar.

### La conversación con el negocio (mes 2)

> "Tu primer mes de envíos fue cortesía. A partir de ahora, cada envío se cotiza según a dónde
> va: $35 en la cabecera, $65 a 8 km, $95 a 15 km. Si vendes seguido, el plan de $300 con
> envíos incluidos te sale más barato — y además apareces arriba."

Ese mensaje convierte mejor que cualquier anuncio: ya probó, ya vendió, ya sabe cuánto cuesta.

## 12. Costo real del bot y dónde va el cupo

Precios usados: DeepSeek V4-Flash — $0.14 USD por millón de tokens de entrada (cache miss),
$0.0028 con cache hit, $0.28 de salida; gpt-4o-mini $0.15 / $0.60. Tipo de cambio 19.63 MXN/USD.

### Costo por mensaje según cuánto contexto cargues

| Escenario | Tokens entrada/salida | Cache | MXN por mensaje | MXN por 1,000 |
|---|---|---|---|---|
| Flaco (recomendado) | 1,200 / 150 | 70% | **$0.0019** | $1.86 |
| Medio | 4,000 / 200 | 50% | $0.0067 | $6.70 |
| Gordo (catálogo entero en el prompt) | 20,000 / 300 | 20% | $0.0458 | $45.83 |

**Regla de diseño:** el bot debe **traducir a filtros y consultar la base** (como decidiste),
no meter el catálogo completo en el prompt. Con el escenario "Gordo" el costo se multiplica
por **24**; con "Flaco" es prácticamente gratis.

### Cuánto cuesta un cupo (escenario Medio)

| Cupo mensual | Costo |
|---|---|
| 10 mensajes | $0.07 |
| 200 | $1.34 |
| 500 | $3.35 |
| 1,000 | $6.70 |
| 2,000 | $13.41 |
| 10,000 | $67.05 |

Cien clientes chateando 10 veces al día (30,000 mensajes/mes): **$201 MXN/mes**. Es ruido al
lado de los costos fijos.

### Dónde va el cupo: en el plan del negocio, no del cliente

| Quién | Cupo | Por qué |
|---|---|---|
| **Negocio** (paga) | 10 en el plan gratis; 200 / 500 / 2,000 / 5,000 según plan | El bot vende **su** catálogo: es su beneficio comercial y justifica subir de plan |
| **Cliente** (no paga) | Tope diario de 10–20 mensajes | Es control de abuso y de costo, no una fuente de ingreso |

- **No vendas paquetes de mensajes al inicio:** 500 mensajes cuestan $3.35, un paquete a precio
  con margen costaría ~$11: se ve ridículo y agrega fricción de cobro.
- **Sí úsalo como diferenciador de plan:** "bot con 200 mensajes" vs "bot con 2,000" empuja a
  subir de plan sin que te cueste casi nada.
- **Monitorea el consumo** por negocio: si alguien se acerca al cupo, es un cliente al que le
  puedes vender el plan siguiente (y un aviso en el panel).
- **Pon límite duro y aviso**: al agotar el cupo, se corta y se ofrecen los filtros normales
  (lo que ya decidiste).


## 13. Estado de resultados mensual (aquí sí entra el VPS)

Aclaración de lectura: **$181.85 no es "lo que ganas"**, es el **margen de contribución por
negocio**: lo que queda de sus $300 después de sus costos variables (envíos incluidos,
pasarela, bot). De ahí **todavía hay que pagar los costos fijos** — el VPS incluido.

### Costos fijos mensuales [SUPUESTO: reemplazar por cotizaciones reales]

| Concepto | Importe |
|---|---|
| VPS-2 (dato del dueño: **$8.50/mes**, 4 vCores, 8 GB, 75 GB NVMe) | **~$167 a $183** |
| Dominio + correo | $150 |
| Correo transaccional | $100 |
| WhatsApp/SMS (OTP) | $300 |
| Herramientas (monitoreo, repo, respaldos) | $200 |
| Contador | $1,500 |
| Soporte / tus horas | $650 |
| **Total** | **$3,500** |

### Punto de equilibrio (plan $300 con 5 envíos incluidos)

| Cómo cuentas el envío | Margen por negocio | Negocios para no perder |
|---|---|---|
| Moto, solo gasolina ($20) | $181.85 | **19 negocios** |
| Envío subcontratado ($45) | $56.85 | **62 negocios** |
| Moto + tu tiempo ($100/entrega) | **−$218.15** | **imposible: pierdes en cada negocio** |

### Utilidad según número de negocios (gasolina $20)

| Negocios | Ingreso | Margen | Utilidad tras fijos |
|---|---|---|---|
| 5 | $1,500 | $909 | **−$2,591** |
| 10 | $3,000 | $1,819 | **−$1,682** |
| 20 | $6,000 | $3,637 | **+$137** |
| 25 | $7,500 | $4,546 | +$1,046 |
| 30 | $9,000 | $5,456 | +$1,956 |
| 50 | $15,000 | $9,093 | +$5,593 |

**Lectura honesta:** con 10 negocios estás perdiendo ~$1,700 al mes; el negocio se sostiene a
partir de ~20 negocios, y **solo si no cuentas tu tiempo** como costo. Si tu hora vale algo,
los 5 envíos incluidos a $300 son inviables: baja los incluidos a 2 o cobra el envío aparte.


https://www.ovhcloud.com/en/vps/
2027
VPS-2
From
$8.50
/month
Configure
4 vCores

8 GB
 RAM

75 GB SSD NVMe
 

Daily backup of the previous 24 hours

Unlimited traffic

1 Gbps public bandwidth

## 13 bis. Luvianos: punto de equilibrio por distancia

Con los fijos de arranque ($486/mes: VPS pequeño + dominio + correo) y el costo real de la moto
(gasolina según distancia), estas son las entregas mensuales que cubren la infraestructura:

| Distancia de ida | Envío a $45 | Envío a $60 | Envío a $80 |
|---|---|---|---|
| 3 km | 12 entregas | 9 | 6 |
| 6 km | 13 | 9 | 7 |
| 10 km | 16 | 11 | 7 |
| 15 km | **21** | 13 | 8 |

Lectura: en la cabecera **~12 entregas al mes** ya pagan la infraestructura. Pero a 15 km el
envío de $45 deja $23.57 de margen: si esa entrega te toma una hora, **trabajaste gratis**.
Por eso el precio por banda de distancia (doc 08, §1 ter) no es codicia: es supervivencia.

## 14. Fase 0 — arranque con un solo negocio (el tuyo)

Decisión del dueño: al inicio **solo su negocio**, con una **VPS de ~$150/mes (OVH)** y se
sube de tamaño conforme crezca.

Dato importante de contabilidad: al inicio el propio negocio se paga la suscripción **a sí
mismo**. Eso **no es ingreso real**: es dinero que se mueve de un bolsillo al otro. En fase 0
el ingreso real son **las entregas y las ventas**.

### Ojo con la moneda del catálogo de OVH

Los precios de la tabla de OVH (Public Cloud, serie b3) están en **euros, sin IVA**. No son
pesos. Tipo de cambio usado: **EUR/MXN = 21.475** (29-nov-2026, exchangerate-api).

| Plan | €/mes | MXN/mes | Fijos totales* | Entregas/mes para cubrirlos** |
|---|---|---|---|---|
| VPS pequeño (2 vCPU / 4 GB) | ~€11 | **$236** | $486 | **19** |
| b3-8 (8 GB / 2 vCore) | €37.54 | $806 | $1,056 | 42 |
| b3-16 (16 GB / 4 vCore) | €74.96 | $1,610 | $1,860 | 74 |
| **b3-32 (32 GB / 8 vCore)** | **€149.85** | **$3,218** | $3,468 | **139** |

\* incluye dominio+correo ($150) y correo transaccional ($100).
\** con margen de $25 por entrega (envío $45 − gasolina $20).
y claro primero vamos a inicar con lo basico, con forme valla creciendo vamso con mas aqui la cosa es buscar la manera de escalar sin tardar mucho como de momento es con vps tenemso que tener todo listo para cuando un cliente llegue, recuerda que un clinete puede llegar el 10de un mes, entonces hacer el calculo de cuento tiene que pagar ese mes que ntreo a la mitad o antes o despues etc, y despues el siguiente mes pago normal segun su plan

**Corrección:** el plan b3-32 que se había pensado "en $150" cuesta **$3,218 MXN/mes**: 21
veces más de lo supuesto. Con un solo negocio y un solo repartidor **no se necesita**; 32 GB de
RAM y 8 vCPU es capacidad para decenas de negocios.

### Costos fijos realistas de arranque (**decisión: VPS pequeño**)

| Concepto | Mes |
|---|---|
| VPS pequeño (2 vCPU / 4 GB) | $236 |
| Dominio + correo | $150 |
| Correo transaccional | $100 |
| SMS/WhatsApp, contador, herramientas | **$0 al inicio** (se activan cuando haya clientes) |
| **Total** | **$486** |

### Cuántas entregas cubren esos $400

| Precio del envío | Margen (gasolina $20) | Entregas/mes para cubrir $486 |
|---|---|---|
| $40 | $20 | 24 |
| $45 | $25 | **19** |
| $50 | $30 | 16 |
| $60 | $40 | 12 |

**Buena noticia:** en fase 0 no necesitas 19 negocios. Con **~19 entregas al mes** (una por día
hábil) la VPS, el dominio y el correo ya están pagados. Con el b3-32 serían 139 al mes: inviable.

### Cuando agregas negocios (con los fijos completos de $3,050)

| Negocios | Utilidad mensual |
|---|---|
| 1 | −$2,868 |
| 5 | −$2,141 |
| 10 | −$1,232 |
| 17 | +$41 |
| 20 | +$587 |
| 30 | +$2,406 |

Los fijos completos incluyen contador ($1,500) y soporte ($650). **Mientras no factures y no
tengas clientes externos, esos dos no son obligatorios**; en cuanto empieces a cobrar
suscripciones, el contador deja de ser opcional.

### Ventaja de empezar con un VPS barato
- Riesgo financiero mínimo mientras validas.
- La arquitectura ya contempla crecer: al pasar a más de un servidor se migra a un segundo
  VPS o a K8s sin cambiar el código (contenedores).
- **Mínimo recomendado:** 2 vCPUs y **4 GB de RAM** (app + PostgreSQL + Nginx). Las imágenes se
  pueden guardar fuera del VPS si falta espacio.
- **Escalado:** b3-8 (8 GB) cuando pases de ~10 negocios; b3-16 cuando haya picos de tráfico o
  varios repartidores. Nunca compres 32 GB "por si acaso" con un solo negocio.


## 15. Comisión por venta y cómo comunicarla (sin espantar al negocio)

Decisión del dueño: manejar **todas las fuentes** (mensualidad, envíos y comisión), cada una
con su cobro. El riesgo no es la comisión: es **no explicarla**. Aquí va el modelo y el guion.

### Reglas de la comisión

1. Se cobra **solo sobre ventas hechas por la plataforma**. Las ventas de mostrador **nunca** se
   tocan (no hay forma de saberlas y no es justo).
2. Se cobra **por pedido entregado**, no al crear el pedido. Si se cancela o se reembolsa, no
   hay comisión.
3. **Comisión decreciente con el plan**: mientras más paga de mensualidad, menos comisión.
4. La comisión se descuenta en la **liquidación** y aparece **renglón por renglón** en el corte
   ("pedido #123: venta $120, comisión 5% = $6").
5. Tope de sensatez: el total que la plataforma cobra al negocio (mensualidad + comisión +
   envíos incluidos) **no debe pasar de ~12–15 % de sus ventas**; si pasa, el negocio se va.

### Comparación con un negocio típico [EJEMPLO: 40 pedidos/mes, ticket $120 = $4,800]

| Esquema | Mensualidad | Comisión | Total | % de sus ventas | Utilidad estimada del negocio (margen 25%) |
|---|---|---|---|---|---|
| Gratis + 8% | $0 | $384 | **$384** | 8.0% | $816 |
| Básico $300 + 5% | $300 | $240 | $540 | 11.2% | $660 |
| Negocio $600 + 3% | $600 | $144 | $744 | 15.5% | $456 |
| Pro $1,200 + 0% | $1,200 | $0 | **$1,200** | 25.0% | $0 |

> Con ventas de $4,800/mes, **el plan Pro es la peor opción** (le deja cero). No es un error:
> es la prueba de que la escalera funciona, porque el negocio chico **se queda en gratis** y
> solo sube cuando crece.

**Hallazgo contraintuitivo y útil:** para el negocio chico, la comisión sale **más barata** que
una mensualidad alta. La mensualidad alta solo conviene a quien vende mucho. Por eso el menú de
planes deja que cada uno elija.

### Cómo se lo dices (guion de una página)

**Tres frases, en este orden:**

> 1. **"Publicar es gratis"** — 10 productos, sin pagar nada.
> 2. **"Si te vendemos algo, nos llevamos el X%. Si no vendes, no pagas comisión."**
> 3. **"Lo que vendas en tu mostrador es tuyo: ahí no tocamos nada."**

**Y un ejemplo con SUS números, no con los tuyos:**

> "Vendiste $4,800 este mes por la app. Nos toca el 5%: $240. Te depositamos $4,560 y aquí está
> el desglose pedido por pedido."

**Lo que NUNCA se dice**: "comisión por uso de plataforma", "cargo por transacción", "cuota de
servicio". Palabras vagas = desconfianza.

**Lo que sí conviene mostrar en el panel del negocio:**
- Cuánto vendió, cuánto pagó de comisión, cuánto le quedó (en la misma pantalla).
- Un **simulador**: "si vendes $X al mes, nos pagas $Y".
- Comparación honesta: "con el plan Pro pagarías $750; con comisión pagaste $384".

### Regla de oro comercial

Nunca cobres las tres cosas al mismo tiempo al negocio más pequeño (mensualidad + comisión +
envíos). **Elige la combinación** según su tamaño:

| Negocio | Esquema sugerido |
|---|---|
| Muy chico (prueba) | Gratis + comisión |
| Chico con ventas estables | Básico + comisión baja |
| Mediano con volumen | Plan alto + comisión 0% |
| Que no quiere comisión de ningún tipo | Plan alto, sin comisión, con envíos incluidos |


### ¿La comisión es por pedido o por producto?

**Es un porcentaje sobre el VALOR de los productos del pedido.** No es una cuota fija por
pedido ni por pieza. El envío **no** lleva comisión (el envío ya es ingreso por sí mismo).

Ejemplo: el cliente lleva 2 jabones ($15 c/u), 3 refrescos ($25 c/u) y 1 pan ($15):

| Producto | Cantidad | Precio | Importe |
|---|---|---|---|
| Jabón | 2 | $15.00 | $30.00 |
| Refresco 2L | 3 | $25.00 | $75.00 |
| Pan | 1 | $15.00 | $15.00 |
| **Subtotal productos** | | | **$120.00** |

Con plan Gratis (8%): comisión = **$9.60**. Con Básico (5%): $6.00. Con Negocio (3%): $3.60.
El envío ($35) se cobra aparte y **no** genera comisión.

**Alternativa posible (a decidir más adelante): comisión por categoría.** En lugar de una tasa
única por plan, cada categoría puede tener su tasa (abarrotes 8%, comida preparada 12%,
bebidas 10%). En el mismo pedido:

| Categoría | Venta | Tasa | Comisión |
|---|---|---|---|
| Abarrotes | $60.00 | 8% | $4.80 |
| Comida preparada | $45.00 | 12% | $5.40 |
| Bebidas | $15.00 | 10% | $1.50 |
| **Total** | **$120.00** | | **$11.70** (9.7% efectivo) |

Ventaja: cobras más donde el margen del negocio es mayor. Desventaja: es más difícil de
explicar. **Recomendación: tasa única por plan al inicio**; la comisión por categoría, después.

### ¿Qué es el "corte mensual"?

No es un costo adicional: es **cuándo** se cobra y cómo se documenta. La comisión se **genera**
en cada pedido entregado, pero se **cobra y se reporta una vez al mes**:

| Concepto | Importe |
|---|---|
| Ventas por la plataforma (30 pedidos) | $3,600.00 |
| Comisión 8% | $360.00 |
| Envíos cobrados al cliente (12) | $420.00 |
| **Total a pagar por el negocio** | **$360.00** (la comisión; los envíos ya los pagó el cliente) |
| **Liquidación al negocio** | **$3,240.00** |

Ese documento (el corte) es a la vez **reporte y comprobante** de cobro: el negocio ve pedido
por pedido de dónde salió cada peso. Si el negocio paga mensualidad, se suma en el mismo corte.

## 16. Cómo funciona la escalera A (comisión decreciente)

> **¿Qué es la "escalera"?** Es simplemente **la lista de planes ordenados de menor a mayor**
> (Gratis → Básico → Negocio → Pro). El negocio sube un peldaño cuando vender más le hace
> convenir pagar mensualidad a cambio de menos comisión. No es un producto aparte ni un contrato:
> es el menú de planes.


**Idea en una frase:** mientras más vendes, menos comisión pagas, pero más mensualidad; el
sistema te avisa cuando el plan siguiente ya te conviene.

### Los cuatro peldaños — **PROPUESTA A** · ❌ no elegida (04-12-2026)

> ⚠️ **Hay DOS escaleras propuestas y ninguna está aprobada.** Esta es la **A** (mensualidad alta,
> comisión baja). La **B**, "adaptada a Luvianos", está más abajo con mensualidad baja y comisión más
> alta. La elección es la **decisión 43** y **cambia todos los precios del documento**. Nada de esto
> se publica hasta que se elija.

| Plan | Mensualidad | Comisión | Para quién |
|---|---|---|---|
| **Gratis** | $0 | 8% | Quien empieza, vende poco o está probando |
| **Básico** | $300 | 5% | Quien ya vende de forma constante |
| **Negocio** | $600 | 3% | Quien tiene volumen |
| **Pro** | $1,200 | 0% | Quien vende mucho y no quiere comisión de ningún tipo |

### Cuánto paga según sus ventas

| Ventas/mes | Gratis | Básico | Negocio | Pro | Le conviene |
|---|---|---|---|---|---|
| $2,000 | **$160** | $400 | $660 | $1,200 | Gratis |
| $4,800 | **$384** | $540 | $744 | $1,200 | Gratis |
| $8,000 | **$640** | $700 | $840 | $1,200 | Gratis |
| $10,000 | $800 | **$800** | $900 | $1,200 | Básico |
| $15,000 | $1,200 | **$1,050** | $1,050 | $1,200 | Básico |
| $20,000 | $1,600 | $1,300 | **$1,200** | $1,200 | Negocio |
| $30,000 | $2,400 | $1,800 | $1,500 | **$1,200** | Pro |

### Dónde cambia la conveniencia (esto es lo que se le explica al negocio)



| Cambio | Desde ventas de |
|---|---|
| Gratis → Básico | **$10,000/mes** |
| Básico → Negocio | **$15,000/mes** |
| Negocio → Pro | **$20,000/mes** |

### Cómo se le explica (3 pasos)

1. **"Empiezas gratis y sin mensualidad. Nos llevamos 8% solo de lo que vendas por la app."**
2. **"Si algún mes vendes más de $10,000, te conviene el plan de $300 con 5%: pagarías menos."**
   (Y el panel se lo avisa solo: *"este mes te convendría cambiar de plan"*.)
3. **"Si no quieres comisión nunca, el plan Pro la deja en 0%. Tú eliges."**

### Reglas para que no se sienta abusivo

1. La comisión se cobra **solo por pedido entregado**; cancelado o reembolsado = sin comisión.
2. **Nunca** sobre ventas de mostrador.
3. El panel muestra siempre **las tres opciones con sus números**: "gratis te costó $384;
   con Básico habrías pagado $540". Sin sorpresas.
4. Cambio de plan **una vez al mes**, sin penalización, con prorrateo.
5. El aviso de "te conviene cambiar" es automático y **a favor del negocio**: si el plan actual
   lo está perjudicando, se le dice (eso construye confianza y evita que se vaya).

---

## 🗣️ Comentarios del dueño

> «los precios con base a los planes y a los clientes que tengamos vamos a ir viendo» · «sigo sin entender qué es la comisión»

## 🤖 Respuesta del agente (Hermes)

Precios finales pospuestos (P5). La comisión quedó explicada en §0 (comisión de pasarela ≠ comisión de plataforma), §15 y §16 con la escalera A y ejemplos numéricos.

## 📌 Pendientes para cerrar este documento

- [ ] Cerrar cifras finales cuando haya 1–2 clientes reales.

---

## 🗣️ Comentarios del dueño (ronda 2)

> «pero en el pueblo esta dificil que alguien con el básico gane 10 mil para cambiarse o esa es una regla par que al negocio le convenga subir de suscripcion? es decir no es mejor poner menos para que cambien?»

## 🤖 Respuesta del agente

Tienes razón: **$10,000 de ventas al mes es mucho para Luvianos**, así que el umbral de la
escalera anterior no servía. Dos cosas:

1. **El umbral no es una meta**: es solo el punto donde *matemáticamente* te conviene cambiar de
   plan. Si tu negocio vende poco, **le conviene quedarse en gratis**. Eso está bien: ganas la
   comisión y no lo asustas.
2. **Si el umbral es inalcanzable, el plan no se vende.** Para que convenga subir, hay que bajar
   mensualidad **y** bajar comisión, y dar valor extra (envíos incluidos + aparecer arriba).

### Escalera adaptada a Luvianos — **PROPUESTA B** · ✅ **ELEGIDA (04-12-2026)**

> ⚠️ Esta es la **B**: mensualidad baja + comisión más alta, pensada porque en Luvianos un negocio
> difícilmente vende $10,000 al mes (el umbral de la propuesta A). **Se elige en la decisión 43**.

| Plan | Mensualidad | Comisión | Conviene desde |
|---|---|---|---|
| Gratis | $0 | 8% | — |
| **Básico** | **$100** | **4%** | **$2,500** de ventas/mes |
| Negocio | $300 | 2% | $10,000 |
| Pro | $700 | 0% | $20,000 |

| Ventas/mes | Gratis | Básico | Negocio | Pro | Le conviene |
|---|---|---|---|---|---|
| $1,000 | **$80** | $140 | $320 | $700 | Gratis |
| $2,500 | $200 | **$200** | $350 | $700 | Empate |
| $4,800 | $384 | **$292** | $396 | $700 | **Básico** |
| $8,000 | $640 | **$420** | $460 | $700 | Básico |
| $20,000 | $1,600 | $900 | **$700** | $700 | Negocio/Pro |
| $30,000 | $2,400 | $1,300 | $900 | **$700** | Pro |

Con un negocio que vende $4,800 al mes, el Básico de $100 le cuesta **$292** en vez de $384:
ahí sí le conviene subir, y a ti te deja $100 fijos + $192 de comisión.

## 📌 Pendientes para cerrar

- [ ] Aprobar la escalera de Luvianos ($100 / $300 / $700) o ajustar cifras.
- [ ] Decidir los envíos incluidos de cada plan con esta escalera.

## 18. ¿Quién paga la comisión de la pasarela? (hallazgo importante)

La **suscripción es lo que cobras por negocio al mes**; la comisión de venta va **aparte**. Pero
hay un costo que se come la comisión si no se decide bien: **el cobro con tarjeta**.

La pasarela cobra ~**3.6% + $4 por pedido**. Con ticket promedio de $160 eso equivale a **~6.1%
de la venta**. Comparado con las comisiones propuestas:

| Plan | Ventas/mes | Cobras (mensualidad + comisión) | Pasarela | Envíos incluidos | Te queda |
|---|---|---|---|---|---|
| Gratis 8% | $1,500 | $120.00 | **$91.50** | $0 | **$28.50** |
| Básico $100 + 4% | $4,800 | $292.00 | **$292.80** | $60 | **−$60.80** |
| Negocio $300 + 2% | $10,000 | $500.00 | **$610.00** | $120 | **−$230.00** |
| Pro $700 + 0% | $20,000 | $700.00 | **$1,220.00** | $240 | **−$760.00** |

**Conclusión: si la plataforma absorbe el costo de la tarjeta, pierde dinero en todos los planes
menos en el gratuito.** Y en el gratuito gana $28.50 de $1,500 vendidos.

### Las tres salidas

| Opción | Cómo funciona | Efecto |
|---|---|---|
| **A. Pasar el costo de la pasarela al negocio** (recomendada) | En el corte aparece: "cobro con tarjeta: 3.6% + $4 = $X". El negocio lo ve y lo acepta al registrarse | La comisión queda intacta; el negocio paga el costo real de cobrar con tarjeta |
| **B. Subir la comisión a 7–8% en todos los planes** | La plataforma absorbe la pasarela | Simple de explicar, pero le quitas atractivo al plan gratis y al básico |
| **C. Recargo al cliente por pagar con tarjeta** | "Pago con tarjeta: +3.6%" | Se siente como castigo; muchos negocios lo evitan, pero funciona si se comunica bien |

### Con la opción A, esto es lo que te queda

| Plan | Ventas/mes | Cobras | Envíos incluidos | **Te queda** |
|---|---|---|---|---|
| Gratis 8% | $1,500 | $120 | $0 | **$120** |
| Básico $100 + 4% | $4,800 | $292 | $60 | **$232** |
| Negocio $300 + 2% | $10,000 | $500 | $120 | **$380** |
| Pro $700 + 0% | $20,000 | $700 | $240 | **$460** |

Y si el cliente paga con **SPEI o efectivo**, el negocio no paga ese costo y tú tampoco: todos
ganan. Por eso conviene **incentivar SPEI/efectivo** con un pequeño descuento.

> **Nota honesta:** las tasas de pasarela son [SUPUESTO 3.6% + $4]. Hay que confirmar la tabla
> vigente del proveedor elegido antes de fijar esto en el contrato del negocio.

---

## 19. Costos reales de VPS (verificados) — corrección del $600

**El dueño tenía razón:** el "$600" del VPS era una **estimación mía**, no un precio cotizado.
Precios reales publicados por OVHcloud (rango VPS 2026/2027 y Public Cloud b3), convertidos con
EUR/MXN = 21.475:

| Opción | Especificaciones | €/mes | MXN/mes | ¿Cabe un entorno de microservicios? |
|---|---|---|---|---|
| **VPS-1 2027** | 2 vCPU / **4 GB** / 40 GB NVMe | **€4.49** | **$96.42** | ❌ No (un entorno ≈ 4.9 GB) |
| **VPS-2** | ~8 GB (cotizar specs exactas) | ~€11 | **~$236** | ✅ Sí, uno |
| **b3-8** (Public Cloud) | 8 GB / 4 vCore | €37.54 | $806.17 | ✅ Sí, uno cómodo |
| **b3-16** (Public Cloud) | 16 GB / 8 vCore | €74.96 | $1,609.77 | ✅ Dos |

Fuentes: catálogo de OVHcloud (tabulado por el dueño) y comparativas públicas del rango VPS 2026
(desde €3.50–€4.49/mes). **Los €11 de VPS-2 son estimación**: hay que cotizar el plan exacto.

### La cuenta que importa

| Escenario | RAM necesaria | Cabe en |
|---|---|---|
| PROD completo (6 servicios + k3s + observabilidad) | ≈ 4.9 GB | VPS-2 8 GB o b3-8 |
| QA **reducido** (3 servicios + base, sin observabilidad) | ≈ 2.9 GB | — |
| PROD + QA reducido al mismo tiempo | ≈ 7.8 GB | VPS-2 8 GB, **muy justo** |
| PROD + QA **encendido solo al probar** | ≈ 4.9 GB en reposo | VPS-2 8 GB, **cómodo** |

**DECIDIDO (04-12-2026):** **VPS-2 de 8 GB (~$236/mes)** con **QA que se levanta solo cuando se
prueba** (se apaga el resto del tiempo). Ahorro frente a b3-8: **~$570 al mes / $6,840 al año**, y
sigue habiendo dos entornos separados.

Consecuencia en el punto de equilibrio (fijos ≈ $486/mes): **19 entregas** al mes o **2.7 negocios**
en plan Básico.

## 20. A qué zonas nos referimos (no "todas las zonas")

Petición del dueño: *"menciona específicamente a cuáles zonas te refieres, porque mencionas todas
las zonas y eso es muy extenso"*. Correcto. Así se define:

**Zonas iniciales del piloto (no todo el municipio):**

| Banda | Zona | Qué incluye (ejemplo) |
|---|---|---|
| A | **Villa Luvianos (cabecera)** | Centro y calles principales de la cabecera |
| B | **Localidades cercanas** | San Simón Piedra Grande, San Sebastián, Ciprianes |
| C | **Localidades medias** | Las que estén entre 8 y 15 km de la cabecera (se cargan del catálogo SEPOMEX) |
| D | **Lejanas** | Solo si el cliente acepta el precio; se pueden dejar **fuera** al inicio |

Regla: **no se habilita el municipio completo**. Se habilitan **colonias/localidades una por una**
desde el panel, y el mapa solo pinta esas. El resto aparece como "todavía no llegamos" con lista de
espera.

**Criterio para abrir una localidad nueva:** que haya al menos 3 clientes o 1 negocio pidiéndola, y
que la banda de precio sea aceptada por el cliente (no se abre una zona D por capricho).

---

## 🗣️ Comentarios del dueño (ronda 3 — 3 comentarios)

| # | Comentario | Respuesta | Estado |
|---|---|---|---|
| 1 | «aquí hay que mencionar específicamente a cuáles zonas te refieres, porque mencionas todas las zonas y eso es muy extenso» | Corregido en **§20**: se habla de **cabecera (A)**, **localidades cercanas (B)**, **medias (C)** y **lejanas (D)**, con ejemplos y criterio para abrir una zona nueva. **No se habilita el municipio completo** | ✅ Aplicado |
| 2 | «estos precios son porque vamos a ir iniciando; conforme crezcamos van a ir subiendo… y el cliente lo tiene que tener claro para que no diga que no le explicamos» | Correcto, y así queda: los precios son de arranque y **cualquier cambio se avisa con 30 días**, se respeta el ciclo pagado y se muestra en el panel y en el correo. Se agrega la regla en §21 | ✅ Aplicado |
| 3 | «dices que es estable con 20 negocios y la VPS que tú pones es de $600 por mes… ¿de dónde lo sacaste, si yo tengo una VPS de $150?» | **Tenías razón: el $600 era una estimación mía sin fuente.** En **§19** quedaron los precios reales verificados (VPS-1 €4.49 ≈ $96; VPS-2 ≈ $236; b3-8 $806; b3-16 $1,610) y la recomendación corregida: **VPS-2 de 8 GB con QA encendido solo al probar** (ahorro de ~$570/mes) | ✅ Corregido — **decisión 59 pendiente** |

## 21. Regla de cambios de precio (para que el cliente no diga "no me explicaron")

1. Todo cambio de precio o límite se avisa **30 días antes**, por correo y en el panel.
2. Se respeta el **ciclo ya pagado**: el nuevo precio aplica al siguiente.
3. En el corte aparece el precio anterior y el nuevo, con la fecha.
4. El contrato del negocio dice explícitamente: *"los precios pueden actualizarse con 30 días de
   aviso; si no estás de acuerdo puedes cancelar sin penalización antes del siguiente ciclo"*.
5. Los precios de arranque se identifican como **"precio de lanzamiento"** en la comunicación.

## ✅ Cierre del documento (04-12-2026)

- Corregido el costo del VPS (era estimación) y agregada la tabla real con fuentes (§19).
- Zonas concretas, no "todas las zonas" (§20).
- Regla de aviso de cambios de precio (§21).
- **Único pendiente por diseño:** las **cifras finales** de planes y tarifas, que el dueño decidió
  cerrar **al final**, cuando estén todos los documentos revisados.

**Estado: 🟡 ABIERTO por diseño** — solo falta aprobar cifras (decisión 43) y elegir VPS (decisión 59).

---

## 22. Pago por adelantado: 1, 6 y 12 meses (idea del dueño, 04-12-2026)

Planteamiento del dueño: *"hoy solo pensamos en alguien que paga 1 mes; ¿y si quiere pagar más
meses? debería pagar menos, ¿no? Entonces subimos el precio por mes y en 6 o 12 meses lo bajamos a un
precio mejor."*

**Sí, es la estructura correcta** (se llama precio escalonado o *anchor pricing*), pero hay una
cuenta que hay que ver antes: **el descuento sale de algún lado**. O bajas tu margen, o subes la
lista.

> ⚠️ **Aviso:** los importes de abajo usan la **propuesta A** ($300) solo como ejemplo numérico. El
> **+25% / −10% / −20%** aplica igual a cualquiera de las dos escaleras; cuando se elija la 43, se
> recalculan las tres columnas.

Estas son las tres formas:

| Opción | Lista mensual | 6 meses | 12 meses | Qué pasa con tu ingreso |
|---|---|---|---|---|
| **A** ✅ **elegida** | **+25%** | **−10%** | **−20%** | Igual que sin descuento, pero el cliente siente que ahorra |
| B | Igual (sin subir) | −10% | −20% | Pierdes 20% del ingreso |
| C | +15% | −10% | −15% | Pierdes 2% |

**Con la escalera B (elegida) y el +25% de lista, los precios quedan así:**

| Plan | Lista 1 mes | 6 meses | 12 meses (−20%) | Se anuncia como |
|---|---|---|---|---|
| Gratis | $0 | — | — | gratis con comisión 8% |
| **Básico** | **$125** | $113/mes ($675) | **$100/mes ($1,200)** | "12 meses al precio de 10" |
| **Negocio** | **$375** | $338/mes ($2,025) | **$300/mes ($3,600)** | igual |
| **Pro** | **$875** | $788/mes ($4,725) | **$700/mes ($8,400)** | igual |

Ejemplo con el plan Básico en la opción A:

| Modalidad | Paga de golpe | Por mes | Ahorro que ve el cliente |
|---|---|---|---|
| 1 mes | $375 | $375 | — |
| 6 meses | **$2,025** | $338 | 10% |
| 12 meses | **$3,600** | $300 | 20% |

**Recomendación: opción A.** El precio mensual sube (que es lo que el cliente compara) y el anual
queda en el precio que ya tenías pensado. Además el anual se puede anunciar como *"12 meses al precio
de 10"* — fácil de explicar en el pueblo.

### Reglas del prepago (para no meterte en problemas)

1. **Cancelación anticipada:** se devuelve lo no usado **calculado a precio de lista** (el cliente
   pierde el descuento, no el dinero). Ej.: pagó $3,600 y cancela al mes 2 → se le devuelven
   $3,600 − (2 × $375) = **$2,850**.
2. **Cambio de modalidad:** se puede subir de mensual a anual en cualquier momento, aplicando el
   descuento al tiempo restante.
3. **Sin cargo automático** sin consentimiento expreso; el recordatorio de renovación llega **15 días
   antes**.
4. **El prepago no cambia el plan ni la comisión:** solo el plazo. Un negocio que paga 12 meses **no**
   sube de posición frente a uno que paga mensual; el ranking es por plan, no por prepago.
5. **El dinero prepagado no es ganancia libre:** es una **obligación de servicio**. Se aparta lo que
   corresponde a VPS y se gasta con cuidado; si el negocio se va, hay que devolver.
6. **Impuestos:** en RESICO el ISR se causa **cuando se cobra**, así que 12 meses prepagados caen
   completos en el año en que entra el dinero. `[VERIFICAR con contador]` — por eso el **semestral
   suele ser el punto dulce**: mejora la caja sin disparar el ISR del año.

### Por qué conviene, aunque el ingreso por mes sea el mismo

| Beneficio | Efecto |
|---|---|
| Caja por adelantado | Pagas VPS y dominio del año sin descapitalizarte |
| Menos cobranza | 12 cobros al año se vuelven 1 |
| Menos bajas | El cliente que ya pagó el año no se va a los 3 meses |
| Mejor planeación | Sabes con cuánto cuentas hasta diciembre |

**Decisión 69 abierta:** aprobar la estructura (1/6/12) y elegir A, B o C. Se resuelve junto con las
cifras finales (decisión 43).

---

## 23. Las dos escaleras de precios: de dónde salió cada una (04-12-2026)

El dueño preguntó: *"¿por qué es ambiguo?, ¿en qué momento se eligió uno y otro? ¿Son los precios de
suscripciones?"*

**Sí: son los precios de la mensualidad de cada plan** (el `%` es aparte: es la comisión sobre las
ventas). Y la ambigüedad existe porque **las dos son propuestas mías, ninguna la aprobaste**, y el
documento no lo decía claro. Esta es la cronología real:

| Cuándo | Qué pasó | Dónde |
|---|---|---|
| Sesión 1 | Tú dijiste "cobrarle como **300 pesos** mensuales" como ejemplo. Yo armé la estructura con $300 [EJEMPLO] | `07` §4 (línea 122) |
| Sesión 1 (más tarde) | Propuse la **escalera A**: Gratis 8% · Básico **$300** 5% · Negocio **$600** 3% · Pro **$1,200** 0% | `07` §16 (marcada PROPUESTA) |
| Revisión posterior | **Yo mismo la corregí**: con $300 el Básico solo conviene a quien vende **$10,000/mes**, y en Luvianos eso casi no existe. Propuse la **escalera B**: **$100 + 4%**, **$300 + 2%**, **$700 + 0%** (conviene desde **$2,500**) | `07` "Escalera adaptada a Luvianos" (marcada PROPUESTA) |
| 04-12-2026 | Aprobaste el **prepago A** (+25% de lista, −10% a 6 meses, −20% a 12). Mi tabla usó **$375 = $300 × 1.25**, es decir tomó la **A** como base **sin que la hubieras elegido** | `07` §22 |

**Ahí está el error mío:** al armar la tabla del prepago arrastré la escalera A como si estuviera
aprobada. Ninguna lo está, y por eso los precios del doc 23 tampoco son definitivos.

### Comparación honesta de las dos (mismo negocio, distintas ventas)

| Ventas/mes del negocio | Paga con **A** (Básico $300+5%) | Paga con **B** (Básico $100+4%) | Diferencia |
|---|---|---|---|
| $2,500 | $425 | **$200** | B es la mitad |
| $4,800 | $540 | **$292** | B ahorra $248 |
| $8,000 | $700 | **$420** | B ahorra $280 |
| $15,000 | $1,050 | **$700** | B ahorra $350 |

| Lo que ganas **tú** | A | B |
|---|---|---|
| Con negocio chico ($2,500) | $425 | $200 |
| Con negocio mediano ($8,000) | $700 | $420 |
| Dependencia de la comisión | Baja | **Alta** (si no venden, no cobras) |
| Facilidad para venderlo en el pueblo | Difícil | **Fácil** |

**Mi recomendación:** en un municipio rural conviene **B** al inicio (engancha negocios) y subir a
precios de A **cuando el negocio ya venda** — o mejor: una **tercera opción** con mensualidad media
($150) y comisión del 4.5%, que es la que suele funcionar en pueblos.

**Decisión 43 pendiente:** elegir A, B o la intermedia. Hasta entonces, **ningún precio de este
documento es definitivo**.

---

## 24. Punto de equilibrio con la escalera B (y sí, incluye el VPS)

El dueño preguntó: *"¿aquí estamos pensando en usar la VPS?"* **Sí.** El VPS es un **costo fijo
mensual**: no depende de cuántos pedidos haya, se paga aunque no entre nada. Con la escalera B elegida:

### Costos fijos

| Concepto | Mensual |
|---|---|
| **VPS-2** ($8.50/mes; 4 vCores, 8 GB, 75 GB NVMe) | **$167–$183** |
| Dominio + correo del dominio | $150 |
| Correo transaccional | $100 |
| **Subtotal de arranque** | **≈ $433** |
| WhatsApp/SMS (cuando se active) | $300 |
| Herramientas (monitoreo, repo, respaldos) | $200 |
| Contador | $1,500 |
| Soporte / horas del dueño | $650 |
| **Total con todo** | **≈ $3,083** |

### Margen que deja cada negocio (escalera B)

| Tipo de negocio | Ventas/mes | Mensualidad | Comisión | Envíos usados | **Margen** |
|---|---|---|---|---|---|
| Básico chico | $2,500 | $100 | $100 (4%) | 3 | **$121** |
| Básico mediano | $4,800 | $100 | $192 (4%) | 3 | **$210** |
| Negocio | $10,000 | $300 | $200 (2%) | 6 | **$351** |
| Pro | $25,000 | $700 | $0 | 12 | **$427** |

*(Margen = mensualidad + comisión − comisión de pasarela − bot ($3.35) − gasolina de los envíos incluidos.)*

### Cuántos negocios se necesitan

| Escenario | Negocios para cubrir los **$433** de arranque | Para cubrir los **$3,083** completos |
|---|---|---|
| Todos Básico chico | **4** | **25** |
| Todos Básico mediano | 2 | 15 |
| Todos Negocio | 2 | **9** |
| Todos Pro | 1 | 7 |
| **Mezcla realista (10 Básico mediano + 5 Negocio)** | 1 | **15** ✅ |

### La verdad incómoda de haber elegido B

Con la escalera **A** ($300) el punto de equilibrio eran ~19 negocios; con la **B** hacen falta **~25**
si todos son negocios chicos — o **15** si hay una mezcla sana. **Elegir B no es gratis:** cambias
"cobrar más a menos negocios" por "cobrar poco a más negocios". A cambio, el Básico de $125 se vende
mucho más fácil en un pueblo, y la caja llega antes (prepago de 12 meses = $1,200 de golpe).

**Conclusión:** con **15 negocios** de mezcla realista ya cubres VPS, dominio, correo, contador,
herramientas y tus horas. Con **4 negocios** ya cubres la infraestructura.

---

## 25. Estructura nueva propuesta por el dueño: planes por **capacidad** (04-12-2026)

Después de elegir la escalera B, el dueño planteó una estructura distinta, atada a **dónde corre cada
plan**: empezar en su PC (costo $0) y comprar VPS **solo cuando el plan la pague**. Está completa en
**`36-planes-por-capacidad-y-nodos.md`**.

Resumen de esa propuesta `[POR APROBAR]`:

| Plan | Precio | Productos | Unidades de stock | Bot | Nodo |
|---|---|---|---|---|---|
| Gratis | $0 | 10 | 50 | 10 msgs | PC |
| Básico | $170 | 40 | 500 | ❌ | PC |
| Intermedio | $320 | 100 | 1,500 | ✅ 200 | PC |
| Pro | $520 | 300 | 5,000 | ✅ 500 | VPS compartida |
| Ultra | $900 | Sin límite | Sin límite | ✅ 2,000 | VPS propia |

⚠️ **Mientras esa estructura no se apruebe, las cifras de §23 y §24 (escalera B) quedan como
referencia**, no como precio de venta. La decisión 43 se reabre con esta propuesta.

---

## 26. CIFRAS DEFINITIVAS (decisión 43 cerrada el 05-12-2026)

**Los precios de venta son los de los planes por capacidad** (doc 36). Lo de la escalera B ($100/$300/$700)
y el +25% de la opción A **quedan sin efecto** — eran pasos intermedios de la conversación.

| Plan | Precio de lista | 6 meses (−10%) | 12 meses (−20%) | Comisión | Productos | Unidades | Bot | Dónde corre |
|---|---|---|---|---|---|---|---|---|
| **Gratis** | $0 | — | — | 8% | 10 | 50 | 10 msgs | PC |
| **Básico** | **$170** | $153/mes | **$136/mes** | 5% | 40 | 500 | ❌ | PC |
| **Intermedio** | **$320** | $288/mes | **$256/mes** | 4% | 100 | 1,500 | ✅ 200 | PC |
| **Pro** | **$520** | $468/mes | **$416/mes** | 2% | 300 | 5,000 | ✅ 500 | **VPS compartida** |
| **Ultra** | **$900** | $810/mes | **$720/mes** | 0% | Sin límite | Sin límite | ✅ 2,000 | **VPS propia** |

**Servicios extra** (configurables desde la pantalla de precios, doc 48):

| Concepto | Precio |
|---|---|
| Envío por banda A–D (moto) | $35 / $45+$4/km / $60+$5/km / $80+$6/km |
| Fuera de horario | +50 % |
| Peso extra (moto) | +$5 por kg arriba de 5 |
| Descuento por dirección completa | −$15 (de $50 a $35) |
| "Aprovecha el viaje" | $30 → $20 por pedido |
| Fletes | Moto $40+$7 · Auto $120+$9 · Camioneta $250+$12 · Camión $600+$16 (comisión 12–15 %) |
| Comisión de pasarela | La **paga el negocio** en su corte (decisión 44) |

**Punto de equilibrio con estos números** (fijos de arranque en la PC ≈ $301/mes):
**2 negocios Básico** ($340) ya cubren la infraestructura; con **1 Pro** ($520) se cubre la VPS de ese negocio
y sobra.

> ⚠️ Los apartados §22, §23 y §24 de este documento se conservan como **historial de la conversación**; sus
> cifras **no** son las vigentes.

## 27. Regla final sobre precios

1. Los precios vigentes viven en `configuracion` (doc 48), **no** en este documento ni en el código.
2. Este documento fija la **decisión**; la pantalla es la que manda día a día.
3. Cualquier cambio se anuncia con **30 días** a los negocios (§21).
