# 90 — Qué se espera de las pruebas: `catalogo` paso 5, fotos del producto

**Estado:** ✅ Construido y revisado el 25-12-2026 (1132 pruebas, 2 rondas del revisor) · Escrito el 23-12-2026 antes de programar (`AGENTS.md` 11.1); las decisiones 🟡 de §3 las aprueba el dueño · **Base:** `docs/84` §3 (`imagen_producto`), §5.2 (ruta de imágenes), R6, R7, C12 a C14 · `docs/05` §6 · `docs/23` (imágenes) · `docs/36` §9.4 · decisión 170 de `docs/14` · **Rama:** `feat/catalogo-fotos` (flujo de `docs/89`).

## 1. Qué entra

La tabla `imagen_producto` (V5, con RLS por `negocio_id` como el resto), la subida de una foto a un producto, su borrado, su orden y su marca de principal, y que la ficha pública muestre las rutas de **tres tamaños**. El servidor **recompone siempre** la imagen: WebP, 3 tamaños (200, 600 y 1,200 px de lado mayor), **sin metadatos (EXIF/GPS)**. El original **no se sirve nunca**. El almacenamiento va detrás de un puerto (`AlmacenDeImagenes`) con un adaptador de disco para el MVP; MinIO se conecta después sin tocar el dominio (🟡 decisión 1).

**No entra:** replicar miniaturas al almacenamiento central (nodos, `docs/36` §9.4), CDN, fotos de negocio o de entrega, ni foto obligatoria para publicar (🟡 decisión 2).

## 2. Casos

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| F1 | Un producto de un negocio `ACTIVO` y un plan con `max_fotos` ≥ 1 | Su dueño o encargado sube un JPG, PNG o WebP válido | **201**; se guardan **3 tamaños WebP** (lado mayor ≤ 200, ≤ 600 y ≤ 1,200 px, sin agrandar una imagen menor); la primera foto queda como principal; la respuesta trae las rutas relativas, nunca la del original |
| F2 | `[Abuso]` Un archivo de más de **5 MB** | Se sube | **413**; no se guarda nada (R6) |
| F3 | Una foto con EXIF (ubicación GPS, modelo del celular, fecha) | Se sube | Los 3 archivos guardados **no contienen EXIF** (se comprueba leyendo los bytes: ni segmento `Exif` ni la latitud/longitud) (R7, C14) |
| F4 | El plan permite 1 foto y el producto ya tiene 1 | Sube otra | **409** `LIMITE_DE_PLAN` con el límite en el mensaje (R6, C12); el tope absoluto de 5 por producto también da 409; una subida rechazada no deja archivos huérfanos |
| F5 | El plan tiene `max_fotos` nulo | Sube | Significa «sin límite del plan», pero **nunca más de 5 por producto** (R6) |
| F6 | Un negocio sin fila de límites | Sube | **409** `PLAN_NO_CONFIGURADO` (no se inventa un plan; igual que P12) |
| F7 | `[Abuso]` Un archivo que **dice** ser `image/jpeg` pero cuyos bytes no lo son (un ejecutable, un HTML, un SVG, un PDF) | Se sube | **415**; el tipo se decide por los **bytes** (firma del archivo), nunca por el `Content-Type` ni por la extensión |
| F8 | `[Abuso]` Una imagen que cabe en 5 MB pero se descomprime a miles de millones de píxeles (bomba de descompresión), o con dimensiones mayores a 8,000 px de lado o 40 megapíxeles | Se sube | **413** o **400** sin agotar la memoria ni el servicio; se corta **antes** de decodificar los píxeles |
| F9 | `[Abuso]` Un archivo truncado, corrupto, de 0 bytes, o un multipart sin parte `archivo` | Se sube | **400** sin 500 y sin eco del contenido |
| F10 | Un archivo HEIC/HEIF | Se sube | **415** con el mensaje de que el front debe convertirlo (🟡 decisión 3); no se acepta a medias |
| F11 | `[Abuso]` Un nombre de archivo con `../`, ruta absoluta, NUL, emoji o 1,000 caracteres | Se sube | El nombre original **se ignora**: las rutas las genera el servidor (UUID); no se escribe fuera de la carpeta de imágenes y el nombre no se guarda ni se devuelve |
| F12 | `[Abuso]` Un `empleado`, alguien sin rol, el rol de otro negocio o un `admin` ajeno | Sube, borra o reordena | **403** idéntico exista o no el negocio o el producto (R13, R14, C23); un producto de otro negocio dentro de la URL propia → **404** idéntico a uno inexistente |
| F13 | Un negocio `BORRADOR`, `EN_REVISION` o `SUSPENDIDO` | Sube una foto | **409** `NEGOCIO_NO_ACTIVO` (como P2); **borrar** y **reordenar** sí se permiten en un negocio suspendido |
| F14 | Un producto con 3 fotos | Se borra la principal | La siguiente por orden pasa a principal; los 3 archivos de la foto borrada se eliminan; el borrado se audita; un producto nunca queda con 2 principales ni con fotos y sin principal |
| F15 | Un producto con 3 fotos | Se marca otra como principal o se reordena con `PUT …/imagenes/orden` | Queda **una sola** principal y el orden 1..n sin huecos ni repetidos; una lista con ids ajenos, repetidos o faltantes → **400**; con `version` desfasada → **409** |
| F16 | `[Abuso]` 8 subidas simultáneas con 5 MB cada una y un límite de 3 fotos | Corren juntas | Exactamente 3 × 201 y el resto 409; ningún 500; no quedan archivos huérfanos ni más filas que el límite; el servicio sigue respondiendo (la decodificación tiene tope de concurrencia) |
| F17 | Un producto `ACTIVO` | Se borra su **única** foto | Se permite (🟡 decisión 2: la foto no es requisito de publicación) |
| F18 | La ficha pública `GET /v1/catalogo/productos/{id}` | Se consulta sin sesión | Trae por foto `orden`, `principal` y las **tres rutas** (`ruta_200`, `ruta_600`, `ruta_1200`); **nunca** `ruta_original`; un producto de un negocio no `ACTIVO` o no `ACTIVO` él mismo → 404 |
| F19 | Una ruta de imagen | Se pide el archivo | Solo se sirve desde la carpeta de imágenes del negocio dueño; una ruta con `..`, `%2e%2e`, enlace simbólico o de otro negocio → **404**; los archivos llevan cabecera `Content-Type: image/webp` y `X-Content-Type-Options: nosniff` |
| F20 | `[Abuso]` Subir fotos sin límite de ritmo | 30 subidas seguidas del mismo usuario | **429** con el mismo límite por persona y por IP del servicio; un 429 no se audita (decisión 274) |
| F21 | Subir, borrar, reordenar y marcar principal | Ocurre | Quedan en auditoría con `antes` y `después` (cantidad de fotos, id de foto, tamaños en bytes); **nunca** el contenido ni el nombre original; si la auditoría falla, la operación se cancela y los archivos escritos se borran |
| F22 | El almacenamiento falla a mitad de la escritura (disco lleno, error de E/S) | Se sube | **503/500 genérico** sin ruta ni detalle interno; no queda la fila ni archivos parciales (se limpia todo o nada) |
| F23 | La migración V5 sobre una base con V1 a V4 y productos existentes | Se aplica | Crea `imagen_producto` con RLS forzada y las mismas guardas de V1 a V4; los productos viejos no cambian; la guardia de arranque falla si falta cualquiera de sus piezas (políticas, triggers, índices únicos, CHECK, grants) |
| F24 | `[Abuso]` Dos negocios, A y B | B intenta leer, cambiar o contar fotos de A con SQL directo o por la API | 0 filas / 403 / 404; el índice único `(producto_id, orden)` y «una sola principal por producto» los hace cumplir la base, no solo la aplicación |
| F25 | Dos subidas a la vez al mismo producto | Corren juntas | Cada una recibe un `orden` distinto; ninguna viola el índice único (sin 500) |

## 3. Decisiones 🟡 (las confirma el dueño)

1. **Almacenamiento en disco detrás de un puerto** para el MVP; MinIO (`docs/23`) se conecta después. Las rutas guardadas son relativas y no dependen del adaptador.
2. **La foto no es requisito para publicar** un producto en el MVP (el front muestra una imagen genérica). Subirlo a «obligatoria» después es un cambio de una línea en la política de publicación.
3. **HEIC se rechaza con 415** en el back: no hay decodificador HEIC en Java sin una librería nativa. El front convierte antes de subir (`docs/23`, «doble compresión»).
4. **Tamaños y topes:** 200/600/1,200 px de lado mayor, WebP calidad 80, 8,000 px de lado y 40 megapíxeles como máximo, 5 MB de entrada, 5 fotos por producto.
5. **El original no se conserva** (se descarta tras recomponer): no se sirve nunca y ahorra disco; `ruta_original` de `docs/84` §3 se guarda como `NULL` o se omite de la tabla.

## 4. Fuera de alcance de las pruebas de este paso

Replicación al almacenamiento central, CDN, carga con miles de fotos y rendimiento sostenido.
