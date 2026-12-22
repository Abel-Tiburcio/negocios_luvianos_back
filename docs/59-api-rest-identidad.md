# 59 — API REST de `identidad` (entrega 6)

> **Qué es:** la puerta por donde la app (web, móvil, bot) habla con el servidor. Los casos de uso ya existen y
> están probados; aquí solo se **exponen** por HTTP.
>
> **Estado:** ✅ 6a–6d implementadas y probadas (405 pruebas verdes, 06-12-2026).
> **Reconciliado con el código el 21-12-2026 (entrega 7b-3):** el token pasó a ser **JWT + refresco rotativo**
> (7b-1 y 7b-2, `docs/70` y `docs/71`) y llegaron los **roles** (7a, `docs/69`). La API va en **1.5.1**
> (`CHANGELOG.md`). Las secciones §3.5, §3.6, §3.6 bis, §3.8, §3.9, §4 y §5 ya describen lo que hace el código.

---

## 1. Reglas que rigen toda la API

| Regla | Por qué |
|---|---|
| Todo va bajo **`/v1`** | Si algún día cambia algo que rompe, se publica `/v2` y los clientes viejos siguen vivos |
| Formato **JSON**, UTF-8 | — |
| Errores con **RFC 7807** (`application/problem+json`) | Un solo formato de error para toda la plataforma |
| **Nunca** se devuelve contraseña, hash ni token ajeno | La respuesta de error tampoco revela si un correo existe |
| Los **precios y totales jamás** vienen del cliente | Vale para el resto de la plataforma (ya está en `AGENTS.md`) |
| Toda entrada se **valida dos veces**: en el borde (formato) y en el dominio (regla) | El borde da mensajes claros; el dominio es la verdad |
| Los **ids son UUID** y no se reutilizan | — |
| Tiempos en **ISO-8601 UTC** (`2026-12-05T22:15:00Z`) | — |
| Cada endpoint tiene **límite de peticiones** | Un SMS cuesta dinero; un login se puede atacar |

---

## 2. Formato de error (uno solo para todos)

```json
{
  "type": "https://rutaluvianos.com/errores/correo-invalido",
  "title": "El correo no es válido",
  "status": 400,
  "detail": "Revisa tu correo e intenta de nuevo",
  "codigo": "CORREO_INVALIDO",
  "traza": "3f2a1c9e"
}
```

- **`detail`** es lo que se puede mostrar al usuario tal cual (ya viene en español del dominio).
- **`traza`** es el identificador de la petición en los registros: sirve para que soporte encuentre el caso sin
  pedirle capturas al cliente.
- **`codigo`** es estable y en mayúsculas: la app decide qué pantalla mostrar sin leer el texto.

### Tabla de traducción: error de negocio → HTTP

| Error del dominio | HTTP | `codigo` |
|---|---|---|
| `NombreInvalido`, `CorreoInvalido`, `TelefonoInvalido`, `ContrasenaDebil`, `MontoInvalido`, `CalificacionInvalida` | **400** | igual, en mayúsculas |
| `CorreoYaRegistrado`, `TelefonoYaRegistrado` | **409** | `CORREO_YA_REGISTRADO`, `TELEFONO_YA_REGISTRADO` |
| `CredencialesInvalidas` | **401** | `CREDENCIALES_INVALIDAS` |
| `CuentaBloqueada`, `UsuarioNoActivo` | **403** | `CUENTA_BLOQUEADA` |
| `SesionVencida`, `SesionRevocada`, `SesionInvalida` | **401** | `SESION_INVALIDA` |
| `CodigoInvalido`, `CodigoVencido`, `CodigoAgotado`, `CodigoYaUsado` | **400** | `CODIGO_INVALIDO` (siempre el mismo mensaje) |
| `DemasiadosIntentos`, `DemasiadosEnvios` | **429** | `DEMASIADOS_INTENTOS` / `DEMASIADOS_ENVIOS` |
| `TransicionInvalida`, `MotivoRequerido`, `HashInvalido` | **409** | `ESTADO_INVALIDO` |
| **`ConcurrenciaEnConflicto`** | **409** | `DATOS_DESACTUALIZADOS` — el cliente **debe** releer y reintentar |
| Ruta que no existe (`NoResourceFoundException`) | **404** | `RUTA_NO_ENCONTRADA` |
| Método no permitido (`HttpRequestMethodNotSupportedException`) | **405** | `METODO_NO_PERMITIDO` (+ cabecera `Allow`) |
| Formato de respuesta no aceptable (`HttpMediaTypeNotAcceptableException`) | **406** | `FORMATO_NO_ACEPTABLE` |
| JSON mal formado o campo faltante (`HttpMessageNotReadableException`, `MethodArgumentNotValidException`) | **400** | `PETICION_INVALIDA` |
| Parámetro obligatorio ausente o con tipo inválido (`MissingServletRequestParameterException`, `MethodArgumentTypeMismatchException`) | **400** | `PETICION_INVALIDA` |
| `Content-Type` no soportado en un POST (`HttpMediaTypeNotSupportedException`) | **415** | `FORMATO_NO_SOPORTADO` |
| Cuerpo demasiado grande (`MaxUploadSizeExceededException`) | **413** | `CUERPO_DEMASIADO_GRANDE` |
| `IllegalArgumentException` (error de programación) | **500** | `ERROR_INTERNO` (**sin** detalle técnico al cliente) |
| Cualquier otra excepción | **500** | `ERROR_INTERNO` + alerta |

**Sobre `DATOS_DESACTUALIZADOS`:** significa "alguien cambió esto mientras lo tenías abierto". El cliente
**tiene** que refrescar y reintentar; no se reintenta solo en el servidor, porque podría repetir una acción
que la persona ya no quiere (decisión 159).

### Cómo se implementa: **una sola puerta** (decisión 168)

En vez de escribir un `@ExceptionHandler` por cada error del framework (que es lo que hicimos al principio y ya
iba por **nueve**), el consejo **extiende la clase base de Spring**:

```java
@RestControllerAdvice
public class ManejadorDeErrores extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ErrorDominio.class)          // los errores del NEGOCIO, con su tabla
    ResponseEntity<Problema> deDominio(...);

    @Override                                       // TODOS los del framework, en un solo sitio
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode estado, WebRequest peticion) { ... }

    @ExceptionHandler(Exception.class)              // solo lo verdaderamente inesperado
    ResponseEntity<Problema> inesperado(...);
}
```

| Por qué es mejor | Detalle |
|---|---|
| **Cubre lo que no hemos previsto** | Cualquier excepción nueva del framework pasa por `handleExceptionInternal`, sin escribir otro handler |
| **No se olvida ninguna** | Hoy hay que acordarse de añadir un `@ExceptionHandler` por cada caso; con la clase base, viene de fábrica |
| **Un solo lugar para el formato** | El cuerpo RFC 7807 se arma **una vez**, no nueve |
| **Respeta las cabeceras** | El 405 conserva su `Allow` (viaja en `HttpHeaders`) |

**La tabla que se aplica** (por estado, no por clase de excepción):

| Estado | `codigo` |
|---|---|
| 400 | `PETICION_INVALIDA` |
| 404 | `RUTA_NO_ENCONTRADA` |
| 405 | `METODO_NO_PERMITIDO` |
| 406 | `FORMATO_NO_ACEPTABLE` |
| 413 | `CUERPO_DEMASIADO_GRANDE` |
| 415 | `FORMATO_NO_SOPORTADO` |

**Lo que no cambia:** los errores de negocio siguen con su tabla (400/401/403/409/429) y el 500 nunca filtra
detalle técnico.

**Regla de oro de los errores del framework (decisión 163):** el manejador genérico `Exception.class` **solo**
atiende lo verdaderamente inesperado. Los errores que produce el propio servidor web (ruta inexistente, método equivocado, formato no aceptable, JSON
inválido) **pasan todos por `handleExceptionInternal`** (una sola puerta, §"Cómo se implementa") y salen con su
HTTP correcto. Si no,
un escáner que pide `/wp-admin` genera un **500** y llena las alertas de falsos positivos.

**Regla de oro del 500:** al cliente se le dice "algo salió mal, intenta de nuevo"; el detalle real va **solo** al
registro del servidor, con la traza.

---

## 3. Los endpoints (7 de la entrega 6 + refresco + 4 de roles)

### 3.1 `POST /v1/usuarios` — registrarse

```json
{
  "nombre": "María",
  "apellidos": "López Ramírez",
  "correo": "maria@correo.com",
  "telefono": "+527891234567",
  "contrasena": "una frase larga y fácil de recordar",
  "aceptaMarketing": false
}
```

**201 Created**
```json
{
  "id": "6f1c…",
  "estado": "PENDIENTE",
  "correo": "ma***@correo.com",
  "mensaje": "Te enviamos un código a tu correo para activar la cuenta"
}
```

- Nunca devuelve la contraseña ni el hash.
- Si el correo o el teléfono ya existen → **409**.
- Límite: **5 registros por IP por hora**.

### 3.2 `POST /v1/codigos` — pedir un código (correo o SMS)

```json
{ "identificador": "maria@correo.com", "tipo": "VERIFICAR_CORREO" }
```

**202 Accepted** · `{ "enviado": true, "canal": "CORREO" }`

- **Siempre la misma respuesta**, exista o no la cuenta (decisión 136). Sin contadores que delaten nada.
- Límite: 3 por hora y 10 por día por usuario y tipo; 20 por IP por hora (este último en la puerta).

### 3.3 `POST /v1/usuarios/correo/verificacion`

```json
{ "correo": "maria@correo.com", "codigo": "123456" }
```

**200** · `{ "estado": "ACTIVO" }` o `{ "estado": "PENDIENTE" }` (si aún falta el teléfono).

### 3.4 `POST /v1/usuarios/telefono/verificacion`

Igual que el anterior, con `telefono` en lugar de `correo`.

### 3.5 `POST /v1/sesiones` — entrar

```json
{
  "correo": "maria@correo.com",
  "contrasena": "…",
  "recordarme": false,
  "dispositivo": "Chrome en Android"
}
```

**200**
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9…",   // JWT de ACCESO: 15 min (12 h en qa)
  "expiraEn": "2026-12-06T10:15:00Z",  // vencimiento del acceso
  "tokenDeRefresco": "…",             // opaco, se muestra UNA vez
  "expiraRefresco": "2026-12-06T22:00:00Z",
  "estado": "ACTIVO",
  "puedeComprar": true,
  "puedeVender": false,
  "motivoSuspension": null
}
```

- **401** con el **mismo** mensaje para correo inexistente y contraseña equivocada.
- **403** si la cuenta está bloqueada.
- **429** con `reintentarEnSegundos` si hubo 5 fallos (15 min) o 10 fallos (1 h), y `requiereCaptcha` que dice si además hay que resolver un captcha (decisión 185).
- Límite por IP: **10 intentos por minuto**.

**Campos de la respuesta (exactos):**

| Campo | Tipo | Nota |
|---|---|---|
| `token` | string | **JWT de acceso** firmado RS256 con `kid` (`docs/70`); la clave pública se publica en `GET /.well-known/jwks.json`. Claims: `iss`, `sub` (id del usuario), `sid` (id de la sesión), `est` (estado), `rol` (roles vigentes, `<código>:<negocioId>` o `<código>`). **Sin datos personales.** La base **no** lo guarda |
| `expiraEn` | string ISO-8601 UTC | Vencimiento del **acceso**: **15 min** en producción, **12 h** en `qa` |
| `tokenDeRefresco` | string | 32 bytes aleatorios en base64url. **Se muestra una sola vez**; en la base solo queda su `SHA-256`. Sirve solo para `POST /v1/sesiones/refrescar` |
| `expiraRefresco` | string ISO-8601 UTC | **12 h**, o **30 días** si `recordarme: true`. No se alarga al usarlo |
| `estado` | `PENDIENTE` \| `ACTIVO` \| `SUSPENDIDO` | `PENDIENTE` **entra** pero no compra (`docs/55` §4) |
| `puedeComprar` | boolean | `estado = ACTIVO` |
| `puedeVender` | boolean | `true` si la persona tiene **algún rol de negocio vigente** (`PermisosPorRol.hayRolDeNegocioVigente`). Cerró la decisión 139 en la API 1.5.0; antes era `false` fijo |
| `motivoSuspension` | string \| null | Solo si `estado = SUSPENDIDO` |

**Errores:**

| Caso | HTTP | `codigo` |
|---|---|---|
| Correo inexistente **o** contraseña mala | **401** | `CREDENCIALES_INVALIDAS` — **mismo texto exacto** para los dos |
| Cuenta bloqueada | **403** | `CUENTA_BLOQUEADA` |
| Cuenta de baja | **401** | `CREDENCIALES_INVALIDAS` (igual que contraseña mala: no se revela que existió) |
| 5 fallos en 15 min | **429** | `DEMASIADOS_INTENTOS` + `reintentarEnSegundos` + `requiereCaptcha: false` |
| 10 fallos en la ventana larga (**1 h**) | **429** | `DEMASIADOS_INTENTOS` + `reintentarEnSegundos` + `requiereCaptcha: true` |
| Correo o contraseña con formato inválido | **400** | `PETICION_INVALIDA` |

> **Nota (decisión 185):** `requiereCaptcha` solo lo lleva el 429 de **intentos**. El otro 429
> (`DEMASIADOS_ENVIOS`, al pedir códigos seguidos) **no** trae el campo: ahí no hay captcha, solo esperar.

### 3.6 `DELETE /v1/sesiones/actual` — cerrar sesión

Cabecera `Authorization: Bearer <token de acceso>` → **204 No Content**, **siempre**.

- La ruta es **pública** en la cadena de seguridad: cerrar con un acceso ya vencido, sin cabecera o dos veces
  responde **204** igual (cierre idempotente, 7b-2).
- La firma **sí** se verifica (decodificador tolerante al vencimiento): un `sid` inventado no cierra nada.
- El `sid` entra en la **lista negra**: el mismo acceso da **401** en la llamada siguiente (decisión 194), y la
  fila del refresco queda revocada.
- El esquema `Bearer` se acepta sin distinguir mayúsculas (RFC 6750).
- No cierra las demás sesiones de la persona.

### 3.7 `GET /v1/usuarios/yo` — mi perfil

Cabecera `Authorization: Bearer <token>` → **200** con los datos del usuario (correo y teléfono **completos**,
porque es su propia cuenta), estado, nivel de confianza y qué puede hacer.

- **401** si el token no sirve o venció.

**Campos de la respuesta (exactos):**

| Campo | Tipo | Nota |
|---|---|---|
| `id` | string UUID | |
| `nombre` / `apellidos` | string | |
| `correo` / `telefono` | string | **completos**: es su propia cuenta |
| `estado` | string | |
| `nivelConfianza` | número 0–3 | |
| `correoVerificado` / `telefonoVerificado` | boolean | Se derivan de las fechas, no se guardan aparte |
| `fechaNacimiento` | string ISO \| null | |
| `aceptaMarketing` | boolean | |
| `creadoEn` | string ISO-8601 UTC | |
| `puedeComprar` / `puedeVender` | boolean | Igual que en el login |

**Nunca** en la respuesta: `contrasenaHash`, `bloqueoMotivo`, `calificacionInterna`, ni datos de otras cuentas.

### 3.10 Segundo paso del personal de plataforma (API 1.7.0, cambio S)

Los usuarios con rol `admin`, `operador`, `soporte` o `cobranza` necesitan, **además de la contraseña**, un segundo código
(decisiones 64 y 231). Los demás roles **no cambian**. Cada persona usa **un solo método**: app autenticadora (TOTP) o código por
correo; no se ofrece uno como respaldo del otro.

**Cambia `POST /v1/sesiones`:** con contraseña correcta de una de esas cuentas **no** devuelve el acceso, sino un **desafío**:

| Campo | Tipo | Qué es |
|---|---|---|
| `requiereSegundoPaso` | boolean | Siempre `true` en este caso |
| `tokenIntermedio` | string | JWT RS256 con `prp=segundo-paso` y **sin** `sid`, `rol`, `est` ni `amr`. Vive 10 min, **no sirve para ninguna otra ruta** (401) y se **gasta** al completar el paso |
| `expiraEn` | string ISO-8601 UTC | Vencimiento del intermedio |
| `estado` | string | `CONFIGURAR` (aún no tiene método) o `VERIFICAR` |
| `metodo` | string \| null | `APP` o `CORREO` si ya eligió |
| `metodosDisponibles` | string[] | Los que puede elegir mientras está en `CONFIGURAR` |

Las cuatro llamadas siguientes llevan `Authorization: Bearer <tokenIntermedio>` (un acceso completo da 401 aquí):

| Llamada | Qué hace | Respuestas |
|---|---|---|
| `POST /v1/sesiones/segundo-paso/app` | Prepara la app: devuelve `secreto` (Base32), `enlace` (`otpauth://`) y `codigosDeRecuperacion` (**8, una sola vez**) | 200 · 409 `SEGUNDO_PASO_YA_CONFIGURADO` si ya está activo (no se reconfigura con solo la contraseña) · 429 si está bloqueado |
| `POST /v1/sesiones/segundo-paso/correo` | Elige el correo como método y manda un código de 6 dígitos | 202 `{enviado, canal}` · 429 `DEMASIADOS_ENVIOS` |
| `POST /v1/sesiones/segundo-paso/correo/reenvio` | Reenvía el código | 202 idéntico exista o no la cuenta · 429 antes de 60 s o al pasar el tope por hora/día |
| `POST /v1/sesiones/segundo-paso/verificacion` | Cuerpo `{codigo}` **o** `{codigoDeRecuperacion}`; si es correcto devuelve la **sesión completa** (la misma forma de `3.5`) | 200 · 400 `CODIGO_INVALIDO` (mensaje genérico) · 409 · 429 `SEGUNDO_PASO_BLOQUEADO` con `reintentarEnSegundos` |

**Reglas (todas con valor de configuración, `docs/60`):** código de 6 dígitos; TOTP con ventana de ±1 paso y sin reutilizar el mismo
código; código por correo de **10 min** y de un solo uso (decisión 256); **5 intentos fallidos bloquean la cuenta 15 min** y se
avisa por correo; 60 s entre reenvíos; **3 por hora y 10 por día**; 8 códigos de recuperación guardados solo con hash.

**El acceso completo** que sale de aquí lleva `amr=["pwd","mfa","app"|"correo"|"recuperacion"]`. Las rutas de `/v1/admin/**` exigen
`mfa` **siempre**; en las demás se exige si el token trae un rol de plataforma. Además `POST /v1/roles` y `DELETE /v1/roles/{id}`
miran los roles del solicitante **en la base** y exigen `mfa` si tiene uno de plataforma, aunque su token no lo diga. Al **dar** un rol de plataforma se
cierran las sesiones vivas de esa persona, igual que al quitarlo (decisión 204). Sin `mfa`, `403 SEGUNDO_PASO_REQUERIDO`.

### 3.6 bis Cómo se valida el token (Spring Security, desde 7b-1)

> **Antes** lo hacía un `FiltroDeToken` propio que buscaba el token opaco en la base en cada llamada.
> **Desde la decisión 192** lo hace **Spring Security** como *resource server* JWT; el `FiltroDeToken` ya no existe.

`ConfiguracionDeSeguridad` arma **dos cadenas** (una cadena = la lista de filtros por la que pasa cada petición):

0. **Cadena pública:** `POST /v1/usuarios`, `POST /v1/codigos`, las dos verificaciones, `POST /v1/sesiones`,
   `POST /v1/sesiones/refrescar`, `DELETE /v1/sesiones/actual` y `GET /actuador/salud`. Se resuelven **sin** mirar
   la cabecera, aunque llegue un `Bearer` viejo: si no, un acceso caducado guardado en el teléfono impediría
   **volver a entrar** o refrescar.
1. **Cadena de la API (todo lo demás):** exige `Authorization: Bearer <acceso>`; sin él → **401**.
2. Verifica la **firma** RS256 (con la clave pública, por `kid`) y el **vencimiento** del JWT **sin ir a la base**.
3. Consulta la **lista negra** de `sid` (`SesionesRevocadas`, en memoria): si la sesión se cerró, se quitó un rol o
   se dio de baja a la persona → **401** aunque el JWT siga vigente (decisiones 194, 197 y 204).
4. Convierte el claim `rol` en autoridades; `IdentidadDelToken` saca de ahí el `usuarioId` y el `sid`.
5. **No** renueva el vencimiento en cada llamada (no hay "sesión deslizante"): al vencer el acceso, la app usa el
   refresco.
6. Los 401 y 403 de seguridad salen en el mismo formato RFC 7807 (`PuntoDeEntradaNoAutenticado`,
   `ManejadorDeAccesoDenegado`).

La seguridad **no** decide permisos de negocio: eso es del caso de uso y del dominio (`puedeComprar`, reglas de roles).

### 3.8 `POST /v1/sesiones/refrescar` — pedir un acceso nuevo (7b-2, API 1.4.0)

Ruta pública (no exige `Authorization`).

```json
{ "tokenDeRefresco": "…" }
```

**200** (`RefrescoRespuesta`)
```json
{
  "token": "eyJ…",                    // acceso nuevo
  "expiraEn": "…",
  "tokenDeRefresco": "…",             // refresco NUEVO: el anterior ya no sirve
  "expiraRefresco": "…"               // el MISMO vencimiento que el refresco anterior
}
```

| Caso | HTTP | `codigo` |
|---|---|---|
| Refresco válido | **200** | — (se **rota**: el viejo queda `reemplazada_por` y `revocada_en`) |
| Refresco inexistente, vencido o revocado | **401** | `SESION_INVALIDA` |
| Refresco **ya usado** (reuso: posible robo) | **401** | `SESION_INVALIDA` y se revoca **toda la familia** de ese inicio de sesión |
| Cuenta bloqueada | **403** | `CUENTA_BLOQUEADA` |
| Cuenta de baja | **401** | `SESION_INVALIDA` (no se revela que existió) |
| Falta el campo o es demasiado largo (>200) | **400** | `PETICION_INVALIDA` |

Detalle y pruebas: `docs/71` Parte 2.

### 3.11 Invitaciones (API 1.8.0, cambio I)

| Ruta | Quién | Qué hace |
|---|---|---|
| `POST /v1/negocios/{negocioId}/invitaciones` | dueño de **ese** negocio | invita a `encargado` o `empleado` (201) |
| `POST /v1/plataforma/personal/invitaciones` | admin con segundo paso | invita a `operador`, `soporte` o `cobranza` (201); nunca a otro `admin` |
| `DELETE /v1/invitaciones/{id}` | dueño (las de su negocio) o admin (las de plataforma) | anula una pendiente (204, idempotente); una aceptada da 409 |
| `POST /v1/invitaciones/aceptar` | **pública** (el enlace es la credencial) | persona sin cuenta: `{ token, nombre, apellidos, telefono, contrasena }`; crea la cuenta con el correo verificado y asigna el rol (201); no inicia sesión |
| `POST /v1/usuarios/yo/invitaciones/aceptar` | con sesión | persona con cuenta: `{ token }`; la sesión debe ser de la persona invitada (201) |

El enlace vence a las 48 h y se usa una vez; solo se guarda su huella SHA-256. Todo rechazo de enlace (inventado, vencido, gastado, anulado o de otra persona) responde **400 `INVITACION_INVALIDA`** con el mismo cuerpo. Si el correo ya tiene cuenta, aceptar sin sesión da **409 `INVITACION_REQUIERE_SESION`**. Detalle y ejemplos: `CHANGELOG.md` 1.8.0 y `docs/83` §4.

### 3.12 Contraseña y límite de tasa (API 1.9.0, cambio P)

| Ruta | Quién | Qué hace |
|---|---|---|
| `POST /v1/contrasena/restablecimiento` | **pública** | `{ correo, codigo, contrasenaNueva }` con el código `RECUPERAR`; 204 siempre con la misma forma de rechazo (400 `CODIGO_INVALIDO`); cierra todas las sesiones y avisa por correo |
| `PUT /v1/usuarios/yo/contrasena` | con sesión | `{ contrasenaActual, contrasenaNueva }`; 204; cierra las demás sesiones y deja la actual |
| `POST /v1/sesiones/cambio-contrasena` | solo el token intermedio `prp=cambio-contrasena` (10 min, un solo uso) | `{ contrasenaNueva }`; cierra todas las sesiones; la persona vuelve a iniciar sesión |

El login con una contraseña temporal (la del primer admin, caduca a los 7 días) devuelve `{ requiereCambioDeContrasena: true, tokenIntermedio }` y nada más. Las rutas públicas tienen un tope por IP (30 por minuto) y, por persona, 20 invitaciones por hora y 10 restablecimientos por hora por correo; al pasarse responde **429** con `Retry-After`. La IP real sale de `CF-Connecting-IP` solo con `IDENTIDAD_PROXY_CONFIABLE=true` (obligatorio en producción detrás del túnel). Un 429 no se audita. Dos peticiones simultáneas con el mismo código o token: una gana (204) y la otra recibe 409 `DATOS_DESACTUALIZADOS`.

### 3.9 Roles (7a, API 1.5.0)

Las cuatro rutas exigen acceso válido. El contrato completo (reglas 1–6, ámbitos y errores) está en **`docs/69` §7**;
aquí solo el índice:

| Método y ruta | Respuesta | Quién |
|---|---|---|
| `GET /v1/usuarios/yo/roles` | **200** `{ roles: [...] }` | La propia persona |
| `POST /v1/roles` con `{correo, rol, negocioId?}` | **201** con el rol asignado | Dueño de ese negocio o `admin` |
| `DELETE /v1/roles/{id}` | **204**; la fila queda `REVOCADO` y **las sesiones de esa persona mueren en el acto** | Dueño de ese negocio o `admin` |
| `GET /v1/negocios/{negocioId}/roles` | **200** `{ roles: [...] }` | Dueño de ese negocio o `admin` |

Cada rol de la respuesta trae: `id`, `usuarioId`, `rol`, `ambito`, `negocioId`, `estado`, `desde`, `hasta` y `asignadoPor`.
Códigos nuevos: `USUARIO_NO_ENCONTRADO` (404), `ROL_INVALIDO`, `AMBITO_INVALIDO` (400), `ROL_YA_ASIGNADO`,
`NO_PUEDES_ASIGNARTE_ESE_ROL` (409), `SIN_PERMISO_PARA_ASIGNAR`, `SIN_PERMISO` (403).

---

## 4. Seguridad de la propia API

| Medida | Detalle |
|---|---|
| **HTTPS obligatorio** | Redirección 301 de HTTP a HTTPS |
| **Cabeceras** | `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Strict-Transport-Security` |
| **CORS** | Solo los orígenes de `IDENTIDAD_CORS_ORIGENES`; nunca `*` (el servicio no arranca si lo ve). Se aplica **dentro de la cadena de Spring Security** para que también los 401/403 lleven las cabeceras |
| **Límite de peticiones** | En la puerta (Nginx) por IP y por ruta; los de negocio, en el caso de uso |
| **Tamaño máximo de cuerpo** | 16 KB (ningún endpoint necesita más) |
| **Tiempo máximo** | 10 s por petición |
| **Token** | Acceso JWT en `Bearer`; viaja **solo** por cabecera, nunca en la URL. El refresco va solo en el cuerpo de `POST /v1/sesiones/refrescar` |
| **Spring Security** | Resource server JWT sin estado (`STATELESS`), dos cadenas (§3.6 bis) y guardia de entorno: el perfil `qa` (acceso de 12 h) no arranca en producción (`docs/70` §2) |
| **Registro** | Se registra la petición **sin** cuerpo, sin contraseña y sin token |
| **Traza** | Cada respuesta lleva `traza` para cruzar con el registro |

---

## 5. Estructura de archivos

```
adapter/in/rest/
├── UsuarioControlador.java        ← POST /v1/usuarios
├── CodigoControlador.java         ← POST /v1/codigos
├── VerificacionControlador.java   ← POST /v1/usuarios/{correo,telefono}/verificacion
├── SesionControlador.java         ← POST /v1/sesiones, POST /refrescar, DELETE /actual
├── PerfilControlador.java         ← GET /v1/usuarios/yo
├── RolControlador.java            ← los 4 endpoints de roles (§3.9)
├── SaludControlador.java          ← GET /actuador/salud
├── ManejadorDeErrores.java        ← @RestControllerAdvice: dominio → HTTP
├── ConfiguracionCors.java · FiltroDeCabeceras.java · FiltroDeTraza.java · Problema.java
├── dto/                            ← los JSON de entrada y salida
└── seguridad/
    ├── ConfiguracionDeSeguridad.java      ← las dos cadenas (pública y API)
    ├── IdentidadDelToken.java             ← saca usuarioId y sid del JWT
    ├── PuntoDeEntradaNoAutenticado.java   ← 401 en RFC 7807
    ├── ManejadorDeAccesoDenegado.java     ← 403 en RFC 7807
    └── ProblemasDeSeguridad.java

adapter/out/seguridad/
├── EmisorDeTokensJwt.java         ← firma el acceso
├── ConfiguracionDeTokensJwt.java  ← decodificadores + lista negra
├── GeneradorRefrescoSeguro.java   ← refresco opaco con SecureRandom
└── ServicioHashArgon2id.java
```

**Los controladores no tienen lógica:** reciben, llaman al caso de uso y devuelven. Si aparece un `if` de
negocio ahí, está mal puesto.

---

## 6. Pruebas (obligatorias antes de dar la entrega por buena)

| Prueba | Qué comprueba |
|---|---|
| Registro correcto | 201, sin contraseña en la respuesta, y el usuario **existe en la base** |
| Correo repetido | 409 con `CORREO_YA_REGISTRADO` |
| Validación de formato | 400 con el campo señalado |
| Código inválido / vencido / agotado | 400 con **el mismo** mensaje en los tres |
| Pedir código a correo inexistente | 202 idéntico al caso real (no filtra existencia) |
| Login correcto | 200 con token; el token **no** está en la base |
| Contraseña mala vs correo inexistente | **mismo** 401 y mismo texto |
| 5 fallos | 429 con `reintentarEnSegundos` |
| Token vencido/revocado | 401 en `GET /v1/usuarios/yo` |
| Cerrar sesión | 204 y el token deja de servir |
| Error inesperado | 500 **sin** detalle técnico, con traza |
| Cabeceras y CORS | presentes y restringidos |

Se harán con **MockMvc sobre PostgreSQL real** (Testcontainers), no contra una base falsa: las pruebas de
contrato son obligatorias según `docs/40`.

---

## 7. Entregas

| # | Contenido | Criterio |
|---|---|---|
| **6a** | Esqueleto: `spring-boot-starter-web`, `ManejadorDeErrores`, `/actuador/salud`, CORS, límites y pruebas del manejador | Un error de dominio sale con el HTTP correcto |
| **6b** | `POST /v1/usuarios` y `POST /v1/codigos` + pruebas de contrato | El registro funciona por HTTP y guarda en la base |
| **6c** | Verificaciones de correo y teléfono | La cuenta se activa por HTTP |
| **6d** | `POST /v1/sesiones`, `DELETE /v1/sesiones/actual`, `GET /v1/usuarios/yo` + `FiltroDeToken` | Se puede entrar, consultar el perfil y salir |

**Estado de las entregas:** 6a ✅ · 6b ✅ · 6c ✅ · **6d ✅ (06-12-2026)**. La suite subió de
**388 a 405 pruebas verdes** (238 núcleo + 72 persistencia + 95 API), **0 saltadas**. Las 12 pruebas
de §9 y las 2 de la deuda 175 están implementadas en `SesionYPerfilApiTest` y
`ConfiguracionDePuertosTest`.

---

## 8. Lo que **no** entra aquí

- Panel de administración (los **roles** sí llegaron después, en 7a: §3.9 y `docs/69`).
- Recuperación de contraseña (es la entrega 3 de casos de uso).
- Segundo factor del admin.
- Documentación interactiva (Swagger/OpenAPI) — se puede añadir después, no bloquea.

---

## 9. Pruebas obligatorias de la entrega 6d

| Prueba | Qué debe comprobar |
|---|---|
| Login correcto | **200** con token; en la base hay fila en `sesion` y **el token no aparece** (solo su hash) |
| Correo inexistente vs contraseña mala | **mismo 401 y mismo texto exacto** (comparación literal, no "parecido") |
| Cuenta bloqueada | **403** `CUENTA_BLOQUEADA` |
| Cuenta de baja | **401** igual que contraseña mala |
| 5 fallos seguidos | **429** con `reintentarEnSegundos`; el contador vive en `intento_login` |
| `recordarme: true` | `expiraRefresco` a **30 días**; `false` a **12 h** (texto original de 6d: medía `expiraEn` porque entonces había un solo token) |
| `GET /v1/usuarios/yo` con token válido | 200 con los campos de §3.7 y **sin** `contrasenaHash` |
| `GET /v1/usuarios/yo` sin token / token inventado / vencido / revocado | **401** los cuatro |
| `DELETE /v1/sesiones/actual` | **204**; el token deja de servir (**401** después) |
| Cerrar dos veces | **204** las dos veces (no es error) |
| Cerrar una sesión **no** cierra las demás | La otra sigue dando 200 |
| Respuestas del login y del perfil | **sin** token en `toString()` de los DTO (PII) |

### Y la deuda 175: el puerto tiene que estar vigilado

| Prueba | Qué debe comprobar |
|---|---|
| Puerto por defecto | `application.yml` declara `${IDENTIDAD_PUERTO:8070}` y **la prueba falla** si alguien lo cambia a 8080 |
| Base por defecto | La URL por defecto apunta a `localhost:5423` |
