# 55 — Entrega 2: sesiones, `IniciarSesion` y `CerrarSesion`

> **Alcance: solo usuarios.** Esta es la segunda parte de la capa de aplicación de `identidad`.
> La primera (registro y verificación) ya está aprobada: `docs/54`.
>
> **Estado:** ✅ **implementado** (entrega 2 en `aee4dac`; JWT en 7b-1; refresco rotativo y cierre inmediato
> en 7b-2, `2f99e21`). **Reconciliado con el código el 21-12-2026 (entrega 7b-3).**

> **Lo que cambió desde que se escribió este documento (léelo primero).** Al principio la sesión era **un
> solo token opaco** de 12 h / 30 días. Desde la decisión **192** (`docs/70`) son **dos tokens**:
>
> | Token | Qué es | Cuánto dura | Dónde vive |
> |---|---|---|---|
> | **Acceso** (`token`) | JWT firmado **RS256** (decisión 241); se manda en cada llamada (`Authorization: Bearer …`) | **15 min** en producción · **12 h** en `qa` | Solo en el teléfono/navegador; la base **no** lo guarda |
> | **Refresco** (`tokenDeRefresco`) | Texto aleatorio (opaco); sirve **solo** para pedir un acceso nuevo | **12 h** · **30 días** con «recordarme» | Su **hash** en `identidad.sesion` |
>
> Cada uso del refresco lo **rota** (sale uno nuevo y el viejo queda revocado) y el nuevo **hereda el mismo
> vencimiento**: usar la app no alarga la sesión. Si un refresco ya usado vuelve a llegar, es **reuso** y se
> revoca **toda la familia** (`docs/71` §2). Cerrar sesión mata el acceso **en el acto** (decisión 194).
> Los valores salen de `application.yml` (`rutaluvianos.jwt.acceso-ttl`, `refresco-ttl`, `refresco-recordarme-ttl`).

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
| `tokenHash` | `String` | Hash SHA-256 del **token de refresco**; **nunca** el token (el de acceso no se guarda) |
| `dispositivo` | `String` | "Chrome en Android"; máximo 120 caracteres |
| `ip` | `String` | IP de origen (solo seguridad) |
| `creadoEn` | `Instant` | Cuándo se abrió |
| `expiraEn` | `Instant` | Vencimiento del **refresco**: **12 h** normal · **30 días** con "recordarme". Al rotar, la nueva fila **hereda** este valor |
| `familia` | `FamiliaDeSesiones` | Cadena de refrescos nacida del mismo inicio de sesión; la primera fila usa su propio id (migración `V3`) |
| `reemplazadaPor` | `SesionId` (opcional) | A qué refresco se cambió esta fila al usarse; `null` = todavía no se usó |
| `revocadaEn` | `Instant` (opcional) | Si se cerró |

### 2.3 Métodos

| Método | Qué hace | Errores |
|---|---|---|
| `abrir(SesionId, UsuarioId, String tokenHash, String dispositivo, String ip, boolean recordarme, Instant ahora)` (estático) | Crea la sesión y calcula su vencimiento | `SesionInvalida` si el hash o el usuario vienen vacíos |
| `reconstruir(...)` (estático) | Arma la sesión desde la base | `SesionInvalida` si los datos son imposibles (vence antes de crear, revocada antes de crear) |
| `estaVigente(Instant ahora)` | Consulta: no revocada **y** no vencida | — |
| `exigirVigente(Instant ahora)` | Lanza si no está vigente | `SesionVencida`, `SesionRevocada` |
| `revocar(Instant ahora)` | Cierra la sesión | `SesionRevocada` si ya estaba cerrada |
| `heredar(SesionId, Sesion origen, String tokenHash, Instant ahora)` (estático) | Crea la fila del refresco nuevo al rotar: misma persona, dispositivo, IP, familia y **mismo vencimiento** | — |
| `reemplazarPor(SesionId, Instant ahora)` | Marca esta fila como usada (`reemplazadaPor`) y la revoca | — |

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
| `RepositorioSesiones` | `guardar(Sesion)`, `buscarPorTokenHash(String)`, `revocarTodasDe(UsuarioId, Instant)`, `buscarPorId(SesionId)`, `revocarFamilia(FamiliaDeSesiones, Instant)` | `revocarTodasDe` se usa al cambiar contraseña (`docs/39` §4.1); `revocarFamilia`, al detectar reuso (7b-2) |
| `GeneradorDeRefresco` | `String generar()` | El **refresco** opaco: 32 bytes aleatorios en base64url con `SecureRandom`. (Antes se llamaba `GeneradorToken` y generaba el único token.) |
| `EmisorDeTokens` | `TokenDeAcceso emitir(SesionId, UsuarioId, EstadoUsuario, List<AsignacionDeRol>, Instant)` | Firma el **JWT de acceso** (7b-1, `docs/70`). Claims sin datos personales: `iss`, `sub` (id del usuario), `sid` (id de la sesión), `est` (estado), `rol` (roles vigentes) |
| `SesionesRevocadas` | `revocar(SesionId, Instant hasta)`, `estaRevocada(SesionId)` | La **lista negra** de `sid` (decisión 194). Vive en memoria y caduca con el propio acceso |
| `SesionesVivas` | `List<SesionId> vivasDe(UsuarioId, Instant)` | Para cerrar de golpe las sesiones de alguien al quitarle un rol o darlo de baja (decisiones 197 y 204) |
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
7. Generar el **refresco** con `GeneradorDeRefresco`, sacar su huella SHA-256 (`HuellaDeToken.de`) y
   `Sesion.abrir(...)` con `recordarme`.
8. Calcular `puedeVender` con los roles vigentes y firmar el **acceso** con `EmisorDeTokens` (lleva el `sid`).
9. Guardar la sesión **antes** de devolver los tokens.

**Salida** (`SesionRespuesta`): `token` (el JWT de acceso), `expiraEn` (del acceso), `tokenDeRefresco` (en
claro, **una sola vez**), `expiraRefresco`, `estado`, `puedeComprar`, `puedeVender` y `motivoSuspension` si
aplica. El `sesionId` ya no viaja suelto: va dentro del JWT como claim `sid`.

**Qué NO hace:** no manda códigos, no crea perfiles, no cambia contraseñas, no escribe el token en la base
en claro.

**Corrección (decisión 137, 05-12-2026):** el paso 5 **no** se escribe con `if (usuario.estado() == ...)`;
se llama a **`usuario.exigirEntradaPermitida()`**, que vive en el dominio y decide quién entra y con qué error.
El caso de uso no debe saber que existe `BLOQUEADO`.

**Corrección (decisión 138):** la respuesta puede traer el **motivo de suspensión** porque el agregado
`Usuario` guardará `suspensionEn` y `suspensionMotivo` (antes solo emitía el evento y se perdía el motivo).

---

## 6. CU-05 `CerrarSesion`

**Entrada:** el `sid` que viene **dentro del JWT de acceso** (cabecera `Authorization: Bearer …`). El
controlador verifica la firma con un decodificador tolerante (acepta un acceso ya vencido) para que nadie
cierre una sesión ajena inventando un `sid`; sin cabecera o con firma mala responde **204** sin hacer nada.

1. Buscar la sesión por su id (`sid`). Si no existe → salida neutra (no error: cerrar dos veces no es un fallo).
2. `sesion.exigirVigente(ahora)`; si ya estaba **revocada** sale neutro; si estaba **vencida**
   también sale neutro (antes avisaba con `SesionVencida` y el cliente recibía 401 — se cambió con
   la decisión 194, ver `docs/71` «H4»). En los dos casos se mete el `sid` en la lista negra para que
   el acceso muera en el acto.
3. `sesion.revocar(ahora)` y guardar.

**Salida:** HTTP **204** sin cuerpo, siempre (cierre idempotente). **No** cierra las demás sesiones de esa persona.

---

## 7. Reglas de la entrega

| Regla | Por qué |
|---|---|
| El refresco **nunca** se guarda en claro, solo su hash; el acceso no se guarda | Si roban la base, no pueden entrar |
| El refresco se muestra **una sola vez** (al entrar y al rotar) | No hay forma de recuperarlo después |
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
| `recordarme` | Refresco de 30 días; sin él, 12 h (el acceso siempre 15 min) |
| Cerrar sesión | El acceso responde **401** en la llamada siguiente y el refresco ya no sirve |
| Cerrar dos veces | Neutro, sin error |
| Acceso vencido o con firma mala | **401** desde Spring Security (antes de llegar al caso de uso) |
| Refresco reusado | **401** `SESION_INVALIDA` y se revoca toda la familia (7b-2) |

**Mordientes:** cada prueba debe poder fallar si se rompe su regla (se comprobará mutando).
