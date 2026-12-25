# Servicio `catalogo`

Negocios, categorías, productos y artículos de Ruta Luvianos (`docs/84`). **Estado: paso 7 de `docs/84` §9** — esqueleto,
validación de los tokens de `identidad`, esquema `catalogo` con **aislamiento por negocio (RLS)**, auditoría propia,
**categorías y atributos** (`GET /v1/catalogo/categorias` pública y `/v1/admin/categorias` para el admin con segundo paso) y, nuevo,
**el negocio**: alta, solicitud de revisión, aprobación, rechazo, suspensión, categorías autorizadas y ficha pública.
Y, nuevo (paso 4), **productos, artículos, stock y límites del plan**: crear (siempre `BORRADOR`), editar, publicar, pausar y reactivar
productos; artículos con precio `DECIMAL(12,2)` y stock; ajuste de stock con motivo y versión; el contador «12 de 40»; y
`PUT /v1/admin/negocios/{id}/limites-de-plan` (los valores del plan los carga el admin, no el código). **El costo se guarda pero ninguna
respuesta lo devuelve** (se muestra en el paso 8) y la auditoría lo anota como `[OCULTO]`.
Y, nuevo (paso 5, `docs/90`), **las fotos del producto**: hasta 5 por producto (y las que permita `max_fotos` del plan); se suben en
`multipart`, el servidor decide el formato por los bytes, comprueba peso y medidas antes de decodificar, endereza según el EXIF, **quita
todos los metadatos** y guarda tres WebP (lado mayor 200, 600 y 1,200 px, sin agrandar, calidad 80). Se pueden borrar, reordenar y marcar
una como principal; el archivo se sirve en `GET /v1/catalogo/imagenes/{negocio}/{archivo}` y la ficha pública
`GET /v1/catalogo/productos/{id}` trae las tres rutas por foto.
Y, nuevo (paso 6, `docs/93`), **la búsqueda pública de productos** `GET /v1/catalogo/productos` (sin sesión): texto, categoría (con sus
subcategorías), atributos, precio, zona, orden y páginas; devuelve tarjetas sin costo, stock, SKU, teléfono ni ruta original.
Y, nuevo (paso 7, `docs/94`), **las reservas de stock** entre servicios (`/interno/**`, solo con token de servicio): reservar, consumir,
liberar, leer un artículo y la caducidad automática. Las ganancias llegan en el paso 8.

## Qué es / dónde está / qué hace

| Qué es | Dónde está | Qué hace |
|---|---|---|
| **Servicio** `catalogo` | `services/catalogo`, puerto `8071` | Guarda negocios, categorías y productos: alta y revisión del negocio (`/v1/negocios`, `/v1/admin/negocios`), ficha pública (`/v1/catalogo/negocios/{id}`) y `/v1/negocios/{id}/productos` |
| **Servicio** `identidad` | `services/identidad`, puerto `8070` | Emite el token de acceso (RS256) y publica su clave pública en `/.well-known/jwks.json`; `catalogo` solo **lee** ese JWKS |
| **Base** PostgreSQL | `infra/` (contenedor), puerto `5423`, esquema `catalogo` | Guarda las filas; con RLS **activada y forzada** solo deja ver el negocio activo de cada transacción |
| **Persona** (dueño, encargado, empleado) | Su teléfono o navegador | Llama con su token; sus roles `dueno:<negocioId>`… viajan **dentro del token** |

## Límites conocidos de las categorías

- **Carrera padre/hija:** que el nombre de un atributo no se repita entre una categoría, su padre y sus hijas lo revisa el caso de
  uso, no la base; dos administradores a la vez en categorías distintas del mismo linaje pueden dejar un repetido. Dentro de una
  misma categoría (y de un mismo padre) sí lo garantizan los índices únicos: la carrera da `409`.
- **Sesiones revocadas:** la lista de sesiones revocadas de `identidad` **no llega a `catalogo`**. En `/v1/admin/**` se exige un
  acceso con `est=ACTIVO` y `sid` UUID, pero un acceso ya emitido de una sesión cerrada vale hasta que vence (15 minutos).
- **Prohibidas:** `POST /v1/admin/categorias` no crea categorías `PROHIBIDA`; las nuevas entran por migración.

## Arranque: tres comandos (desde la raíz del repo)

```bash
# 1) Base de datos (el PostgreSQL de infra/) y el usuario de base de la aplicación (SIN privilegios para saltarse la RLS)
(cd infra && docker compose up -d) && ENTORNO=desarrollo CATALOGO_APP_CONTRASENA=cambiar_en_produccion ./infra/scripts/preparar-catalogo.sh

# 2) La aplicación (compila, migra con el usuario dueño de las tablas y arranca en :8071). `identidad` debe estar en :8070.
#    El orden 1 -> 2 da igual para los permisos (el script crea el grupo `catalogo_aplicacion` y la migración le da sus
#    privilegios), pero la aplicación necesita que el usuario del paso 1 exista para conectarse.
cd services/catalogo && CATALOGO_DB_MIGRACION_CONTRASENA=rutaluvianos_dev /opt/maven/bin/mvn -B spring-boot:run

# 3) Una llamada de ejemplo (salud; sin token)
curl -s localhost:8071/actuator/health
```

Para crear un producto hace falta un token real de `identidad` con rol `dueno:<negocioId>` y un negocio existente (se da de alta
con `POST /v1/negocios`, ya sin insertar filas a mano):

```bash
# 1. El admin (con segundo paso) fija el plan del negocio; sin esa fila no se crea nada (409 PLAN_NO_CONFIGURADO)
curl -s -X PUT localhost:8071/v1/admin/negocios/$NEGOCIO/limites-de-plan -H "Authorization: Bearer $TOKEN_ADMIN" \
     -H 'Content-Type: application/json' -d '{"maxProductos":40,"maxUnidades":null,"maxFotos":null,"maxZonas":null}'
# 2. La persona dueña crea el producto (negocio ACTIVO) con sus artículos y lo lista con el contador
curl -s -X POST localhost:8071/v1/negocios/$NEGOCIO/productos -H "Authorization: Bearer $TOKEN" \
     -H 'Content-Type: application/json' \
     -d '{"nombre":"Tortillas de maíz","articulos":[{"sku":"TORT-1","nombre":"Kilo","precio":"28.50","costo":"19","stock":20,"unidadVenta":"kilo"}]}'
curl -s localhost:8071/v1/negocios/$NEGOCIO/productos -H "Authorization: Bearer $TOKEN"
```

## Tabla de puertos

| Puerto | Qué | Dueño |
|---|---|---|
| `5423` | PostgreSQL de Ruta Luvianos (todos los esquemas: `identidad`, `catalogo`…) | Ruta Luvianos |
| `8070` | API de `identidad` | Ruta Luvianos |
| **`8071`** | **API de `catalogo`** (`CATALOGO_PUERTO`) | Ruta Luvianos |
| `5434` · `8080` | **Reservados:** Tortillerías Luvianos ya los usa | otro proyecto |

## Variables de entorno (`.env.example`; el `.env` real nunca se versiona)

| Variable | Para qué | Si falta |
|---|---|---|
| `CATALOGO_DB_URL` | URL JDBC de la base | usa `localhost:5423/rutaluvianos` |
| `CATALOGO_DB_USUARIO` · `CATALOGO_DB_CONTRASENA` | usuario **de la aplicación** (miembro de `catalogo_aplicacion`) | `catalogo_app` / `cambiar_en_produccion` (solo desarrollo) |
| `CATALOGO_DB_MIGRACION_USUARIO` · `CATALOGO_DB_MIGRACION_CONTRASENA` | usuario que **migra** (dueño de las tablas) | **no arranca** sin la contraseña |
| `CATALOGO_APP_CONTRASENA` | solo para `infra/scripts/preparar-catalogo.sh`: la contraseña del usuario de la aplicación | el script se niega |
| `CATALOGO_JWT_JWKS_URL` | dónde está el JWKS de `identidad` | `http://localhost:8070/.well-known/jwks.json` |
| `CATALOGO_JWT_EMISOR` | emisor (`iss`) que deben traer los tokens | `rutaluvianos-identidad` |
| `CATALOGO_JWT_AUDIENCIA` | si se define, el token debe traerla en `aud` | vacía: no se exige |
| `CATALOGO_JWKS_CACHE_TTL` · `CATALOGO_JWKS_ESPERA_MINIMA` | caché del JWKS y mínimo entre descargas | `PT5M` · `PT10S` |
| `CATALOGO_JWT_AUDIENCIA_DE_SERVICIO` | audiencia **obligatoria** de los tokens de servicio (`/interno/**`) | `catalogo` |
| `CATALOGO_SERVICIOS_RESERVAS` · `CATALOGO_SERVICIOS_LECTURA_DE_ARTICULOS` | qué servicios (el `sub` del token, separados por coma) llaman a reservar/consumir/liberar y a leer un artículo | `pedidos` · `pedidos` |
| `CATALOGO_RESERVAS_VIGENCIA_POR_DEFECTO` · `_VIGENCIA_MAXIMA` | duración de una reserva y tope de `minutos` | `PT15M` · `PT30M` |
| `CATALOGO_RESERVAS_MAX_RENGLONES` · `_MAX_CANTIDAD` | renglones por llamada y unidades por renglón | `50` · `10000` |
| `CATALOGO_RESERVAS_CADUCIDAD_HABILITADA` · `_INTERVALO` · `_LOTE` | si corre la tarea que libera las vencidas en esta instancia, cada cuánto y de a cuántas reservas por lote | `true` · `PT1M` · `100` |
| `CATALOGO_LISTADO_MAXIMO` | tope de filas del listado | `100` |
| `CATALOGO_LIMITE_IP_MAXIMO` · `_VENTANA` | peticiones por IP a toda la API (429 con `Retry-After`) | `120` por `PT1M` |
| `CATALOGO_LIMITE_BUSQUEDA_IP_MAXIMO` · `_VENTANA` | peticiones por IP a la búsqueda pública (tope propio, aparte del general) | `60` por `PT1M` |
| `CATALOGO_BUSQUEDA_*` | largo del texto (80), palabras (8), atributos (5), tamaños (20/50), filas alcanzables (10,000), tiempo máximo (`PT5S`), búsquedas simultáneas (4, `SIMULTANEAS_MAXIMAS`) y espera por turno (`PT1S`, `ESPERA_MAXIMA`) | ver `application.yml` |
| `CATALOGO_LIMITE_USUARIO_MAXIMO` · `_VENTANA` | peticiones por usuario (el `sub` del token) | `60` por `PT1M` |
| `CATALOGO_LIMITE_SERVICIO_MAXIMO` · `_VENTANA` | llamadas por servicio (el `sub` del token de servicio) a `/interno/**`; esas rutas NO cuentan en el tope por IP | `600` por `PT1M` |
| `CATALOGO_PROXY_CONFIABLE` | `true` solo detrás del túnel de Cloudflare: la IP sale de `CF-Connecting-IP` | `false` |
| `CATALOGO_AUDITORIA_RECHAZO_REPETIDO_VENTANA` | un mismo rechazo se audita una vez por ventana | `PT10M` |
| `CATALOGO_AUDITORIA_RECHAZOS_POR_USUARIO_MAXIMO` · `_VENTANA` | rechazos auditados por usuario | `20` por `PT1H` |
| `CATALOGO_CUERPO_MAXIMO_BYTES` · `CATALOGO_CABECERA_MAXIMA` | tope del cuerpo (413) y de las cabeceras (400) | `32768` · `16KB` |
| `CATALOGO_IMAGENES_CARPETA` | carpeta donde se guardan los WebP (un subdirectorio por negocio); en producción, un volumen aparte con respaldo | `./datos-imagenes` |
| `CATALOGO_IMAGENES_ENTRADA_MAXIMA_BYTES` · `_PETICION_MAXIMA_BYTES` | peso máximo de la foto subida (413) y de la petición completa de la ruta de fotos | `5242880` · `5308416` |
| `CATALOGO_IMAGENES_LADO_MAXIMO` · `_MEGAPIXELES_MAXIMOS` · `_CALIDAD` | lado máximo (px), megapíxeles máximos (se miden en la cabecera, antes de decodificar) y calidad WebP | `8000` · `40` · `80` |
| `CATALOGO_IMAGENES_DECODIFICACIONES_SIMULTANEAS` · `_ESPERA_MAXIMA` | cuántas fotos se decodifican a la vez y cuánto espera una por turno (503 si no llega); ver «Memoria» abajo | `1` · `PT30S` |
| `ENTORNO` | `desarrollo`, `qa` o `produccion`; en `produccion` el JWKS exige `https` (salvo en el propio equipo) | `desarrollo` |

**Ninguna clave va en el repositorio:** `catalogo` solo necesita la clave **pública** de `identidad`, que lee de su JWKS.

## Cómo se garantiza el aislamiento (docs/84 C23 y C24)

1. **El token manda qué negocios puede tocar quien llama:** los roles `dueno:<id>`, `encargado:<id>`, `empleado:<id>` se leen del claim
   `rol`. Sin rol **en ese negocio** es `403` con el mismo cuerpo exista o no el negocio (no se filtra qué negocios hay).
2. **La base lo refuerza:** cada transacción fija `app.negocio_id` con `set_config(..., true)` (vale solo hasta el fin de la transacción,
   nunca se queda en la conexión del pool). Las políticas RLS de `negocio`, `producto` y `auditoria` están **activadas y forzadas**:
   una consulta sin `WHERE` solo ve el negocio activo y sin negocio activo no ve nada.
3. **El usuario de la aplicación no se salta nada:** sin superusuario, sin `BYPASSRLS`, sin ser dueño de las tablas. Si no se cumple,
   `GuardiaDeAislamiento` impide que el servicio arranque.

## El negocio (paso 3, `docs/87`)

- **Ciclo:** `BORRADOR → EN_REVISION → ACTIVO ⇄ SUSPENDIDO`; el admin rechaza (vuelve a `BORRADOR` con motivo) y un `ACTIVO` que cambia
  domicilio o categoría vuelve a `EN_REVISION`. Lo defienden el dominio (`EstadoDeNegocio`, `Negocio`) **y** un disparador de la base.
- **Quién es la persona dueña:** el `sub` del token igual al `usuario_dueno_id` guardado, o el rol `dueno:<id>`. Cualquier otra persona
  recibe el mismo `403` exista o no el negocio. Un admin no decide sobre un negocio suyo.
- **Contextos de la base:** `app.negocio_id` (un negocio), `app.admin` (lectura de todos) y `app.dueno_id` («mis negocios»), todos
  `set_config(..., true)` por transacción. La ficha pública lee solo `estado = 'ACTIVO'`.

## Precondiciones de la migración V3 y dudas abiertas

- **V3 sobre una base con filas de desarrollo:** un negocio `SUSPENDIDO` sin motivo hace **fallar** la migración (el CHECK
  `chk_negocio_motivo_suspension` lo exige); hay que ponerle motivo o borrarlo antes. Un `ACTIVO` preexistente **sin teléfono ni
  sucursal queda `ACTIVO` y público** (la migración no lo revisa). En producción no hay filas: antes de este paso no existía el alta.
- **Duda (sin acción):** responder `403` a quien no es dueña tarda 2.45 ms contra 1.77 ms si el negocio no existe (medido
  en la solicitud de revisión): una diferencia de tiempo mínima que en teoría permite distinguir ambos casos.
- **Duda (sin acción):** un horario no puede cerrar pasada la medianoche (`abre` < `cierra` el mismo día).
- **Duda (sin acción):** una autorización de categoría cerrada es inmutable: no existe la revocación.
- **Duda (sin acción):** `municipioId` y `zonaId` no se validan contra ninguna tabla (no existen todavía).
- **Lo que solo hace valer el dominio:** devolver a revisión al cambiar domicilio o categoría de un `ACTIVO`, y que un `ACTIVO`
  siga completo, no los exige la base (ver el CHANGELOG, API 0.3.0).

### Dudas del paso 4 (se eligió lo más seguro; ver el CHANGELOG, API 0.4.0)

- Solo un negocio `ACTIVO` crea productos o artículos, publica y reactiva; editar, ajustar stock y pausar se permiten aunque se suspenda.
- Sin fila de límites no se crea nada (también artículos ni se sube stock). Un límite nulo es «sin límite»; `0` impide crear.
- Los productos `PAUSADO`, `AGOTADO` y `BORRADOR` cuentan para el límite de productos; las unidades son la suma del `stock` de todos los
  artículos del negocio. Bajar el stock nunca se rechaza por el plan.
- Publicar exige un artículo con **stock mayor a 0** (lectura estricta de «precio y stock»).
- `AGOTADO` sale del stock total del artículo (no de lo disponible = stock − reservado): se afina cuando exista la reserva (paso 7).
- El artículo no tiene estado propio (docs/84 §3 lo lista sin valores): se omite hasta que se documente.
- Los valores de atributo se agregan o cambian; no hay forma de quitarlos (no hay `DELETE`).
- Un negocio suspendido o en revisión puede seguir cambiando precio, nombre y stock de lo que ya tiene (duda de producto: ¿congelar?).
- `maxFotos` y `maxZonas` se guardan pero nadie los consume todavía (fotos y zonas, pasos futuros).
- El SKU se compara por una clave (NFKC + minúsculas): «café» NFC y NFD son el mismo; ancho completo y emoji son 400.
- El costo no se puede borrar con `PUT` de un artículo: `costo: null` es «sin cambio».
- Pendiente (baja): la guardia no vigila aún `CREATE RULE`, `GRANT … WITH GRANT OPTION`, FK `DEFERRABLE`, funciones `IMMUTABLE`,
  `CHECK`/`UNIQUE` extra ni `COLLATE`.
- Unidades del plan = suma de `stock`; las reservadas cuentan (docs/88 §3, decisión 8; duda a confirmar cuando exista `reserva_stock`).
- `PUT …/limites-de-plan` exige los cuatro límites escritos (`null` = sin límite a propósito) y `version` si ya hay fila.

## Fotos del producto (paso 5, `docs/90`)

- `POST /v1/negocios/{id}/productos/{pid}/imagenes` (`multipart/form-data`, parte `archivo`; 201 con la foto), `GET` (lista y `version` del
  producto), `DELETE …/imagenes/{iid}`, `PUT …/imagenes/orden` `{ orden: [ids…], version }` y `PUT …/imagenes/{iid}/principal` `{ version? }`.
  Cada cambio sube la `version` del producto. Dueño o encargado; empleado y ajenos, el mismo 403; producto ajeno o inexistente, el mismo 404.
- Errores: `413 IMAGEN_DEMASIADO_GRANDE`, `415 FORMATO_NO_SOPORTADO` (HEIC con su propio mensaje), `400 IMAGEN_INVALIDA`, `409 LIMITE_DE_PLAN`
  (plan o tope de 5), `409 PLAN_NO_CONFIGURADO`, `409 NEGOCIO_NO_ACTIVO` (solo subir; borrar y reordenar se permiten suspendido), `404
  IMAGEN_NO_ENCONTRADA`, `503 SERVICIO_NO_DISPONIBLE` (disco o demasiadas decodificaciones a la vez; texto fijo, sin rutas).
- Rutas: `<negocio>/<foto>_<200|600|1200>.webp`, generadas con UUID por el servidor (el nombre del archivo subido se ignora y no se guarda);
  un CHECK de la base obliga a esa forma. El original **no se guarda**. Auditoría: `SUBIR_IMAGEN`, `BORRAR_IMAGEN`, `REORDENAR_IMAGENES`,
  `MARCAR_IMAGEN_PRINCIPAL` (cantidad, ids y bytes; nunca contenido ni nombre).
- La base hace cumplir el orden único por producto (diferible), una sola principal (índice parcial) y, al confirmar, 1..n sin huecos.
- La ficha pública `GET /v1/catalogo/productos/{id}` (nueva: `docs/84` la ubica en el paso 6) lee con una marca de transacción
  (`app.publico`) y políticas `lectura_publica` que solo dejan ver productos `ACTIVO` de negocios `ACTIVO`.

### Memoria y librería nativa de WebP (revisión del paso 5)

- **Memoria:** un WebP de 40 megapíxeles no se puede submuestrear al leerlo (JPG y PNG sí) y se decodifica completo (~160 MB de píxeles).
  Medido en este repositorio (JDK 21, x86_64): decodificar y recomponer UNA foto WebP de 8,000 x 5,000 px necesita ~220 MB de heap
  (con 192 MB falla y se responde 503; con 224 MB pasa). Por eso `decodificaciones-simultaneas` vale **1** por defecto. Heap mínimo
  recomendado: **`-Xmx512m` con 1 decodificación simultánea** (≈220 MB de la foto + el cuerpo de 5 MB + la aplicación) y sumar **≈250 MB por
  cada decodificación simultánea más** que se permita. **Cola de subidas:** cada petición en espera del turno retiene en memoria su cuerpo (hasta ≈5,3 MB) hasta 30 s; con muchas cuentas subiendo a la vez conviene sumar esa cola al heap (duda abierta del revisor, no medida). Si falta memoria, el servicio responde `503 SERVICIO_NO_DISPONIBLE` (no se cae).
- **Librería nativa:** al arrancar se codifica un WebP de 1x1 como prueba; si `libwebp` no carga, el servicio **no arranca** y dice por qué.
  Durante el servicio, `UnsatisfiedLinkError`, `NoClassDefFoundError` y cualquier `LinkageError` se responden como `503
  SERVICIO_NO_DISPONIBLE` de texto fijo (sin rutas).
- **Directorio temporal privado:** la librería extrae su `.so` a `java.io.tmpdir`. En producción fija un directorio privado del usuario del
  servicio (permisos 700, no compartido): `-Dcom.luciad.imageio.webp.tmpdir=/var/lib/catalogo/tmp` (la propiedad la lee la propia librería,
  `NativeLoader`).
- **Versiones:** `webp-imageio` 0.11.0 se compila contra `kotlin-stdlib` 2.x; el BOM de Spring Boot 3.4.5 impone `kotlin-stdlib` 1.9.25 y esa
  combinación **no está declarada como soportada por el autor**, pero pasa las pruebas (codificar, decodificar, 8 hilos). Si se sube Spring
  Boot o la librería, vuelve a correr las pruebas de fotos.

### Decisión tomada (se queda así) y a confirmar por el dueño: fotos públicas sin sesión (H6)

- El archivo de una foto se sirve por `GET /v1/catalogo/imagenes/{negocio}/{archivo}` **sin sesión y aunque su producto siga en `BORRADOR`
  o su negocio esté suspendido**: la ruta es una URL-capacidad (dos UUID v4, no adivinables), no se lista en ningún lado salvo en la
  respuesta de quien la subió y en la ficha pública de productos `ACTIVO`. Si el dueño quiere que una foto deje de ser accesible al
  suspender o pausar, hay que consultar la base en cada petición (más lento) o borrar los archivos. **No se cambió el código.**

### Dudas del paso 5 (se eligió lo más seguro; ver el CHANGELOG, API 0.5.0)

- **Codificador WebP:** no existe uno en Java puro (TwelveMonkeys `imageio-webp` solo lee). Se usó `com.github.usefulness:webp-imageio:0.11.0`
  (mantenido; trae `libwebp` por JNI dentro del jar para Linux/macOS/Windows x86_64 y arm64; arrastra `kotlin-stdlib`). Extrae un `.so`
  a `java.io.tmpdir` al primer uso. **No verificado:** Alpine/musl (la imagen de producción debe ser glibc o hay que probarlo).
  Alternativas: `libwebp` por proceso (`cwebp`), `imgproxy`/`thumbor`, o `sharp` en un sidecar.
- La ficha pública de producto **no existía** (docs/84 la lista en el paso 6, pero F18 la exige): se creó mínima (sin costo, sin stock exacto).
- docs/05 §6 habla de un lado de 1,600 px; docs/90 fija 200/600/1,200: se siguió docs/90.
- El tope de concurrencia es por proceso (semáforo); con varias instancias cada una tiene el suyo.
- Una foto cortada se detecta por las advertencias del decodificador (JPEG) y por el trozo `IEND` (PNG); WebP corrupto lo rechaza el decodificador.
- JPEG en CMYK o con perfil raro puede fallar al decodificar: se responde 400 (que el front reexporte en sRGB).
- El borrado de archivos tras borrar una foto es «lo mejor posible»: si el disco falla queda un archivo sin fila (sobra espacio, no hay fuga).
- Marcar principal y reordenar son independientes: reordenar conserva la principal; marcar principal no cambia el orden.

## Búsqueda pública de productos (paso 6, `docs/93`)

`GET /v1/catalogo/productos` — pública, sin sesión (un token mandado se ignora: da lo mismo que sin token, así que un token vencido de una
persona logueada no rompe la búsqueda). Solo lee. Muestra **productos `ACTIVO` de negocios `ACTIVO` con al menos un artículo disponible**
(`stock > stock_reservado`, la misma cuenta de la ficha pública).

| Parámetro | Qué hace |
|---|---|
| `q` | Texto, hasta 80 caracteres y 8 palabras. Cada palabra tiene que aparecer (subcadena) en el nombre, el nombre de un artículo disponible, la descripción o un valor de atributo. No distingue mayúsculas ni acentos. `%`, `_` y `\` son texto literal |
| `categoria` | UUID. Incluye las subcategorías (el árbol es de 2 niveles). Una categoría que no existe da `200` con 0 resultados (igual que una vacía) |
| `atr=<atributoId>:<valor>` | Hasta 5, repetible (`atr=…&atr=…`), un solo filtro por atributo. Igualdad sin distinguir mayúsculas ni acentos. Solo atributos con `visible_en_filtro`; uno que no lo es (o no existe) da el mismo `400` |
| `precio_min`, `precio_max` | Decimales (hasta 9 enteros y 2 decimales, sin signo ni notación científica). Extremos incluidos. Cuenta el precio de los artículos **disponibles**: sale el producto si alguno cae en el rango |
| `zona` | UUID. Negocios con una sucursal **activa** en esa zona |
| `orden` | `precio_asc`, `precio_desc`, `reciente` o `relevancia` (lista cerrada). Por defecto `relevancia` si hay `q`, si no `reciente`. `relevancia` sin `q` es `400`. Empates por `id` (orden estable entre páginas) |
| `pagina`, `tamano` | Página desde 0; tamaño 1 a 50 (20 por defecto). `pagina * tamano` no puede pasar de 10,000 (`400`) |

Respuesta `200`: `{ total, pagina, tamano, productos: [{ id, nombre, categoria_id, precio_desde, moneda, disponible, negocio: { id, nombre },
foto: { ruta_200, ruta_600 } | null }] }`. Nunca trae `costo`, stock, `stock_reservado`, SKU, teléfono, el dueño ni `ruta_original`/`ruta_1200`.
`total` y la página salen de **una sola sentencia** (misma lectura): el total siempre es el de los productos que se ordenaron.

**Errores** (texto fijo, jamás repiten lo recibido): `400 PETICION_INVALIDA`, `429 DEMASIADAS_PETICIONES` con `Retry-After` (60 por minuto por IP, tope
propio de esta ruta; `CATALOGO_LIMITE_BUSQUEDA_IP_*`) y `503 SERVICIO_NO_DISPONIBLE` con `Retry-After` si la base falla (el registro lleva solo el SQLSTATE).
El texto buscado y la IP completa **no se registran**; buscar no escribe auditoría.

### Texto sin acentos (decisión 🟡 1): función propia, sin extensiones

`catalogo.normalizar_busqueda(texto)` (V6) es `translate` + `lower` + quitar las marcas combinantes (NFD): PostgreSQL puro, `IMMUTABLE`,
independiente del idioma de la base. **No** se usó `unaccent` ni `pg_trgm`: las dos piden `CREATE EXTENSION`, y en producción eso exige
superusuario. El texto buscado pasa por **la misma función SQL** (no hay una segunda versión en Java que pueda diferir). La ñ se pliega a n
(quien no tiene la tecla encuentra «piñata» escribiendo «pinata»). La guardia vigila su cuerpo (md5), volatilidad y privilegios.

### Migración V6

Políticas `lectura_publica` (solo con la marca `app.publico` de la transacción, como la ficha) en `valor_atributo` (valores de un producto o
artículo público) y `sucursal` (la sucursal **activa** de un negocio `ACTIVO`); `categoria` y `atributo_categoria` ya eran de lectura abierta
desde la V2 (no necesitan política). Siete índices parciales/funcionales (producto `ACTIVO` por fecha, por categoría y por negocio; artículo
disponible por producto y por precio; sucursal activa por zona; valor de atributo plegado). La guardia de arranque vigila políticas (expresión
exacta), la función (cuerpo, volatilidad, privilegios) y los siete índices (definición completa, válidos y listos).

### Dudas del paso 6 para el dueño (se eligió lo más seguro; ver el CHANGELOG, API 0.6.0)

- **Parámetro vacío (`q=`, `categoria=`…) es `400`**, no «sin filtro»: es más estricto y evita confundir un error del front con «ver todo».
- **Orden por defecto** (no está en docs/93): `relevancia` con `q`, `reciente` sin `q`.
- **«Disponible» = `stock > stock_reservado`** (como la ficha pública). El disparador que pasa un producto a `AGOTADO` usa `stock` total: un
  producto con todo reservado sigue `ACTIVO` pero no sale en la búsqueda hasta que se libere.
- **Varias palabras = todas deben aparecer** (Y), con tope de 8. La relevancia suma 3 si está en el nombre, 2 en un artículo, 1 en
  descripción o atributo (por palabra).
- **La ñ se pliega a n.** Si el dueño no lo quiere, se cambia la función (nueva migración) y se actualiza el md5 de la guardia.
- **JSON en `snake_case`** (`precio_desde`, `ruta_200`) como pide el contrato de docs/93/84, aunque el resto de las respuestas del servicio usa
  `camelCase`: hay que unificar en una versión mayor del contrato.
- **La búsqueda ignora el token**: las otras rutas públicas del servicio responden `401` si se manda un Bearer inválido; aquí `200` (docs/93 B17).
- **Búsqueda por subcadena sin índice de trigramas** (`pg_trgm` exige superusuario): el texto libre recorre los productos publicados por
  su índice parcial y su costo crece lineal con el número de productos (unos 70 µs por producto: unos 0.7 s con 10,000). Con cientos de miles
  de productos hará falta otra solución (búsqueda de texto completo en español, una columna de búsqueda mantenida con disparadores o un servicio
  aparte). El total cuenta **todos** los candidatos en cada petición.
- **Rendimiento medido (revisión H1)**: PostgreSQL 16 (Testcontainers), rol de la aplicación con RLS real, 10,000 productos, 30,000 artículos y
  50,000 valores de atributo. Tiempos por la API (`BusquedaRendimientoApiTest`, que imprime las líneas `MEDIDA`):

  | Búsqueda | Antes | Ahora |
  |---|---|---|
  | 8 palabras | 66 s | 0.6 a 0.9 s |
  | `zzz zzz zzz` | 24 s | 0.7 s |
  | 1 palabra | 8.2 s | 0.7 a 0.8 s |
  | 80 letras | 8 a 9 s | 0.7 a 0.8 s |
  | atributo + precio | 4.8 s | 0.2 a 0.3 s |
  | sin texto | 0.07 s | 0.1 s |

  **Causa real:** no eran las políticas en sí sino el **JIT de PostgreSQL**: la consulta con las políticas copiadas es enorme y PostgreSQL la
  compilaba con LLVM (de 5 a 60 s), compilación que **no se puede cancelar**, y por eso `statement_timeout` tampoco cortaba a tiempo. Ahora cada
  lectura fija `jit = off` y `statement_timeout` locales a la transacción (con el tope de 300 ms de la prueba, la respuesta 503 salió a los 331 ms).
  Además la consulta se reescribió: los textos de cada producto se pliegan una vez por producto (no una vez por palabra) y el filtro por atributo es
  una unión de conjuntos por el índice. **Búsquedas simultáneas:** un semáforo (`CATALOGO_BUSQUEDA_SIMULTANEAS_MAXIMAS`, 4) se pide antes de abrir la
  transacción; sin turno en `CATALOGO_BUSQUEDA_ESPERA_MAXIMA` (1 s) responde `503` con `Retry-After`. Con 30 búsquedas caras a la vez: 4 atendidas,
  26 con 503, y `GET /v1/catalogo/categorias` siguió respondiendo (peor espera 0.9 a 1.1 s por la carga de CPU de la base, no por falta de conexiones).
  Las cifras dependen de la máquina; las pruebas usan presupuestos de entre 2 y 3 veces lo medido (el caso de 8 palabras que coinciden tiene 3 s de presupuesto para unos 1.0 s medidos).
- **Categorías `CERRADA`** con productos ya publicados no se filtran: sale lo que está `ACTIVO`.
- El tope de tiempo de cada lectura es `statement_timeout` local de 5 s (`CATALOGO_BUSQUEDA_TIEMPO_MAXIMO`); al pasarse, `503`.
- **`q` también busca en valores de atributos que no son `visible_en_filtro`** (H7): el texto libre mira todos los valores de atributo publicados.
  Si algún atributo debe quedar fuera de la búsqueda pública, hay que marcarlo; hoy no existe esa marca. No se cambió el comportamiento.
- **Cabeceras de caché en datos públicos** (H9): la búsqueda responde con `Cache-Control: no-cache, no-store` (lo pone Spring Security a todos los
  200). Para que un CDN guarde resultados públicos habría que cambiarlo ruta por ruta; no se cambió.
- **CORS del front por decidir** (H10): el servicio no declara orígenes permitidos. Cuando exista el front hay que fijar los orígenes en la
  configuración de seguridad (los pide docs/05 y no están decididos). No se cambió.
- **El 429 no lleva las cabeceras de seguridad de los 200** (H8: `Cache-Control`, `X-Frame-Options`, `X-XSS-Protection`, `Pragma`, `Expires`): los
  tres filtros de límite de tasa del servicio (general por IP, por usuario y el de la búsqueda) escriben la respuesta antes de la cadena de
  seguridad y todos conservan solo `X-Traza`, `X-Content-Type-Options`, `Referrer-Policy` y `Retry-After`. `BusquedaCabecerasDel429ApiTest` fija que
  la búsqueda es igual a los demás 429. Es un cuerpo JSON sin datos; no se cambió.
- `docs/auditoria-arquitectura.md` debe actualizarse (tabla de componentes) — esta tarea no tocó `docs/`.
- docs/84 y docs/93 mencionan una política sobre `atributo_categoria`: no hace falta, ya es de lectura global desde la V2.

## Reservas de stock (paso 7, `docs/94`)

**Qué hay.** Cuatro rutas internas (no se publican por el gateway; el mismo `401` para cualquier token que no sea de servicio):

| Ruta | Qué hace |
|---|---|
| `POST /interno/reservas` | aparta unidades de artículos de **un** negocio para un `pedido_id` (todo o nada, idempotente) |
| `POST /interno/reservas/{id}/consumir` | descuenta de verdad (`stock` y `stock_reservado`), recalcula `AGOTADO` |
| `POST /interno/reservas/{id}/liberar` | devuelve lo apartado (un pedido ya consumido no se libera) |
| `GET /interno/articulos/{id}` | precio, moneda, nombre, unidad, negocio, estado y disponible; nunca el costo |

**Tablas y funciones nuevas (V7).** `catalogo.reserva_stock` (un renglón por pedido y artículo; los de una misma llamada comparten
`reserva_id`, que es el `id` que se devuelve), RLS activada y forzada: solo se ve y se escribe con la marca de servicio
(`servicio_activo()`, la fija únicamente `TransaccionSpring.ejecutarComoServicio` después de validar el token de servicio). No se borra
ni se reescribe: la aplicación solo cambia `estado` y `actualizado_en`, y un disparador solo deja pasar `ACTIVA` → `CONSUMIDA`/`LIBERADA`.
Otro disparador impide que `stock_reservado` cambie sin la marca de servicio. La guardia de arranque exige todo esto.

**Cómo se evitan los interbloqueos.** Orden fijo de candados, el mismo en todos los casos: candado del pedido (solo al reservar) → filas
de la reserva → artículos por `id` → productos por `id`. La caducidad toma las filas con `SKIP LOCKED`. El orden lo decide el
`ORDER BY id` de cada consulta (PostgreSQL ordena un `uuid` por sus bytes; no es el `compareTo` de `java.util.UUID`, que compara con signo).

**Defensa en profundidad (mutaciones que sobreviven a propósito).** Dos reglas se comprueban en dos capas, y quitar solo una no cambia lo que
ve quien llama: que haya disponible (`stock − stock_reservado`) se mira en el dominio y otra vez dentro del `UPDATE` de apartar; quitar la
del dominio da la misma respuesta (`409 STOCK_INSUFICIENTE`, la da el SQL). Lo vencido se filtra en la consulta de la caducidad, otra vez
al bloquear y otra vez en el dominio. Las pruebas matan la ausencia de la capa de SQL y la del bloqueo (cada una por separado), y la
del dominio es la que queda como redundancia deliberada.

**Caducidad con una reserva «venenosa».** Si una reserva no se puede liberar (dato inconsistente), la pasada la cuenta y sigue con las demás;
se reintenta en la siguiente pasada. El registro lleva **una sola línea por pasada** con el conteo y el tipo del fallo (nunca ids, pedidos
ni mensajes de la base), así que un problema que dura días deja una línea por minuto, no una por reserva. La línea no se oculta ni se
acumula más. Quien la vea debe revisar esas filas a mano.

**Límites conocidos.**
- **Límite de tasa de las llamadas internas.** `/interno/**` ya NO cuenta en el tope por IP (120 por minuto): una ráfaga de basura desde la
  misma IP dejaba a `pedidos` con `429` (medido en la revisión: 200 reservas legítimas dieron 120 × `201` y 80 × `429`). Tiene su
  propio tope por servicio (el `sub` del token, **después** de autenticar): `CATALOGO_LIMITE_SERVICIO_MAXIMO` (600) por
  `CATALOGO_LIMITE_SERVICIO_VENTANA` (`PT1M`); al pasarlo, `429 DEMASIADAS_PETICIONES` con `Retry-After` y el texto fijo. Un token inválido
  no gasta cupo de nadie (lo corta la seguridad con `401`) y por eso no queda ninguna ruta interna con tope de IP: **el gateway o el
  firewall deben dar su propio freno a `/interno/**` desde fuera**, porque la basura con token inválido ya no se frena aquí (cada una
  cuesta una validación de firma con la llave en caché). Lo que cuenta por IP: solo las rutas que **no** empiezan con `/interno/` tal cual, como `/Interno/…`, `/INTERNO/…`, `/interno` (sin barra) y
`/v1/interno/…` (todas terminan en 401 de la cadena general y no ejecutan nada). En cambio `//interno/…`, `;x=1` y `%2e` NO cuentan por
IP (según la revisión de la ronda 2; el filtro lee la ruta que ya normalizó el servidor): van a la cadena general como 401 y no ejecutan nada.
- `GET /interno/articulos/{id}` no trae peso ni medidas (`docs/84` §5.4 las menciona; `docs/94` RV20 no): se agregan cuando `envios` las pida.
- El artículo no tiene estado propio (V4): «artículo no `ACTIVO`» (RV8) se reduce al estado de su producto y de su negocio.
- Las llamadas internas rechazadas (409, 404, 403) no se auditan: solo lo que cambia datos (la tabla de auditoría es inmutable y una ráfaga
  la llenaría). Un `401` nunca llega a la aplicación.
- Si el negocio se suspende en el mismo instante en que alguien reserva, la reserva puede entrar; consumir y liberar siguen permitidos (RV22).
- **Modo servicio ancho.** Con `app.servicio=true` el rol de la aplicación LEE negocio, producto y artículo de cualquier negocio (**incluido
  el costo**) y puede ACTUALIZAR las columnas que ya podía actualizar (precio, nombre, stock...) de cualquier negocio, sin filtro por
  negocio: la defensa es el código (solo los casos de reservas ponen la marca, en `TransaccionSpring.ejecutarComoServicio`) y los
  disparadores, no la RLS. Un proceso de `catalogo` comprometido o un cambio de código descuidado podrían abusar de eso. Un modo servicio
  más estrecho (políticas por columna y por tabla) sería más trabajo de V7; queda como mejora si el dueño lo pide.
- **Un `stock_reservado` «fantasma».** Si una base ya tenía `stock_reservado > 0` sin filas en `reserva_stock` (editado a mano antes de
  V7), nada lo corrige solo: soltar o descontar más de lo apartado por las reservas falla como inconsistencia (`500`, sin datos). No
  hay tarea de conciliación; habría que corregirlo con una migración o a mano.
- **Reloj de la aplicación contra el de la base.** `creado_en`, `expira_en` y la decisión «ya venció» salen del reloj de la aplicación
  (`Reloj`), no de `now()` de PostgreSQL. Con varias instancias, la hora de cada una manda cuando decide: una con el reloj adelantado
  libera o rechaza antes de tiempo (la misma diferencia que haya entre sus relojes). Los servidores deben tener NTP; no se compensa en código.
- **La versión del artículo sube con cada reserva, consumo o liberación.** `articulo.version` protege las ediciones del dueño (`PUT .../stock`
  pide la versión que leyó). Cada movimiento de reservas la sube en 1, así que mientras hay ventas el dueño recibe `409 VERSION_DESACTUALIZADA`
  y tiene que volver a leer (la prueba comprueba que la versión sube; el 409 es el de siempre). Se evaluó dejarla quieta cuando solo cambia `stock_reservado`: **no se hizo** porque
  no es seguro. El ajuste del dueño valida «el stock nuevo no baja de lo reservado» con lo que leyó; si lo reservado cambiara sin subir la
  versión, ese `UPDATE` podría chocar con el `CHECK stock_reservado <= stock` en la base (un error de base en vez de un `409` limpio).
  Hacerlo bien exige que el ajuste del dueño tome el candado del artículo; eso toca código de otro paso y se deja como duda (6 abajo).
- Los tokens de servicio todavía no los emite `identidad`: `catalogo` espera `tipo=servicio`, `aud=catalogo` y `sub=pedidos`.

### Dudas del paso 7 para el dueño (se eligió lo más seguro; ver el CHANGELOG, API 0.7.0)

1. **Volver a reservar un pedido ya liberado.** `docs/94` (decisión 3) dice que `pedidos` «vuelve a reservar» si el pago tarda. Aquí, el
   mismo `pedido_id` con la misma solicitud sobre una reserva `LIBERADA` da `409 RESERVA_LIBERADA` (la unicidad por pedido y artículo se
   mantiene entera); para reservar de nuevo hace falta un `pedido_id` nuevo. ¿Debe poder reservar de nuevo con el mismo pedido?
2. **Auditar los rechazos internos.** Hoy solo se audita lo que cambia datos. ¿Se quiere dejar también rastro de los 403 (servicio no autorizado)?
3. **Quién más lee artículos.** `GET /interno/articulos/{id}` acepta solo `pedidos` («por ahora»); `envios` y `ganancias` se agregan en la lista de configuración.
4. **Tope de `minutos`.** 30 por configuración (`docs/92` RP6); si `pedidos` necesita más, es un cambio de variable.
5. **Límites de la llamada.** 50 renglones y 10,000 unidades por renglón (`docs/94` RV9), configurables.
6. **`409` al ajustar stock durante las ventas.** Ver «La versión del artículo sube...»: ¿se acepta que el dueño tenga que releer, o se quiere
   que el ajuste tome el candado del artículo y que las reservas no suban la versión?

**Camino más seguro para volver a reservar (propuesta).** Un `pedido_id` nuevo por cada intento de reserva: la reserva `LIBERADA` queda
como historia, no hay conflicto con la unicidad por pedido y artículo, y `pedidos` no depende de que `catalogo` reabra una reserva ya
cerrada. Mientras el dueño no decida, el mismo `pedido_id` sobre una reserva `LIBERADA` sigue dando `409 RESERVA_LIBERADA`.

**Lectura estricta del cuerpo de `POST /interno/reservas`.** Un campo que no existe (por ejemplo `minuto` mal escrito o `servicio`), una
cantidad o unos minutos como texto, decimal o con exponente (`"1"`, `1.0`, `1e0`) y un identificador mal formado dan `400
PETICION_INVALIDA` con texto fijo, sin repetir lo recibido. Tampoco se acepta nada después del objeto (`{...} basura`, `{...}{}`): 400. No se detectan llaves repetidas dentro del mismo objeto JSON (la última gana).

## Tabla de problemas comunes

| Si ves… | Suele ser |
|---|---|
| El servicio no arranca: «superusuario o tiene BYPASSRLS» / «es dueño de tablas» | `CATALOGO_DB_USUARIO` apunta a un usuario con demasiado poder: usa el de `preparar-catalogo.sh` |
| No arranca: `CATALOGO_DB_MIGRACION_CONTRASENA` sin definir | Falta la contraseña del usuario que migra (en desarrollo con `infra/`: `rutaluvianos_dev`) |
| `permission denied for schema catalogo` | El usuario de la aplicación no es miembro de `catalogo_aplicacion`: corre `preparar-catalogo.sh` (con `CATALOGO_DB_USUARIO` igual al usuario con el que arrancas) |
| `429` con `Retry-After` | Te pasaste del tope por IP o por usuario; espera lo que indica la cabecera. Un 429 nunca queda en la auditoría |
| El script dice «ENTORNO debe ser desarrollo, qa o produccion» | No hay valor por defecto: escríbelo exacto y en minúsculas |
| `401 SESION_INVALIDA` con un token que parece bueno | Token vencido, emisor distinto, `kid` que el JWKS no conoce, o `identidad` caído (sin JWKS no hay acceso) |
| `403 SIN_PERMISO` | En productos: el token no trae rol (`dueno`/`encargado`/`empleado`) en **ese** `negocioId`. En `/v1/negocios/{id}`: no eres la persona dueña |
| `403 CUENTA_NO_VERIFICADA` | El token no trae `est=ACTIVO`: falta verificar la cuenta en `identidad` |
| `403 CATEGORIA_NO_PERMITIDA` | La categoría es cerrada sin autorización del admin, prohibida o no existe |
| `409 NEGOCIO_NO_ACTIVO` | El negocio aún no está aprobado (o está suspendido): no crea productos ni artículos, ni publica |
| `409 PLAN_NO_CONFIGURADO` / `409 LIMITE_DE_PLAN` | El admin aún no fijó el plan del negocio / ya se llegó al límite de productos o de unidades |
| `404 NEGOCIO_NO_ENCONTRADO` | Tienes rol en ese negocio pero la fila no existe en `catalogo.negocio` |
| `Connection refused` en `5423` | El contenedor no está arriba: `cd infra && docker compose up -d` |

## Pruebas

`/opt/maven/bin/mvn -B clean test` dentro de `services/catalogo` (necesita Docker: Testcontainers levanta `postgres:16-alpine`).
Cubren `docs/84` §8 C23 y C24, `docs/88` P1 a P30 (productos, artículos, stock y límites), `docs/90` F1 a F25 (fotos), `docs/93` B1 a B25 (búsqueda pública), `docs/94` RV1 a RV27 (reservas: API, concurrencia real, caducidad por lotes, RLS y guardia), el aislamiento a nivel de base, la validación de tokens por JWKS (firma, `alg`, `kid`, expiración, JWKS
caído, rotación), la auditoría (si falla, la operación se cancela) y la migración desde cero. Verificadores de arquitectura:
`./scripts/check-arquitectura.sh --estricto` y `./scripts/check-java21.sh` (cubren los dos servicios).
