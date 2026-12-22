# 85 — Qué se espera de cada prueba: contraseña (recuperar y cambiar) y límite de tasa en `identidad`

**Estado:** ✅ Construido y revisado el 22-12-2026 (API 1.9.0, V9, 1015 pruebas). Las decisiones 267 a 274 siguen «por confirmar». Escrito el 22-12-2026 a partir de lo que pediste ("no hay endpoint para cambio de contraseña" y "el límite de tasa hay que corregirlo", `docs/83` §9) · **Base:** `dev` en `6db0fe8` · **Reglas:** `AGENTS.md` 11.1 (primero lo esperado, después las pruebas).

> **Para qué sirve.** Es la lista de lo que debe pasar en cada caso, escrita **antes** de programar, igual que `docs/83`. Las pruebas salen de aquí y no del código.
> Las decisiones **267 a 274** (en `docs/14`) son **mi propuesta**: las tomé con la opción más segura y las marqué «por confirmar». Si alguna no te gusta, se cambia aquí.

---

## 1. Qué cambia y por qué

| Hoy | Después |
|---|---|
| El código `RECUPERAR` se puede pedir (`POST /v1/codigos`) pero **no sirve para nada** (`docs/75` A5) | Con ese código se pone una contraseña nueva |
| Nadie con sesión puede cambiar su contraseña | Puede cambiarla con la actual |
| La contraseña temporal del primer admin **no se obliga a cambiar** (caso A7 de `docs/83`) | Con una contraseña temporal solo se entra a cambiarla; después se sigue con el segundo paso |
| El servicio **no limita** peticiones por IP ni por persona (`docs/83` §9) | Tope configurable por IP en las rutas públicas y por persona en las que mandan correos |

---

## 2. Recuperar la contraseña (olvidé la mía) — decisiones 267 y 268

**Pedir el código ya existe:** `POST /v1/codigos` con `tipo: RECUPERAR` (dura 30 min, respuesta igual exista o no la cuenta).
**Lo que falta:** `POST /v1/contrasena/restablecimiento` con `{ correo, codigo, nuevaContrasena }` → **204**.

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| C1 | Una cuenta con un código `RECUPERAR` vigente | Manda el código correcto y una contraseña nueva válida | **204**; la contraseña queda cambiada (hash argon2id, como en el registro) ✅ |
| C2 | El mismo código | Se usa **otra vez** | **Rechazado**; el código es de un solo uso ✅ |
| C3 | `[Abuso]` Un código vencido (más de 30 min), uno equivocado o de **otra** cuenta | Se usa | **400** con **el mismo mensaje y cuerpo** en los tres casos ✅ |
| C4 | `[Abuso]` Un correo que **no tiene cuenta** | Intenta restablecer | **El mismo 400** de C3; no se revela quién tiene cuenta, ni por el cuerpo ni por el tiempo de respuesta ✅ |
| C5 | `[Abuso]` Cinco códigos equivocados seguidos para el mismo correo | Se intenta de nuevo | **Bloqueo temporal** con la política `LimiteDeIntentos` (5 fallos, 15 min); ni el código correcto sirve durante el bloqueo ✅ (decisión 256) |
| C6 | La contraseña nueva | Mide menos de 10 caracteres o no cumple las reglas de `docs/59` | **400 de validación**; **el código no se gasta** ✅ |
| C7 | Restablecer con éxito | Ocurre | **Se cierran todas las sesiones** de esa persona (acceso y refresco), igual que al quitar un rol (decisión 204) ✅ |
| C8 | Restablecer con éxito | Ocurre | Se manda un **aviso por correo** («tu contraseña cambió») y queda en **auditoría** `RESTABLECER_CONTRASENA` sin la contraseña ni el código ✅ |
| C9 | Una cuenta de **plataforma** (admin, operador, soporte, cobranza) | Restablece la contraseña | Puede, pero **entrar sigue exigiendo el segundo paso**: la recuperación **no** lo salta ✅ |
| C10 | Una cuenta en `BAJA` o `BLOQUEADO` | Intenta restablecer | **El mismo 400** de C3 ✅ |
| C11 | Auditoría o logs | Tras cualquier intento | **Nunca** la contraseña nueva ni el código completo ✅ (`AGENTS.md`) |
| C12 | Si la auditoría falla | Se restablece | **Se cancela** y la contraseña no cambia ✅ (decisión 254) |

---

## 3. Cambiar la contraseña con la sesión abierta — decisión 269

`PUT /v1/usuarios/yo/contrasena` con `{ actual, nueva }` → **204**. Exige acceso válido.

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| W1 | Una persona con sesión y su contraseña actual correcta | Manda una nueva válida | **204**; cambia ✅ |
| W2 | `[Abuso]` La contraseña actual **equivocada** | Intenta cambiar | **403**, mismo mensaje siempre; cuenta para `LimiteDeIntentos` (5 fallos, bloqueo de 15 min) ✅ |
| W3 | La contraseña nueva | Es **igual a la actual** | **400**; no cambia nada ✅ |
| W4 | Un cambio exitoso | Ocurre | **Se cierran las demás sesiones** de esa persona y **la actual sigue abierta** ✅ |
| W5 | `[Abuso]` Sin acceso o con un acceso vencido | Intenta cambiar | **401** ✅ |
| W6 | `[Abuso]` Una cuenta de plataforma con acceso **sin** la marca del segundo paso | Intenta cambiar | **403 `SEGUNDO_PASO_REQUERIDO`** ✅ (decisión 256) |
| W7 | Un cambio exitoso | Ocurre | Aviso por correo y auditoría `CAMBIAR_CONTRASENA` ✅ (como C8) |
| W8 | `[Abuso]` Alguien manda `{ actual, nueva }` de **otra persona** | Cualquier forma de indicar otro usuario (cuerpo o ruta) | **Se ignora**: solo se cambia la contraseña de quien tiene la sesión ✅ |

---

## 4. Contraseña temporal — decisión 270 (cierra el caso A7)

La cuenta lleva una marca **`contrasena_temporal`** (migración **V9**). `crear-admin` la deja **activa**. Mientras esté activa, la contraseña solo sirve para cambiarse.

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| T1 | El admin recién creado con su contraseña temporal | Inicia sesión (`POST /v1/sesiones`) | **No** recibe acceso ni desafío del segundo paso: recibe `{ requiereCambioDeContrasena: true, tokenIntermedio }` ✅ |
| T2 | Ese token intermedio (propósito `cambio-contrasena`, 10 min, **de un solo uso**) | Manda `POST /v1/sesiones/cambio-contrasena` con `{ nueva }` | **204**; la marca se apaga y **la temporal deja de valer** ✅ |
| T3 | `[Abuso]` El token intermedio | Se usa **en cualquier otra ruta** (perfil, roles, etc.) | **401/403**; solo sirve para T2 ✅ |
| T4 | `[Abuso]` Un token intermedio del **segundo paso** | Se usa en T2 | **Rechazado**; son propósitos distintos ✅ |
| T5 | `[Abuso]` La contraseña nueva | Es **igual a la temporal** | **400** ✅ |
| T6 | Después de T2 | Inicia sesión con la nueva | Recibe el desafío del segundo paso como siempre (`CONFIGURAR` la primera vez) ✅ |
| T7 | La marca activa | Pasan **7 días** sin cambiarla | La temporal **caduca**: `crear-admin` no se puede repetir (decisión 259), así que se recupera por el camino de recuperación (§2) 🟡 |
| T8 | `[Abuso]` Con la marca activa | Intenta `POST /v1/contrasena/restablecimiento` | **Puede**: es el camino legítimo y apaga la marca ✅ |
| T9 | Una cuenta **sin** la marca | Inicia sesión | **Igual que hoy**, sin cambios ✅ |
| T10 | Cualquier paso de T1 a T8 | Ocurre | Queda en auditoría sin la contraseña ✅ |

---

## 5. Límite de tasa — decisiones 271, 272, 273 y 274

Un solo mecanismo, configurable, **antes** de los controladores. Responde **429** con `Retry-After`, código `DEMASIADAS_PETICIONES` y un cuerpo genérico.

**Por IP (rutas públicas):** `POST /v1/usuarios`, `/v1/codigos`, `/v1/sesiones`, `/v1/sesiones/refrescar`, `/v1/usuarios/correo/verificacion`, `/v1/usuarios/telefono/verificacion`, `/v1/contrasena/restablecimiento`, `/v1/invitaciones/aceptar`: **30 peticiones por minuto por IP** (por defecto, configurable).
**Por persona:** invitaciones creadas por un dueño o admin: **20 por hora**; restablecimientos por correo: **10 por hora**.
**Sin límite:** `GET /actuador/salud` y `GET /.well-known/jwks.json`.

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| R1 | Una IP que manda menos peticiones que el tope | Pasa el minuto | **Todas** se atienden normal ✅ |
| R2 | `[Abuso]` Una IP que pasa el tope en una ruta pública | Manda una más | **429** con `Retry-After`; no llega al controlador ✅ |
| R3 | `[Abuso]` La misma IP | Espera a que pase la ventana | **Vuelve a poder** ✅ |
| R4 | Dos IP distintas | Una se pasa del tope | **La otra no se ve afectada** ✅ |
| R5 | `[Abuso]` Un atacante | Manda una IP falsa en `X-Forwarded-For` | **Se ignora**, salvo que el servicio esté configurado para confiar en el proxy (Cloudflare) ✅ (decisión 273) |
| R6 | El servicio configurado detrás de Cloudflare Tunnel | Llega una petición con `CF-Connecting-IP` | Se cuenta **esa** IP, no la del túnel ✅ |
| R7 | `[Abuso]` Un dueño | Manda 21 invitaciones en una hora | La **21.ª da 429**; las anteriores se atendieron ✅ (`docs/83` §9) |
| R8 | `[Abuso]` Alguien | Intenta restablecer 11 veces en una hora con el mismo correo | La **11.ª da 429**, **igual** exista o no la cuenta ✅ |
| R9 | `[Abuso]` Un atacante | Manda millones de IP o llaves distintas | La memoria del límite **no crece sin tope** (se descartan las llaves viejas) ✅ |
| R10 | El 429 | Se envía | El cuerpo **no** revela la IP, el tope ni el motivo exacto ✅ |
| R11 | Salud y JWKS | Reciben muchas peticiones | **Nunca** dan 429 ✅ |
| R12 | Un 429 | Ocurre | **No** deja fila de auditoría (evita inflar la tabla inmutable, `docs/83` §9) ✅ |
| R13 | Los topes | Se leen | Salen de la configuración (`IDENTIDAD_LIMITE_*`), **nunca** escritos fijos en el código ✅ |

**Deuda conocida:** el contador vive en memoria; con más de una instancia pasa a Redis (`docs/71` §5), igual que la lista negra de sesiones.

---

## 6. Orden de construcción

1. Migración **V9** (`contrasena_temporal`) y política de contraseña compartida con el registro.
2. §2 recuperar, §3 cambiar, §4 temporal (en ese orden).
3. §5 límite de tasa.
4. `crear-admin` deja `contrasena_temporal = true`; se actualizan sus pruebas y `docs/83` §9 (A7 resuelto).
5. API **1.9.0** en `CHANGELOG.md`; contrato en `docs/59` §3.12.

## 7. Decisiones por confirmar (267 a 274)

| # | Decisión propuesta | Por qué |
|---|---|---|
| 267 | Restablecer la contraseña con el código `RECUPERAR` que ya existe; respuesta idéntica exista o no la cuenta | No se inventa otro código |
| 268 | Restablecer cierra **todas** las sesiones y avisa por correo | Si alguien robó la cuenta, queda fuera |
| 269 | Cambiar con sesión pide la actual, cierra las demás sesiones y deja la actual abierta | Equilibrio entre seguridad y comodidad |
| 270 | La contraseña temporal **solo sirve para cambiarse**, antes del segundo paso, y caduca a los 7 días | Cierra A7 |
| 271 | Límite por IP de **30 por minuto** en las rutas públicas (configurable) | Frena adivinar códigos y enlaces |
| 272 | Límite por persona: 20 invitaciones por hora y 10 restablecimientos por hora por correo | Evita usar la plataforma para mandar correo basura |
| 273 | La IP real solo se lee de `CF-Connecting-IP` si `IDENTIDAD_PROXY_CONFIABLE=true`; si no, la IP de la conexión | Una IP falsa no salta el tope |
| 274 | Un 429 no se audita | La auditoría es inmutable |

## 8. Lo que **no** entra aquí

Cambiar el **correo** o el **teléfono**, cerrar la cuenta, Redis, y el límite de tasa en otros servicios (cada servicio tendrá el suyo).
