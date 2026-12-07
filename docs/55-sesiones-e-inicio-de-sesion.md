# 55 — Entrega 2: sesiones, `IniciarSesion` y `CerrarSesion`

> **Alcance: solo usuarios.** Esta es la segunda parte de la capa de aplicación de `identidad`.
> La primera (registro y verificación) ya está aprobada: `docs/54`.
>
> **Estado:** 📝 documento listo, espera turno de programación.

---

## 1. Qué resuelve esta entrega

| # | Caso de uso | Qué logra |
|---|---|---|
| CU-04 | `IniciarSesion` | Comprueba correo + contraseña, cuenta los intentos fallidos, y abre una **sesión** con su token |
| CU-05 | `CerrarSesion` | Revoca **esa** sesión (el token deja de servir de inmediato) |

**Lo que NO incluye:** entrar sin contraseña con código (el código ya existe, se conecta después),
cambio de contraseña, "cerrar sesión en todos los dispositivos" (se resuelve con el mismo método de
revocar todas, se expone luego), segundo factor del admin.

---

## 2. El agregado `Sesion`

### 2.1 Qué es, en simple

Un objeto que representa **un dispositivo conectado**: sabe de quién es, cuándo vence, si ya se cerró y
**nunca guarda el token en claro** (solo su hash).

### 2.2 Campos (coinciden con la tabla `sesion` de `docs/39` §4.1)

| Campo | Tipo | Regla |
|---|---|---|
| `id` | `SesionId` (UUID) | `SesionId.generar()`, igual que `UsuarioId` |
| `usuarioId` | `UsuarioId` | De quién es |
| `tokenHash` | `String` | Hash SHA-256 del token; **nunca** el token |
| `dispositivo` | `String` | "Chrome en Android"; máximo 120 caracteres |
| `ip` | `String` | IP de origen (solo seguridad) |
| `creadoEn` | `Instant` | Cuándo se abrió |
| `expiraEn` | `Instant` | **12 h** normal · **30 días** con "recordarme" |
| `revocadaEn` | `Instant` (opcional) | Si se cerró |

### 2.3 Métodos

| Método | Qué hace | Errores |
|---|---|---|
| `abrir(SesionId, UsuarioId, String tokenHash, String dispositivo, String ip, boolean recordarme, Instant ahora)` (estático) | Crea la sesión y calcula su vencimiento | `SesionInvalida` si el hash o el usuario vienen vacíos |
| `reconstruir(...)` (estático) | Arma la sesión desde la base | `SesionInvalida` si los datos son imposibles (vence antes de crear, revocada antes de crear) |
| `estaVigente(Instant ahora)` | Consulta: no revocada **y** no vencida | — |
| `exigirVigente(Instant ahora)` | Lanza si no está vigente | `SesionVencida`, `SesionRevocada` |
| `revocar(Instant ahora)` | Cierra la sesión | `SesionRevocada` si ya estaba cerrada |

### 2.4 Errores nuevos (mensaje fijo, como los 4 del código)

| Error | Mensaje al usuario |
|---|---|
| `SesionInvalida` | "No pudimos abrir tu sesión. Intenta de nuevo" |
| `SesionVencida` | "Tu sesión venció. Vuelve a entrar" |
| `SesionRevocada` | "Tu sesión se cerró. Vuelve a entrar" |
| `CredencialesInvalidas` | "El correo o la contraseña no son correctos" |
| `DemasiadosIntentos` | "Intentaste muchas veces. Espera un momento" |

**Regla de seguridad:** `CredencialesInvalidas` es **el mismo mensaje** para correo inexistente y para
contraseña equivocada. Si no, se puede usar la pantalla para descubrir quién está registrado.

---

## 3. Intentos fallidos: política `LimiteDeIntentos` (dominio)

Sale de `docs/10` §2 y la decisión **105**:

| Fallos acumulados | Qué pasa |
|---|---|
| **5** | Bloqueo temporal **15 minutos** |
| **10** | Bloqueo **1 hora + captcha** |

| Método | Qué hace |
|---|---|
| `puedeIntentar(int fallosEn15Min, int fallosEn1Hora)` | `true` o lanza `DemasiadosIntentos` con la espera |
| Constantes | `FALLOS_PARA_PAUSA = 5` · `FALLOS_PARA_CAPTCHA = 10` · `PAUSA = 15 min` · `PAUSA_LARGA = 1 h` |

**Igual que `LimiteDeEnvios`:** la política vive en el dominio, el caso de uso solo pregunta.

**Se cuenta por correo, no por usuario:** si se contara por usuario, un atacante podría bloquear la cuenta
de otra persona a propósito. Se cuenta por correo + IP.

---

## 4. Puertos nuevos

| Puerto | Métodos | Nota |
|---|---|---|
| `RepositorioSesiones` | `guardar(Sesion)`, `buscarPorTokenHash(String)`, `revocarTodasDe(UsuarioId, Instant)`, `buscarPorId(SesionId)` | `revocarTodasDe` se usa al cambiar contraseña (`docs/39` §4.1) |
| `GeneradorToken` | `String generar()` | 32 bytes aleatorios en base64url; lo genera el adaptador con `SecureRandom` |
| `RepositorioIntentosLogin` | `registrar(String correo, String ip, boolean exito, Instant ahora)`, `int contarFallidos(String correo, String ip, Instant desde)` | Tabla nueva `intento_login` (ver §8). **La IP va también al contar** (corrección del revisor, 05-12-2026): si se contara solo por correo, un atacante desde otra IP frenaría a la persona legítima |

**Y un método más en un puerto que ya existe:**

| Puerto | Método que se añade | Para qué |
|---|---|---|
| `RepositorioUsuarios` | `Optional<Usuario> buscarPorId(UsuarioId)` | Cerrar sesión y consultar el perfil sin volver a buscar por correo |

---

## 5. CU-04 `IniciarSesion`

**Entrada:** correo, contraseña, `recordarme` (sí/no), dispositivo, IP.

**Pasos**

1. Normalizar el correo (`Correo.de(...)`); si el formato es inválido → `CredencialesInvalidas` (no
   `CorreoInvalido`: no se revela nada en la pantalla de entrada).
2. Contar fallos recientes y preguntar a `LimiteDeIntentos.puedeIntentar(...)`.
3. Buscar al usuario por correo (`RepositorioUsuarios.buscarPorCorreo`).
   - No existe → registrar intento fallido y lanzar `CredencialesInvalidas`.
4. Comparar la contraseña con `ServicioHash.coincide(...)`.
   - No coincide → registrar intento fallido y `CredencialesInvalidas`.
5. Comprobar el estado con `usuario.puedeIniciarSesion()`:
   - `BLOQUEADO` → `CuentaBloqueada`.
   - `BAJA` → `CredencialesInvalidas` (no se anuncia que la cuenta existe).
   - `PENDIENTE` → **sí entra**, pero la respuesta lo dice (`puedeComprar = false`) para que la app muestre
     "verifica tu correo".
   - `SUSPENDIDO` → entra, con el motivo en la respuesta.
6. Registrar el intento **exitoso** (sirve para no arrastrar los fallos viejos).
7. Generar el token con `GeneradorToken`, hashearlo (`ServicioHash.hash` o SHA-256 directo) y
   `Sesion.abrir(...)` con `recordarme`.
8. Guardar la sesión **antes** de devolver el token.

**Salida:** `token` (en claro, **una sola vez**), `sesionId`, `expiraEn`, `estado`, `puedeComprar`,
`puedeVender`, y `motivoSuspension` si aplica.

**Qué NO hace:** no manda códigos, no crea perfiles, no cambia contraseñas, no escribe el token en la base
en claro.

**Corrección (decisión 137, 05-12-2026):** el paso 5 **no** se escribe con `if (usuario.estado() == ...)`;
se llama a **`usuario.exigirEntradaPermitida()`**, que vive en el dominio y decide quién entra y con qué error.
El caso de uso no debe saber que existe `BLOQUEADO`.

**Corrección (decisión 138):** la respuesta puede traer el **motivo de suspensión** porque el agregado
`Usuario` guardará `suspensionEn` y `suspensionMotivo` (antes solo emitía el evento y se perdía el motivo).

---

## 6. CU-05 `CerrarSesion`

**Entrada:** token.

1. Buscar la sesión por `tokenHash`. Si no existe → salida neutra (no error: cerrar dos veces no es un fallo).
2. `sesion.exigirVigente(ahora)`; si ya estaba **revocada** sale neutro; si estaba **vencida**
   también sale neutro (antes avisaba con `SesionVencida` y el cliente recibía 401 — se cambió con
   la decisión 194, ver `docs/71` «H4»). En los dos casos se mete el `sid` en la lista negra para que
   el acceso muera en el acto.
3. `sesion.revocar(ahora)` y guardar.

**Salida:** `{ cerrada: true }`. **No** cierra las demás sesiones de esa persona.

---

## 7. Reglas de la entrega

| Regla | Por qué |
|---|---|
| El token **nunca** se guarda en claro, solo su hash | Si roban la base, no pueden entrar |
| El token se muestra **una sola vez** | No hay forma de recuperarlo después |
| Contraseña mala y correo inexistente dan el mismo mensaje | No revelar quién está registrado |
| Los intentos fallidos se cuentan **por correo + IP** | Evitar que cualquiera bloquee la cuenta de otro |
| El intento se registra **antes** de lanzar el error | Si no, la fuerza bruta nunca se frena |
| Reloj siempre por puerto `Reloj` | Poder probar sin esperar 30 días |
| **Ningún DTO con secretos en `toString()`** | Contraseña y token se ocultan siempre: los `record` los imprimen si no se sobreescribe. Un log con el token es una sesión regalada (hallazgo H-01 del revisor, 05-12-2026) |
| **Cada DTO con secreto tiene su prueba** `toStringNoLleva...` | Para que no vuelva a colarse |
| Cerrar sesión no da de baja la cuenta | Son cosas distintas |

---

## 8. Tabla nueva: `intento_login`

`docs/39` no la tenía; se necesita para contar los fallos sin recurrir a la auditoría (que es solo anexar y
más pesada).

| Columna | Tipo | Regla |
|---|---|---|
| `id` | `uuid` | PK |
| `correo` | `citext` | Tal como lo escribió la persona (puede no existir la cuenta) |
| `ip` | `inet` | Origen |
| `exito` | `boolean` | Si entró o no |
| `creado_en` | `timestamptz` | Para las ventanas de 15 min y 1 h |

**Se borra sola:** los registros de más de **24 h** se eliminan con la limpieza diaria. No es auditoría.

---

## 9. Pruebas que debe traer (cuando se programe)

| Caso | Qué se prueba |
|---|---|
| Entrada correcta | Devuelve token, y el token **no** está en la sesión guardada (solo su hash) |
| Contraseña mala vs. correo inexistente | **El mismo mensaje** exacto |
| 5 fallos | El 6.º intento da `DemasiadosIntentos` |
| 10 fallos | Exige captcha |
| Cuenta `BLOQUEADA` | `CuentaBloqueada` |
| Cuenta `BAJA` | `CredencialesInvalidas` |
| Cuenta `PENDIENTE` | Entra con `puedeComprar = false` |
| `recordarme` | 30 días; sin él, 12 h |
| Cerrar sesión | El token ya no sirve (`SesionRevocada`) |
| Cerrar dos veces | Neutro, sin error |
| Token ajeno/expirado | `SesionVencida` |

**Mordientes:** cada prueba debe poder fallar si se rompe su regla (se comprobará mutando).
