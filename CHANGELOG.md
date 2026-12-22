# Changelog de la API

Formato: `[API MAYOR.MENOR.PARCHE]`. Reglas en `docs/63-versionado-de-la-api.md`.

- **MAYOR** → se publica `/v2` (cambio que rompe)
- **MENOR** → campo o endpoint nuevo (compatible)
- **PARCHE** → corrección compatible (mismo contrato)

> **Siempre en orden: la versión más nueva arriba, y cada versión aparece una sola vez.**

## [API 1.9.0] — 2026-12-22

### Añadido (cambio P: contraseña —recuperar, cambiar y temporal— y límite de tasa; docs/85, decisiones 267 a 274, docs/83 A7)
- `POST /v1/contrasena/restablecimiento` (204, **pública**): `{ correo, codigo, nuevaContrasena }` con el código `RECUPERAR` que llegó al correo. De un solo uso.
  Código vencido, equivocado, de otra cuenta, cuenta inexistente, `BAJA` o `BLOQUEADA`: **el mismo 400 `CODIGO_INVALIDO`**, mismo cuerpo y mismo trabajo (hash ficticio).
  Cinco códigos malos bloquean 15 min (`LimiteDeIntentos`). Contraseña débil: 400 `CONTRASENA_DEBIL` sin gastar el código. Cierra **todas** las sesiones, avisa por correo y
  audita `RESTABLECER_CONTRASENA`. Las cuentas de plataforma siguen necesitando el segundo paso al volver a entrar. Tope: 10 por hora por correo, exista o no la cuenta.
- `PUT /v1/usuarios/yo/contrasena` (204, con sesión): `{ actual, nueva }`. La persona sale del token (nada en el cuerpo ni la ruta cambia a otra). Contraseña actual mala: 403
  `CONTRASENA_ACTUAL_INCORRECTA` (mismo mensaje siempre; cuenta para el bloqueo). Nueva igual a la actual: 400 `CONTRASENA_DEBIL`. Cierra las **otras** sesiones y deja la actual.
  Cuenta de plataforma sin segundo paso en el token: 403 `SEGUNDO_PASO_REQUERIDO`. Audita `CAMBIAR_CONTRASENA` y avisa por correo.
- `POST /v1/sesiones/cambio-contrasena` (204): `{ nueva }`, **solo** con el acceso intermedio de propósito `cambio-contrasena` (10 min, un solo uso; no sirve en otras rutas y el
  intermedio del segundo paso no sirve aquí). Cierra todas las sesiones, quita la marca temporal y audita `CAMBIAR_CONTRASENA_TEMPORAL`.
- `POST /v1/sesiones` con contraseña **temporal vigente** devuelve `{ requiereCambioDeContrasena: true, tokenIntermedio, expiraEn }` (ni acceso ni desafío del segundo paso).
  Temporal vencida: credenciales inválidas genéricas; se recupera por `restablecimiento`. Sin marca, todo igual que antes.
- `crear-admin` deja la contraseña **temporal** (7 días, `IDENTIDAD_CONTRASENA_TEMPORAL_VIGENCIA`), cerrando la deuda A7.
- **Límite de tasa** (429, `DEMASIADAS_PETICIONES`, cabecera `Retry-After`, cuerpo genérico sin IP ni tope, **sin auditoría**): 30 por minuto por IP en
  `POST /v1/usuarios`, `/v1/codigos`, `/v1/sesiones`, `/v1/sesiones/refrescar`, `/v1/usuarios/correo/verificacion`, `/v1/usuarios/telefono/verificacion`,
  `/v1/contrasena/restablecimiento` y `/v1/invitaciones/aceptar`; 20 invitaciones por hora por quien invita. Salud y JWKS nunca se limitan. La IP es la de la
  conexión; solo con `IDENTIDAD_PROXY_CONFIABLE=true` se lee `CF-Connecting-IP` (`X-Forwarded-For` nunca). Todos los topes: `IDENTIDAD_LIMITE_*` (ver `.env.example`).
- **Carreras (409):** si dos peticiones usan a la vez el mismo código de recuperación, o el mismo acceso intermedio de cambio de contraseña, una gana (204) y la otra
  recibe **409** `DATOS_DESACTUALIZADOS` (bloqueo optimista): nunca se aplican dos cambios con el mismo código o token.
- La IP que se audita y con la que se cuenta el bloqueo del login, del segundo paso y de las invitaciones es la misma del límite de tasa (conexión, o `CF-Connecting-IP` con `IDENTIDAD_PROXY_CONFIABLE=true`).
- Migración **V9**: `usuario.contrasena_temporal` (boolean, por defecto `false`) y `usuario.contrasena_temporal_vence_en` (timestamptz), con restricción de que una temporal siempre caduca.

## [API 1.8.0] — 2026-12-22

### Añadido (cambio I: invitación de empleados y de personal de plataforma; docs/83 §4, decisiones 204, 218, 222, 234, 250, 253, 254, 257 y 258)
- `POST /v1/negocios/{negocioId}/invitaciones` (201): el **dueño de ese negocio** invita a un `encargado` o `empleado`. Cuerpo
  `{ correo, rol }`. Respuesta `{ id, rol, negocioId, correo (enmascarado), estado, venceEn }`: **nunca** trae el enlace ni dice si el correo ya
  tiene cuenta (la respuesta es idéntica en los dos casos). El enlace viaja solo en el correo y vence a las **48 h** (`IDENTIDAD_INVITACION_VIGENCIA`,
  por defecto `PT48H`).
- `POST /v1/plataforma/personal/invitaciones` (201): el **admin** (con segundo paso) invita a `operador`, `soporte` o `cobranza`. Nunca a otro `admin` (decisión 234).
- `DELETE /v1/invitaciones/{id}` (204, idempotente): anula una invitación pendiente (el dueño las de su negocio; el admin las de plataforma). Una ya aceptada: 409.
- `POST /v1/invitaciones/aceptar` (201, **pública**: el enlace es la credencial): una persona **sin cuenta** manda `{ token, nombre, apellidos, telefono, contrasena }`
  (reglas del registro, contraseña de 10 o más). Se crea la cuenta con el **correo ya verificado** y el rol con su `negocioId`. Respuesta
  `{ rol, cuentaNueva, requiereSegundoPaso }`. No inicia sesión: la persona entra después con su contraseña (si el rol es de plataforma, le toca el segundo paso).
- `POST /v1/usuarios/yo/invitaciones/aceptar` (201, con sesión): quien **ya tiene cuenta** inicia sesión y acepta con `{ token }`. La sesión debe ser de
  la persona invitada. Si el rol es de plataforma se **cierran sus sesiones vivas**.
- Códigos nuevos: `INVITACION_INVALIDA` (400; **un solo mensaje y cuerpo** para enlace inventado, vencido, gastado, anulado o de otra persona) e
  `INVITACION_REQUIERE_SESION` (409; el correo ya tiene cuenta: hay que iniciar sesión). Los permisos reutilizan `SIN_PERMISO_PARA_ASIGNAR`,
  `AMBITO_INVALIDO`, `NO_PUEDES_ASIGNARTE_ESE_ROL`, `ROL_YA_ASIGNADO` y `SEGUNDO_PASO_REQUERIDO`.
- Migración **V8** (`identidad.invitacion`): solo la **huella SHA-256** del enlace (nunca el enlace), un índice único parcial (una sola `PENDIENTE` por
  correo + rol + negocio; reinvitar anula la anterior) y restricciones que repiten el techo de roles. Aceptar es un `UPDATE` condicional de un solo uso.
- Auditoría: `INVITAR_PERSONA`, `ANULAR_INVITACION` y `ACEPTAR_INVITACION` (también sus rechazos), con el correo enmascarado y sin enlace ni contraseña.
  Si la auditoría falla, se cancela la operación (decisión 254).
- El correo sale por el puerto nuevo `EnviadorDeInvitaciones`; hasta que haya proveedor real solo registra «envío no ejecutado» (sin el enlace).

## [API 1.7.1] — 2026-12-22

### Añadido (el contrato HTTP NO cambia: ninguna ruta, ningún DTO, ningún código de error nuevo)
- **Comando `crear-admin` del servidor** (cambio A; decisiones 135 y 259; `docs/52` §2, `docs/83` §5). Se corre **una sola
  vez**, en el servidor, con `./infra/scripts/crear-admin.sh` (envoltura del comando que vive dentro del servicio:
  `java -jar identidad.jar --rutaluvianos.comando=crear-admin`). Pregunta correo, nombre, apellidos y teléfono, crea la cuenta
  `ACTIVO` con correo y teléfono ya verificados y rol `admin`, con una **contraseña temporal** que muestra **una sola vez** en la
  terminal (no se guarda, no va a logs ni a la auditoría). El primer inicio de sesión de ese admin devuelve el desafío de segundo
  paso `CONFIGURAR` (cambio S): sin completarlo no obtiene acceso.
- Se **niega** (código de salida 1) si ya existe un admin (`ACTIVO` o `SUSPENDIDO`) o si el correo o el teléfono ya pertenecen a
  **cualquier** cuenta: no convierte cuentas. Dos corridas a la vez se ponen en fila con un candado consultivo de PostgreSQL
  (`pg_advisory_xact_lock`): solo una crea.
- Todo en una transacción con su auditoría (`CREAR_PRIMER_ADMIN`, origen `sistema`, con usuario del sistema operativo y host; sin
  datos sensibles). Si la auditoría falla, no se crea nada (decisión 254). Un rechazo también deja su fila `negado`.
- En `ENTORNO=produccion` pide escribir la frase `CREAR ADMIN EN PRODUCCION`; en cualquier entorno pide «si». Sin terminal
  interactiva se niega (la contraseña no debe acabar en un archivo). `ENTORNO` es obligatorio y solo admite
  `desarrollo|qa|produccion`; en producción rechaza los valores de ejemplo `cambiar_en_produccion`.
- Sin la configuración de la base falla con un mensaje claro antes de arrancar (`IDENTIDAD_DB_URL`, `_USUARIO`, `_CONTRASENA`; no
  usa los valores por defecto de desarrollo). Códigos de salida: 0 creado · 1 negado por una regla · 2 uso/configuración/sin
  confirmar · 3 fallo técnico (nada creado) · 4 el servicio no pudo arrancar.
- Nuevos adaptadores y puertos internos: `CrearPrimerAdmin`, `ControlDelPrimerAdmin`, `GeneradorDeContrasenaTemporal`. Sin
  migración (V8 no hizo falta: el candado es del motor y la unicidad de roles ya la dan los índices de V4).

- Endurecimiento tras la revisión: la consola avisa que se complete el segundo paso ahora y en una terminal que no se grabe; el
  entorno y el permiso de «sin terminal» solo valen como argumento (nunca por variable de entorno); el script se niega con un `.env`
  escribible por grupo u otros; si el arranque falla por una clave JWT o del segundo paso mal formada, muestra el mensaje curado.

### Notas de versión (por qué 1.7.1 y no 1.8.0)
- La versión de la API sigue a lo que ve un cliente HTTP (`docs/63`). Este cambio no toca ningún endpoint, así que es un
  **PARCHE** compatible que sirve para dejar constancia operativa; si el dueño prefiere no subir versión por un cambio sin
  contrato, basta con renombrar este encabezado a «Sin cambio de API».
- **El comando no hace nada en el servicio web:** solo se activa con el argumento explícito `--rutaluvianos.comando=crear-admin`
  (una variable de entorno o un archivo de configuración lo hacen fallar al arrancar, no ejecutarlo) y en ese modo el servidor
  no abre ningún puerto.

### Pendiente (dependencia que NO existe todavía)
- **Cambio forzoso de la contraseña temporal en el primer inicio de sesión** (`docs/52` §2 paso 7, `docs/83` A7): el servicio
  aún no tiene endpoint de cambiar ni de recuperar contraseña (`docs/75`, P5 «Recuperar contraseña»). Hasta entonces la temporal
  queda como contraseña vigente del admin; el segundo paso sí es obligatorio desde el primer acceso.

## [API 1.7.0] — 2026-12-22

### Añadido (compatible para quien no tiene rol de plataforma)
- **Segundo paso para `admin`, `operador`, `soporte` y `cobranza`** (cambio S; decisiones 64, 135, 230, 231,
  235 y 256). Además de la contraseña piden un segundo código: el de una **app autenticadora** (TOTP,
  RFC 6238) o el que se manda **por correo**. Los demás roles (cliente, dueño, encargado, empleado,
  repartidor, transportista) **no notan ningún cambio**.
- **`POST /v1/sesiones`** puede responder, con la contraseña correcta de esos roles, **200** con
  `{requiereSegundoPaso: true, tokenIntermedio, expiraEn, estado: "CONFIGURAR"|"VERIFICAR", metodo, metodosDisponibles}`
  **en lugar de** `{token, tokenDeRefresco, ...}`. El `tokenIntermedio` no es una sesión: solo sirve en las
  rutas de abajo y vence en 10 min.
- **`POST /v1/sesiones/segundo-paso/app`** → **200** con `{secreto, enlace, codigosDeRecuperacion[8]}`,
  **una sola vez** (el secreto se guarda cifrado; los códigos, solo su hash).
- **`POST /v1/sesiones/segundo-paso/correo`** → **202**: elige el correo como método y manda el primer código.
- **`POST /v1/sesiones/segundo-paso/correo/reenvio`** → **202**; **429** si no pasaron 60 s.
- **`POST /v1/sesiones/segundo-paso/verificacion`** con `{codigo}` **o** `{codigoDeRecuperacion}` → **200** con
  la sesión completa (`SesionRespuesta`). Código incorrecto: **400** `CODIGO_INVALIDO` (mensaje genérico).
  Tras 5 fallos seguidos: **429** `SEGUNDO_PASO_BLOQUEADO` durante 15 min y aviso por correo.
- El JWT de acceso de quien pasó el segundo paso lleva **`amr: ["pwd","mfa","app"|"correo"|"recuperacion"]`**.
- **Rutas de administración (`/v1/admin/**`) exigen `amr` con `mfa`**: sin ella, **403** `SEGUNDO_PASO_REQUERIDO`.
  En el resto de rutas la misma regla solo aplica a un token que traiga un rol de plataforma.
- Códigos de error nuevos: `SEGUNDO_PASO_BLOQUEADO` (429), `SEGUNDO_PASO_YA_CONFIGURADO` (409),
  `SEGUNDO_PASO_NO_CONFIGURADO` (409), `SEGUNDO_PASO_REQUERIDO` (403).
- Migración `V7`: tablas `segundo_paso` y `codigo_recuperacion`, columna `sesion.segundo_paso_via` y tipo de
  código `SEGUNDO_PASO`.
- Configuración (todo con valor por defecto menos la clave): `IDENTIDAD_SEGUNDO_PASO_CLAVE` (**obligatoria**,
  AES-256 en Base64; sin ella el servicio no arranca), `IDENTIDAD_SEGUNDO_PASO_HABILITADO`,
  `..._EMISOR`, `..._ACCESO_INTERMEDIO_TTL`, `..._CODIGO_CORREO_VIGENCIA` (10 min, decisión 256),
  `..._INTENTOS_MAXIMOS` (5), `..._BLOQUEO` (15 min), `..._ESPERA_REENVIO` (60 s),
  `..._CODIGOS_DE_RECUPERACION` (8), `..._VENTANA_TOTP` (1), `..._PASO_TOTP` (30 s).

- Tope de códigos por correo del segundo paso: 3 por hora y 10 por 24 h por persona (429, `reintentarEnSegundos`
  3600 o 86400); `..._ENVIOS_POR_HORA` y `..._ENVIOS_POR_DIA`.
- El acceso intermedio es de **un solo uso**: al completar el segundo paso deja de valer (401).

### Cambiado
- **`POST /v1/roles` y `DELETE /v1/roles/{id}`**: si la base dice que quien pide tiene un rol de plataforma y su
  acceso no trae `amr`/`mfa`, responden **403** `SEGUNDO_PASO_REQUERIDO` (el token puede ser anterior al rol).
- **Dar un rol de plataforma** (admin, operador, soporte, cobranza) **cierra las sesiones vivas** de quien lo
  recibe, igual que al revocar (decisión 204).
- Un admin con sesión abierta **antes** de esta versión no tiene la marca `amr`: sus accesos reciben 403
  `SEGUNDO_PASO_REQUERIDO` hasta que vuelva a iniciar sesión y pase el segundo paso.
- **Contradicción resuelta:** `docs/83` S17 dice 15 min para el código por correo; manda la decisión 256
  (posterior, del dueño): **10 min**, de un solo uso.

## [API 1.6.0] — 2026-12-22

### Añadido (compatible)
- **`GET /.well-known/jwks.json`** — la clave **pública** de firma del JWT (JWKS, RFC 7517) con su `kid`,
  sin autenticación y sin ningún dato de la privada. Los demás servicios validan el acceso con ella
  (decisión 241). Va fuera de `/v1` por ser un descubrimiento estándar.

### Cambiado
- **El JWT de acceso se firma con RS256** (antes HS256): la cabecera trae `alg=RS256`, `typ=JWT` y `kid`.
  Los claims, las vigencias y el uso (`Authorization: Bearer …`) **no cambian**; el cliente que trate el
  token como opaco sigue funcionando.
- **Se cierran todas las sesiones abiertas** (decisión 255, migración `V6`): los accesos HS256 dejan de
  valer y los refrescos anteriores quedan revocados; cada persona vuelve a iniciar sesión una vez. No se
  aceptan los dos tipos de token.
- Configuración: `IDENTIDAD_JWT_SECRETO` desaparece; ahora se exige `IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA`
  (o `IDENTIDAD_JWT_CLAVE_PRIVADA`) y el servicio no arranca sin una clave RSA PKCS#8 válida de 2048 bits o más.

## [API 1.5.1] — 2026-12-21

### Corregido (compatible)
- **Dar de baja cierra las sesiones vivas** (decisión 204). `DarDeBajaUsuario` revocaba los roles pero no
  las sesiones: quien quedaba `BAJA` conservaba un access token válido hasta **15 min** (12 h en `qa`) con
  los roles viejos dentro del claim. Ahora los `sid` vivos de esa persona entran en la lista negra en la
  misma transacción que la baja, y la petición siguiente responde **401**.

## [API 1.5.0] — 2026-12-07

### Añadido (compatible)
- **`GET /v1/usuarios/yo/roles`** — los roles vigentes del propio usuario, con su ámbito (`docs/69` §7).
- **`POST /v1/roles`** → **201** con `{correo, rol, negocioId?}`. Aplica las reglas 1–6: nadie se asigna a sí
  mismo (**409** `NO_PUEDES_ASIGNARTE_ESE_ROL`), solo el dueño de ese negocio o un `admin`
  (**403** `SIN_PERMISO_PARA_ASIGNAR`), el dueño no reparte roles de plataforma, el destinatario debe estar
  `ACTIVO`, el ámbito debe cuadrar con el rol (**400** `AMBITO_INVALIDO`) y no hay dos `ACTIVO` iguales en el
  mismo ámbito (**409** `ROL_YA_ASIGNADO`, con el índice `uq_usuario_rol_vigente` como red de seguridad).
- **`DELETE /v1/roles/{id}`** → **204**, deja la fila en `REVOCADO` (no la borra) y **cierra las sesiones vivas**
  de esa persona: su token deja de servir en el acto (**401**), no en 15 minutos (decisión 197).
- **`GET /v1/negocios/{negocioId}/roles`** — quién tiene qué en ese negocio (dueño del negocio o `admin`).
- **404 `USUARIO_NO_ENCONTRADO`** al asignar un rol a un correo que no existe (decisión 201).

### Cambiado (compatible)
- **`puedeVender`** deja de ser `false` fijo: `POST /v1/sesiones`, `POST /v1/sesiones/refrescar` y
  `GET /v1/usuarios/yo` lo calculan de los roles vigentes (`PermisosPorRol.hayRolDeNegocioVigente`).
  Cierra la decisión 139. Si no hay rol de negocio activo, sigue siendo `false`.
- El claim **`rol`** del access token viaja con contenido real: `<código>:<negocioId>` en roles de negocio y
  `<código>` en los de plataforma (formato fijado en la decisión 199).

## [API 1.4.0] — 2026-12-06

### Añadido (compatible)
- **`POST /v1/sesiones/refrescar`** (`docs/71` §2): cambia un refresco por un acceso nuevo **y un
  refresco nuevo**. El refresco **se rota en cada uso**; el anterior queda `reemplazada_por` y
  `revocada_en`. Si vuelve a presentarse un refresco ya rotado (**reuso**), se responde **401
  `SESION_INVALIDA`** y se revoca **toda la familia** de sesiones de ese inicio.
- Cada sesión pertenece a una **familia** (`sesion.familia`, migración `V3`): todos los refrescos
  que salen de un mismo inicio comparten familia.

### Cambiado (compatible en la práctica, más estricto)
- **Cerrar sesión mata el acceso en el acto** (decisión 194): antes de esto, el JWT de acceso seguía
  sirviendo hasta 15 min después de `DELETE /v1/sesiones/actual`. Ahora la respuesta siguiente es
  **401**. Un cierre repetido sigue siendo **204**: la lista negra de `sid` vive en memoria y caduca
  con la vigencia del propio acceso.
- El esquema `Authorization` se acepta **sin distinguir mayúsculas** (`bearer`, `Bearer`), como manda
  RFC 6750.

### Notas de implementación
- La lista negra es **en memoria**: con más de una instancia hace falta Redis (deuda anotada).
- El cierre con la fila de refresco **ya vencida** también responde **204** y revoca el acceso: cerrar
  nunca es un error para el cliente.

## [API 1.3.0] — 2026-12-06

### Añadido
- **JWT HS256** para el acceso (`docs/70`): claims `iss`, `sub`, `sid`, `est`, `rol`, `iat`, `exp`;
  **sin correo, teléfono ni nombre**. Vigencia **15 min** en producción y **12 h** en `qa`.
- **401 y 403 en RFC 7807** con `traza` y cabecera `X-Traza`, por el mismo camino que el resto de
  errores.
- CORS dentro de la cadena de seguridad con **origen explícito**; `*` no arranca.

### Cambiado (rompe si alguien guardaba el token opaco)
- El token de acceso ya **no** es opaco de 32 bytes: es un JWT. Se retiraron el filtro y los
  generadores del token anterior.

## [API 1.2.0] — 2026-12-06

### Añadido (compatible: solo un campo nuevo)
- El **429 de intentos** (`DEMASIADOS_INTENTOS`) incluye `requiereCaptcha` (booleano): `false` en el bloqueo
  de 15 min, `true` cuando además hay que resolver un captcha (10 fallos). El otro 429
  (`DEMASIADOS_ENVIOS`, al pedir códigos) **no** lleva el campo: ahí no hay captcha (decisión 185)

## [API 1.1.0] — 2026-12-06

Entrega 6d: entrar, ver el perfil y salir.

### Añadido
- `POST /v1/sesiones` — iniciar sesión: 200 con `token`, `expiraEn`, `estado`, `puedeComprar`,
  `puedeVender` y `motivoSuspension`. El token (32 bytes `SecureRandom` en base64url) se muestra
  **una sola vez**; en la base solo queda su `SHA-256`.
- `DELETE /v1/sesiones/actual` — cerrar la sesión actual: **204**, idempotente, no cierra las demás.
- `GET /v1/usuarios/yo` — perfil propio con correo y teléfono completos, estado, nivel de confianza y
  qué puede hacer; **401** sin token, inventado, vencido o revocado.
- `FiltroDeToken` — valida `Authorization: Bearer` y deja solo `usuarioId` y `sesionId` en la petición.

### Corregido
- **Un token vencido o revocado ya no bloquea las rutas públicas**: antes, un cliente que mandaba su token
  guardado en todas las llamadas recibía `401` al intentar **volver a entrar**. Ahora `POST /v1/sesiones`,
  `POST /v1/codigos`, el registro, las verificaciones y la salud se resuelven sin mirar la cabecera.

### Contrato
- El filtro no renueva el vencimiento; el preflight `OPTIONS` no se corta.
- `401` idéntico para correo inexistente, contraseña mala y cuenta de baja; `403` para bloqueada;
  `429` con `reintentarEnSegundos` (5 fallos → 15 min; 10 → 1 h).
- `recordarme: true` dura **30 días**; sin él, **12 horas**.
- Los DTO con token o datos personales enmascaran en `toString()`.

## [API 1.0.0] — 2026-12-06

Primera versión publicable de `identidad` (`/v1`).

### Añadido
- `POST /v1/usuarios` — crear cuenta (estado inicial `PENDIENTE`)
- `POST /v1/codigos` — pedir código de 6 dígitos (correo o SMS). Respuesta idéntica exista o no la cuenta
- `POST /v1/usuarios/correo/verificacion` — verificar correo
- `POST /v1/usuarios/telefono/verificacion` — confirmar teléfono (activa la cuenta)
- `GET  /actuador/salud` — estado del servicio y de la base

### Contrato
- Errores en **RFC 7807** (`application/problem+json`) con `codigo` estable y `traza`
- Traza por petición en la cabecera `X-Traza`
- CORS restringido por configuración (nunca `*`)
- Puertos de desarrollo: PostgreSQL `5423`, API `8070`
