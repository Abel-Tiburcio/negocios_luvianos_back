# Changelog de la API de `catalogo`

Formato: `[API MAYOR.MENOR.PARCHE]`. Reglas en `docs/63-versionado-de-la-api.md`.
Siempre en orden: la versión más nueva arriba, y cada versión aparece una sola vez.

## [API 0.7.0] — 2026-12-25

Paso 7 de `docs/84` §9 (`docs/94`): reservas de stock. Migración V7: tabla `reserva_stock`, función `servicio_activo()`, políticas del
modo servicio y dos disparadores. Las rutas son internas (entre servicios): no se publican por el gateway.

### Añadido
- `POST /interno/reservas` — aparta unidades de uno o varios artículos de **un solo negocio** para un pedido. Cuerpo (`snake_case`):
  `{ pedido_id, renglones: [{ articulo_id, cantidad }], minutos? }`. Todo o nada. **201** al crear y **200** con la misma reserva si se
  repite la llamada idéntica (idempotente por `pedido_id`). Respuesta `{ id, pedido_id, negocio_id, estado, creada_en, expira_en, renglones }`.
  Vigencia 15 minutos por defecto; `minutos` opcional de 1 a 30 (tope configurable).
- `POST /interno/reservas/{id}/consumir` — descuenta `stock` y `stock_reservado` lo mismo, recalcula `AGOTADO` y deja `CONSUMIDA`.
  Idempotente (200 con el mismo resultado). Una reserva vencida (pasó `expira_en`, aunque la caducidad no haya corrido) es `409 RESERVA_VENCIDA`.
- `POST /interno/reservas/{id}/liberar` — devuelve lo apartado y deja `LIBERADA`. Idempotente. Una `CONSUMIDA` es `409 RESERVA_CONSUMIDA`.
- `GET /interno/articulos/{id}` — precio vigente, moneda, nombre, unidad, `negocio_id`, `producto_id`, estado (`ACTIVO` o `NO_DISPONIBLE`) y
  `disponible` (`stock − stock_reservado`). **Nunca el costo.**
- Consumir y liberar se permiten con el negocio `SUSPENDIDO`; reservar no.
- Errores nuevos: `409 STOCK_INSUFICIENTE` (dice qué artículo), `409 ARTICULO_NO_DISPONIBLE`, `409 RESERVA_EN_CONFLICTO` (mismo pedido,
  otro cuerpo), `409 RESERVA_VENCIDA`, `409 RESERVA_CONSUMIDA`, `409 RESERVA_LIBERADA` (también al volver a reservar un pedido ya liberado),
  `404 RESERVA_NO_ENCONTRADA`; `400 PETICION_INVALIDA` para cantidades, listas, minutos o ids inválidos.
- Seguridad: solo token de **servicio** (RS256 de `identidad`, `tipo=servicio`, audiencia `catalogo`, `sub` = el servicio). Sin token o
  con cualquier otro (persona, vencido, firma o `kid` ajenos, otra audiencia) el mismo `401 SESION_INVALIDA`; un servicio válido que no
  esté autorizado para la ruta, `403 ACCESO_DENEGADO`. Por ahora solo `pedidos` (lista en configuración).
- Caducidad: tarea programada (cada `PT1M`) que libera por lotes las reservas `ACTIVA` vencidas; segura con varias instancias
  (`FOR UPDATE SKIP LOCKED`); si una reserva falla, las demás siguen; deja `CADUCAR_RESERVA` en la auditoría.
- Auditoría: `RESERVAR_STOCK`, `CONSUMIR_RESERVA`, `LIBERAR_RESERVA` y `CADUCAR_RESERVA` con el servicio que llamó (`sub`), el pedido,
  los artículos y las cantidades, en la misma transacción que el cambio (si la auditoría falla, no queda nada a medias).
- Variables: `CATALOGO_JWT_AUDIENCIA_DE_SERVICIO`, `CATALOGO_SERVICIOS_RESERVAS`, `CATALOGO_SERVICIOS_LECTURA_DE_ARTICULOS`,
  `CATALOGO_RESERVAS_VIGENCIA_POR_DEFECTO`, `_VIGENCIA_MAXIMA`, `_MAX_RENGLONES`, `_MAX_CANTIDAD`,
  `CATALOGO_RESERVAS_CADUCIDAD_HABILITADA`, `_INTERVALO` y `_LOTE`.
- La guardia de arranque vigila la V7 (tabla, RLS forzada, políticas del modo servicio con su expresión exacta, los dos disparadores con
  la huella de su cuerpo, los cuatro índices, las restricciones, los privilegios por columna, los tipos y `servicio_activo()`).

### Revisión del paso 7 (ronda 1)
- `/interno/**` ya no cuenta en el tope por IP; tiene su tope por servicio (`sub`), después de autenticar:
  `CATALOGO_LIMITE_SERVICIO_MAXIMO` (600) y `_VENTANA` (`PT1M`). Antes 200 reservas legítimas de `pedidos` desde una IP daban 80 × `429`.
- `POST /interno/reservas` lee el cuerpo de forma estricta: campo desconocido, número como texto, decimal o con exponente y ids mal
  formados son `400 PETICION_INVALIDA` (sin eco). Antes un campo de más se ignoraba.
- La caducidad deja una sola línea de advertencia por pasada (conteo y tipo del fallo) en vez de una por reserva que falla.
- La guardia de arranque ahora también exige que `trg_articulo_reservas` vigile todo el `UPDATE` (no solo otra columna), rechaza llaves
  foráneas o `CHECK` diferibles (salvo `uq_imagen_producto_orden`) y cualquier regla (`CREATE RULE`) sobre las tablas de `catalogo`.

### Cambiado
- Compatible hacia atrás: ninguna ruta anterior cambia. La aplicación recibe `UPDATE (stock_reservado)` sobre `articulo`, pero un
  disparador lo rechaza si la transacción no trae la marca de servicio (la edición del dueño nunca lo mueve, igual que antes).

## [API 0.6.0] — 2026-12-25

Paso 6 de `docs/84` §9 (`docs/93`): búsqueda pública de productos. Migración V6: función `normalizar_busqueda(text)`, políticas
`lectura_publica` en `valor_atributo` y `sucursal`, y siete índices.

### Añadido
- `GET /v1/catalogo/productos` (pública, sin sesión; un token mandado se ignora). Parámetros `q`, `categoria` (con subcategorías),
  `atr=<atributoId>:<valor>` (hasta 5; solo atributos `visible_en_filtro`), `precio_min`, `precio_max`, `zona`, `orden`
  (`precio_asc|precio_desc|reciente|relevancia`), `pagina` (desde 0) y `tamano` (1 a 50, 20 por defecto; `pagina*tamano` ≤ 10,000).
  Respuesta `{ total, pagina, tamano, productos: [{ id, nombre, categoria_id, precio_desde, moneda, disponible, negocio: { id, nombre },
  foto: { ruta_200, ruta_600 } | null }] }` en `snake_case`; sin costo, stock, SKU, teléfono ni `ruta_original`.
- Errores: `400 PETICION_INVALIDA` (texto fijo, sin repetir el valor), `429 DEMASIADAS_PETICIONES` (60 por minuto por IP en esta ruta,
  `Retry-After`), `503 SERVICIO_NO_DISPONIBLE` con `Retry-After`.
- Variables: `CATALOGO_LIMITE_BUSQUEDA_IP_MAXIMO`, `CATALOGO_LIMITE_BUSQUEDA_IP_VENTANA` y `CATALOGO_BUSQUEDA_*` (largo del texto, palabras,
  atributos, tamaños, filas alcanzables, tiempo máximo).
- La guardia de arranque vigila la V6 (políticas de lectura pública con su expresión exacta, cuerpo/volatilidad/privilegios de la
  función de plegado y los siete índices con su definición completa).

- Búsquedas simultáneas acotadas: `CATALOGO_BUSQUEDA_SIMULTANEAS_MAXIMAS` (4) y `CATALOGO_BUSQUEDA_ESPERA_MAXIMA` (PT1S); sin turno, `503` con
  `Retry-After`. Cada lectura fija `jit = off` y el tope de tiempo locales a la transacción (el JIT no se podía cancelar y volvía lenta la consulta).

### Cambiado
- Compatible hacia atrás: ninguna ruta anterior cambia. La búsqueda es la única ruta pública que ignora un Bearer inválido.

## [API 0.5.0] — 2026-12-24

Paso 5 de `docs/84` §9 (`docs/90`): fotos del producto. Migración V5: tabla `imagen_producto` (RLS forzada), función `publico_activo()` y
políticas `lectura_publica` en `producto`, `articulo` e `imagen_producto`.

### Añadido
- `POST /v1/negocios/{id}/productos/{pid}/imagenes` (multipart, parte `archivo`) → `201` con `{ id, productoId, orden, principal,
  ruta_200, ruta_600, ruta_1200, creadoEn }`; `GET` (lista `{ version, imagenes }`); `DELETE …/imagenes/{iid}`; `PUT …/imagenes/orden`
  `{ orden, version }`; `PUT …/imagenes/{iid}/principal` (`{ version? }`). Cada cambio sube la `version` del producto.
- `GET /v1/catalogo/imagenes/{negocio}/{archivo}` (pública, solo lectura, `image/webp`, `nosniff`, caché inmutable) y
  `GET /v1/catalogo/productos/{id}` (pública: producto `ACTIVO` de negocio `ACTIVO`, artículos sin costo ni stock exacto, y las tres rutas
  de cada foto; nunca `ruta_original`).
- Errores: `413 IMAGEN_DEMASIADO_GRANDE`, `415 FORMATO_NO_SOPORTADO`, `400 IMAGEN_INVALIDA`, `404 IMAGEN_NO_ENCONTRADA`,
  `503 SERVICIO_NO_DISPONIBLE`; `409 LIMITE_DE_PLAN` también por el tope de 5 por producto.
- Reglas: 5 MB de entrada, 8,000 px de lado, 40 megapíxeles (medidos en la cabecera, antes de decodificar), formato por firma de bytes
  (JPG, PNG, WebP; HEIC → 415), salida en WebP calidad 80 con lado mayor de 200, 600 y 1,200 px sin agrandar, sin EXIF ni ningún
  metadato (la orientación del EXIF se aplica antes de quitarlo). El nombre original se ignora; las rutas llevan UUID. Tope de
  decodificaciones simultáneas (semáforo, `503` si no hay turno a tiempo).
- Auditoría: `SUBIR_IMAGEN`, `BORRAR_IMAGEN`, `REORDENAR_IMAGENES`, `MARCAR_IMAGEN_PRINCIPAL` (antes y después con cantidades, ids y bytes).
- Variables: `CATALOGO_IMAGENES_CARPETA` y las de peso, medidas, calidad y concurrencia (ver el README). La ruta de fotos tiene su propio
  tope de cuerpo; las demás conservan 32 KB.
- La guardia de arranque vigila la V5 (políticas exactas, disparador de reglas y disparador de consistencia diferido, orden único diferible,
  índice único parcial de la principal, CHECK completos, privilegios por columna, tipos y funciones sin `SECURITY DEFINER`).
- Dependencia nueva: `com.github.usefulness:webp-imageio:0.11.0` (ver las dudas del README).

### Revisión del paso 5
- `decodificaciones-simultaneas` por defecto `1` (un WebP de 40 MP se decodifica completo); heap recomendado y medición en el README.
- Prueba de arranque del codificador WebP (falla rápido si la librería nativa no carga) y `LinkageError` → `503 SERVICIO_NO_DISPONIBLE`.
- Fotos públicas por URL-capacidad aun con producto en `BORRADOR` o negocio suspendido: decisión pendiente del dueño (README).

### Dudas (se eligió lo más seguro; ver el README)
- Codificador WebP con código nativo (JNI), sin alternativa en Java puro; Alpine/musl sin verificar.
- La ficha pública del producto no existía y se creó mínima; docs/05 §6 dice 1,600 px y docs/90 200/600/1,200 (se siguió docs/90).
- El semáforo es por instancia; el borrado de archivos tras borrar una foto es de mejor esfuerzo.

## [API 0.4.0] — 2026-12-23

Paso 4 de `docs/84` §9 (`docs/88`): productos, artículos, stock y límites del plan. Migración V4: completa `producto` y crea `articulo`,
`valor_atributo` y `limite_de_plan_negocio` (las tres con `negocio_id` y RLS forzada; sin `DELETE`).

### Cambiado (rompe el producto mínimo del paso 1)
- `POST /v1/negocios/{id}/productos` ya no acepta solo `{ nombre, descripcion }`: acepta también `categoriaId`, `pesoKg`, `altoCm`,
  `anchoCm`, `largoCm`, `esFragil`, `requiereRefrigeracion`, `atributos` y `articulos` (0 o más). El negocio debe estar `ACTIVO`
  (`409 NEGOCIO_NO_ACTIVO`) y tener plan (`409 PLAN_NO_CONFIGURADO`). La respuesta incluye ahora los artículos, `version` y fechas.
- `GET /v1/negocios/{id}/productos` devuelve `{ productos: [...con artículos], contador: { productos, limiteProductos, unidades,
  limiteUnidades, planConfigurado } }` en 3 consultas. El aislamiento (403 idéntico, RLS, solo lo propio) no cambia.
- La acción de auditoría de crear un producto sigue siendo `CREAR_PRODUCTO_BORRADOR`.

### Añadido
- `GET /v1/negocios/{id}/productos/{pid}` (con valores de atributo), `PUT` (edita; lo que no viene no cambia; `version?` opcional),
  `POST …/publicar`, `…/pausar`, `…/reactivar` (cuerpo opcional `{ version }`). **No hay `DELETE`**: «borrar» es pausar.
- `POST /v1/negocios/{id}/productos/{pid}/articulos`, `PUT /v1/negocios/{id}/articulos/{aid}` (sku, nombre, precio, costo,
  unidadVenta, atributos) y `PUT …/articulos/{aid}/stock` `{ stock, motivo, version }` (motivo y versión obligatorios; el stock
  es el que queda, no una diferencia; nunca negativo ni bajo lo reservado; dos ajustes a la vez: uno gana y el otro `409`).
- `PUT /v1/admin/negocios/{id}/limites-de-plan` `{ maxProductos, maxUnidades, maxFotos, maxZonas, version? }` (admin + segundo paso +
  `est` + `sid`; reemplazo completo; `null` = sin límite; enteros de 0 o más; auditado con antes y después). La persona dueña **no**
  cambia el suyo (`403 NEGOCIO_PROPIO` para el admin que es dueño; la base lo impide además a quien no es admin).
- Errores nuevos: `409 NEGOCIO_NO_ACTIVO`, `PLAN_NO_CONFIGURADO`, `LIMITE_DE_PLAN`, `SKU_REPETIDO`, `TRANSICION_DE_PRODUCTO_INVALIDA`,
  `STOCK_POR_DEBAJO_DE_LO_RESERVADO`; `404 PRODUCTO_NO_ENCONTRADO`, `ARTICULO_NO_ENCONTRADO`; `400 PRODUCTO_NO_PUBLICABLE` (el `detail`
  dice todo lo que falta), `IMPORTE_INVALIDO`.
- Reglas: precio `> 0` con 2 decimales como máximo y 10 enteros; costo `>= 0` o nulo; stock entero `>= 0`; SKU único por negocio sin
  distinguir mayúsculas; moneda siempre `MXN`. Publicar (`BORRADOR → ACTIVO`) exige peso, tres medidas, categoría elegible, atributos
  obligatorios de la categoría (los de nivel artículo, en todos los artículos) y al menos un artículo con stock. `AGOTADO` lo calcula
  el sistema (sin unidades en ningún artículo; con alguna vuelve a `ACTIVO`); el negocio no lo marca ni lo puede mandar.
- **El costo se guarda y NO se devuelve en ninguna respuesta**; la auditoría lo anota como `[OCULTO]` (y `costo` es clave secreta del
  saneador). Auditoría con antes y después: `CREAR_PRODUCTO_BORRADOR`, `EDITAR_PRODUCTO`, `PUBLICAR_PRODUCTO`, `PAUSAR_PRODUCTO`,
  `REACTIVAR_PRODUCTO`, `CREAR_ARTICULO`, `EDITAR_ARTICULO`, `AJUSTAR_STOCK`, `FIJAR_LIMITES_DE_PLAN`.
- La guardia de arranque cubre las tablas, políticas, disparadores, índices, CHECK y privilegios nuevos (y recalcula los md5 de las
  funciones `producto_reglas` y `articulo_reglas`).

### Endurecido tras la revisión del paso 4
- `PUT /v1/admin/negocios/{id}/limites-de-plan` exige los **cuatro** campos escritos (`null` solo si se manda a propósito = sin límite; un
  campo ausente o `{}` es `400`) y la `version` cuando el negocio ya tiene fila (sin ella `400`; desfasada `409`).
- Un artículo nuevo, o editado, de un producto que ya salió de `BORRADOR` (activo, agotado o pausado) exige los atributos obligatorios
  de nivel artículo de su categoría: `400 PRODUCTO_NO_PUBLICABLE` que los nombra.
- SKU: se guarda en NFC y se compara por una **clave** (NFKC + minúsculas con `Locale.ROOT`, columna `sku_clave` con su índice único):
  «café» en NFC y NFD, `A-1` y `a-1`, `İ` e `i̇` son el mismo SKU (409 igual en cuerpos separados y en el mismo cuerpo). Solo letras,
  números, marcas, espacio y `- _ . / #`: ancho completo, ligaduras, emoji y símbolos son `400`.
- Los cuerpos con una clave JSON repetida (`"precio":5,"precio":-1`) son `400` (`STRICT_DUPLICATE_DETECTION`).
- Base: `precio_lista` y `costo` rechazan `NaN`; la aplicación ya **no puede** actualizar `stock_reservado` (UPDATE por columna; lo moverá
  el servicio de reservas con su propio rol); un trigger mantiene `AGOTADO` también por SQL directo (sin stock en todos los artículos
  de un producto publicado pasa a `AGOTADO`; con stock vuelve a `ACTIVO`).
- La guardia de arranque ahora vigila también tipos y precisión de las columnas de V4, nulabilidad, defaults, columnas de más, la lista
  EXACTA de disparadores por tabla, que las funciones de reglas no sean `SECURITY DEFINER` ni lleven `SET`, que ninguna llave
  foránea tenga `ON DELETE`/`ON UPDATE` distinto de `NO ACTION` y las columnas actualizables de `articulo`.
- Publicar, pausar y reactivar con una `version` desfasada: `409` (la versión sigue siendo opcional en esos tres cuerpos).

### Segunda revisión del paso 4
- El disparador de disponibilidad ahora **toma el producto** (`FOR UPDATE`) y **sube su `version`** cuando mueve el estado
  (`ACTIVO` ↔ `AGOTADO`): quien leyó el producto antes recibe `409` al pausarlo o editarlo con la versión vieja.
- La auditoría de `AJUSTAR_STOCK` y `CREAR_ARTICULO` anota el estado del producto de **antes de verdad** (se lee antes de tocar el
  artículo) y el de después (se relee de la base, no de la memoria de la transacción). `CREAR_ARTICULO` ahora trae `datos_antes`
  con solo `estadoDelProducto`.
- `PUT …/limites-de-plan` toma el candado del negocio: seis administradores a la vez sobre un negocio sin fila dejan una sola fila y
  ningún `500` (el que pierde recibe `400` si no llevaba `version`, o `409` si la llevaba desfasada); la llave primaria repetida
  también se traduce a `409 VERSION_DESACTUALIZADA` como defensa.
- `DatosDeArticuloNuevo`, `CambiosDeArticulo`, `SolicitudDeArticuloRest` y `CambiosDeArticuloRest` ocultan el costo en su `toString`.
- Unidades del plan = suma de `stock` (las reservadas **cuentan**); decisión 🟡 en `docs/88` §3, fijada por prueba.
- El costo **no se puede borrar** con `PUT` de un artículo: `costo: null` significa «sin cambio» (como todo campo ausente). Poner un
  costo de nuevo en `0` sí se puede; dejarlo vacío otra vez no tiene ruta en este paso.
- Pendiente (baja, no se hizo): la guardia aún no vigila `CREATE RULE`, `GRANT … WITH GRANT OPTION`, llaves foráneas `DEFERRABLE`,
  funciones `IMMUTABLE`, `CHECK`/`UNIQUE` extra ni `COLLATE` distintos.

### Dudas elegidas por seguridad (sin acción)
- (H11) Un negocio `SUSPENDIDO` o en revisión **puede** seguir cambiando precio, nombre y stock de lo que ya tiene (solo no crea, publica
  ni reactiva). Es una duda de producto: ¿debe quedar congelado el catálogo mientras está suspendido?
- `maxFotos` y `maxZonas` se guardan pero todavía nadie los consume: los usarán fotos y zonas en pasos futuros.
- Solo un negocio `ACTIVO` crea, publica o reactiva; editar, ajustar stock y pausar se permiten aunque se suspenda.
- Sin fila de límites no se crea nada ni se sube stock; los `PAUSADO`, `AGOTADO` y `BORRADOR` cuentan para el límite de productos.
- Publicar exige stock mayor a 0 en algún artículo. `AGOTADO` se calcula con el stock total (no con lo disponible).
- El artículo no tiene estado propio; los valores de atributo no se pueden quitar; V4 normaliza a `BORRADOR` cualquier producto viejo.

## [API 0.3.0] — 2026-12-22

Paso 3 de `docs/84` §9 (`docs/87`): el negocio (alta, solicitud, aprobación, rechazo, suspensión, categorías autorizadas y ficha
pública). Migración V3: completa `negocio` y crea `sucursal` y `negocio_categoria_autorizada`.

### Añadido
- Rutas de la persona dueña (con sesión; el dueño sale **siempre** del `sub` del token, nunca del cuerpo; también vale el rol `dueno:<id>`):
  - `POST /v1/negocios` `{ nombreComercial, descripcion?, telefono?, categoriaPrincipalId?, municipioId?, direccion?, lat?, lng?,
    zonaId?, horario? }` (201): crea un `BORRADOR`. Exige cuenta verificada (`est=ACTIVO`); si no, `403 CUENTA_NO_VERIFICADA`.
    Dos negocios pueden llamarse igual. Domicilio = `direccion` + `lat` + `lng` juntos. `horario` = lista de
    `{ dia (LUNES..DOMINGO), abre (HH:mm), cierra (HH:mm) }`.
  - `PUT /v1/negocios/{id}` (200): edita (todo opcional; `null` = no cambiar; `descripcion` en blanco la borra; `version?` opcional,
    si no es la vigente `409 VERSION_DESACTUALIZADA`). Solo en `BORRADOR` o `ACTIVO`; en `EN_REVISION` o `SUSPENDIDO`
    `409 NEGOCIO_NO_EDITABLE`. Un `ACTIVO` que cambia **domicilio o categoría** vuelve a `EN_REVISION`; teléfono, horario, nombre y
    descripción no. **El cuerpo no puede fijar** estado, dueño, motivos, logo, id ni versión: se ignoran.
  - `POST /v1/negocios/{id}/solicitud` (200): `BORRADOR → EN_REVISION`. Falta algo: `400 DATOS_INCOMPLETOS` y el `detail` dice qué
    (categoría, domicilio con pin, teléfono, horario). Otro estado: `409 TRANSICION_INVALIDA`.
  - `GET /v1/negocios/{id}/solicitud` (200): el negocio completo con su estado y el motivo de rechazo o de suspensión.
  - `GET /v1/negocios` (200): `{ negocios: [{ id, nombreComercial, estado, motivoRechazo, motivoSuspension, version, creadoEn }] }`
    solo los de quien llama.
  - Quien no es la persona dueña recibe `403 SIN_PERMISO` **idéntico exista o no el negocio**.
- Rutas de administración (admin + segundo paso + `est=ACTIVO` + `sid`, igual que el paso 2): `GET /v1/admin/negocios?estado=`,
  `POST /v1/admin/negocios/{id}/aprobar`, `/rechazar` `{ motivo }`, `/suspender` `{ motivo }`, `/reactivar`
  (esta última no estaba en `docs/84` §5.3: sale de N16) y `POST /v1/admin/negocios/{id}/categorias-autorizadas`
  `{ categoriaId, evidencia }` (201). Todas aceptan `version?`. Un admin **nunca** decide sobre un negocio propio:
  `403 NEGOCIO_PROPIO`. Motivo o evidencia vacíos: `400`. Un paso que no existe: `409 TRANSICION_INVALIDA`.
  Categoría `PROHIBIDA` o `ABIERTA`: `409 CATEGORIA_NO_AUTORIZABLE`; repetida: `409 CATEGORIA_YA_AUTORIZADA`.
- `GET /v1/catalogo/negocios/{id}` (pública, sin sesión; `HEAD` y `OPTIONS` tampoco): solo un negocio `ACTIVO`, con `id`,
  `nombreComercial`, `descripcion`, `logoUrl`, `categoria { id, nombre }` y `municipioId`. **Sin** teléfono, dueño, domicilio, horario,
  estado, motivos ni versión. Uno que no existe, en borrador, en revisión o suspendido da el **mismo** `404 NEGOCIO_NO_ENCONTRADO`.
- Categorías: un negocio elige una `ABIERTA` (y su padre también), o una `CERRADA` que el admin le haya autorizado. `PROHIBIDA`,
  `CERRADA` sin autorizar o inexistente: el mismo `403 CATEGORIA_NO_PERMITIDA`.
- Auditoría (con antes y después; si falla el cambio se deshace; los rechazos también, con tope): `CREAR_NEGOCIO`, `EDITAR_NEGOCIO`,
  `DEVOLVER_NEGOCIO_A_REVISION`, `SOLICITAR_REVISION_DE_NEGOCIO`, `APROBAR_NEGOCIO`, `RECHAZAR_NEGOCIO`, `SUSPENDER_NEGOCIO`,
  `REACTIVAR_NEGOCIO`, `AUTORIZAR_CATEGORIA_DE_NEGOCIO`. El teléfono se audita enmascarado.
- No hay `DELETE` de negocios: se suspenden.

### Seguridad
- La base defiende los **estados** por sí sola (disparador `trg_negocio_reglas`): un negocio nace `BORRADOR`, solo se dan los pasos
  permitidos, aprobar/rechazar/suspender/reactivar exigen `admin_activo()`, y pedir revisión exige datos completos (categoría,
  teléfono, sucursal activa con domicilio y horario). **Matiz:** devolver a revisión un `ACTIVO` que cambia domicilio o categoría
  (K3) y que un `ACTIVO` siga completo después de editar solo lo hace valer el dominio; un SQL directo podría dejar un `ACTIVO`
  sin teléfono o sin domicilio.
- Nuevas políticas de lectura de `negocio`: `lectura_admin` (`admin_activo()`), `lectura_publica` (`estado = 'ACTIVO'`) y
  `lectura_del_dueno` (`usuario_dueno_id = dueno_activo()`, variable `app.dueno_id` fijada solo por la transacción «mis negocios»).
  La escritura sigue siendo solo por negocio activo; el admin escribe un negocio fijando admin **y** ese negocio. La guardia de arranque
  conoce cada política con su expresión exacta (también `aislamiento_por_negocio`, con USING y WITH CHECK), el **cuerpo** de los dos
  disparadores (md5 del texto, no solo cuántas reglas llevan), los índices, la definición **completa** de los CHECK y los privilegios nuevos
  (`negocio`: SELECT/INSERT/UPDATE; `sucursal`: SELECT/INSERT/UPDATE; `negocio_categoria_autorizada`: SELECT/INSERT; nunca DELETE).

### Límites conocidos
- `lectura_publica` es una política de la base: cualquier transacción puede leer los negocios `ACTIVO` (no los demás). La aplicación
  solo lee de ellos las columnas públicas por la ficha, pero un SQL escrito a mano dentro de la aplicación vería también su teléfono.
- **Precondición de V3:** en una base con filas de desarrollo, un negocio `SUSPENDIDO` sin motivo hace fallar la migración, y un
  `ACTIVO` preexistente sin teléfono ni sucursal queda `ACTIVO` y público. En producción no hay filas (antes no existía el alta).
- Dudas sin acción: responder `403` a quien no es dueña tarda un poco más que para un negocio inexistente (2.45 ms contra 1.77 ms
  medidos en la solicitud); un horario no cierra pasada la medianoche; la autorización de una categoría cerrada no se revoca;
  `municipioId` y `zonaId` no se validan contra nada todavía.
- El pin se acepta con hasta **6 decimales** (los que se guardan); con más es `400` (antes se redondeaba hasta 20).
- `est=ACTIVO` es lo que hoy significa «cuenta con correo verificado»: el token de `identidad` no trae otro dato.
- Una sola categoría principal por negocio y una sola sucursal; la lista de categorías secundarias y varias sucursales llegan después.

## [API 0.2.0] — 2026-12-22

Paso 2 de `docs/84` §9 (`docs/86`): categorías y atributos. Migración V2 con el árbol de arranque de `docs/05` §4 bis.

### Añadido
- `GET /v1/catalogo/categorias` (pública, sin sesión; `HEAD` y `OPTIONS` tampoco piden sesión, para el preflight de CORS): `{ categorias: [{ id, nombre, atributos, hijas }] }` solo con las categorías
  **abiertas** (y cuyo padre también lo es); las cerradas y las prohibidas no salen ni por su nombre. Cada atributo trae
  `nombre`, `nivel`, `obligatorio`, `visibleEnFiltro` y `heredado` (las hijas heredan los atributos de su padre). Sin versiones,
  fechas, estado de apertura ni datos de quien administra. Cuenta para el tope por IP.
- Rutas de administración (`/v1/admin/**`): **siempre** `admin` con la marca del segundo paso (`amr` con `mfa`) y un acceso de sesión
  activa (`est=ACTIVO` y `sid` UUID; sin ellos, `401 SESION_INVALIDA`). Quien no es admin:
  `403 ACCESO_DENEGADO`; admin sin la marca: `403 SEGUNDO_PASO_REQUERIDO`; sin sesión: `401`.
  - `GET /v1/admin/categorias` y `GET /v1/admin/categorias/{id}`: el árbol completo y una categoría, con `estadoApertura` y `version`.
  - `POST /v1/admin/categorias` `{ nombre, padreId?, estadoApertura? }` (201; sin estado nace `CERRADA`). **No crea categorías
    `PROHIBIDA`**: pedirlo es `409 APERTURA_NO_PERMITIDA` (las prohibidas nuevas entran por migración).
  - `PUT /v1/admin/categorias/{id}` `{ nombre?, estadoApertura?, version }` (200): abrir, cerrar o renombrar.
  - `POST /v1/admin/categorias/{id}/atributos` `{ nombre, nivel, obligatorio?, visibleEnFiltro? }` (201).
  - `PUT /v1/admin/categorias/{id}/atributos/{atributoId}` `{ nombre?, obligatorio?, visibleEnFiltro?, version }` (200; el nivel no cambia).
  - No hay `DELETE`: una categoría no se borra, se cierra.
- Errores: `400 NOMBRE_INVALIDO` (vacío, más de 100 caracteres, control, NUL, invisibles, relleno de hangul, braille en blanco, espacios
  que no sean el normal, sustitutos sueltos, o una palabra que mezcla latín con cirílico o griego), `400 PETICION_INVALIDA`
  (falta `nivel` o `version`), `404 CATEGORIA_NO_ENCONTRADA` / `ATRIBUTO_NO_ENCONTRADO`, `409 NOMBRE_REPETIDO` (único por padre, o por
  categoría para atributos, sin acentos ni mayúsculas), `409 ARBOL_DE_DOS_NIVELES`, `409 CATEGORIA_PROHIBIDA` (una prohibida no cambia
  nunca ni lleva hijas ni atributos), `409 APERTURA_NO_PERMITIDA` (una existente no pasa a prohibida), `409 VERSION_DESACTUALIZADA`
  (otro admin cambió lo mismo antes).
- Auditoría en `catalogo.auditoria`: `CREAR_CATEGORIA`, `CAMBIAR_CATEGORIA`, `AGREGAR_ATRIBUTO_CATEGORIA`, `CAMBIAR_ATRIBUTO_CATEGORIA`
  con el antes y el después; si la auditoría falla el cambio se deshace. Los rechazos también se anotan, con tope.

### Límites conocidos
- La unicidad del nombre entre **padre e hija** (un atributo no se repite entre una categoría, su padre y sus hijas) la revisa el caso de
  uso, no la base: dos administradores que lo intenten a la vez, en categorías distintas del mismo linaje, pueden dejar un repetido.
  La unicidad dentro de **una** categoría y de **un** padre sí la garantizan los índices únicos (la carrera da `409`).
- La lista de sesiones revocadas de `identidad` no llega a `catalogo`: un acceso ya emitido vale hasta que vence (15 minutos).

### Seguridad
- Al arrancar, la guardia de la base comprueba también que **esté** lo que protege a las categorías (políticas exactas, disparadores
  habilitados, índices únicos, CHECK, funciones `admin_activo()` y `negocio_activo()` estables, privilegios, categorías prohibidas de
  arranque), no solo que no sobre nada.
- `categoria` y `atributo_categoria` son tablas globales (sin `negocio_id`): la aplicación solo puede `SELECT`, `INSERT` y `UPDATE`
  (nunca `DELETE`), y la RLS forzada solo deja escribir en una transacción de administrador (`catalogo.admin_activo()`). El guardia
  de arranque conoce las tablas y no deja arrancar si cambian sus privilegios o sus políticas.

## [API 0.1.0] — 2026-12-22

Paso 1 de `docs/84` §9: esqueleto del servicio, aislamiento por negocio y auditoría propia. Solo existe lo necesario
para demostrar el aislamiento (C23 y C24); las rutas reales del catálogo llegan en los pasos siguientes.

### Añadido
- `GET /actuator/health` (pública): `{ "estado": "ok", "base": "ok" }`; `503` con `base: error` si la base no responde.
- `POST /v1/negocios/{negocioId}/productos` (201, con sesión): `{ nombre, descripcion? }` crea un producto en `BORRADOR`.
  Exige rol `dueno` o `encargado` **en ese negocio** (claim `rol` del token de `identidad`); sin él, `403 SIN_PERMISO` con el
  mismo cuerpo exista o no el negocio. Con rol pero negocio inexistente, `404 NEGOCIO_NO_ENCONTRADO`. Nombre vacío o de más de
  200 caracteres: `400 NOMBRE_INVALIDO`. El negocio sale solo de la ruta. Audita `CREAR_PRODUCTO_BORRADOR` (también el rechazo).
- `GET /v1/negocios/{negocioId}/productos` (200, con sesión): `{ productos: [...] }` solo del negocio de la ruta, del más nuevo al
  más viejo, con tope configurable (`CATALOGO_LISTADO_MAXIMO`). Exige rol `dueno`, `encargado` o `empleado` en ese negocio.
- Errores en el mismo formato RFC 7807 que `identidad` (`type`, `title`, `status`, `detail`, `codigo`, `traza`); `401 SESION_INVALIDA`
  para token ausente, vencido, de firma, algoritmo o `kid` malos, o si no se puede leer el JWKS de `identidad` (falla cerrada).

### Límites y errores
- `429 DEMASIADAS_PETICIONES` con `Retry-After` al pasar el tope por IP (toda la API salvo la salud) o por usuario; corta antes de
  validar el token, de abrir transacción y de auditar, y nunca deja fila de auditoría. Los topes son configuración (`CATALOGO_LIMITE_*`).
- La auditoría de rechazos tiene tope: un mismo rechazo se anota una vez por ventana y cada usuario tiene un máximo por ventana.
- `413 CUERPO_DEMASIADO_GRANDE` si el cuerpo pasa `CATALOGO_CUERPO_MAXIMO_BYTES` (también si llega por partes).
- Nombre y descripción del producto rechazan NUL, caracteres de control y sustitutos UTF-16 sueltos (`400 NOMBRE_INVALIDO`); la
  descripción admite saltos de línea y tabuladores.
- Los errores que corta Tomcat antes de Spring (token o cabecera enorme) salen en RFC 7807, no en HTML.

### Seguridad
- Tokens: solo RS256 con `kid` conocido por el JWKS de `identidad`; HS256, `none` y cualquier otro algoritmo se rechazan.
- Base: esquema `catalogo` con RLS **activada y forzada** por `negocio_id`; la aplicación usa un usuario sin BYPASSRLS que no es
  dueño de las tablas y el servicio no arranca si no se cumple.
