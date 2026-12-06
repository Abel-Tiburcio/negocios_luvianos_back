# 19 — Calendario comercial (eventos del año en México)

Petición del dueño: tener **todos los eventos del año cargados de una vez** para preparar
campañas y **venderlos como parte de los planes**. Los eventos no se inventan: fechas fijas son
fijas, las movibles se calculan y las que dependen de decreto se verifican cada año.

## 1. Eventos de fecha fija

| Fecha | Evento | Qué se vende | Gancho para la plataforma |
|---|---|---|---|
| 1 ene | Año Nuevo | Comida, bebidas sin alcohol, desechables | "Recibe tu comida sin salir" |
| 6 ene | **Día de Reyes** | Juguetes, rosca de reyes, chocolate | **Preventa de juguetes** (alta de productos en diciembre) |
| 2 feb | Día de la Candelaria | Tamales, maíz, atole, velas | Paquete "tamalada" |
| 14 feb | San Valentín | Flores, dulces, regalos, cena | Envío sorpresa con hora programada |
| 24 feb | Día de la Bandera | — | Bajo impacto comercial |
| 8 mar | Día Internacional de la Mujer | Flores, regalos, comidas | Bajo/medio |
| 30 abr | **Día del Niño** | Juguetes, dulces, piñatas | Paquete escolar/fiesta |
| 10 may | **Día de la Madre** | Flores, regalos, comida, pasteles | **El evento más fuerte del año en México** |
| 15 may | Día del Maestro | Regalos, comida | Medio |
| 1–2 nov | **Día de Muertos** | Pan de muerto, flores, velas, comida | Alta demanda de panadería y florería |
| 12 nov | Día del Cartero | — | Bajo |
| 12 dic | **Virgen de Guadalupe** | Flores, velas, comida, antojitos | Muy alto en municipios con tradición |
| 24–25 dic | **Navidad** | Comida, regalos, juguetes, bebidas sin alcohol | **El segundo más fuerte**; preparar desde noviembre |
| 31 dic | Fin de año | Cena, bebidas sin alcohol, desechables | "Última entrega del año" |

## 2. Eventos de fecha movible (calculados, no supuestos)

| Evento | Regla | 2026 | 2027 | 2028 |
|---|---|---|---|---|
| **Carnaval** | 47 días antes de Pascua | 17 feb | 9 feb | 29 feb |
| Jueves Santo | Pascua − 3 días | 2 abr | 25 mar | 13 abr |
| **Viernes Santo / Semana Santa** | Pascua − 2 días | 3 abr (Pascua 5 abr) | 26 mar (Pascua 28 mar) | 14 abr (Pascua 16 abr) |
| **Día de la Familia** | 1.er domingo de marzo | 1 mar | 7 mar | 5 mar |
| **Día del Padre** | 3.er domingo de junio | 21 jun | 20 jun | 18 jun |
| **El Buen Fin** | Por decreto (noviembre) | **13–17 nov** (oficial) | `[VERIFICAR]` | `[VERIFICAR]` |
| Fiestas patronales de Luvianos | Calendario local | `[VERIFICAR]` con el municipio | — | — |

> El Buen Fin 2026 es del **13 al 17 de noviembre** según el sitio oficial. Las fechas de 2027 y
> 2028 se confirman cuando se publique el decreto: no se programan campañas con fechas supuestas.

## 3. Cómo se usa esto en el producto

### a) Calendario configurable por el admin
Cada evento es un **registro** con: nombre, fecha o regla de cálculo, categorías sugeridas,
etiqueta (`NAVIDAD`, `DIA_MADRE`…), y si aplica descuento o paquete. El admin los activa o
desactiva; **se cargan una vez y el sistema calcula las fechas movibles**.

### b) Campañas que el negocio puede armar
- Etiqueta de campaña en el producto (`rebaja_dia_madre`) con vigencia automática.
- Banner en el catálogo: "Especial Día de la Madre: flores y pasteles".
- Cupón con fecha de inicio y fin = fecha del evento.
- Sugerencia automática: 30 días antes, el panel le dice al negocio *"el Día de la Madre es el
  10 de mayo: carga tus productos de flores y pasteles"*.

### c) Cómo se **vende** en los planes (lo que pediste)
| Mecanismo | Qué paga el negocio |
|---|---|
| **Paquete de temporada** (ej. "Navidad") | Cargo único por destacar sus productos en el banner del evento |
| **Prioridad en campaña** | Solo planes Negocio/Pro aparecen en el bloque de campaña (o pagan extra) |
| **Preventa** | El negocio paga por publicar antes del evento (cupo limitado) |
| **Comisión** | No cambia: la comisión siempre es sobre la venta, el evento no la altera |

Regla de transparencia: todo lo que se cobre por campaña se muestra **antes** de activarla, y
nunca se cobra automáticamente por "haber participado".

## 4. Requisitos

| ID | Requisito | Criterio |
|---|---|---|
| RF-P01 | Catálogo de eventos cargado | El admin ve todos los eventos del año con sus fechas |
| RF-P02 | Fechas movibles calculadas | Carnaval, Semana Santa, Día del Padre y Día de la Familia se calculan por año |
| RF-P03 | Campañas con vigencia | Un producto o cupón se activa/desactiva automáticamente en la fecha |
| RF-P04 | Aviso al negocio | 30 días antes del evento, aviso en el panel con categorías sugeridas |
| RF-P05 | Paquete de temporada | Se puede cobrar por participar; se muestra el costo antes de activar |
| RF-P06 | Reporte por evento | Ventas por campaña/evento para saber qué funciona en Luvianos |

## 5. Pendientes de este tema

- Confirmar **fiestas patronales de Luvianos** y las ferias locales (son el evento más rentable
  de un municipio rural y no aparecen en calendarios nacionales).
- Confirmar fechas de Buen Fin 2027/2028 cuando se publiquen.
- Decidir si el paquete de temporada es cargo único o se incluye en los planes altos.

## 🗣️ Comentarios del dueño

> «hay que buscar todos los eventos del año… para venderlos en los planes»

## 🤖 Respuesta del agente (Hermes)

Aplicado: eventos fijos y movibles calculados (§1–§2), y el modelo de datos y cobro en el doc 29 §3 (campañas, cupones, paquete de temporada).

## 📌 Pendientes para cerrar este documento

- [ ] Fiestas patronales de Luvianos.
- [ ] Fechas oficiales de Buen Fin 2027 y 2028.

---

## 6. Precio de evento por artículo (configurable por suscripción)

Petición del dueño: *"debería poder tener una carga de artículos para un evento del año, de los
artículos que ya tiene, pero con un precio especial, ya sea más caro o más barato según el evento
activo; debería mostrar el precio de la campaña; y mostrar un recordatorio a cada negocio con
anticipación si tiene la suscripción correspondiente; y en el curso del evento mostrar publicidad
sobre el evento"*.

### 6.1 Cómo funciona el precio de evento

Tabla `precio_evento`:

```
precio_evento (id, evento_id, articulo_id, precio, moneda, prioridad, creado_por, creado_en)
```

| Regla | Detalle |
|---|---|
| Se carga **por artículo**, no por producto | Cada presentación puede tener su precio de evento |
| El precio puede **subir o bajar** | Ej. Navidad: sube el pavo; Día del Niño: bajan los dulces |
| Vigencia automática | Aplica **solo** entre las fechas del evento; fuera de ellas vuelve el precio normal |
| Qué ve el cliente | Precio normal **tachado** + precio de campaña + etiqueta *"Especial Día de la Madre"* |
| Prioridad | Si dos eventos se traslapan, gana el de mayor prioridad (ej. Navidad sobre Buen Fin) |
| Comisión | Se calcula sobre el **precio efectivamente cobrado** (el de campaña), no sobre el de lista |
| Stock | No cambia: si se agota, se agota (no se permite sobrevender por campaña) |
| Historial | El precio de campaña queda guardado en el pedido: si mañana cambia, el cliente pagó lo que vio |

**Regla de honestidad:** el precio de campaña **no puede ser más alto que el precio de lista y
anunciarse como "oferta"**. Si sube, se llama "precio de temporada" y se muestra sin el tachado. Nunca
se simula un descuento falso (es práctica prohibida por PROFECO).

### 6.2 Qué desbloquea cada plan (configurable por suscripción)

`[PROPUESTA — los números se aprueban con la decisión 43]`

| Función de campaña | Gratis | Básico | Negocio | Pro |
|---|---|---|---|---|
| Ver el calendario de eventos | ✅ | ✅ | ✅ | ✅ |
| **Recordatorio anticipado** (30/15/7 días) | Solo 7 días | 15 y 7 días | ✅ los tres | ✅ los tres + WhatsApp opcional |
| **Cargar precio de evento** por artículo | ❌ | hasta 10 | hasta 50 | ilimitado |
| **Aparecer en el banner del evento** | ❌ | ❌ | ✅ | ✅ y primero |
| **Publicidad del evento** (bloque destacado en la app) | ❌ | ❌ | ✅ | ✅ destacado + primero en búsqueda |
| Paquete de temporada | Se compra | Se compra | **1 incluido** | **2 incluidos** |
| Reporte de ventas del evento | ❌ | ✅ | ✅ | ✅ con comparación contra el año anterior |

Todo se muestra **antes** de activar la campaña, y nunca se cobra automáticamente por "haber
participado".

### 6.3 Recordatorios: cuándo y a quién

| Cuándo | A quién | Qué dice |
|---|---|---|
| **30 días antes** | Planes Negocio y Pro | "El Día de la Madre es el 10 de mayo: carga tus precios de evento (te faltan 8 productos con precio)" |
| **15 días antes** | Básico, Negocio y Pro | "Ya viene el Día de la Madre: 5 productos sin precio de campaña" |
| **7 días antes** | Todos (incluido Gratis) | "Faltan 7 días: aquí está la lista de tus productos sin precio de evento" |
| **Durante el evento** | Todos | La app muestra el bloque del evento a los clientes; el negocio ve cómo va (ventas, productos más vistos) |

El recordatorio **no** se manda si el negocio ya cargó todo: nadie quiere avisos inútiles.

### 6.4 Publicidad durante el evento

- **Banner del evento** en la portada del catálogo (con los negocios que sí cargaron precios).
- **Bloque "Especial de temporada"** en la búsqueda, marcado como publicidad para que no se confunda
  con resultados normales.
- El negocio que **no cargó** precios de evento no aparece en el bloque (no se le puede promocionar
  algo que quedó con precio viejo).
- Se apaga solo al terminar el evento.

## 7. Expo Feria Luvianos: la fecha local más importante (verificada)

`[VERIFICADO]` **Expo Feria Luvianos 2026: del 12 al 20 de diciembre**, en la cabecera municipal, con
jaripeos, bailes populares, exposición ganadera y juegos mecánicos.

Fuentes: prensa de El Heraldo de México (Edomex) y el sitio de ferias `dondehayferia.com`, que
coinciden en las fechas de 2026.

Consecuencias para la plataforma:

| Qué | Cómo se usa |
|---|---|
| **Por qué importa** | Es el evento con más gente en el municipio: comida, bebidas, dulces, juguetes, artesanías y **todo lo que se olvida en casa** |
| Cuándo preparar | Campaña de carga de precios desde el **12 de noviembre** |
| Traslape | Coincide con la Virgen de Guadalupe (12 dic) y con la antesala de Navidad: **es el pico del año** |
| Logística | Se espera más volumen del normal: **revisar capacidad de la moto y tiempos** antes de prometer entregas el mismo día |
| Advertencia | Las fechas **pueden cambiar cada año** por decisión del ayuntamiento: hay que confirmar antes de publicar la campaña |

**Nota de honestidad:** la fecha de 2026 está verificada en dos fuentes; **las fiestas patronales
religiosas exactas** (el santo patrono y las peregrinaciones) **no las pude verificar** en fuentes
oficiales: hay que preguntarlas en el ayuntamiento o en la parroquia.

## 🗣️ Comentarios del dueño (ronda 2)

**«Sería configurable por suscripción: cargar artículos con precio especial para un evento (más caro o
más barato), mostrar el precio de campaña, recordatorio anticipado si tiene la suscripción
correspondiente, y en curso del evento mostrar publicidad.»**
→ Aplicado en **§6**: tabla `precio_evento` por artículo con vigencia automática (§6.1), tabla de qué
desbloquea cada plan (§6.2), recordatorios a 30/15/7 días según plan (§6.3) y publicidad del evento
(§6.4). Y en **§7** quedó verificada la **Expo Feria Luvianos (12–20 de diciembre)**.

## 📌 Pendientes para cerrar este documento

- [ ] Aprobar la tabla de qué incluye cada plan en campañas (§6.2) — va con la **decisión 43**.
- [ ] Confirmar con el ayuntamiento las **fechas de la feria de cada año** y las **fiestas patronales
      religiosas**.
- [ ] Confirmar fechas oficiales de **Buen Fin 2027 y 2028** cuando se publiquen.

**Estado: ✅ CERRADO** (visto bueno final pendiente) — lo pendiente es de calendario externo, no de
diseño.
