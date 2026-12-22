# 04 — Requisitos funcionales (MVP)

**Estado:** ✅ **CERRADO** (04-12-2026) — **visto bueno final pendiente** (el dueño revisará todo al terminar).

Formato: cada requisito tiene ID, historia y criterios de aceptación verificables.
Si un requisito no se puede probar, está mal escrito.

Prioridades: **M** = imprescindible en MVP, **S** = debería, **C** = podría.

---

## Módulo A — Cuenta y acceso

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-A01 | M | Registro por correo o teléfono | Se envía OTP de 6 dígitos; expira en 10 min; máx. 5 intentos |
| RF-A02 | M | Login con JWT + refresh | Token de acceso corto (≤30 min) y refresh revocable; logout invalida refresh |
| RF-A03 | M | Recuperación de contraseña | Enlace/OTP de un solo uso con vigencia ≤30 min |
| RF-A04 | M | Perfiles múltiples | Un usuario puede activar perfil comprador y uno o más negocios sin crear otra cuenta |
| RF-A05 | S | Verificación de teléfono obligatoria para comprar | Sin teléfono verificado (N1) no puede crear pedido |
| RF-A06 | M | Aceptación de aviso de privacidad y términos | Se guarda versión, fecha, IP y huella del documento aceptado |
| RF-A07 | S | Ejercicio de derechos ARCO desde la cuenta | Formulario que genera solicitud con folio y plazo visible |
| RF-A08 | M | Eliminación de cuenta | Baja lógica + anonimización de datos personales, conservando registros fiscales/contables obligatorios |

## Módulo B — Negocio

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-B01 | M | Alta de negocio | Datos, categoría principal, ubicación en mapa, horario, datos fiscales, aceptación de términos de negocio |
| RF-B02 | M | Estado del negocio | `BORRADOR` / `EN_REVISION` / `ACTIVO` / `SUSPENDIDO`; solo `ACTIVO` es visible al público |
| RF-B03 | M | Zonas de entrega del negocio | Selecciona zonas (municipio + colonias) ya creadas por el admin; no puede inventar cobertura |
| RF-B04 | M | Límites del plan visibles | Panel muestra productos usados/límite, envíos usados/incluidos, mensajes de bot |
| RF-B05 | S | Varios empleados | Alta de `STAFF` con permisos limitados |
| RF-B06 | S | Cierre temporal | Pausar pedidos sin desactivar el negocio |

## Módulo C — Catálogo y categorías

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-C01 | M | Categorías jerárquicas | Árbol de 2 niveles (ej. Alimentos → Botanas); el admin las crea |
| RF-C02 | M | Atributos por categoría | Cada categoría define campos obligatorios/opcionales con tipo y validación (ver doc 05) |
| RF-C03 | M | Alta de producto | Nombre, categoría, precio, stock, peso, dimensiones, imágenes (mín. 1, máx. 5), descripción |
| RF-C04 | M | Validación de "se puede enviar" | Si peso/volumen exceden el límite del vehículo/zona (moto 10 kg por defecto), no se publica y el mensaje dice el límite y el peso del producto |
| RF-C05 | M | Descuento y promoción | Precio de lista + precio con descuento con vigencia; se muestra el vigente al momento del pedido |
| RF-C06 | M | Producto con varios artículos | Un **producto** agrupa uno o varios **artículos** (sabor, tamaño, presentación), cada uno con su SKU y **stock propio**; se vende el artículo, no el producto |
| RF-C07 | M | Stock | No se puede pedir más de lo disponible; descuento al confirmar pago, no al agregar al carrito |
| RF-C08 | S | Carga masiva | Importar productos desde CSV con validación por fila y reporte de errores |
| RF-C09 | S | Códigos de barras / SKU | Campo SKU único por negocio |

## Módulo D — Búsqueda y bot

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-D01 | M | Búsqueda por texto | Devuelve resultados en < 1 s para 10 000 productos; tolera errores de dedo |
| RF-D02 | M | Filtros por categoría y atributos | Los filtros se generan de los atributos de la categoría elegida |
| RF-D03 | M | Orden | Por precio, cercanía, calificación, novedad |
| RF-D04 | M | Cupo de bot por usuario | Se descuenta 1 por mensaje del usuario; al llegar a 0 se bloquea el chat y se muestra aviso con alternativas |
| RF-D05 | M | Aviso al agotar cupo | Mensaje al cliente + registro del caso para seguimiento humano |
| RF-D06 | M | El bot llena los filtros | El bot **no inventa productos**: traduce la frase a los filtros del buscador (categoría, atributos, precio, zona) y deja los resultados aplicados en pantalla |
| RF-D06b | M | Respuesta corta | El bot responde en 1–2 líneas (qué encontró y cuántos) y el resto lo hace el buscador |
| RF-D06c | M | Sin resultados | Si no hay productos, lo dice y sugiere categorías parecidas; no inventa ni ofrece lo que no existe |
| RF-D07 | C | Bot sugiere alternativas | Si no hay resultados, propone categorías parecidas sin gastar cupo extra |
| RF-D08 | M | Mapa de cobertura público | El cliente busca su colonia y obtiene sí/no antes de registrarse; las colonias cubiertas se ven resaltadas en el mapa |

## Módulo E — Carrito y pedido

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-E01 | M | Carrito | Persistente por usuario; recálculo de precio, stock y envío al abrir |
| RF-E02 | M | Un pedido por negocio | Un carrito con productos de dos negocios genera dos pedidos (decisión D3) |
| RF-E03 | M | Dirección de entrega | Desde direcciones guardadas o nueva; valida que esté dentro de la zona |
| RF-E04 | M | Cálculo de envío | Según zona + peso/volumen + recargo; se muestra desglosado antes de pagar |
| RF-E05 | M | Ventana de entrega | El cliente elige ventana disponible según horario del negocio y capacidad |
| RF-E06 | M | Máquina de estados | `CREADO → PAGADO → PREPARANDO → LISTO → ASIGNADO → EN_RUTA → ENTREGADO → CERRADO` (+ `PROGRAMADO`, `CANCELADO`, `DEVUELTO`, `FALLIDO`, `EN_DISPUTA`); detalle en `docs/81` |
| RF-E07 | M | Cancelación | Cliente puede cancelar solo hasta `PAGADO` (decisión 246); después requiere aprobación del negocio |
| RF-E08 | M | Idempotencia | Reintentar "pagar" o "crear pedido" no duplica pedidos ni cobros |
| RF-E09 | S | Recompra | "Pedir otra vez" con verificación de stock y precios |
| RF-E10 | M | Validación de colonia | La dirección debe pertenecer a una colonia habilitada; si no, se bloquea y se ofrece lista de espera |
| RF-E10b | M | Varios negocios = varios pedidos | Si el carrito trae productos de 2 negocios, se generan 2 pedidos con folio propio; el cliente los ve por separado y cada negocio solo ve el suyo |

## Módulo F — Entrega

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-F01 | M | Código de entrega (OTP) | 4–6 dígitos, válido solo en `EN_RUTA`, expira en 15 min, máx. 3 intentos, se regenera con autorización. **Se envía por correo** (WhatsApp/SMS opcional y de pago) |
| RF-F02 | M | Sin código no hay entrega | El sistema no permite marcar `ENTREGADO` sin OTP correcto o resolución manual auditada |
| RF-F03 | S | Evidencia de entrega | **Obligatoria en pedidos de $500 o más y en todos los fletes**: foto + coordenadas. En pedidos menores basta el **código por correo** |
| RF-F04 | M | Asignación de repartidor | Manual (admin) en MVP; automática por zona en fase 2
| RF-F05 | M | Cliente ausente | Reintento, devolución al negocio y regla de cargo configurable. Se **califica a las tres partes** (repartidor, cliente y negocio) según causa |
| RF-F05b | M | Confirmación antes de asignar | El cliente confirma la ventana; si no confirma 2 h antes, el pedido **no se asigna** y se reprograma |
| RF-F06 | S | Rastreo del repartidor | Posición visible durante `EN_RUTA` (solo al cliente del pedido) |
| RF-F07 | M | Agrupar entregas en un viaje | Varios pedidos del mismo cliente y misma ventana pueden ir en un viaje; cada uno conserva folio, OTP y evidencia independientes |
| RF-F08 | M | Cierre por pedido | Cerrar un pedido del viaje no cierra los demás; el viaje se cierra cuando todos están entregados o fallidos |
| RF-F09 | M | Modalidades de entrega | Solo el admin habilita domicilio, punto de recogida y retiro en negocio; negocio y cliente eligen entre lo habilitado |
| RF-F10 | M | Puntos de recogida | El admin crea/edita puntos con horario, capacidad y zonas; el cliente los ve en el mapa al elegir |
| RF-F11 | M | Hoja de ruta del repartidor | Origen y destino con pin, referencia escrita, teléfono y ruta; funciona sin señal con los datos ya descargados |
| RF-F12 | M | Privacidad de ubicación | La dirección del cliente solo se revela al negocio con el pago y al repartidor con la asignación |
| RF-F13 | M | Acceso del repartidor | El repartidor entra con **su propio usuario** y solo ve las entregas asignadas a él |

## Módulo G — Pagos

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-G01 | M | Pago contra entrega | Se registra monto y método; el pedido no se cierra sin confirmación de cobro |
| RF-G02 | M | Transferencia (SPEI) | Se muestra CLABE/referencia; conciliación manual asistida en MVP |
| RF-G03 | S | Tarjeta | Pasarela con 3D Secure; nunca se almacenan datos de tarjeta |
| RF-G04 | M | Retención hasta entrega | El dinero del producto se libera al negocio tras confirmar entrega (regla del modelo) |
| RF-G05 | M | Reembolsos | Registro de reembolso total/parcial con motivo y autorización |
| RF-G06 | S | Factura de la mensualidad | CFDI por suscripción con datos fiscales del negocio |
| RF-G07 | M | Pago anticipado obligatorio | Sin pago confirmado el pedido no pasa a `PREPARANDO`; el cliente ve el total con envío antes de pagar |
| RF-G08 | M | Efectivo solo con reputación | El efectivo contra entrega se habilita con umbrales configurables (pedidos entregados, estrellas, sin disputas) |
| RF-G09 | M | Topes de efectivo | Tope de monto y de pedidos en efectivo por mes por cliente; el negocio puede desactivarlo |
| RF-G10 | M | Corte de caja y liquidación | Corte diario por repartidor, liquidación al negocio con comprobante y registro de diferencias |
| RF-G11 | S | Anticipo parcial | Se puede exigir el pago del envío por adelantado y cobrar el producto al recibir |
| RF-G12 | M | Varias formas de pago de la suscripción | Transferencia, tarjeta y efectivo; cada pago con evidencia y comprobante |
| RF-G13 | M | Efectivo de suscripción ganado | Efectivo habilitado con 3 meses de pago puntual y se retira con un atraso. Al vencer: **5 días de gracia**; si no paga, el negocio se **suspende** (sin pedidos nuevos), **baja su calificación** y se notifica en la página y por correo |

## Módulo H — Confianza y reputación

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-H01 | M | Calificación del producto (1–5) | Solo quien compró y recibió puede calificar |
| RF-H02 | M | Calificación del negocio y del cliente | Doble ciego: se publican al calificar ambas partes o a los 14 días |
| RF-H03 | M | Prueba de entrega | OTP + foto + GPS quedan asociados al pedido |
| RF-H04 | M | Disputa | Cliente o negocio abre disputa ≤72 h; soporte resuelve con evidencia; queda registro |
| RF-H05 | S | Degradación automática | Bajo umbral de calificación: suspensión de nuevas zonas o revisión obligatoria |
| RF-H06 | S | Lista negra de clientes | Bloqueo por impago reincidente, con apelación |

## Módulo I — Administración

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-I01 | M | Gestión de zonas | Crear/editar geocercas, nombre, CP/colonias, precio de envío y disponibilidad |
| RF-I02 | M | Gestión de planes | Nombre, precio, límite de productos, envíos incluidos, cupo de bot, zonas permitidas |
| RF-I03 | M | Suscripciones | Alta, renovación, suspensión por falta de pago, historial |
| RF-I04 | M | Catálogo de categorías y atributos | Crear categoría y su plantilla de campos |
| RF-I05 | M | Reportes | Pedidos, ticket promedio, entregas fallidas, ingreso por negocio, costo por entrega |
| RF-I06 | M | Auditoría | Registro inmutable de acciones sensibles con usuario, IP y hora |

## Módulo J — Notificaciones

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-J01 | M | Correo transaccional | Pedido creado, pagado, en ruta, entregado, OTP |
| RF-J02 | S | Campanita in-app | Centro de notificaciones por usuario |
| RF-J03 | C | WhatsApp/SMS | Solo para OTP y eventos críticos (por costo) |

## Módulo K — Visibilidad, posición y capacidad

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-K01 | M | Prioridad por plan | Todo plan define un `boost_visibilidad` (0.0–1.0); el listado ordena por `reputación × (1 + boost)`, no por pago puro |
| RF-K02 | M | Piso de reputación | Con al menos 3 calificaciones y promedio < 4.0, el negocio **no** recibe boost, pague el plan que pague; si baja de 3.0 se suspende de zonas nuevas |
| RF-K03 | M | Transparencia | Todo resultado impulsado por plan se marca visiblemente como "Promocionado"; el usuario puede ordenar sin patrocinados |
| RF-K04 | M | Envíos incluidos configurables | Cada plan define envíos incluidos por mes **por zona** y peso máximo por bulto; el panel muestra usados/límite y la fecha de reinicio |
| RF-K05 | M | Envío extra | Al agotar los incluidos, el sistema cotiza el envío al precio de la zona y lo cobra; nunca bloquea el pedido sin avisar antes |
| RF-K06 | M | Validación de peso | Un producto que excede el peso máximo del plan no se publica para esa zona; el mensaje dice el límite y el peso del producto |
| RF-K07 | M | Capacidad del reparto | El sistema limita pedidos por ventana según capacidad configurada por zona; al llenarse, ofrece la siguiente ventana |
| RF-K08 | S | Sin reseñas | Negocio nuevo (0 reseñas): boost neutro, nunca por encima de uno bien calificado con el mismo plan |
| RF-K09 | M | El plan gratis no se posiciona | Un negocio en plan gratis **no** recibe boost ni aparece arriba; el orden lo compra el plan pagado |
| RF-K10 | M | Envíos de cortesía del primer mes | El plan gratis incluye **5 envíos** solo en el primer mes; al mes 2 el envío se cotiza y se cobra, con aviso previo |
| RF-K11 | M | Límite por vehículo | Un producto que exceda 10 kg (moto) no se puede enviar; el sistema ofrece el servicio de fletes si está habilitado |

---

## Módulo L — API pública (detalle en `15-api-publica.md`)

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-L01 | M | API key por negocio | Se muestra una sola vez; en base solo el hash; revocación inmediata |
| RF-L02 | M | Scopes por key | Una key de solo lectura no puede escribir (403) |
| RF-L03 | M | Catálogo y stock por API | Crear/actualizar producto y stock con validación de categoría y de "se puede enviar" |
| RF-L04 | M | Pedidos por API | Leer y transicionar respetando la máquina de estados del doc 06 |
| RF-L05 | M | Webhooks firmados | HMAC-SHA256 + timestamp; reintentos; deduplicación por `event_id` |
| RF-L06 | M | Límite de tasa | 429 con `Retry-After`; el abuso no tumba la plataforma |
| RF-L07 | M | Idempotencia | `Idempotency-Key` evita duplicados en reintentos |
| RF-L08 | S | Sandbox | Keys `pk_test_` con datos aislados |
| RF-L09 | S | OpenAPI | Documentación generada y publicada |

> **Nota de negocio:** el negocio del dueño de la plataforma es un inquilino `PROPIO` con
> `modo_integracion = API` y **paga su suscripción igual que los demás**: la plataforma no se
> autoexenta de sus propias reglas, así se detectan los límites reales del producto.

## Módulo M — Sincronización con sistemas del negocio (detalle en `16-sincronizacion-catalogo-stock.md`)

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-M01 | M | Importación con ensayo en seco | Reporte por fila (válida/error + motivo); no escribe nada si hay errores |
| RF-M02 | M | Idempotencia por SKU | Reimportar el mismo archivo no duplica productos |
| RF-M03 | M | Peso y medidas obligatorios | Un producto sin peso o dimensiones no se publica |
| RF-M04 | M | Reserva de stock con TTL | Reserva expira en 15 min y libera automáticamente |
| RF-M05 | M | Sin sobreventa | Dos pedidos simultáneos del último artículo: solo uno se confirma |
| RF-M06 | M | Aviso de venta al sistema externo | Webhook firmado en < 5 s con SKU y cantidades; reintentos |
| RF-M07 | S | Reconciliación diaria | Reporte de diferencias de stock por SKU |
| RF-M08 | S | Ajuste con motivo | Todo ajuste manual de stock registra usuario, motivo y fecha |

## Módulo N — Cotización del envío y cobro (detalle en `17-cotizador-y-cobro-envio.md`)

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-N01 | M | Cotizar antes de pagar | Cliente y negocio ven el mismo total desglosado (base, km, peso, vehículo) |
| RF-N02 | M | Cotización congelada | Vale 15 min; al vencer responde `COTIZACION_VENCIDA` y se recotiza |
| RF-N03 | M | Envíos incluidos | Si al negocio le quedan, el cliente paga $0 y se descuenta el cupo al confirmar |
| RF-N04 | M | Sin pago no hay preparación | El pedido no pasa a `PREPARANDO` sin pago confirmado o efectivo autorizado |
| RF-N05 | M | Recotización | Cambio de dirección/peso recotiza y cobra la diferencia antes de salir |
| RF-N06 | M | Efectivo condicionado | Solo se ofrece al cliente que cumple reputación y topes |
| RF-N07 | M | Auditoría de precios | Toda cotización y cambio de tarifa queda registrada con motivo |

## Módulo R — Documentación fiscal y de terceros (`21-fiscal-y-dinero-de-terceros.md`)

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-R01 | M | Liquidación mensual por negocio | Genera documento con ventas, comisión, envíos y neto; descargable |
| RF-R02 | M | Comprobante de transferencia | Cada liquidación queda ligada a su referencia bancaria |
| RF-R03 | M | CFDI propio | Se archiva el XML/PDF de comisión y envío por periodo |
| RF-R04 | M | Corte de caja diario | Cobrado, comisión, a liquidar y diferencia por repartidor |
| RF-R05 | M | Evidencia por pedido | Pedido, pago, entrega y términos aceptados quedan inmutables |
| RF-R06 | S | Exportación contable | Reporte mensual en CSV/Excel para el contador |

## Módulo U — Agregados de la revisión del doc 01

| ID | Prio | Requisito | Criterios de aceptación |
|---|---|---|---|
| RF-U01 | M | Calificación del repartidor | El cliente califica al repartidor (1–5) tras la entrega; afecta su asignación futura |
| RF-U02 | M | Referencia de transferencia | Cliente y negocio pueden capturar el **ID/referencia** de la transferencia y adjuntar comprobante; sin referencia válida no se marca pagado |
| RF-U03 | M | Código de recolección | El negocio entrega el paquete al repartidor con un código distinto al de entrega; ambos quedan registrados |
| RF-U04 | M | Ticket con promoción | El ticket muestra precio de lista, nombre de la promoción, descuento y total pagado |
| RF-U05 | M | Soporte con bot y escalamiento | Bot de soporte con base de conocimiento; si no resuelve, genera ticket que llega al admin con folio y plazo |
| RF-U06 | S | Descuento por completar datos | Opcional: el envío baja de precio si el cliente aporta foto de fachada, entre calles y referencia |
| RF-W01 | M | Carrito para invitado | Sin sesión puede ver catálogo y llenar carrito; al pagar se le pide registrarse sin perder el carrito |
| RF-W02 | M | Selector de tipo de cuenta | Solo cliente, negocio o repartidor; el admin no aparece en el sitio público (`/admin` es URL aparte) |
| RF-W03 | M | Registro de prueba | Al elegir tipo, pide solo los datos de ese tipo y marca la cuenta como "de prueba" |
| RF-W04 | M | Control de abuso del bot | Bloqueo de **1 hora** por: spam, insultos, intento de saltarse el sistema o **20 mensajes en 5 minutos**; el cupo diario se respeta |
| RF-W05 | M | Asignación por disponibilidad | Al pagar se notifica a repartidores disponibles de la zona/ventana; el primero que acepta se queda; si nadie acepta en 10 min, asigna el admin |
| RF-W06 | M | Roles por negocio | El dueño crea roles y permisos dentro de **su** negocio, con techo: no puede otorgar permisos de dinero ni de plataforma |
| RF-V01 | M | Responsive obligatorio | Sin scroll horizontal en 320–430 px; botones ≥44 px; texto legible sin zoom; carga < 5 s en 3G; probado en Android de gama baja |
| RF-V02 | M | Proceso asíncrono con estados | Las tareas largas (validar importación, generar corte) se encolan con estado `PENDIENTE/EN_PROCESO/LISTO/ERROR` y el usuario ve el avance |
| RF-U07 | S | Login social | Entrar con Google/Apple (fase 2); vincula a la misma cuenta, nunca crea duplicados |

## Requisitos no funcionales

| ID | Requisito | Criterio |
|---|---|---|
| RNF-01 | Rendimiento | Búsqueda p95 < 800 ms con 10 000 productos |
| RNF-02 | Disponibilidad | 99% mensual en MVP (aceptable para un municipio) |
| RNF-03 | Seguridad | Contraseñas con hash fuerte (bcrypt/argon2), TLS, secretos fuera del repo |
| RNF-04 | Aislamiento | Un negocio nunca puede leer/editar datos de otro |
| RNF-05 | Auditabilidad | Toda acción sobre dinero o datos personales queda registrada, **incluida la baja total de una persona** (por ella o por un familiar con acta) |
| RNF-11 | Seguridad previa | Antes de cada entrega se corre la **revisión de seguridad** (OWASP ASVS nivel 1) y no se publica con hallazgos altos |
| RNF-06 | Portabilidad | Contenedores; sin dependencias de un proveedor de nube específico |
| RNF-07 | Accesibilidad | Navegable con teclado y lectores; contraste suficiente |
| RNF-08 | Idioma | Español de México; moneda MXN; zona horaria del municipio |
| RNF-09 | Respaldos | Base de datos respaldada a diario, restauración probada mensualmente |
| RNF-10 | Privacidad | Minimización de datos: no se pide un dato que no se use |

---

## 🗣️ Comentarios del dueño

> «cada prueba que se haga es con todo lo esperado… necesito un documento con las pruebas por cada cosa»

## 🤖 Respuesta del agente (Hermes)

Se creó el doc 32 (plan de pruebas por funcionalidad con la matriz C1–C9). Además, por tu decisión, solo son obligatorias las pruebas de contrato y de aislamiento; el resto cuando las pidas (registrado en AGENTS.md).

## 📌 Pendientes para cerrar este documento

- [ ] Validar que la matriz C1–C9 cubre lo que esperas en cada prueba.

---

## 🗣️ Comentarios del dueño (ronda 3 — 8 comentarios)

| # | Comentario | Respuesta | Estado |
|---|---|---|---|
| 1 | «aquí vamos a buscar skill que revisan la seguridad… antes de iniciar y qué debemos saber antes de implementar» | Se agrega **RNF-11**: revisión de seguridad (OWASP ASVS nivel 1) antes de cada entrega, sin hallazgos altos. Además se creará un **skill de revisión de seguridad** para que el agente la corra igual cada vez (pendiente escribirlo) | 🟡 Requisito + skill pendiente |
| 2 | «hay que llamar producto… pero un producto tiene varios **artículos** en lugar de variantes» | **Cambio aplicado en todo el modelo**: `producto` agrupa `articulo` (con SKU y stock propio). Actualizado en doc 04 (RF-C06), doc 06 (tabla `articulo`) y doc 07 | ✅ Aplicado |
| 3 | «este código es por WhatsApp, yo prefiero que sea por correo» | OTP **por correo** por defecto; WhatsApp/SMS solo opcional y de pago (RF-F01 y doc 08 §6) | ✅ Aplicado |
| 4 | «la foto no me conviene a menos que sea algo caro… de momento solo con el código por correo» | **Foto opcional**: obligatoria solo arriba del umbral (ej. $500) y en fletes. En pedidos normales, el código es la prueba (RF-F03 y doc 08 §7) | ✅ Aplicado |
| 5 | «de momento manual, después automático… ¿cómo sabe el repartidor qué producto es para qué persona? ¿puede llevar 2 pedidos?» | Manual ahora, automático en fase 2. El repartidor ve **una tarjeta por pedido** (folio, cliente, productos, código) y **puede llevar varios en un viaje** (RF-F07), cada uno con su código. No se mezclan: cada paquete lleva su folio | ✅ Aclarado |
| 6 | «si el cliente no está, ahí queda la calificación del repartidor, del cliente y del vendedor… y antes de asignar se tiene que confirmar que va a estar» | Se **califica a las tres partes** según la causa, y se agrega **RF-F05b**: el cliente confirma la ventana; si no confirma 2 h antes, no se asigna y se reprograma | 🟡 Requisito nuevo |
| 7 | «dar 5 días para pagar; si no, se cancela el negocio hasta que pague, baja puntos y notificaciones en página y correo» | Aplicado en **RF-G13**: 5 días de gracia → suspensión (sin pedidos nuevos) → baja de calificación → aviso en el panel y por correo | ✅ Aplicado |
| 8 | «debe existir manera de dar de baja todo sobre una persona si le pasa algo» | Agregado a **RNF-05**: baja total por la persona o por un familiar con acta; se conservan solo los registros fiscales obligatorios | ✅ Aplicado |

## 📌 Pendientes para cerrar

- [ ] Escribir el **skill de revisión de seguridad** y decir cuándo se corre (antes de cada release).
- [ ] Definir el **umbral** a partir del cual se exige foto (propuesta: $500).
- [ ] Confirmar el plazo de confirmación de ventana (propuesta: 2 h antes).

---

## ✅ Cierre del documento (04-12-2026)

Cerrado con los valores acordados. **Pendiente tu visto bueno final** cuando terminemos de revisar
todos los documentos.


| Pendiente | Valor cerrado |
|---|---|
| Umbral para exigir foto de entrega | **$500** (y todos los fletes) |
| Confirmación de ventana | **2 horas antes**; sin confirmar, no se asigna y se reprograma |
| Skill de revisión de seguridad | **Tarea del agente**: se escribe y se corre antes de cada release (RNF-11) |

**Estado: ✅ CERRADO** (con visto bueno final pendiente).
