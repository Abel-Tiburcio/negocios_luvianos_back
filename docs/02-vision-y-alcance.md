# 02 — Visión y alcance

**Estado:** ✅ **CERRADO** (04-12-2026) — **visto bueno final pendiente** (el dueño revisará todo al terminar).

## 1. Problema

En un municipio, los negocios pequeños venden por WhatsApp y Facebook: sin catálogo
ordenado, sin control de pedidos, sin forma de cobrar a distancia y sin reparto confiable.
El cliente, por su lado, no sabe quién vende qué ni si le van a cumplir.

## 1 bis. Identidad del proyecto

| Dato | Valor |
|---|---|
| Nombre | **Ruta Luvianos** |
| Dominio principal | `rutaluvianos.com` (sin guion, confirmado libre en Verisign) |
| Dominio de respaldo | `ruta-luvianos.com` (libre también; se compra y redirige al principal) |
| Mercado inicial | Luvianos, Estado de México |
| Por qué sin guion | El guion se pierde al dictarlo por teléfono o WhatsApp; "rutaluvianos" se dice de corrido |

## 2. Propuesta de valor

| Para | Valor |
|---|---|
| Negocio | Catálogo propio en minutos, pedidos ordenados, cobro en línea, reparto dentro de la plataforma, reputación que le trae clientes |
| Cliente | Un solo lugar para pedir de varios negocios, precios claros, entrega con código de confirmación, calificación real |
| Administrador (tú) | Suscripciones recurrentes + ingreso por envío + datos de qué se vende y dónde |

## 3. Modelo del negocio en una frase

> La plataforma es **intermediaria** de los productos de terceros; el **negocio del dueño es un
> inquilino más** (integrado por **API REST** con su propia key y su propia mensualidad).
> Dicho de otro modo: la plataforma **además vende**, pero como un vendedor sujeto a las mismas
> reglas, no con privilegios.
> productos propios; el negocio paga una **mensualidad por plan** (con envíos incluidos
> según zona y límite mensual); el envío adicional se paga por entrega; el cliente paga
> producto + envío; la plataforma retiene el pago hasta confirmar la entrega.
> La **visibilidad en el listado** se puede mejorar pagando más plan, siempre que la
> reputación esté por encima del piso exigido.

## 4. Alcance del MVP (lo que SÍ)

- Registro de usuarios con teléfono verificado y roles (comprador / dueño de negocio). aqui vamos a iniciar con validar el correo no? que es gratis, lo de telefono con whats lo dejamos al final
- Alta de negocio: datos, ubicación en mapa, horario, zonas donde entrega.
- Catálogo con **categorías y atributos por categoría**, imágenes, precio, descuento,
  stock, peso y dimensiones (para saber si se puede enviar).
- Búsqueda con filtros por categoría y atributos, orden por precio/cercanía/calificación.
- Carrito y pedido: **un pedido = un negocio**; si el carrito tiene productos de dos negocios, son dos pedidos (decisión D3 en doc 14; texto corregido en la decisión 216).
- Envío: cálculo por zona, límites de peso/volumen, ventanas de entrega.
- Pago: transferencia para todos y efectivo contra entrega **solo para quien se lo ganó** (decisión 215; doc 09 §1); tarjeta en la fase 2 del producto, después del MVP.
- **Código de entrega (OTP)** obligatorio para cerrar el pedido.
- Calificación mutua y comentarios.
- Panel del negocio: pedidos, productos, límites del plan.
- Panel del administrador: negocios, zonas, planes, pedidos, reportes básicos.
- Bot de ayuda **con cupo de mensajes** y salida a filtros normales.
- Aviso de privacidad, términos y condiciones, y registro de consentimientos.
- aqui un ojo porque nosotros como dueños de la plataforma podemos dar una promocion para que el vendedor pueda comprar una mebresia mas barata igual que los demas eventos del año pero aqui es el admin para los vendedores y aparte cada vendedor puede dar esas promociones segun el evento del año pero todo debe ser configurable falta llegar aya
## 4 bis. Varios negocios por dueño y límites geográficos

- Un mismo dueño puede tener **varios negocios**, incluso **en la misma localidad** (misma
  bodega, distintos giros o marcas). Cada uno es un inquilino con su propio plan y su propio
  catálogo.
- **La cobertura es solo del municipio piloto (Luvianos)**. Un negocio en **otro municipio** no
  tiene envíos de la plataforma: no se puede cubrir desde acá.
- Para otros municipios se puede **buscar un tercero que reparta y pagarle** (subcontratación),
  pero eso es un modelo operativo distinto y se decide cuando exista demanda real.
  Si claro puede tener mas de 1 negocio a la mejor 1 es de venta de flores y otro en otro lugar pero en la misma localidad de pasteles peor al final es el mismo duelño pero diferentes lugares de negocio a la mejor el mism nombre para ambos o todos o diferentes tomarlo en cuenta

## 5. Fuera del MVP (explícito)

- Apps nativas Android/iOS (primero PWA/web responsive). porque quedarian fuera
- Venta de **medicamentos, alcohol, tabaco** o cualquier producto regulado **sin permiso** (se
  abren cuando el negocio acredite licencia; ver `05-catalogo-y-categorias.md` §4 bis).
- Rutas optimizadas con algoritmo, rastreo en tiempo real del repartidor.
- Suscripciones con cobro automático recurrente a tarjeta (se puede empezar con
  transferencia/recordatorio y automatizar después).
- Multi-idioma, multi-moneda, multi-país.
- Facturación automática al cliente final (CFDI por pedido) al inicio; sí facturación de
  las mensualidades de los negocios.
- Recomendaciones con machine learning, cupones complejos, programa de puntos.
- **Fletes con vehículos mayores** (documentado en `22-fletes-y-transportistas.md`, se construye en fase 2).
- Marketplace de repartidores independientes con subasta de envíos. este no lo entendi y ademas querria que fuera tener todos los repartidores y avisarles cuando exista algun viaje pues avisas y ver con cual me conviene hacer el viaje e igual pues calificar a los fletes o llevan el flete y ademas al cliente como tal con recordatorios algo asi califica al cliente o caliica al vendedor

## 6. Métricas de éxito del MVP

| Métrica | Meta inicial sugerida [EJEMPLO] |
|---|---|
| Negocios activos con al menos 5 productos | 10 en el mes 2 |
| Pedidos entregados por semana | 30 en el mes 2 |
| Entregas fallidas | < 8% |
| Tiempo de alta de un negocio (con ayuda) | < 30 min |
| Ticket promedio | Medirlo, no fijarlo antes |
| Costo real por entrega | Medirlo con 20 entregas |
me gusta

## 7. Principios de diseño del producto

1. **El teléfono primero**: la mayoría de los clientes entrará desde el celular.

2. **Sin fricción para el negocio**: si el alta tarda más de media hora, no lo usan.
3. **Nada se entrega sin código**: la confianza es la moneda de la plataforma.
4. **Todo límite es visible**: el negocio debe saber cuántos productos y envíos le quedan. correcto
5. **Los datos del cliente se piden una vez y se usan poco**: minimización desde el diseño. correcto
6. **La reputación no se compra**: pagar más da prioridad en el listado, pero una calificación. correcto
   por debajo del piso excluye el impulso. Se muestra la etiqueta "Promocionado".
7. **Todo límite se puede configurar**: envíos incluidos, peso máximo, zonas y planes son
   datos administrables, no valores escritos en el código. ojo aqui esto lo administra el administrador solo el administrador y nadie puede eliminar el administrador
8. **La cobertura se ve antes de comprar**: si no llegas a su colonia, el cliente lo sabe en
   la primera pantalla y puede dejar su contacto para cuando llegues. si es correcto pero con los datos anteriores que le pase para que sea mas precisa o el repartidor de mas rapido ya te la coemnte solo falto un cmpo de descripcion al final

---

## 🗣️ Comentarios del dueño

> «yo quiero usar microservicios desde el inicio»

## 🤖 Respuesta del agente (Hermes)

Arquitectura cambiada a microservicios: vive en el doc 27. El **alcance del MVP no cambia**; cambia cómo se construye (servicios, entornos, k3s) y el costo de infraestructura (VPS de 8 GB).

## 📌 Pendientes para cerrar este documento

- [ ] Confirmar que el alcance del MVP sigue siendo el mismo con microservicios.

---

## 🗣️ Comentarios del dueño (ronda 2)

> «porque queda fuera?» · «esta me parce bien y explicar porque no se podria hacer recurrente?» · «si solo es aqui en Mexico no seria necesario o si?»
> «Esto si podria ser pero vemos que necesitamos y como se haria?» · «porque quedaria fuera, me gusta? ademas quiero tener como graficas o no recuerdo el nonmbre pero es para ir viendo que se vende mas, quien vende mas etc o eso no?» · «porque queda fuera si habiamos quedado que yo como admin o dueño de la plataforma lo podia agarrar y ya ese dinero seria de la plataforma?»

## 🤖 Respuesta del agente

**Rutas optimizadas y rastreo en tiempo real — por qué fuera del MVP:** no es que no sirvan, es
que cuestan mucho para 1 repartidor. Un optimizador de rutas necesita mapas de tráfico, cálculo
de matrices de distancia y prueba real; el rastreo continuo consume batería y datos del celular
y obliga a una app nativa. El sistema **sí** guarda ruta sugerida, estados y hoja de ruta (doc 08
§7 bis). Se agregan en fase 2–3, cuando haya varios repartidores.

**Cobro recurrente — sí se puede; va en fase 2** porque necesita pasarela con suscripciones,
tokenización de tarjeta y manejo de rechazos. Al inicio: transferencia + recordatorio, que además
te enseña cuántos pagan tarde. El modelo de datos ya tiene `renovacion_automatica` (doc 06).

**Multi-idioma / multi-moneda / multi-país:** si solo es México, **no es necesario**. Aun así el
sistema guarda `moneda` y `zona horaria` por configuración, así que abrir otro municipio no exige
rehacer nada; abrir otro país sí.

**Facturación al cliente final:** sí es posible. Se hace con un PAC (doc 24) y hay que decidir
**quién factura**: si el negocio vende, él emite; si la plataforma vende o factura por cuenta del
negocio, emite ella (doc 21). Va en fase 2, cuando haya quien la pida.

**Recomendaciones con ML, cupones complejos y puntos:** ML necesita datos que aún no existen
(con 10 negocios no hay con qué aprender). Pero **cupones simples sí están** (doc 29 §3) y
**gráficas/reportes sí están desde el inicio**: qué se vende más, quién vende más, ticket
promedio, entregas fallidas (doc 04 módulo I). Eso es lo que pediste con "gráficas".

**Fletes fuera del MVP:** no hay prohibición. Como **admin puedes tomar un flete desde el día 1
a mano** (lo cotizas, lo cobras y lo registras). Lo que se deja para fase 2 es el **módulo** para
que otros transportistas tomen viajes solos. Así no pierdes el ingreso, solo no lo automatizas.

## 📌 Pendientes para cerrar

- [ ] Decidir si el cobro recurrente entra en fase 2 o fase 3.
- [ ] Confirmar qué reportes/gráficas quieres ver en el panel desde el primer día.

---

## 🗣️ Comentarios del dueño (ronda 3)

> 1) «me parece bien.» *(sobre las categorías reguladas)*
> 2) «Sí, la mayoría entrará con su celular, entonces necesito que quede responsivo para todos los
> celulares, un responsive bien hecho.»
> 3) «Pues por eso quería usar Kafka: uno para enviar los datos, decirle al usuario "ya quedó, los
> datos están validando, cuando quede listo enviaremos".»
> 4) «correcto» *(dos veces: nada se entrega sin código / todo límite visible)*

## 🤖 Respuesta del agente

**1) Categorías reguladas:** confirmado, quedan cerradas hasta permiso.

**2) Responsive:** de acuerdo, y no basta con "que se vea": se prueba en celulares reales de gama
baja (Android de 2 GB de RAM) y en pantallas de 5". Se agrega como requisito obligatorio
(RF-V01) con criterios medibles: sin scroll horizontal, botones de al menos 44 px, texto legible
sin zoom, y carga en < 5 s en 3G.

**3) Kafka — aquí hay que separar dos cosas.** Lo que describes ("ya quedó, estamos validando,
cuando esté listo te avisamos") **no es Kafka**: es una **cola de trabajo con estados**. Y ya está
resuelto sin Kafka:

| Lo que quieres | Cómo se hace | Kafka |
|---|---|---|
| "Recibí tus datos, los estoy validando" | Se guarda la tarea en tabla `trabajo` con estado `PENDIENTE` | No hace falta |
| Un proceso que los valida en segundo plano | Un *worker* (`@Scheduled`) toma las tareas pendientes | No hace falta |
| Avisar al usuario cuando termine | Notificación + estado visible en la app | No hace falta |
| Que **otro sistema** se entere (P1 ↔ P2) | **Webhook firmado** con reintentos | No hace falta |

Kafka entra cuando hay **muchos servicios** y **mucho volumen**; ahí sí es el tubo correcto. Con
un municipio y 6 servicios, la tabla + worker + webhooks hacen el mismo trabajo con menos piezas
que mantener (doc 23 §5). Se queda anotado en la lista "revisar después" con su disparador.

**4) Los dos "correcto":** registrados.

## 📌 Pendientes para cerrar

- [ ] Confirmar si el aviso de "estamos validando" va por correo o solo dentro de la app.
- [ ] Definir los celulares de prueba del responsive (marca/modelo).

---

## ✅ Cierre del documento (04-12-2026)

Cerrado con los valores acordados. **Pendiente tu visto bueno final** cuando terminemos de revisar
todos los documentos.


| Pendiente | Valor cerrado |
|---|---|
| Aviso "estamos validando" | **Correo + aviso dentro de la app** |
| Celulares de prueba | Un **Android de gama baja (2 GB)** y un **iPhone chico** (modelos se definen al comprar; se prueban los dos) |

**Estado: ✅ CERRADO** (con visto bueno final pendiente).
