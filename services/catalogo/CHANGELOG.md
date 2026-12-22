# Changelog de la API de `catalogo`

Formato: `[API MAYOR.MENOR.PARCHE]`. Reglas en `docs/63-versionado-de-la-api.md`.
Siempre en orden: la versión más nueva arriba, y cada versión aparece una sola vez.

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
