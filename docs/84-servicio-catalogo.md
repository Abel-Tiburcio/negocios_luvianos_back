# 84 — Servicio `catalogo`: negocios, categorías, productos y artículos

**Estado:** ✅ aprobado por el dueño el 22-12-2026 («dale»); K1 a K7 contestadas · **Base:** `dev` en `10d28b3` · **Exigido por:** decisión 99 («ningún servicio nuevo se empieza sin su documento aprobado») y el plan maestro (`docs/82` §4, Fase 2)

> **Para qué sirve.** Es el documento que hay que aprobar **antes** de programar `catalogo`. Dice qué guarda, qué
> reglas cumple, qué llamadas ofrece, qué espera de los demás servicios y qué se espera de sus pruebas. Si algo no es lo
> que quieres, **se cambia aquí**, no después. Solo documentos: no se programa nada hasta que lo apruebes.
>
> **Fuentes:** `docs/05` (catálogo y categorías), `docs/06` §3 (tablas), `docs/27` (microservicios), `docs/36` §4 (límites
> de plan), `docs/76` y `docs/77` (pantallas), decisiones 209, 219, 220 y 221. Lo que **yo** propongo para cerrar
> huecos va marcado 🟡 y termina en preguntas (§10).

---

## 0. Glosario

| Palabra | Qué es |
|---|---|
| **Negocio** | La tienda que vende (inquilino). Vive en `catalogo` (decisión 209). |
| **Producto** | Lo que el cliente busca; tiene peso y medidas. |
| **Artículo** | La presentación concreta que se vende; **aquí viven el precio y el stock**. Nunca «variante». |
| **Costo** | Lo que le cuesta al negocio un artículo; **privado**, nunca lo ve el cliente (decisión 221). |
| **Estado del negocio** | `BORRADOR`, `EN_REVISION`, `ACTIVO` o `SUSPENDIDO` (`docs/06` §3). |
| **Aislamiento (RLS)** | Regla de la base de datos que impide que un negocio vea las filas de otro. |
| **Límite de plan** | Cuántos productos, unidades, fotos y zonas permite el plan contratado (`docs/36` §4). |

---

## 1. Qué es `catalogo` y qué NO es

| Es | No es |
|---|---|
| Dueño de los datos de **negocio, sucursal, categoría, atributo, producto, artículo, foto y costo** | Dueño de la **suscripción y los planes** (eso es `pagos`, decisión 209) |
| El que **valida** que un producto se pueda publicar y enviar | El que **calcula el envío** (eso es `envios`) |
| El que **reserva y descuenta** el stock de un artículo | El que **crea el pedido** (eso es `pedidos`; `catalogo` solo responde la reserva) |
| El que **busca** y muestra el catálogo público | El **bot** (Fase 6); el bot solo consultará esta búsqueda |

**Fuera del MVP** (queda para después y **no** se construye en la Fase 2): importación masiva por archivo, sincronización
con el sistema de otro negocio (`docs/16`), venta por kilo con decimales, cupones y promociones por evento. 🟡 ver **K1**.

---

## 2. Reglas que ya están decididas y aplican a todo `catalogo`

| Regla | Fuente |
|---|---|
| El negocio **no aparece en el catálogo hasta que el admin lo apruebe** | `docs/13` Fase 2, `docs/41` §2.2 |
| Un producto es de **una** categoría (hoja del árbol) y **un** negocio | `docs/05` §4 |
| **Precio y stock viven en el artículo**; un producto no se borra, se **desactiva** | `docs/05` §4 ter |
| Peso y dimensiones del producto son **obligatorios**; sin ellos no se puede cotizar el envío | `docs/05` §4 |
| Los atributos obligatorios de la categoría deben venir completos para **publicar** | `docs/05` §4 |
| Solo productos `ACTIVO` con stock mayor a 0 salen en la búsqueda pública | `docs/05` §4 |
| Imágenes: 1 a 5 por producto, máx. 5 MB, jpg/png/webp/heic; el back las reduce a WebP, 3 tamaños, **sin EXIF** | `docs/05` §6 |
| Categorías: **abiertas** desde el día 1; las **cerradas** necesitan permiso que carga el admin; las **prohibidas** nunca | `docs/05` §4 bis |
| **Un solo precio por artículo**; el negocio nunca pone el envío | decisión 220 |
| El **costo** es privado del dueño y nunca sale en una respuesta pública | decisión 221 |
| Los nombres de negocio **pueden repetirse**; se distinguen por su ubicación | decisión 219 |
| Un pedido es de un solo negocio | decisión D3 |
| **Ningún precio, comisión ni límite va fijo en el código**; salen de configuración | `AGENTS.md` |
| Cada tabla de datos del negocio lleva `negocio_id` y RLS | `AGENTS.md` regla 4 |
| Dinero en `DECIMAL`; operaciones sensibles con auditoría | `AGENTS.md` |

---

## 3. Tablas

Una sola base PostgreSQL con **esquema propio `catalogo`** (`docs/27` §6). Los nombres siguen `docs/06` §3; lo marcado 🟡 es
agregado por mí.

| Tabla | Qué guarda | Campos clave (además de `id`, `creado_en`) |
|---|---|---|
| `negocio` | La tienda | `usuario_dueno_id`, `nombre_comercial`, `descripcion`, `logo_url`, `telefono`, `categoria_principal_id`, `estado`, `motivo_rechazo` 🟡, `municipio_id` |
| `sucursal` | El local: domicilio, pin y horario | `negocio_id`, `direccion`, `lat`, `lng`, `telefono`, `zona_id`, `activa`, `horario` (días y horas) 🟡 |
| `categoria` | Árbol de 2 niveles | `padre_id`, `nombre`, `estado_apertura` (`ABIERTA`\|`CERRADA`\|`PROHIBIDA`) |
| `atributo_categoria` | Atributos que pide cada categoría | `categoria_id`, `nombre`, `nivel` (`PRODUCTO`\|`ARTICULO`), `obligatorio`, `visible_en_filtro` |
| `negocio_categoria_autorizada` | Categorías cerradas que el admin activó para un negocio | `negocio_id`, `categoria_id`, `evidencia_ref`, `autorizado_por` |
| `producto` | Lo que se busca | `negocio_id`, `categoria_id`, `nombre`, `descripcion`, `peso_kg`, `alto_cm`, `ancho_cm`, `largo_cm`, `es_fragil`, `requiere_refrigeracion`, `estado` (`BORRADOR`\|`ACTIVO`\|`PAUSADO`\|`AGOTADO`) |
| `articulo` | Lo que se vende | `producto_id`, `negocio_id` (para RLS), `sku`, `nombre_articulo`, `precio_lista` `DECIMAL(12,2)`, `costo` `DECIMAL(12,2)` (nulo, privado), `moneda`, `stock`, `stock_reservado`, `unidad_venta`, `estado` |
| `valor_atributo` | El valor de cada atributo | `producto_id` o `articulo_id`, `atributo_id`, `valor` |
| `imagen_producto` | Fotos | `producto_id`, `orden`, `ruta_original`, `ruta_200`, `ruta_600`, `ruta_1200` |
| `reserva_stock` | Apartado de unidades | `articulo_id`, `pedido_id`, `cantidad`, `expira_en`, `estado` (`ACTIVA`\|`CONSUMIDA`\|`LIBERADA`) |
| `limite_de_plan_negocio` 🟡 | Copia local de los límites del plan, **mientras `pagos` no exista** | `negocio_id`, `max_productos`, `max_unidades`, `max_fotos`, `max_zonas` |

**Qué NO se guarda aquí:** contraseñas, tokens, datos de pago ni la suscripción (viven en `identidad` y `pagos`).
**Quién escribe cada tabla:** solo `catalogo`; ningún otro servicio escribe en su esquema (`docs/27`).

**Historial de precios:** el precio mostrado es siempre el vigente y se **congela al crear el pedido** (`docs/05` §4 regla 6);
el historial de cambios queda en la **auditoría** (🟡 ver **K2**: dónde vive la de `catalogo`).

---

## 4. Estados

### 4.1 Negocio

| De | A | Quién | Condición |
|---|---|---|---|
| `BORRADOR` | `EN_REVISION` | Dueño (envía la solicitud) | Nombre, categoría abierta, domicilio con pin, teléfono, horario y zona completos |
| `EN_REVISION` | `ACTIVO` | **Admin** (aprueba) | — |
| `EN_REVISION` | `BORRADOR` | **Admin** (rechaza, con motivo) | El dueño ve el motivo y corrige |
| `ACTIVO` | `SUSPENDIDO` | **Admin** o `cobranza` por impago (con 5 días de aviso) | Motivo obligatorio |
| `SUSPENDIDO` | `ACTIVO` | **Admin** | — |
| `ACTIVO` | `EN_REVISION` | Sistema | El dueño cambia el **domicilio** o las **categorías** (propuesta de `docs/77` N13) 🟡 K3 |

Un negocio `SUSPENDIDO` o en revisión **no sale en la búsqueda** y sus productos tampoco; los pedidos en curso se terminan.

### 4.2 Producto y artículo

| Producto | Qué significa |
|---|---|
| `BORRADOR` | Se está armando; no sale |
| `ACTIVO` | Publicado; sale **solo si algún artículo tiene stock** |
| `PAUSADO` | El negocio lo ocultó; conserva su historial |
| `AGOTADO` | Sin stock en todos sus artículos; **lo calcula el sistema**, el negocio no lo marca. **Se oculta** de la búsqueda y de la ficha pública (decisión 266); el negocio lo sigue viendo en su panel |

Un producto **nunca se borra**: se pasa a `PAUSADO` (`docs/05` §4 regla 7).

---

## 5. Llamadas (API) y quién puede hacerlas

Prefijo `/v1`. Los roles viajan en el token como `dueno:<negocioId>`, etc. (`docs/70` §0). **Toda llamada de negocio comprueba
que la persona tenga rol en ese `negocioId`** y responde `403` si no.

### 5.1 Públicas (sin sesión)

| Llamada | Qué hace | Notas |
|---|---|---|
| `GET /v1/catalogo/productos` | Búsqueda con filtros, orden y paginación | Solo `ACTIVO` con stock, de negocios `ACTIVO`; **nunca** devuelve `costo` |
| `GET /v1/catalogo/productos/{id}` | Ficha con artículos y fotos | Idem |
| `GET /v1/catalogo/categorias` | Árbol y atributos | Solo las **abiertas** |
| `GET /v1/catalogo/negocios/{id}` | Datos públicos de una tienda | Sin teléfono (`docs/08` §7 bis: contacto por la plataforma) |

### 5.2 Del dueño y su equipo

| Llamada | Quién | Qué hace |
|---|---|---|
| `POST /v1/negocios` | Cualquier cuenta con correo verificado | Crea el negocio en `BORRADOR`; quien lo crea queda como `dueno` |
| `PUT /v1/negocios/{id}` | `dueno` | Edita datos, local, horario y zonas |
| `POST /v1/negocios/{id}/solicitud` | `dueno` | Pasa a `EN_REVISION` |
| `GET /v1/negocios/{id}/solicitud` | `dueno` | Estado y motivo de rechazo |
| `GET /v1/negocios/{id}/productos` | `dueno`, `encargado`, `empleado` según permiso | Lista con contador «12 de 40» |
| `POST /v1/negocios/{id}/productos` | `dueno`, `encargado` (permiso de editar) | Crea producto y artículos |
| `PUT /v1/negocios/{id}/productos/{pid}` | Idem | Edita; pausa o reactiva |
| `POST /v1/negocios/{id}/productos/{pid}/imagenes` | Idem | Sube una foto (se procesa en el servidor) |
| `PUT /v1/negocios/{id}/articulos/{aid}/stock` | Idem | Ajusta stock, con motivo |
| `GET /v1/negocios/{id}/ganancias` | **`dueno`**, o quien tenga el permiso `ver_costo` que el dueño le dio | Ganancia por artículo, categoría o producto, usando el costo (decisión 221) |

### 5.3 Del admin

| Llamada | Qué hace |
|---|---|
| `GET /v1/admin/negocios?estado=EN_REVISION` | Lista de solicitudes |
| `POST /v1/admin/negocios/{id}/aprobar` · `…/rechazar` · `…/suspender` · `…/reactivar` | Cambios de estado, con motivo (`reactivar` la agregó el paso 3: un suspendido vuelve a `ACTIVO`) |
| `POST /v1/admin/negocios/{id}/categorias-autorizadas` | Activa una categoría cerrada con su evidencia |
| `GET/PUT /v1/admin/categorias` | Árbol, atributos y apertura |

### 5.4 Entre servicios (no las ve el front)

| Llamada | La usa | Qué hace |
|---|---|---|
| `POST /interno/reservas` | `pedidos` | Aparta unidades de uno o varios artículos por **15 minutos**; responde si alcanzan o no |
| `POST /interno/reservas/{id}/consumir` · `…/liberar` | `pedidos` | Descuenta de verdad o libera |
| `GET /interno/articulos/{id}` | `pedidos` | Devuelve el precio **vigente** y los datos para el envío (peso, medidas) |

Las llamadas internas **no se publican por el gateway** y exigen una credencial de servicio 🟡 ver **K4**.

---

## 6. Reglas de negocio de `catalogo` (las que las pruebas deben demostrar)

| # | Regla | Fuente |
|---|---|---|
| R1 | Un negocio no se publica con datos incompletos | `docs/41` §2.2 |
| R2 | Un negocio **no puede elegir** una categoría cerrada si no está autorizada; las prohibidas nunca | `docs/05` §4 bis |
| R3 | Un producto no se **publica** sin peso, medidas, categoría ni los atributos obligatorios | `docs/05` §4 |
| R4 | El precio y el costo son `DECIMAL`; el precio es mayor a 0; el costo es 0 o más | `AGENTS.md` |
| R5 | El **número de productos** y de **unidades** no pasa el límite del plan; al llegar al tope se rechaza con un mensaje que dice cuántos permite | `docs/36` §4 |
| R6 | Las **fotos** por producto no pasan el límite del plan (1 a 5) y cada una pesa a lo sumo 5 MB | `docs/05` §6 |
| R7 | Una foto se **recompone siempre**: WebP, 3 tamaños, sin EXIF; el original no se sirve | `docs/05` §6 |
| R8 | El stock nunca es negativo; la reserva no puede pasar de lo disponible (`stock − reservado`) | `docs/16` §4 |
| R9 | Una reserva **vence a los 15 minutos** y libera las unidades sola | `docs/16` §4, `docs/20` §4 |
| R10 | Reservar y consumir son **idempotentes** (repetir la misma llamada no descuenta dos veces) | `docs/04` RF-E08 |
| R11 | Solo `ACTIVO` con stock sale en la búsqueda pública | `docs/05` §4 |
| R12 | El `costo` **nunca** aparece en una respuesta pública. En las privadas **solo lo ve quien tenga el permiso `ver_costo`**: por defecto **solo el `dueno`**, y el dueño puede dárselo a quien quiera con los ajustes por persona o una plantilla propia (`docs/44`; decisión 264) | decisiones 221 y 264 |
| R13 | Un negocio no ve ni toca productos de otro (**aislamiento**) | `AGENTS.md` regla 4 |
| R14 | Un `empleado` de un negocio solo hace lo que su permiso le deja (con techo) | `docs/43`, `docs/69` |
| R15 | Los cambios de precio, de costo, de stock y de estado del negocio quedan en **auditoría** | `AGENTS.md` |
| R16 | Todo precio o límite sale de **configuración**, no del código | `AGENTS.md` |

---

## 7. Qué espera `catalogo` de los demás servicios

| De quién | Qué necesita | Mientras no exista |
|---|---|---|
| `identidad` | Token **RS256** con los roles `dueno:<id>` (decisión 241) y auditoría (cambio U) | **Bloqueante:** por eso `identidad` va primero (decisión 250) |
| `pagos` | Los **límites del plan** de cada negocio | 🟡 Tabla local `limite_de_plan_negocio` que llena el admin; se reemplaza cuando exista `pagos` (**K5**) |
| `envios` | Las zonas del negocio | 🟡 `zona_id` queda como dato suelto hasta que `envios` exista |
| `pedidos` | Quien llama a la reserva | Se prueba con llamadas de prueba |

---

## 8. Qué se espera de las pruebas (`AGENTS.md` 11.1)

Dado → cuando → entonces, resumido. **Casos de abuso** marcados.

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| C1 | Una cuenta con correo verificado | Crea un negocio | Queda `BORRADOR` y esa persona es `dueno` de **ese** negocio |
| C2 | `[Abuso]` Una cuenta sin correo verificado | Crea un negocio | **403** |
| C3 | Un negocio con datos incompletos | Pide revisión | **400** que dice qué falta (R1) |
| C4 | `[Abuso]` Un `dueno` | Elige una categoría **cerrada** sin autorización | **403** (R2) |
| C5 | `[Abuso]` Un `dueno` | Elige una categoría **prohibida** | **403** siempre, incluso si el admin intenta autorizarla |
| C6 | Un negocio `EN_REVISION` | El admin aprueba | Pasa a `ACTIVO`, queda auditado y ahora sale en la búsqueda |
| C7 | `[Abuso]` Un `dueno` (no admin) | Llama a `…/aprobar` | **403** |
| C8 | Un admin | Rechaza **sin motivo** | **400** |
| C9 | Un producto sin peso, o sin atributo obligatorio | Se publica | **400** (R3) |
| C10 | Un producto con precio 0 o negativo | Se guarda | **400** (R4) |
| C11 | El plan permite 10 productos y ya hay 10 | Crea el 11.º | **409** `LIMITE_DE_PLAN` con el límite en el mensaje (R5) |
| C12 | El plan permite 1 foto | Sube la 2.ª | **409** (R6) |
| C13 | Una foto de 6 MB | Se sube | **413** (R6) |
| C14 | Una foto con ubicación (EXIF) | Se sube | La que se guarda **no trae EXIF** y hay 3 tamaños en WebP (R7) |
| C15 | Un artículo con 5 unidades | Se reservan 6 | **409** `STOCK_INSUFICIENTE` (R8) |
| C16 | Una reserva activa | Pasan 15 minutos | Se libera sola y las unidades vuelven (R9) |
| C17 | La misma reserva | Se pide dos veces con la misma clave | **Una sola** reserva y un solo descuento (R10) |
| C18 | Dos reservas **al mismo tiempo** por la última unidad | Corren a la vez | **Solo una** gana; no hay sobreventa (R8) |
| C19 | Un producto `ACTIVO` sin stock | Se busca | **No sale** (R11) |
| C20 | Un producto de un negocio `SUSPENDIDO` | Se busca | **No sale** |
| C21 | Cualquier búsqueda o ficha | Se lee la respuesta | **No hay** `costo` (R12) |
| C22 | `[Abuso]` Un `empleado` o `encargado` **sin** el permiso `ver_costo` | Pide un producto de su negocio | El `costo` **no viene** (R12, R14) |
| C22b | El `dueno` le da `ver_costo` a un `encargado` (ajuste individual) | El `encargado` pide el producto | El `costo` **sí viene**; si el dueño se lo quita, **ya no** (R12, decisión 264) |
| C22c | `[Abuso]` Un `empleado` | Se da a sí mismo `ver_costo`, o lo pide en otro negocio | **403**; solo el `dueno` de ese negocio da o quita permisos (R13) |
| C23 | `[Abuso]` El `dueno` del negocio X | Pide o edita un producto del negocio Y | **403/404**, y no filtra si existe (R13) |
| C24 | Dos negocios de prueba con productos | Cada uno lista los suyos | Cada uno ve **solo los suyos** (prueba de RLS, criterio de la Fase 1) |
| C25 | El `dueno` | Cambia el precio de un artículo | Queda en auditoría con el antes y el después (R15) |
| C26 | Un artículo | Se pide su ganancia | `precio − costo` por unidad, calculado con `DECIMAL`, sin errores de redondeo |
| C27 | Dos negocios con el **mismo nombre** | Se crean | **Se permite** (decisión 219) y la búsqueda los distingue por ubicación |
| C28 | Un producto | Se «borra» | Pasa a `PAUSADO`; **no desaparece** de la base (`docs/05` §4 regla 7) |
| C29 | Una llamada interna sin credencial de servicio | Se hace | **401** |

Todas las pruebas se escriben **desde esta lista**, no desde el código, y cada una debe fallar si se rompe la regla.

---

## 9. Orden de construcción dentro de la Fase 2

**Avance (22-12-2026):** pasos 1, 2 y 3 ✅ (802 pruebas, revisor independiente en 2 rondas cada uno); paso 4 ✅ (998 pruebas; revisor independiente en 3 rondas: CAMBIOS NECESARIOS, CAMBIOS NECESARIOS, APROBADO).
**Avance (25-12-2026):** paso 5 ✅ (fotos, 1132 pruebas, 2 rondas); paso 6 ✅ (búsqueda pública, 1264 pruebas; revisor independiente en 2 rondas: CAMBIOS NECESARIOS, APROBADO); paso 7 ✅ (reservas de stock, 1433 pruebas; revisor independiente en 2 rondas: CAMBIOS NECESARIOS menores, APROBADO).

| Paso | Qué | Depende de |
|---|---|---|
| 1 | Esqueleto del servicio, esquema `catalogo`, RLS y la prueba con dos negocios (C24) | `identidad` con RS256 y auditoría |
| 2 | Categorías y atributos (con las abiertas y cerradas de `docs/05` §4 bis) | Paso 1 |
| 3 | Negocio: crear, solicitud, aprobar, rechazar, suspender | Pasos 1 y 2 |
| 4 | Producto y artículos, con los límites del plan | Paso 3 |
| 5 | Fotos | Paso 4 |
| 6 | Búsqueda pública | Pasos 4 y 5 |
| 7 | Reservas de stock | Paso 4 |
| 8 | Costo y ganancia (decisión 221) | Paso 4 |

Cada paso lo hace **un agente desarrollador y lo revisa otro** (`AGENTS.md`).

---

## 10. Preguntas para el dueño — contestadas el 22-12-2026

| # | Pregunta | Respuesta del dueño | Decisión |
|---|---|---|---|
| **K1** | ¿La importación por archivo (CSV/Excel) entra en la Fase 2? | **No en la Fase 2.** Entra **después del piloto** (Fase 7): es lo primero que se construye cuando haya negocios reales con catálogos grandes (`docs/13` «Después del MVP») | 260 |
| **K2** | ¿Dónde se audita lo que pasa en `catalogo`? | **Cada servicio con su propia tabla de auditoría, con el mismo formato** | 261 |
| **K3** | ¿Cambiar domicilio o categorías de un negocio activo lo devuelve a revisión? | **Sí** | 262 |
| **K4** | ¿Cómo se autentican las llamadas entre servicios? | **Token de servicio firmado por `identidad`** | 263 |
| **K5** | Mientras `pagos` no exista, ¿los límites del plan van en una tabla local? | **Sí, y se reemplaza después** | 265 |
| **K6** | ¿Quién puede ver el costo? | **Por defecto solo el dueño del negocio, pero es configurable:** el dueño decide a quién le da el permiso `ver_costo` | 264 |
| **K7** | ¿Qué se ve cuando un producto está `AGOTADO`? | **Se oculta** (de la búsqueda **y** de la ficha pública; el negocio y quien tenga permiso lo siguen viendo en su panel) | 266 |

---

## 11. Qué sigue

1. ✅ Contestadas **K1 a K7** (decisiones **260 a 266**, `docs/14`).
2. ✅ `docs/84` aprobado el 22-12-2026 e `identidad` lista (RS256, auditoría, API 1.9.0): se empieza el **paso 1** de §9. El dueño pidió avanzar **sin preguntarle**: los pasos 1 a 8 se hacen en orden, cada uno con su commit local; las dudas que salgan se juntan en una lista para el final.
