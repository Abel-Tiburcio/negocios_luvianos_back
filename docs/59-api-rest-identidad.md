# 59 — API REST de `identidad` (entrega 6)

> **Qué es:** la puerta por donde la app (web, móvil, bot) habla con el servidor. Los casos de uso ya existen y
> están probados; aquí solo se **exponen** por HTTP.
>
> **Estado:** ✅ 6a–6d implementadas y probadas (405 pruebas verdes, 06-12-2026).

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

## 3. Los 7 endpoints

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
  "token": "…",                       // se muestra UNA vez
  "expiraEn": "2026-12-06T10:15:00Z",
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
| `token` | string | 32 bytes aleatorios en base64url. **Se muestra una sola vez**; en la base solo queda su `SHA-256` |
| `expiraEn` | string ISO-8601 UTC | 12 h, o **30 días** si `recordarme: true` |
| `estado` | `PENDIENTE` \| `ACTIVO` \| `SUSPENDIDO` | `PENDIENTE` **entra** pero no compra (`docs/55` §4) |
| `puedeComprar` | boolean | `estado = ACTIVO` |
| `puedeVender` | boolean | **Hoy siempre `false`**: los roles no existen todavía (decisión 139). Se deja el campo para no cambiar el contrato después |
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

Cabecera `Authorization: Bearer <token>` → **204 No Content**.

- Cerrar dos veces no es error (204 igual).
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

### 3.6 bis Cómo valida el token el `FiltroDeToken`

0. **Rutas públicas** (`POST /v1/usuarios`, `POST /v1/codigos`, las dos verificaciones,
   `POST /v1/sesiones` y `GET /actuador/salud`) se resuelven **sin** mirar la cabecera, aunque llegue un
   `Bearer` viejo. Si no, un token caducado guardado en el teléfono impediría **volver a entrar**.
1. En el resto, lee `Authorization: Bearer <token>`; si no está, **no** corta: deja pasar sin sesión y el
   endpoint que necesita sesión la exige después.
2. Calcula el **`SHA-256`** del token y busca en `identidad.sesion` por `token_hash` (el token en claro **nunca**
   se guarda ni se busca).
3. Rechaza con **401** si: no existe, está revocada (`revocada_en` no nulo) o venció (`expira_en` pasado).
4. Si es válida, deja en la petición **solo** el `usuarioId` y la `sesionId`.
5. **No** renueva el vencimiento en cada llamada (no hay "sesión deslizante"): 12 h son 12 h.

El filtro **no** decide permisos de negocio: eso es del caso de uso y del dominio (`puedeComprar`).

---

## 4. Seguridad de la propia API

| Medida | Detalle |
|---|---|
| **HTTPS obligatorio** | Redirección 301 de HTTP a HTTPS |
| **Cabeceras** | `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Strict-Transport-Security` |
| **CORS** | Solo el dominio de la tienda y el panel; nunca `*` |
| **Límite de peticiones** | En la puerta (Nginx) por IP y por ruta; los de negocio, en el caso de uso |
| **Tamaño máximo de cuerpo** | 16 KB (ningún endpoint necesita más) |
| **Tiempo máximo** | 10 s por petición |
| **Token** | `Bearer`; viaja **solo** por cabecera, nunca en la URL |
| **Registro** | Se registra la petición **sin** cuerpo, sin contraseña y sin token |
| **Traza** | Cada respuesta lleva `traza` para cruzar con el registro |

---

## 5. Estructura de archivos

```
adapter/in/rest/
├── UsuarioControlador.java        ← POST /v1/usuarios
├── CodigoControlador.java         ← POST /v1/codigos
├── SesionControlador.java         ← POST/DELETE /v1/sesiones
├── PerfilControlador.java         ← GET /v1/usuarios/yo
├── ManejadorDeErrores.java        ← @RestControllerAdvice: dominio → HTTP
├── dto/                            ← los JSON de entrada y salida
└── seguridad/
    ├── FiltroDeToken.java          ← valida el Bearer y resuelve la sesión
    └── ConfiguracionDeSeguridad.java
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

- Panel de administración, roles y permisos (van con su propio servicio).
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
| `recordarme: true` | `expiraEn` a **30 días**; `false` a **12 h** |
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
