# Changelog de la API

Formato: `[API MAYOR.MENOR.PARCHE]`. Reglas en `docs/63-versionado-de-la-api.md`.

- **MAYOR** → se publica `/v2` (cambio que rompe)
- **MENOR** → campo o endpoint nuevo (compatible)
- **PARCHE** → corrección compatible (mismo contrato)

> **Siempre en orden: la versión más nueva arriba, y cada versión aparece una sola vez.**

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
