# Changelog de la API

Formato: `[API MAYOR.MENOR.PARCHE]`. Reglas en `docs/63-versionado-de-la-api.md`.

- **MAYOR** → se publica `/v2` (cambio que rompe)
- **MENOR** → campo o endpoint nuevo (compatible)
- **PARCHE** → corrección compatible (mismo contrato)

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

### Pendiente para 1.1
- `POST /v1/sesiones`, `DELETE /v1/sesiones/actual`, `GET /v1/usuarios/yo`
