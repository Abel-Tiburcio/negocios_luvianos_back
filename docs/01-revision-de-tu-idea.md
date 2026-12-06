# 01 — Revisión de tu idea

**Estado:** ✅ **CERRADO** (04-12-2026) — **visto bueno final pendiente** (el dueño revisará todo al terminar).

Lo que pediste (resumen fiel), lo que **falta**, lo que **se contradice**, y las mejoras que
propongo. Nada de esto es código todavía: es la conversación antes de construir.

---

## 1. Lo que pediste, ordenado

**Producto.** Plataforma donde negocios locales publican productos y clientes los piden a
domicilio. Filtro por categoría (medicina, juguetes, comida, refrescos…). Cada categoría
tiene sus propios campos (un juguete: marca, precio, descuento, promoción, descripción;
la comida: otros distintos).

**Bot.** Un chatbot que ayuda al cliente a encontrar lo que necesita y a aplicar filtros.
Límite de mensajes: ~10 para el cliente nuevo, ~20/día o 50/día según plan; al agotarse se
avisa al cliente y se le informa que una persona continúa la búsqueda.

**Roles.** Cliente/comprador (que puede ser también dueño de negocio) y administrador.

**Cobro.** Mensualidad al dueño (ejemplo: 300 pesos/mes con 10 productos gratis), con
límites de stock, de envíos y de peso por producto. Envíos incluidos hasta cierto número;
más envíos = más pago. Más zona = más caro el plan.

**Envío.** Zonas configuradas por el administrador. Código de entrega (si no se da el
código, no se entrega). Verificación del producto antes de enviar. Mapa para ubicar
negocio y cliente. Calificación mutua (cliente↔dueño↔producto) con degradación por
incumplimiento.


**Pagos.** Tarjeta, transferencia o efectivo. Necesidad de proteger al vendedor del cliente
que no paga (algo pequeño).

**Técnico.** Java 21 + Spring Boot (Security, OAuth2, JWT), JPA, Angular, apps Android y
Apple, SQL Server/MySQL/Oracle, Docker, K8s, VPS. Clean code, hexagonal, patrones de diseño.
README + `claude.md`.

**Legal.** "Buscar toda la información para tener nuestra aplicación bien en México".

---

## 2. Lo que falta (huecos que te van a doler si no se definen hoy)

Ordenados por impacto, no por dificultad.

| # | Hueco | Por qué importa |
|---|---|---|
| H1 | **El reparto no es software, es operación** | Cobrar 300/mes *e incluir envíos* puede dar pérdida en cada pedido. Hay que separar "suscripción" de "envío".
| H2 | **Multi-negocio vs. una base por negocio** | Una BD por negocio (Oracle/Docker por cliente) no escala ni en costo ni en mantenimiento. Se resuelve con multi-inquilino (una base, datos aislados).
| H3 | **Quién es el vendedor legal** | ¿La plataforma vende (y responde ante PROFECO) o solo intermedia? Cambia contratos, facturación y responsabilidad.
| H4 | **Estados del pedido** | No hay máquina de estados: creado → pagado → preparado → asignado → en ruta → entregado → cerrado / cancelado / devuelto. Sin eso no hay código posible. |
| H5 | **Devoluciones y garantía** | La ley mexicana da derecho de retracto de 5 días hábiles en compras a distancia y garantía mínima de 90 días. Hay que modelarlo. |
| H6 | **Verificación de identidad real** | Dices "que sean personas reales". Falta definir **cómo**: teléfono verificado, INE, CURP, comprobante de domicilio. Y ojo: la INE contiene datos personales sensibles.
| H7 | **Repartidores: riesgo laboral** | Desde la reforma de 2025, si un repartidor genera al menos un salario mínimo mensual en la plataforma hay relación laboral (IMSS, Infonavit, aguinaldo). Esto puede cambiar por completo el costo por envío.
| H8 | **Facturación** | Si vendes en México necesitas CFDI 4.0 y ver si aplican retenciones de plataforma digital.
| H9 | **Método de pago contra entrega** | Efectivo = riesgo de no pago y de robo al repartidor. Falta límite de monto y política.
| H10 | **Notificaciones** | ¿Push, SMS, WhatsApp, correo? Cada canal cuesta distinto (WhatsApp Business API no es gratis).
| H11 | **Inventario y variantes** | Un refresco tiene sabor y tamaño; una comida tiene porciones. Falta variantes + stock por variante, no solo por producto. *(Terminología corregida: hoy se llama **artículos**.)*
| H12 | **Horarios y disponibilidad** | Negocio cerrado, producto agotado, zona sin repartidor disponible.
| H13 | **Categorías sensibles** | "Medicina" no es una categoría más: la venta de medicamentos está regulada (COFEPRIS). Recomiendo **no** abrirla en el MVP.
| H14 | **Resolución de disputas** | Si el cliente dice "no llegó" y el repartidor dice "sí entregué", ¿quién gana? Falta evidencia (foto, OTP, GPS).
| H15 | **Soporte y SLA** | Quién contesta, en qué horario, con qué promesa de respuesta.
| H16 | **Analítica** | Sin métricas (pedidos, ticket promedio, entregas fallidas) no vas a poder fijar precios.

---

## 3. Contradicciones o decisiones que chocan

| # | Lo que dijiste | El problema | Propuesta |
|---|---|---|---|
| C1 | "Darle una base de datos solo para su negocio (Docker con Oracle)" | Costo y operación imposibles con muchos negocios; Oracle por cliente no es viable. | Una sola BD PostgreSQL multi-inquilino, con aislamiento por negocio (RLS). Ver doc 06.
| C2 | "Precio descuento y precio promoción por producto" | Dos campos fijos no alcanzan (promociones con fecha, mayoreo, cupones). | Tabla de precios con vigencia + tabla de promociones.
| C3 | "Cliente puede ser dueño y cliente" | Un mismo usuario con dos roles y **datos fiscales distintos** (persona física vs. negocio). | Un usuario, varios "perfiles": comprador y N negocios.
| C4 | "Cobrar 300/mes e incluir algunos envíos" | Si el envío cuesta más que la mensualidad, pierdes dinero en cada entrega. | Mensualidad = software; envío = precio por zona + paquete de envíos.
| C5 | "Bot con 10 mensajes" | Un bot que responde "no encontré nada" puede consumir los 10 mensajes en 2 minutos. | Contar mensajes al **usuario que pregunta**, no al bot; y dar salida a búsqueda por filtros sin gastar mensajes.
| C6 | "Calificación al dueño y al producto" | Sin reglas antirepresalia (el dueño califica al cliente según si lo califican) el sistema se corrompe. | Doble ciego 14 días + reglas de baja automática + apelación.
| C7 | Apps Android y Apple desde el día 1 | Duplica costo y triplica tiempo de MVP. | MVP: web responsive (Angular) + PWA; apps nativas cuando haya tracción. |
| C8 | "K8s" desde el inicio | Un VPS con Docker Compose aguanta el MVP de sobra. | Docker Compose en VPS; K8s solo cuando haya más de un nodo/nodos reales.

---

## 4. Mejoras que propongo (lo que "podemos usar para mejorarlo")

1. **Separar el producto en dos servicios** (catálogo/pedidos y reparto). Permite vender el
   software sin reparto, y el reparto como extra. Ver doc 07.
2. **Modelo de atributos por categoría** (plantilla + atributos comunes). Es exactamente lo
   que pediste, pero sin crear 40 tablas: cada categoría define su "esquema" de campos y el
   producto guarda sus valores validados. Ver doc 05.
3. **Búsqueda por filtros primero, bot después.** El bot debe *usar* los filtros, no
   reemplazarlos. Así el límite de mensajes no arruina la experiencia.
4. **Código de entrega (OTP) + foto + GPS** como prueba de entrega. Resuelve H14 y protege
   al repartidor.
5. **Reputación bidireccional con doble ciego** y umbrales automáticos (baja de zona,
   suspensión temporal, revisión manual).
6. **Pago retenido (escrow) hasta confirmar entrega.** Protege al cliente y al dueño; se
   libera al validar el OTP.
7. **Zonas por geocerca + CP/colonia**, no "radio de km": es como realmente se reparte en
   México y evita prometer entregas imposibles.
8. **Reglas de "qué se puede enviar"**: peso, volumen, frágil, refrigerado, prohibido
   (medicamentos controlados, alcohol sin permiso, etc.), validadas en el alta del producto.
9. **Panel de administrador con métricas desde el día 1** (pedidos, ticket, entregas
   fallidas, costo por entrega) para poder calcular precios con datos reales.
10. **Modo "catálogo sin pago en línea"** al inicio (pedido + pago contra entrega o
    transferencia), y tarjeta después: reduce el tiempo al primer cliente real.
11. **PWA con GPS para repartidor** antes de app nativa; si se necesita rastreo en segundo
    plano real, ahí sí app nativa.
12. **Nombre y marca antes del código**: afecta dominio, correo, contratos y facturación.

---

## 5. Riesgos que debes conocer antes de invertir tiempo

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Costo real del envío mayor al precio cobrado | Pérdida por pedido | Medir 20 entregas reales antes de fijar precios |
| Reforma laboral de plataformas (2025) | Ser "patrón" de repartidores | Subcontratar mensajería local o modelo con tope de ingresos (revisar con abogado) |
| Venta de productos regulados (medicina, alcohol, tabaco) | Multas, clausura | Excluir en MVP; lista de categorías prohibidas |
| Datos personales mal manejados (INE, ubicación) | Sanciones de la nueva autoridad | Aviso de privacidad + minimización de datos (doc 11) |
| Fraude con tarjeta / contracargos | Pérdida de dinero y de la cuenta de la pasarela | Pasarela con 3D Secure, límites, escrow, KYC |
| Que el negocio no tenga productos buenos | Plataforma vacía | Piloto con 10–20 negocios elegidos a mano |

---

## 6. Lo que necesito de ti para avanzar

Está todo en `14-decisiones-pendientes.md`, pero en corto:

1. ¿La plataforma **vende** o **intermedia**? (define contratos y responsabilidad)
2. ¿El reparto lo haces **tú** o un **tercero**?
3. ¿Municipio piloto y cuántos negocios para arrancar?
4. ¿Hay presupuesto mensual para infraestructura, dominio, pasarela, bot y soporte?
5. ¿Nombre del proyecto? (aunque sea provisional)

---

## 🗣️ Comentarios del dueño

> «falta como va a quedar los permisos, roles, configuraciones… como quedará la base… y no vi nada sobre campañas o fechas especiales»

## 🤖 Respuesta del agente (Hermes)

Cubierto: permisos y configuración en el doc 29 (§1 y §2), base de datos en el 06 + tablas nuevas del 29, y campañas en el 19 (calendario) + 29 §3 (modelo de datos y cobro).

## 📌 Pendientes para cerrar este documento

- [ ] Revisar el doc 01 y marcar qué huecos siguen abiertos para ti.

---

## 🗣️ Comentarios del dueño (ronda 2)

> 1) «aqui no seria algo asi de estoy buscando algo para comer y el bot busca las categorias y ya con las categorias puede validar que negocios venden comida ahi si los bnegocios van a ser por primero los que paguen mas y al final los que sean gratis o menor pago no?»
> 2) «me parece bien y ese dinero a quien le quedaria?»
> 3) «tambien tiene que poder el vendedir generar su pedido por ejemplo un cliente hace un pedido en algun negocio y el negocio lo parta y dice paso al rato a als 3 por poner ejemplo y pasa pero puede que no pasa entonces ahi el cliente esta perdiendo puntos porque puede que llegue a un punto en el que el cliente ya no pueda. reconozca que pues no queda bien aunque ahiga pagado entiendes?»

## 🤖 Respuesta del agente

**1) El bot y las categorías.** Sí, exactamente: el bot traduce la frase a **categorías** ("algo
para comer" → Comida preparada + Botanas) y con eso filtra los **negocios que venden esas
categorías**. El orden entre esos negocios ya está definido: `score = reputación × (1 + boost)`
—pagan más, salen antes, **pero nunca por encima de uno mal calificado**— y con etiqueta
"Promocionado" (doc 07 §8 y doc 04 módulo K).

**2) ¿A quién le queda el dinero retenido?** Al **negocio**. La plataforma solo lo **custodia**
en la cuenta concentradora: no es su ingreso ni puede usarlo. Se libera al validar el OTP +
evidencia; si hay disputa se congela; si se cancela, se reembolsa al cliente. Lo único que se
descuenta es la comisión, y eso ocurre **al liberar** (doc 09 §2).

**3) El negocio aparta y el cliente no llega.** Caso real de un pueblo. Regla propuesta:
- Se marca `FALLIDO` **por causa del cliente** solo si el negocio esperó la ventana completa y hay
  evidencia (hora, aviso en la app).
- **Primera vez: aviso**, no sanción. Reincidencia (2–3): restricción y pérdida del efectivo.
- Si el negocio cambió la hora o cerró antes, la causa es **del negocio** y afecta su reputación.
- Si el cliente avisó dentro de la ventana, no hay incidente.

## 📌 Pendientes para cerrar

- [ ] Confirmar cuántos no-show permiten antes de restringir (propuesta: 1 aviso, 3 restricción).

---

## 🗣️ Comentarios del dueño (ronda 3 — los 26 comentarios de las tablas)

> Se movieron aquí desde el cuerpo del documento. Cada uno con su respuesta y su estado:
> ✅ resuelto · 🟡 pendiente · 🔴 decisión abierta.

| # | Comentario | Respuesta | Estado |
|---|---|---|---|
| 1 | «aqui hace falta mas calificaciones, ejemplo para el dueño del negocio para el producto del dueño, para el cliente y para el repartidor» | Sí, faltaban dos: **repartidor** y **producto del dueño**. Queda: se califica negocio, producto, cliente y repartidor (doc 10 §5; doc 04 RF-H01/H02 + RF-H07 nuevo). | ✅ Resuelto |
| 2 | «si por eso deberiamos cobrarlo en la mensualidad, porque recuerda hay una mensulidad que seria gratis con 5 envios y en la plataofrma solo 10 productos o stock 10 /» | El plan gratis lleva **5 envíos solo el primer mes** y 10 productos / 10 unidades de stock (doc 07 §11). Ojo: esos 5 envíos te cuestan ~$100 de gasolina → es marketing, no ingreso. | ✅ Decidido |
| 3 | «aqui no entendi a que se refiere con esto /» | **Multi-inquilino** = una sola base de datos, con un campo `negocio_id` en cada tabla y una regla en la propia base que impide ver datos de otro negocio (RLS). Es un edificio con departamentos y llave propia, **no** una casa por inquilino. Doc 06 §1. | ✅ Explicado |
| 4 | «aqui sigo sin entender /» | **Intermediario** = tú acercas a las partes; si el cliente reclama, responde el **negocio** y tú ayudas a resolver. **Vendedor** = la plataforma vende y responde ella ante PROFECO. Elegiste **intermediaria** (doc 02 y 21). | ✅ Decidido |
| 5 | «Si es justo como lo quiero porque seran datos del negocio y los datos del dueño no y porque mencionas datos sencibles? no se pueden pedir o que?/» | **Datos sensibles** son los que revelan salud, origen étnico, religión, opiniones políticas, preferencia sexual o datos biométricos. La **INE no es sensible por sí misma**, pero contiene datos personales y su foto permite suplantación: se pide **una vez**, se guarda el **resultado** (verificado sí/no), no la imagen. Sí se pueden pedir, con aviso de privacidad y consentimiento (doc 11). | ✅ Explicado |
| 6 | «pero aqui no ves que vamos iniciando como le podemos hacer? /» | Al inicio **no aplica**: el riesgo laboral nace cuando hay repartidores que ganan al menos un salario mínimo en la plataforma. Mientras repartas tú, eres el dueño. Cuando crezcas: subcontratar mensajería o contratar formalmente (doc 08 §9). | ✅ Resuelto |
| 7 | «ya habias dicho que con los reportes podiamos validar que no era de nosotros /» | Los reportes **no bastan** para el SAT: hacen falta **CFDI + contrato + transferencias + registro de pedidos**. Los reportes son tu prueba interna; el CFDI es la prueba fiscal (doc 21 §2 quinquies). | ✅ Aclarado |
| 8 | «hay que irlas buscadno para ver cual nos conviene e igual te digo que sea pagos con tarjeta y transferencia y en la aplicacion tanto con el dueño como del negocio poner un campo que sea para transferencia el…» | Sí a los dos: hay que **cotizar la tabla vigente** de la pasarela, y se agrega un campo de **referencia/ID de transferencia** con comprobante, visible para cliente y negocio, con validación manual al inicio (doc 04 RF-G14 nuevo). | 🟡 Nueva decisión + requisito |
| 9 | «hay que ver los precios, pero yo voy mas por correo en lugar de whatss de momento porque en whats si cobra y en correo lo podemos usar nosotros con el dominio que compremos no? /» | Correcto: **correo con tu dominio** en vez de WhatsApp al inicio. Requiere SPF/DKIM/DMARC y un proveedor transaccional; nunca enviar desde el VPS (doc 25 §1). | ✅ Decidido |
| 10 | «esto hay que revisarlo bien para saber como quedaria bien, junto con los eventos que salen en el año porque aun no veo nada de eso al momento. /» | Variantes en doc 05 y 06; eventos del año en doc 19 y su modelo de datos/cobro en doc 29 §3. | ✅ Resuelto |
| 11 | «aqui recuerda que yo sere el repartidor al inicio, ya despues vamos viendo como agregar a los repartidores pero ya pensarlo desde ahorita/» | Sí, y el sistema ya lo soporta: el reparto es configurable y agregar repartidores es crear usuarios con rol `COURIER` y asignarles viajes (doc 03 y 08 §9). | ✅ Resuelto |
| 12 | «vamos a no abrirla como dices /» | No se abre la categoría de medicamentos (doc 05 §4 bis). | ✅ Decidido |
| 13 | «aqui por eso antes de entregar se pide el codigo si el cliente lo da pues es que si se entrego. /» | Exacto: el código **es** la prueba de entrega; sin código no se cierra el pedido (doc 08 §6). | ✅ Decidido |
| 14 | «hay que hacerlo igual hay que tener al bot para soporte y ya si no puede entonces lo pasamos con un admin o una persona en este caso conmigo hay que revisar como lo hariamos./» | Sí: **bot de soporte** con base de conocimiento y, si no resuelve, **escala a ti** como admin con un ticket. Falta definir horario y promesa de respuesta (SLA) → nueva decisión. | 🟡 Pendiente SLA |
| 15 | «necesitamos implementarlo hay que revisarlo como lo podemos hacer /» | Sí: panel con pedidos, ticket promedio, entregas fallidas, costo por entrega y ventas por negocio (doc 04 módulo I). | ✅ Resuelto |
| 16 | «aqui es lo que yo pensaba era porque vamos inicando, quedmos que ibamos a inicar swqlserver aqui lo que vamos a ver es como lo vamos a hacer para todos los negocios y ademas por dueños porque a la mejor un d…» | **Aquí no está decidido y tenías razón en marcarlo.** Yo documenté PostgreSQL; tú recordabas SQL Server. Es una decisión abierta: PostgreSQL (gratis, PostGIS, RLS) vs SQL Server (licencia por núcleo). Multi-negocio se resuelve con **esquemas por negocio** en la misma base, y el almacenamiento queda en el VPS. → **Nueva decisión 47**. | 🔴 Decisión abierta |
| 17 | «aqui solo es la idea que yo tengo tanto para los rpoducto y para las fechas de desceunto ene l año segun su fecha pero ademas que pasa si un vendendor quiere dar un producto en descuento de momento como lo h…» | Válido: descuentos **programados** (campañas con fecha, doc 29 §3) y **descuento inmediato** del vendedor (precio con vigencia corta). Falta la pantalla, no el modelo. | 🟡 Modelo sí, pantalla pendiente |
| 18 | «pues aqui puede que una persona sea la dueña del negocio que se registrara tal cual pero a la mejor el mismo dueño quiere comprar cosas de otro negocio por eso seria el cliente que te digo pero igual si ya e…» | Un mismo usuario con **perfiles** (comprador + N negocios), doc 03. Y sí: login con **Google/Apple** en fase 2 (doc 15). | ✅ Resuelto |
| 19 | «aqui recuerda que hay un plan gratis con 5 envios claro no van a mandar cosas que no valla aguntar en el plan gratis ahi seria un limite todo eso pensado y falta pensarlo para que me ayudes/» | Plan gratis: 5 envíos el primer mes, 10 productos, 10 unidades, y **solo cosas que quepan en moto (10 kg)**. Los 5 envíos te cuestan ~$100: es inversión de enganche. | ✅ Decidido |
| 20 | «claro aqui tenemos ensado si lanza 10 mensajes pues ya no tendria mas mensajes por ese dia y ademas recuerda en los planes que vamso a poner a la venta ya despues esta el precio por mes para mejora y asi suc…» | Bot: 10 mensajes al día por cliente; al agotarse se corta y se ofrecen los filtros. Precios de planes: pendientes (decisión 43). | ✅/🟡 |
| 21 | «esto falta terminarlo solo es una duda mia o una idea falta pensarlo bien como lo vamos a hacer /» | Calificaciones con **doble ciego** (14 días) para evitar represalias; faltan umbrales y apelación (doc 10 §5). | 🟡 Falta umbral |
| 22 | «aqui seria las imagenes de front y back y aaparte la base en la misma base de datos y ademas recuerda que aqui tendriamos qa y prod /» | Imágenes: doble compresión front+back (doc 23 §4 bis). Base: una sola instancia con esquemas por servicio (doc 27 §4). QA y PROD separados en el VPS (doc 27 §5). | ✅ Resuelto |
| 23 | «me parece bien pero aqui solo estamos viendo esto y que pasa con la venta con el detalle con el rastreo del pedido, tambien tenemso que pensar en puede que un cliente quede lejos y pues no le de tiempo de ll…» | Sí, y hace falta **un segundo código**: el negocio entrega al repartidor con **código de recolección**, y el repartidor entrega al cliente con **código de entrega**. Así nadie puede decir "no me dieron / no me devolvieron" (doc 04 RF-F14 nuevo). | 🟡 Requisito nuevo |
| 24 | «aqui se me ocurre poner un precio alto es decir tenemos un precio fijo que son por ejemplo 35 pesos pero cobrar ejemplo 50 y poner entre mas osas pongas para llegar y dar rapido se va descontando el dinero q…» | Buena idea, con cuidado: se puede **bajar el precio si el cliente completa datos que ayudan a entregar** (foto de la fachada, entre qué calles, color de casa). **No** conviene descontar por seguir redes: se siente comprado y algunas plataformas lo limitan. Precio base $50 que baja a $35 al completar los datos. | 🟡 Nueva decisión 48 |
| 25 | «aqui en los ticket ya meter todo que quiero decir si hay alguna promocion o algun nombre de la promocion ahi va incluida lo que valia antes y lo que paga por si hay descuento» | Sí: el ticket muestra **precio de lista, nombre de la promoción, descuento y total pagado** (doc 09 y doc 04 RF-E12 nuevo). | 🟡 Requisito nuevo |
| 26 | «me parece bien estos puntos para validar y tomar en cuenta» | Registrado: los 12 puntos quedan aprobados como mejoras a validar. | ✅ Aprobado |

## 📌 Decisiones nuevas que salieron de esta revisión

| # | Decisión | Propuesta |
|---|---|---|
| 47 | **Motor de base de datos** (no estaba decidido) | PostgreSQL (gratis, PostGIS, RLS) vs SQL Server (licencia por núcleo) |
| 48 | **Descuento por completar datos de entrega** | Precio base $50 → $35 al subir foto de fachada + entre calles + referencia |
| 49 | **Código de recolección** (negocio → repartidor) | Sí, además del código de entrega |
| 50 | **Soporte con bot y escalamiento** | Bot de soporte + ticket que llega a ti; definir horario y SLA |

## 📌 Pendientes para cerrar este documento

- [ ] Resolver las decisiones 47–50.
- [ ] Confirmar que las 26 respuestas de arriba son correctas.
- [ ] Marcar el documento como ✅ CERRADO cuando 47–50 estén resueltas.

---

## ✅ Cierre del documento (04-12-2026)

Cerrado con los valores acordados. **Pendiente tu visto bueno final** cuando terminemos de revisar
todos los documentos.


| Decisión | Valor cerrado |
|---|---|
| **48** Descuento por completar datos | **Sí**: envío **$50 → $35** al aportar foto de fachada + entre calles + referencia. No se descuenta por seguir redes sociales |
| **49** Código de recolección | **Sí**: el negocio entrega al repartidor con un código distinto al de entrega |
| **50** Soporte y SLA | Bot primero; si escala, **respuesta ≤ 4 horas hábiles** (lunes a sábado, 9:00–19:00) |
| 47 Base de datos | Ya cerrada: **PostgreSQL** |

**Estado: ✅ CERRADO** (con visto bueno final pendiente).
