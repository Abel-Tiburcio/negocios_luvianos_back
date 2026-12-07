# Changelog de la API

Formato: `[API MAYOR.MENOR.PARCHE]`. Reglas en `docs/63-versionado-de-la-api.md`.

- **MAYOR** → se publica `/v2` (cambio que rompe)
- **MENOR** → campo o endpoint nuevo (compatible)
- **PARCHE** → corrección compatible (mismo contrato)

> **Siempre en orden: la versión más nueva arriba, y cada versión aparece una sola vez.**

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
