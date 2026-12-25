# Servicio `catalogo`

Negocios, categorías, productos y artículos de Ruta Luvianos (`docs/84`). **Estado: paso 5 de `docs/84` §9** — esqueleto,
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
`GET /v1/catalogo/productos/{id}` trae las tres rutas por foto. Búsqueda, reservas y ganancias llegan en los pasos 6 a 8.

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
| `CATALOGO_LISTADO_MAXIMO` | tope de filas del listado | `100` |
| `CATALOGO_LIMITE_IP_MAXIMO` · `_VENTANA` | peticiones por IP a toda la API (429 con `Retry-After`) | `120` por `PT1M` |
| `CATALOGO_LIMITE_USUARIO_MAXIMO` · `_VENTANA` | peticiones por usuario (el `sub` del token) | `60` por `PT1M` |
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
Cubren `docs/84` §8 C23 y C24, `docs/88` P1 a P30 (productos, artículos, stock y límites), `docs/90` F1 a F25 (fotos), el aislamiento a nivel de base, la validación de tokens por JWKS (firma, `alg`, `kid`, expiración, JWKS
caído, rotación), la auditoría (si falla, la operación se cancela) y la migración desde cero. Verificadores de arquitectura:
`./scripts/check-arquitectura.sh --estricto` y `./scripts/check-java21.sh` (cubren los dos servicios).
