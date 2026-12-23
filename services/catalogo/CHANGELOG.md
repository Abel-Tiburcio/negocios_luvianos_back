# Changelog de la API de `catalogo`

Formato: `[API MAYOR.MENOR.PARCHE]`. Reglas en `docs/63-versionado-de-la-api.md`.
Siempre en orden: la versión más nueva arriba, y cada versión aparece una sola vez.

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
