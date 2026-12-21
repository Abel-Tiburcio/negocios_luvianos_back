# 08 — Envíos y logística

El envío es la parte que **no se arregla con código**: es operación, gente y calle. Este
documento define las reglas que el sistema debe hacer cumplir.

## 1. Zonas: municipio → colonia (decisión del dueño)

La cobertura se organiza **por municipio y, dentro, por colonia**. No se usan "radios de km":
el radio miente (cruza ríos, cerros, carreteras) y promete entregas que no se pueden cumplir.

```
Estado → Municipio → Colonia → Zona (tarifa y reglas)
```

- El administrador habilita **municipios** y, dentro, **colonias** concretas.
- Una **zona** agrupa una o más colonias de un municipio y lleva la tarifa, el peso máximo, el
  horario y la capacidad por ventana.
- Un negocio **elige** entre las zonas ya creadas; no puede inventar cobertura. Su plan limita
  cuántas zonas puede activar.
- **Catálogo de colonias**: se carga del catálogo oficial de códigos postales (SEPOMEX, que
  incluye colonia, municipio, estado y coordenadas/shapefiles) y se cruza con el catálogo de
  municipios del INEGI. Así no se escriben colonias a mano con errores de dedo.

### El mapa: "¿llegan a mi casa?" y "¿dónde se entrega?"

Dos cosas distintas y las dos visibles:

| Vista | Para quién | Qué muestra |
|---|---|---|
| **Mapa de cobertura** (público) | Cliente, antes de registrarse | Municipios y colonias donde **sí** se puede pedir, resaltadas sobre el mapa; al buscar su colonia, respuesta inmediata sí/no |
| **Ubicación de entrega** (en el pedido) | Cliente, negocio y repartidor | El pin exacto de la dirección, la colonia detectada y la zona/tarifa aplicada |

Reglas:

1. Al escribir la dirección, el sistema **detecta municipio y colonia** y valida que estén
   habilitados. Si no, no deja continuar y ofrece "avísame cuando lleguen".
2. Si la colonia está habilitada pero la calle cae fuera del polígono (borde, colonia nueva),
   se acepta con bandera de revisión y se avisa al administrador.
3. El cliente **siempre ve la tarifa de envío** de su colonia antes de pagar.
4. El negocio ve solo las colonias donde entrega; no ve la dirección exacta hasta que el
   pedido está pagado y asignado.
5. El mapa de cobertura se actualiza cuando el administrador habilita o deshabilita colonias.
6. Zona sin cobertura ⇒ **lista de espera** con colonia y contacto; eso te dice dónde crecer.

## 1 bis. Puntos de entrega y de recogida: **los define el admin**

Decisión del dueño: **ni el negocio ni el cliente** eligen dónde se entrega o se recoge. El
administrador habilita los modos y los puntos; los demás solo eligen **entre las opciones
permitidas**.

| Modalidad | Quién la habilita | Qué significa |
|---|---|---|
| **Domicilio del cliente** | Admin, por zona | Se entrega en la dirección validada dentro de una colonia cubierta |
| **Punto de recogida** | Admin (lista de puntos) | Se entrega en un punto fijo (local, oficina, tienda) con horario; el cliente recoge ahí |
| **Retiro en el negocio** | Admin, por zona | El cliente pasa por el producto al negocio; sin costo de envío o con costo reducido |

Reglas:

1. Cada `punto_entrega` lo crea el admin: nombre, dirección, colonia/municipio, coordenadas,
   horario, capacidad y a qué zonas sirve.
2. El negocio **no** puede crear puntos ni cambiar la modalidad; solo consulta las disponibles.
3. El cliente elige entre las modalidades habilitadas para su colonia. Si su colonia no tiene
   domicilio pero sí punto de recogida, se le ofrece el punto.
4. La tarifa se calcula por **zona** y por **modalidad**: a domicilio, punto de recogida y
   retiro en negocio pueden tener precios distintos.
5. Todo cambio de punto o modalidad lo hace el admin y queda en auditoría.

## 1 ter. Ejemplo real: Luvianos, Estado de México

Municipio piloto. Datos verificados:

| Dato | Valor | Fuente |
|---|---|---|
| Población | **28,822 hab.** (Censo 2020) | INEGI vía INESLE |
| Localidades | **164** | INEGI (compendio municipal) |
| Cabecera | **Villa Luvianos**, ~8,704 hab. | INEGI / pueblosamerica |
| Códigos postales | **51440 a 51468** (19 CPs, ~199 asentamientos) | SEPOMEX |
| Ámbito | **Rural** (pueblos y rancherías, no colonias urbanas) | SEPOMEX |

### Consecuencia 1: la unidad de zona es la **localidad**, no la colonia

En un municipio rural el cliente no dice "colonia"; dice el nombre del pueblo o la ranchería
("San Simón Piedra Grande", "San Sebastián", "Ciprianes"). El modelo de datos usa
**`asentamiento` con tipo** (`COLONIA`, `PUEBLO`, `RANCHERIA`, `BARRIO`, `FRACCIONAMIENTO`) y
ámbito (`URBANO`/`RURAL`), para que el catálogo de SEPOMEX entre tal cual.

### Consecuencia 2: la tarifa debe ir por **distancia**, no plana

Costo real de una entrega en moto [SUPUESTOS: 35 km/L, gasolina $25/L, 35 km/h promedio,
7 min de servicio en puerta]:

| Distancia de ida | Km totales | Gasolina | Tiempo por entrega | Costo si tu hora vale $100 |
|---|---|---|---|---|
| 3 km | 6 km | $4.29 | 17 min | $33.10 |
| 6 km | 12 km | $8.57 | 28 min | $54.52 |
| 10 km | 20 km | $14.29 | 41 min | $83.10 |
| 15 km | 30 km | $21.43 | 58 min | $118.81 |
| 20 km | 40 km | $28.57 | 76 min | $154.52 |

**Una entrega a 15 km cuesta, en tiempo, más que la mensualidad completa de un negocio.** Por
eso la tarifa no puede ser la misma para la cabecera que para una ranchería lejana.




### Consecuencia 3: capacidad diaria real

| Distancia de ida | Entregas en 6 h de trabajo |
|---|---|
| 3 km | ~20 |
| 6 km | ~13 |
| 10 km | ~8 |
| 15 km | ~6 |

En un municipio rural **no se hacen 30 entregas al día**: se hacen 6 a 13 según las distancias.

### Límite de cobertura: solo Luvianos

- La plataforma **solo entrega dentro de Luvianos**. Un negocio de otro municipio no puede
  ofrecer envío (no hay quién lo haga desde acá).
- Si un negocio quiere vender fuera, la opción es **buscar un tercero que reparta en ese
  municipio y pagarle**: se registra como repartidor subcontratado (`modelo_reparto`), no como
  envío propio.
- El mapa de cobertura **no** debe pintar colonias de otros municipios: sería prometer un
  servicio que no existe.

### Consecuencia 4: propuesta de tarifas por banda de distancia

| Banda | Distancia de ida | Tarifa sugerida | Margen con hora a $0 (solo gasolina) |
|---|---|---|---|
| A — Cabecera | 0–3 km | $35–45 | $31–41 |
| B — Cercana | 3–8 km | $55–70 | $46–61 |
| C — Media | 8–15 km | $85–110 | $71–96 |
| D — Lejana | 15–25 km | $130–170 | $108–148 |

Si no cobras la banda C y D al menos a ese nivel, **pierdes dinero en cada viaje** aunque el
cliente pague el envío. Y si cobras la banda D, casi nadie la va a pedir: por eso la cobertura
inicial debería ser **cabecera + localidades cercanas**.

## 2. ¿Qué se puede enviar?

Reglas configuradas por el administrador (y validadas en el alta del producto):

| Regla | Ejemplo de valor [EJEMPLO] |
|---|---|
| Peso máximo por bulto | **10 kg en moto**, ampliable a carro/ camioneta por configuración del admin |
| Suma de dimensiones máxima | 150 cm |
| Volumen máximo | 0.10 m³ en moto; mayor según vehículo |
| Vehículo | `MOTO` (10 kg), `AUTO` (configurable, ej. 30 kg), `CAMIONETA` (configurable) |
| Frágil permitido | Sí, con recargo y empaque obligatorio |
| Refrigerado permitido | Solo en zonas y horarios con cadena de frío |
| Prohibido siempre | Medicamentos, alcohol, tabaco, pirotecnia, armas, animales vivos, dinero, joyería, documentos oficiales, perecederos sin empaque |
| Requiere cotización manual | Refrigeradores, muebles, colchones, cualquier cosa > límite |

El sistema **rechaza en el alta** con un mensaje claro: "Este producto pesa 14 kg; en moto el
límite es 10 kg. Se puede publicar si se habilita auto para esta zona."

## 3. Cálculo del envío

> El detalle completo (fórmula, bandas de Luvianos, congelado de la cotización y reglas de
> cobro) está en **`17-cotizador-y-cobro-envio.md`**. Aquí queda la regla general.

```
costo_envio = tarifa_base(zona)
            + tarifa_por_kg × ceil(peso_kg)
            + recargos (frágil, refrigerado, lluvia, horario nocturno, piso sin elevador)
            − subsidio_del_negocio (opcional)
```

- Se muestra **desglosado** antes de pagar (obligación de informar el costo total).
- El precio se **congela** en el pedido; un cambio de tarifa posterior no lo altera.
- Si el cliente queda fuera de toda zona: no se puede pedir (se le avisa y se le ofrece aviso
  cuando llegues a su colonia).

## 4. Ventanas de entrega y capacidad

**Horario de pedidos vs. horario de entrega** (decisión del dueño):

| Qué | Horario |
|---|---|
| Hacer el pedido en la app | **24/7, los 365 días** |
| Entrega a domicilio | Solo dentro del **horario configurable** por el admin/negocio |
| Fuera de horario | El pedido se **programa** para la siguiente ventana disponible (doc 20) |
| Día sin reparto (ej. 25 de diciembre) | Se bloquea la venta a domicilio y se ofrece otro día |

### Quién configura qué horario

| Horario | Quién lo configura |
|---|---|
| **Horario del reparto** (cuándo sale la moto) | **Solo el admin** |
| **Horario del negocio** (cuándo atiende) | **Cada negocio** |
| **Recargo fuera de horario** | **Solo el admin** (tabla de precios) |

## 4 bis. Recargo fuera de horario y envíos incluidos

Decisión del dueño: el reparto normal termina a las 18:00. **De 18:00 a 20:00 el precio sube**
y en esa banda **no aplican los envíos gratis del plan**.

| Banda | Horario | Precio | ¿Consume envío incluido del plan? |
|---|---|---|---|
| Normal | Hasta las 18:00 | Tarifa de banda (doc 17) | ✅ Sí |
| **Fuera de horario** | 18:00–20:00 | Tarifa + **recargo** (ej. +50%) | ❌ **No**: se cobra aparte |
| Sin servicio | Después de 20:00 | No se reparte | Se programa al día siguiente |

Reglas:
1. El recargo lo define el admin (porcentaje o monto) y se **muestra antes de pagar**.
2. El envío fuera de horario **siempre se cobra**: no consume cupo del plan. Si el negocio quiere
   regalarlo, lo paga él como subsidio (pendiente, doc 17 §8).
3. Si el negocio está cerrado en la ventana pedida, no se ofrece esa ventana.
4. Todo esto es configurable: mañana puedes abrir domingos o ampliar a 21:00 sin tocar código.

- Cada zona tiene ventanas (ej. 10:00–13:00, 16:00–19:00) con capacidad máxima de pedidos.
- La capacidad se calcula por repartidor activo × entregas estimadas por ventana.
- Si la ventana se llena, se bloquea y se ofrece la siguiente.
- El negocio define su horario de preparación; el sistema no ofrece ventanas que no alcanza.

## 5. Asignación de repartidores

| Etapa | MVP | Fase 2 |
|---|---|---|
| Asignación | Manual por el administrador | Automática por zona + carga de trabajo |
| Aceptación | Repartidor acepta/rechaza en la app | Igual, con puntuación de aceptación |
| Seguimiento | Estados + hora por evento | Posición en tiempo real |
| Varios pedidos por viaje | No (1 pedido = 1 viaje) | Sí, agrupando por zona y ventana |

## 5 bis. Agrupación de entregas: un viaje, varios pedidos

Decisión del dueño: **un pedido siempre es de un solo negocio**, pero si el mismo cliente
pide a dos negocios (o hay dos pedidos en la misma zona y ventana), **el traslado se agrupa**.

| Qué se comparte | Qué NO se comparte |
|---|---|
| El viaje (vehículo, gasolina, tiempo) | El folio del pedido |
| La ventana de entrega | El código OTP (uno por pedido) |
| La evidencia de ruta | La foto/evidencia de entrega (una por pedido) |
| El costo real de gasolina (se reparte) | La responsabilidad y la calificación (por pedido y por negocio) |

Reglas:
1. Solo se agrupa si es **el mismo cliente** o **la misma zona y ventana**.
2. Cada pedido tiene su OTP: entregar uno no valida el otro.
3. Si un pedido del viaje falla, los demás siguen su curso; el viaje se cierra al resolver todos.
4. El costo del viaje se reparte entre pedidos para poder medir el costo real por entrega
   (sin esto, el cálculo de precios del doc 07 queda ciego).
5. El cliente ve **dos pedidos separados** en su historial, con su estado cada uno.
6. El negocio solo ve su pedido: no sabe (ni ve) que el cliente compró en otro negocio.

## 6. Código de entrega (OTP) — el corazón de la confianza

Reglas exactas:

1. Se genera de **5 dígitos** al pasar el pedido a `EN_RUTA` (decisión 214).
2. Se envía **al cliente** (no al negocio) **por correo** (decisión del dueño); SMS/WhatsApp solo si el cliente lo pide y el plan lo permite.
3. Vive en la base **hasheado**, nunca en claro.
4. Expira a los **15 minutos**; se puede regenerar (máx. 3 veces por pedido).
5. Máximo **3 intentos** fallidos; al cuarto se bloquea y requiere autorización de soporte.
6. Sin OTP correcto, el sistema **no permite** marcar `ENTREGADO`.
7. Excepción auditada: soporte puede cerrar una entrega sin OTP solo con foto, motivo y
   registro en `auditoria` (por ejemplo, cliente sin teléfono).
8. El OTP **no** sustituye el pago: si es contra entrega, el repartidor confirma cobro aparte.

## 7. Evidencia de entrega

Al cerrar el pedido se guarda: **código validado**, hora del servidor y nombre de quien recibe.

**La foto es opcional** (decisión del dueño: "de momento solo con el código por correo"): se exige
solo en pedidos por encima de un umbral configurable (ej. $500) y en fletes, donde el riesgo de
disputa es alto. En pedidos normales, el código es la prueba.

## 7 bis. Ubicaciones: quién ve qué y cómo llega el repartidor

Tres puntos distintos y cada quien ve lo que necesita:

| Punto | Quién lo define | Quién lo ve |
|---|---|---|
| **Punto del negocio** (origen) | El negocio al registrarse; validado por el admin | **Público**: aparece en su ficha y en el mapa de cobertura (el cliente debe saber dónde está) |
| **Punto del cliente** (destino) | El cliente al elegir dirección | Negocio: **solo cuando el pedido está pagado**. Repartidor: **cuando se le asigna**. Nadie más |
| **Punto de recogida** (si aplica) | Solo el admin | Cliente y repartidor, con horario |

### Cómo sabe el repartidor a dónde ir

Cada entrega le muestra una **hoja de ruta** con:

1. **Origen**: nombre del negocio, dirección y pin exacto en el mapa.
2. **Destino**: dirección del cliente, pin, **referencia escrita** ("frente a la iglesia, portón
   verde, después del puente") y teléfono con botón de llamada.
3. **Ruta sugerida** con distancia y tiempo estimado.
4. **Instrucciones del pedido**: frágil, refrigerado, "no tocar el timbre".
5. **Botón "llegué"** y luego **OTP + foto** para cerrar.
6. La misma información **sin señal**: la PWA guarda la ruta asignada antes de salir (en un
   municipio rural la cobertura es irregular).

### Regla de privacidad

El cliente **no** ve el teléfono del negocio en la ficha (solo un botón de contacto que pasa por
la plataforma). El negocio **no** ve la dirección exacta del cliente hasta que el pedido está
pagado. El repartidor ve la dirección solo del pedido que tiene asignado, y nada más.

## 8. Fallos de entrega (cliente ausente, dirección mal, rechazo)

| Causa | Qué hace el sistema | Quién paga |
|---|---|---|
| Cliente no está (1.er intento) | Reintento en la misma ventana o la siguiente | Cliente (segundo envío) o negocio según política |
| Dirección incorrecta | Se contacta al cliente; si no responde, `FALLIDO` | Cliente |
| Cliente rechaza el producto sin motivo válido | Se devuelve al negocio; se registra | Cliente (envío) |
| Producto en mal estado | Se devuelve, se reembolsa, se afecta la calificación del negocio | Negocio |
| Repartidor no puede acceder (calle cerrada) | Se contacta; si falla, `FALLIDO` con evidencia | Plataforma |

Cada caso debe quedar en `evento_envio` con motivo tipificado (no texto libre) para poder
medir y cobrar bien.

## 9. Repartidores: el riesgo que hay que decidir ya

En México, la reforma en materia de trabajo en plataformas digitales (vigente desde 2025)
establece que las personas que generan al menos un salario mínimo mensual en una plataforma
tienen relación laboral, con acceso a seguridad social, aguinaldo y aportaciones de vivienda;
la plataforma queda como responsable de inscribirlos ante el IMSS. Aun sin alcanzar ese
mínimo, hay protección por accidentes de trabajo.
Fuentes en `11-legal-mexico.md`.

Consecuencias prácticas:

| Modelo | Ventaja | Riesgo / costo |
|---|---|---|
| **Repartidor propio** (empleado) | Control total, marca consistente | Nómina, IMSS, Infonavit, aguinaldo, rotación |
| **Mensajería local subcontratada** | Sin carga laboral directa, escala rápido | Menos control, margen menor, dependencia |
| **El negocio entrega** (sin reparto de la plataforma) | Cero costo de reparto | No cobras envío; el diferenciador se pierde |
| **Repartidor "socio"** | Flexible | Riesgo de reclasificación laboral; requiere revisión legal |

**Recomendación para el MVP:** empezar con **mensajería local subcontratada** o con el
reparto a cargo del negocio, y no construir la operación propia hasta tener volumen. El
sistema debe soportar los cuatro modelos desde el modelo de datos (campo `modelo_reparto` en
la zona), para no rehacerlo después.

## 10. Reglas operativas mínimas (para el día que arranques)

- 20 entregas de prueba cronometradas antes de fijar tarifas.
- Guion de entrega: identificación, mostrar producto, pedir OTP, foto.
- Protocolo si hay lluvia, si el cliente no contesta y si el producto se daña.
- Seguro o fondo de contingencia para producto dañado (aunque sea pequeño).
- Tarjeta de instrucciones del repartidor (impresa y en la app).

---

## 🗣️ Comentarios del dueño

> «por colonia pero por municipio… que en el mapa salga dónde queda» · «menos de 10 kg porque voy en moto»

## 🤖 Respuesta del agente (Hermes)

Aplicado: cobertura municipio → localidad, mapa de cobertura público y pin de entrega (§1 y §1 ter), peso 10 kg en moto configurable (§2), horarios y recargo fuera de horario (§4 y §4 bis).

## 📌 Pendientes para cerrar este documento

- [ ] Fiestas patronales de Luvianos (preguntar al ayuntamiento).
- [ ] Confirmar tarifas por banda con 20 entregas medidas.

---

## 8 bis. Cuando el cliente no llega (retiro o ventana acordada)

Caso que planteó el dueño: el negocio separa el pedido, el cliente dice "paso a las 3" y no llega.

| Situación | Causa | Consecuencia |
|---|---|---|
| Cliente no llega y **no avisó** | Cliente | Se marca `FALLIDO` con motivo `CLIENTE_NO_RECOGIO`. 1.ª vez: aviso. 3.ª vez en 90 días: restricción de efectivo y de retiro |
| Cliente avisó dentro de la ventana | Ninguno | Se reprograma sin costo |
| Negocio cerró antes o cambió la hora | Negocio | Afecta la calificación del negocio; el cliente no pierde nada |
| Producto perecedero ya preparado | Cliente (si no avisó) | No hay reembolso del producto; el envío ya se cobró |
| El repartidor llegó y nadie recibió | Cliente | `FALLIDO` con evidencia (foto, hora, GPS). Aplica la misma regla de aviso |

Regla de oro: **el incidente se registra con evidencia, nunca "porque lo dice el negocio"**. Sin
hora ni aviso, no hay sanción para el cliente.

---

## 1 quater. Zonas con **círculo** en el mapa (decisión del dueño)

El dueño pidió: *"como todo Luvianos está cerca, usar **círculos** en el mapa y de ahí ver si entran
o no los negocios y los clientes"*. Se acepta: es lo más simple y suficiente al inicio.

| Modelo de zona | Cómo se define | Cuándo conviene |
|---|---|---|
| **Círculo** ✅ (arranque) | Centro (lat/lng) + **radio en metros** | Rápido de configurar, fácil de entender: "llegamos a 3 km a la redonda" |
| Polígono | Puntos dibujados sobre el mapa | Cuando el círculo incluya zonas imposibles (cerro, río, sin camino) |

Regla técnica: la dirección es válida si está **dentro del círculo** (`ST_DWithin` en PostGIS).
Cada banda (A/B/C/D) es simplemente **un círculo con otro radio y otra tarifa**.

**Advertencia honesta:** un círculo no conoce el terreno — puede incluir una loma a la que se llega
en 40 minutos por otro camino. Por eso el admin puede marcar **"excepciones"** (una localidad
excluida del círculo). Cuando eso pase más de 3 veces en la misma zona, se cambia a polígono.

## 11. Estrategia: "aprovecha el viaje" (vender más y cobrar menos al cliente)

Esto es lo que planteaste, ordenado. La idea: **si ya vas a ir a esa zona, sumar otro pedido no te
cuesta gasolina extra, así que puedes cobrar menos y ganar más.**

### El ejemplo con tus números

Producto $100 + envío $30 = el cliente paga **$130**.
Si hay **dos pedidos** en esa misma ruta, puedes bajar el envío a **$20** cada uno:

| Escenario | Cobras | Gasolina (20 km) | Tu margen | El cliente paga |
|---|---|---|---|---|
| 1 pedido solo | $30 | $14.29 | **$15.71** | $130 |
| 2 pedidos a $30 | $60 | $14.29 | $45.71 | $130 |
| **2 pedidos a $20** | **$40** | $14.29 | **$25.71** | **$120** |
| 3 pedidos a $20 | $60 | $14.29 | **$45.71** | $120 |

**Los dos ganan:** el cliente paga $10 menos y tú ganas $10 más que yendo con un solo pedido.

### Cómo se muestra en la app

> "Hay un viaje programado a tu zona hoy a las 17:00. Si tu pedido entra en ese viaje, tu envío
> cuesta **$20 en vez de $30**."

- El descuento se llama **"Aprovecha el viaje"** y lo activa el sistema (o el admin) cuando ya hay
  una entrega a esa banda en la misma ventana.
- El descuento **lo absorbe la plataforma** (es gasolina que ya se iba a gastar), no el negocio.
- El negocio ve en su corte: "envío cobrado $20, subsidio de plataforma $10".

### La otra parte de tu idea: comprar cerca de la ruta

Si el cliente está en la zona B y quiere algo de un negocio de la zona A, el sistema **sugiere
primero los negocios que están sobre la ruta** (misma banda, camino directo). Así:
- el viaje es más corto,
- el envío se puede compartir,
- y el negocio de la zona A igual vende.

Implementación: en los resultados de búsqueda se ordena por *cercanía a la ruta del repartidor*
cuando el cliente ya tiene una zona B seleccionada y hay un viaje activo hacia allá.

### Reglas para que no se vuelva un enredo

1. El descuento por viaje compartido **nunca** baja el envío por debajo del costo de gasolina.
2. No acumula con el descuento por "dirección completa" (doc 17 §5 bis): se aplica el mayor.
3. Solo aplica cuando el viaje ya existe o hay **2+ pedidos** en la misma banda y ventana.
4. El repartidor puede **rechazar** un pedido extra si ya no le cabe (peso/volumen).
5. Todo descuento queda registrado con su motivo (auditoría y reporte de rentabilidad por zona).

## 🗣️ Comentarios del dueño (ronda 3 — 2 comentarios)

**1) «Todo Luvianos está cerca; usar círculos en el mapa y de ahí ver si entran los negocios y los
clientes»** → Aceptado. Se implementa con **círculos por banda** (§1 quater), con excepciones
manuales para lo que el círculo incluya de más. El polígono queda para cuando haga falta.

**2) «Estrategia para vender más: cliente de zona B quiere algo de zona A, cobro $30 de envío, y si el
viaje ya va para allá puedo dejarlo en $20… y aprovechar la ruta para más pedidos»** → Reescrito y
verificado en **§11 "Aprovecha el viaje"**: con dos pedidos a $20 ganas **$25.71 en vez de $15.71** y
el cliente paga **$120 en vez de $130**. Es lo que pediste, con los números comprobados.

## ✅ Cierre del documento (04-12-2026)

- Zonas por **círculo** (con excepciones) además de polígono.
- Estrategia de **viaje compartido** con descuento y su control de margen.
- Reglas: nada por debajo de la gasolina, no acumulable, auditable.

**Estado: ✅ CERRADO** (visto bueno final pendiente).
