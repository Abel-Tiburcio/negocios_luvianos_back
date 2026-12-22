# Changelog de la API de `catalogo`

Formato: `[API MAYOR.MENOR.PARCHE]`. Reglas en `docs/63-versionado-de-la-api.md`.
Siempre en orden: la versión más nueva arriba, y cada versión aparece una sola vez.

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
