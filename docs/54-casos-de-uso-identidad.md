# 54 — Casos de uso de `identidad` (capa de aplicación)

> **Alcance: SOLO usuarios.** Nada de negocios, catálogo ni pedidos. Este documento define lo que se
> implementa en `services/identidad/.../application/`.
>
> **Estado:** 🟡 espera visto bueno del dueño (decisión 133 abierta, ver §6).

---

## 1. Qué es un caso de uso (en simple)

Un caso de uso es **una acción completa del sistema**, escrita como una clase con un solo método
`ejecutar(...)`. Ejemplos: "registrar a una persona", "entrar a la cuenta".

**Qué hace:** coordina. Pide datos, llama a las reglas del dominio, guarda y avisa.

**Qué NO hace:**

| No hace | Por qué |
|---|---|
| No valida reglas de negocio | De eso se encargan `Usuario` y los objetos de valor |
| No habla con la base de datos, ni con Spring, ni con HTTP | Solo conoce **puertos** (interfaces) |
| No calcula precios ni umbrales | Los umbrales llegan como parámetro |
| No decide el estado de la cuenta | Lo decide el agregado (`activar()` cuando corresponde) |

**Regla de oro:** un caso de uso **no tiene lógica de negocio propia**; si aparece un `if` que decide
algo del negocio, ese `if` pertenece al dominio.

---

## 2. Los 5 casos de uso de esta entrega

| # | Caso de uso | Quién lo usa | Qué logra |
|---|---|---|---|
| CU-01 | `RegistrarUsuario` | Cualquier persona (comprador, futuro dueño, futuro repartidor) | Crea la cuenta en `PENDIENTE` y manda el código al correo |
| CU-02 | `VerificarCorreo` | La persona, con el código que recibió | Marca el correo como verificado y **activa** la cuenta si ya están las dos verificaciones |
| CU-03 | `ConfirmarTelefono` | La persona, con el código que recibió por SMS | Marca el teléfono como confirmado y activa si ya están las dos |
| CU-04 | `IniciarSesion` | La persona | Comprueba correo + contraseña y decide si puede entrar |
| CU-05 | `CerrarSesion` | La persona | Invalida la sesión actual |

**Se implementa en dos entregas (para cerrar cada una antes de seguir):**

| Entrega | Casos de uso | Por qué así |
|---|---|---|
| **1 (ahora)** | CU-01 `RegistrarUsuario`, CU-02 `VerificarCorreo`, CU-03 `ConfirmarTelefono` | Son el registro completo: crear cuenta → verificar correo → activar |
| **2 (después)** | CU-04 `IniciarSesion`, CU-05 `CerrarSesion` | Necesitan la **sesión** (tabla `sesion` de `docs/39` §4.1), que es otro agregado con sus reglas |

**Fuera de esta entrega (a propósito):** cambio de contraseña, cambio de correo, baja, suspensión,
bloqueo, perfiles/roles, segundo factor del admin. Están diseñados en `docs/50` y se implementan después
sobre el mismo dominio, que ya los tiene.

---

## 3. Detalle de cada caso de uso

### CU-01 `RegistrarUsuario`

**Entrada**

| Dato | Obligatorio | Regla |
|---|---|---|
| Nombre y apellidos | Sí | 2–80 caracteres, sin números |
| Correo | Sí | Formato válido y **no registrado antes** |
| Teléfono | Sí | México, 10 dígitos, **no registrado antes** |
| Contraseña | Sí | Mínimo 10 caracteres, no igual al correo ni al teléfono |
| Fecha de nacimiento | No | Solo se pide al comprar categorías restringidas |
| Acepta marketing | No | Falso por omisión |

**Pasos**

1. Construir los objetos de valor (`NombrePersona`, `Correo`, `Telefono`, `Contrasena`). Si alguno es
   inválido, se detiene aquí con el error del dominio.
2. Comprobar con `RepositorioUsuarios` que el correo **no** exista → si existe, `CorreoYaRegistrado`.
3. Comprobar que el teléfono **no** exista → si existe, `TelefonoYaRegistrado`.
4. Cifrar la contraseña con `ServicioHash` → **el caso de uso nunca guarda la contraseña en claro**.
5. Pedir el id a `GeneradorId` (UUID; no lo genera la base).
6. `Usuario.registrar(...)` con el `Instant` de `Reloj` → nace en `PENDIENTE` y emite `UsuarioRegistrado`.
7. **Crear el código de verificación** del correo (6 dígitos, vigencia **24 h** según `docs/10` y `docs/39` §4.2) y guardarlo.
8. `RepositorioUsuarios.guardar(...)`.
9. `EnviadorCodigo.enviarPorCorreo(...)`.
10. `PublicadorEventos.publicar(...)` con los eventos del paso 6.

**Salida:** `id`, `estado` (`PENDIENTE`), y los datos públicos (nombre, correo, teléfono).

**Errores posibles:** `NombreInvalido`, `CorreoInvalido`, `TelefonoInvalido`, `ContrasenaDebil`,
`CorreoYaRegistrado`, `TelefonoYaRegistrado`.

**Qué NO hace:** no activa la cuenta (falta verificar correo y teléfono), no crea negocio, no pide INE.

---

### CU-02 `VerificarCorreo`

**Entrada:** correo + código de 6 dígitos.

**Pasos**

1. Buscar al usuario por correo → si no existe: error genérico `CodigoInvalido` (no revelar si el correo
   existe o no).
2. Buscar el código vigente de ese usuario y ese tipo.
3. Validar el código: **no vencido** (24 h), **no usado**, **no agotado** (máximo 5 intentos).
   Cada intento fallido suma uno; al llegar a 5 el código se anula.
4. Si el código es correcto: marcarlo como usado.
5. `usuario.verificarCorreo(ahora)` → emite `CorreoVerificado`.
6. Si ya estaban correo **y** teléfono verificados → `usuario.activar(ahora)` (el agregado decide).
7. Guardar y publicar eventos.

**Salida:** `estado` resultante (`PENDIENTE` o `ACTIVO`).

**Errores:** `CodigoInvalido`, `CodigoVencido`, `CodigoAgotado`, `UsuarioNoActivo` (si la cuenta está
`BAJA` o `BLOQUEADA`).

**Regla de seguridad:** el mensaje al usuario **nunca** dice "ese correo no existe"; siempre
"el código no es válido". Así no se puede usar la pantalla para descubrir quién está registrado.

---

### CU-03 `ConfirmarTelefono`

Igual que CU-02, pero con el código enviado por SMS y `usuario.confirmarTelefono(ahora)` →
`TelefonoConfirmado`. Activa la cuenta si ambas verificaciones están completas.

**Nota:** el envío por SMS es de pago; en el MVP el código puede salir por correo si el SMS no está
contratado (`docs/07`). El caso de uso no cambia: solo cambia qué implementación de `EnviadorCodigo` se
inyecta.

---

### CU-04 `IniciarSesion`

**Entrada:** correo + contraseña.

**Pasos**

1. Buscar por correo.
2. Si no existe → error genérico `CredencialesInvalidas` (mismo mensaje que contraseña incorrecta).
3. Comparar con `ServicioHash.coincide(...)`.
4. Comprobar `usuario.puedeIniciarSesion()`:
   - `BLOQUEADO` → `CuentaBloqueada` ("tu cuenta está bloqueada, escríbenos").
   - `BAJA` → `CredencialesInvalidas` (una cuenta dada de baja no se anuncia).
   - `PENDIENTE` → **sí entra**, pero solo puede ver la pantalla "verifica tu correo".
   - `SUSPENDIDO` → sí entra, con aviso del motivo.
5. Crear la sesión (token) y guardarla con su fecha y caducidad.

**Salida:** token de sesión + `estado` + qué puede hacer (`puedeComprar`, `puedeVender`).

**Errores:** `CredencialesInvalidas`, `CuentaBloqueada`.

**Límite de intentos:** 5 fallos en 15 minutos por correo → bloqueo temporal de 15 minutos
(`docs/10`). El contador vive fuera del agregado (tabla de intentos).

**Qué NO hace:** no manda código, no cambia la contraseña, no crea perfiles.

---

### CU-05 `CerrarSesion`

**Entrada:** token de la sesión.

**Pasos:** marcar la sesión como cerrada con la fecha. El token deja de servir de inmediato.

**No confundir:** cerrar sesión **no** da de baja la cuenta ni la suspende.

---

## 4. Reglas que valen para los 5

| Regla | Por qué |
|---|---|
| El caso de uso recibe `Reloj`, nunca llama a `Instant.now()` | Para poder probar sin esperar |
| El caso de uso **no** lanza errores técnicos al usuario | Los errores de negocio ya vienen del dominio |
| Una operación = un `guardar` | Se guarda al final, con el objeto ya coherente |
| Se guarda **antes** de mandar el correo | Si el correo falla, la cuenta ya existe y se puede reintentar |
| Los eventos se publican **después** de guardar (outbox) | Si se publica antes y falla el guardado, se avisa de algo que no pasó |
| La contraseña en claro **nunca** se guarda ni se registra en logs | Solo viaja al `ServicioHash` |

---

## 5. Estructura de archivos

```
application/
├── port/                      ← 6 puertos que ya existen + 1 que falta (ver §6)
├── caso/                      ← los casos de uso
│   ├── RegistrarUsuario.java
│   ├── VerificarCorreo.java
│   ├── ConfirmarTelefono.java
│   ├── IniciarSesion.java
│   └── CerrarSesion.java
└── dto/                       ← entrada y salida de cada caso de uso (sin lógica)
    ├── SolicitudRegistro.java
    └── UsuarioCreado.java
```

**Sin Spring todavía:** los casos de uso son clases normales con un constructor que recibe los puertos.
Spring se conecta al final (adaptadores), no ahora.

---

## 6. El código de verificación: agregado `CodigoAcceso` ✅ (decisión 133 = **A**)

**Problema que resuelve:** los pasos 7 de CU-01 y 3 de CU-02 necesitan **guardar y validar un código de
6 dígitos** (vencimiento, intentos, si ya se usó). Los 6 puertos que existían no lo cubren
(`EnviadorCodigo` solo **manda** el código).

**Decidido por el dueño el 05-12-2026: opción A** — un agregado propio con su puerto, igual que la tabla
`codigo_acceso` de `docs/39` §4.2.

### 6.1 Qué es, en simple

Un objeto que representa **un código de 6 dígitos que se entregó a alguien** y que:
sabe cuándo vence · cuenta los intentos fallidos · se marca usado · **nunca guarda el código en claro**.

### 6.2 Campos

| Campo | Tipo | Regla |
|---|---|---|
| `id` | `CodigoId` (UUID) | Lo genera **`CodigoId.generar()`** (mismo patrón que `UsuarioId`; el puerto `GeneradorId` solo devuelve `UsuarioId`) |
| `usuarioId` | `UsuarioId` | A quién pertenece |
| `tipo` | `TipoCodigo` | `LOGIN`, `VERIFICAR_CORREO`, `VERIFICAR_TELEFONO`, `RECUPERAR`, `AUTORIZAR_ACCESO` |
| `hash` | `String` | **Hash** del código, nunca el código |
| `expiraEn` | `Instant` | Se calcula al crearlo según el tipo |
| `usadoEn` | `Instant` (opcional) | Un código usado no sirve otra vez |
| `intentos` | `int` | Fallos acumulados; al llegar a 5 el código queda anulado |
| `creadoEn` | `Instant` | Auditoría |

### 6.3 Vigencia según el tipo

| Tipo | Vigencia | De dónde sale |
|---|---|---|
| `LOGIN` | **10 min** | `docs/10` §1 ter |
| `VERIFICAR_CORREO` | **24 h** | `docs/10` §1 bis y `docs/39` §4.2 |
| `VERIFICAR_TELEFONO` | **10 min** | `docs/39` §4.2 |
| `RECUPERAR` | **30 min** | `docs/39` §4.2 |
| `AUTORIZAR_ACCESO` (código del dueño) | **15 min** por defecto | `docs/43` §5 |

**Máximo de intentos: 5** en todos los tipos.

### 6.4 Métodos del agregado

| Método | Qué hace | Errores que lanza |
|---|---|---|
| `generar(CodigoId id, UsuarioId usuarioId, TipoCodigo tipo, String hash, Instant ahora)` (estático) | Crea el código y calcula su vencimiento | `CodigoInvalido` si el hash viene vacío o el tipo es nulo |
| `reconstruir(...)` (estático) | Arma el código **desde la base**, con su `intentos`, `usadoEn` y fechas | `CodigoInvalido` si: hash nulo o en blanco · `expiraEn` nulo o **anterior o igual a `creadoEn`** · `intentos` negativo · `usadoEn` anterior a `creadoEn` |
| `validar(String hashRecibido, Instant ahora)` | Comprueba todo y lo marca usado si es correcto | `CodigoVencido`, `CodigoAgotado`, `CodigoYaUsado`, `CodigoInvalido` |
| `estaVigente(Instant ahora)` | Solo consulta (no cambia nada) | — |
| `intentosRestantes()` | Para mostrar "te quedan 3 intentos" | — |

**Regla dura:** `validar` **suma un intento fallido antes de lanzar** el error, para que un ataque de
fuerza bruta se agote en 5 tiros. Comparar el hash **no** debe filtrar por tiempo la respuesta.

### 6.5 Errores nuevos (van a `domain/error/`)

| Error | Mensaje al usuario | Cuándo |
|---|---|---|
| `CodigoInvalido` | "El código no es válido. Revisa e intenta de nuevo" | Hash que no coincide, código nulo o tipo nulo. **También** cuando el correo no existe (no revelar) |

> Estas 4 excepciones llevan **el mensaje fijo dentro de la clase** (constructor sin argumentos), a diferencia de las 15 anteriores: así el texto no se puede desviar en cada caso de uso. `[05-12-2026]`
| `CodigoVencido` | "El código ya venció. Pide uno nuevo" | `ahora` después de `expiraEn` |
| `CodigoAgotado` | "Hiciste demasiados intentos. Pide un código nuevo" | `intentos >= 5` |
| `CodigoYaUsado` | "Ese código ya se usó. Pide uno nuevo" | Ya tiene `usadoEn` |

### 6.6 El puerto `RepositorioCodigos` (el séptimo)

```
Optional<CodigoAcceso> buscarVigente(UsuarioId usuarioId, TipoCodigo tipo)
void guardar(CodigoAcceso codigo)
void invalidarAnteriores(UsuarioId usuarioId, TipoCodigo tipo, Instant ahora)
```

- `buscarVigente`: trae el código **no usado** más reciente de ese usuario y tipo.
- `invalidarAnteriores`: al pedir un código nuevo, los anteriores dejan de servir (si no, quedarían varios
  válidos a la vez y el ataque se multiplica).

**Implementación más adelante** (`adapter/out/persistencia`, con la tabla `codigo_acceso`). El dominio y
los casos de uso solo ven la interfaz.

### 6.5 bis Quién guarda el intento fallido

`validar(...)` del agregado **suma el intento antes de lanzar el error**, pero el agregado no se guarda solo.
El caso de uso **debe guardar el código en un `finally`**, incluso cuando la validación falla; si no, cada
intento fallido se perdería y la fuerza bruta **nunca se agotaría** (5 intentos se volverían infinitos).

### 6.5 ter Clase de apoyo `VerificadorDeCodigo`

`VerificarCorreo` y `ConfirmarTelefono` hacen exactamente lo mismo salvo el método final del usuario. Para no
duplicar, ambos usan una clase de paquete `application/caso/VerificadorDeCodigo` (**no es un caso de uso**: no
tiene `ejecutar`, la llaman los otros dos).

### 6.6 bis El puerto `GeneradorCodigo` (el octavo)

```
String generar()
```

Devuelve un código de **6 dígitos** generado con `SecureRandom` (implementación en el adaptador). Va como
puerto y no dentro del dominio para poder probar con códigos fijos ("123456") sin aleatoriedad.

### 6.7 Por qué sirve para todo lo demás

El mismo agregado resuelve, sin duplicar reglas:

| Uso | Tipo |
|---|---|
| Entrar sin contraseña | `LOGIN` |
| Verificar correo al registrarse | `VERIFICAR_CORREO` |
| Confirmar teléfono | `VERIFICAR_TELEFONO` |
| Recuperar contraseña | `RECUPERAR` |
| Código del dueño para que el admin vea datos sensibles | `AUTORIZAR_ACCESO` |

## 6.9 Código del teléfono: caso de uso `SolicitarCodigo` ✅ (decisión 134 = **B**)

**Decidido por el dueño el 05-12-2026: opción B.** Al registrarse **solo se manda el código del correo**.
El del teléfono (SMS) se manda **cuando la persona lo pide**, con un caso de uso propio y reutilizable.

### 6.9.1 Qué resuelve

| Situación | Qué se manda |
|---|---|
| Terminó de registrarse | Correo (lo manda `RegistrarUsuario`) |
| Quiere confirmar su teléfono | **SMS** (lo pide con este caso de uso) |
| No le llegó el correo y quiere otro | Correo |
| Quiere entrar sin contraseña | Correo |
| Olvidó su contraseña | Correo |
| Cambió de número y quiere confirmarlo | SMS |

**Un solo caso de uso para los cinco reenvíos.** El `tipo` decide qué código se crea y el canal lo decide
el tipo (`VERIFICAR_TELEFONO` → SMS; el resto → correo).

### 6.9.2 Entrada y reglas

| Dato | Regla |
|---|---|
| Usuario | **Correo o teléfono** (si trae `@` se trata como correo; si no, como teléfono). Buscar por id requiere `buscarPorId`, que el puerto aún no tiene — se añadirá en la entrega 2 |
| `tipo` | `VERIFICAR_CORREO`, `VERIFICAR_TELEFONO`, `LOGIN`, `RECUPERAR` |

**Pasos**

1. Buscar al usuario. Si no existe → **la misma respuesta** que si se hubiera enviado (no revelar quién
   está registrado). Ver §6.9.8: no basta con "parecida", tiene que ser **idéntica**.
2. Si la cuenta está `BLOQUEADA` o `BAJA` → **respuesta neutra sin enviar nada** (decisión 136, §6.9.9).
3. Comprobar el **límite de reenvíos** (§6.9.3). Si se pasó → **respuesta neutra sin enviar nada** (decisión 136).
4. `invalidarAnteriores(...)` del puerto → los códigos viejos dejan de servir.
5. Generar el código con `GeneradorCodigo`, hashearlo y crear el `CodigoAcceso` con su vigencia.
6. Guardar el código.
7. Mandar por el canal que toque (`EnviadorCodigo.enviarPorCorreo` o `enviarPorSms`).

**Salida:** `{ enviado: true, canal: CORREO|SMS }`. **Sin contadores** (ver §6.9.8).

### 6.9.3 Límite de reenvíos (para que nadie use el sistema como ametralladora de SMS)

| Ventana | Máximo | Qué pasa al pasarse |
|---|---|---|
| 1 hora | **3 códigos** por usuario y tipo | `DemasiadosEnvios` |
| 24 horas | **10 códigos** por usuario y tipo | `DemasiadosEnvios` |
| Por IP | 20 por hora | Se corta en el gateway (no en este caso de uso) |

**Por qué:** un SMS cuesta dinero y cada envío se puede usar para molestar a alguien.

**Dónde vive el límite:** en el **dominio**, no en el caso de uso (§1: un caso de uso no tiene lógica de
negocio propia). Es la política `LimiteDeEnvios` (§6.9.6); el caso de uso solo pregunta "¿puede enviar?".

**Cómo se cuenta:** con `RepositorioCodigos.contarEnviados(UsuarioId, TipoCodigo, Instant desde)`, contando
filas de `codigo_acceso` por `creado_en`.

### 6.9.4 Error nuevo

| Error | Mensaje | Cuándo |
|---|---|---|
| `DemasiadosEnvios` | "Pediste muchos códigos. Espera un momento e intenta de nuevo" | Pasó el límite de 3/hora o 10/día |

La espera **real** viaja en `espera()` (`PT1H` o `PT24H`); el texto al usuario es fijo.

### 6.9.5 Efecto en los otros casos de uso

| Caso de uso | Cambio |
|---|---|
| `RegistrarUsuario` | **Nada**: sigue mandando solo el correo |
| `ConfirmarTelefono` | **Nada**: ya valida el código; ahora sí hay quién lo emita |

### 6.9.6 La política `LimiteDeEnvios` (dominio)

| Elemento | Qué hace |
|---|---|
| `puedeEnviar(int enLaUltimaHora, int enLasUltimas24h)` | Devuelve `true` o lanza `DemasiadosEnvios` con la espera |
| `MAXIMO_POR_HORA` = 3 · `MAXIMO_POR_DIA` = 10 | Constantes públicas y nombradas |
| `VENTANA_POR_HORA` = 1 h · `VENTANA_POR_DIA` = 24 h | Para no escribir duraciones sueltas en los casos de uso |

**Por qué una clase y no dos números sueltos:** cuando quieras cambiar el límite (o poner uno distinto para
usuarios nuevos) se cambia **en un solo lugar** y queda auditado.

### 6.9.7 Decisiones de implementación (05-12-2026)

| Tema | Decisión | Por qué |
|---|---|---|
| Mensaje de `DemasiadosEnvios` | Texto **fijo**; la espera real en `espera()` | Con dos contadores no se pueden calcular minutos exactos |
| Respuesta neutra | Idéntica a la real, **sin contadores** (§6.9.8) | Cualquier número que dependa de la cuenta delata si existe |
| Identificador ilegible | Responde neutro en vez de lanzar error de formato | Un error de formato delataría que ese texto no es una cuenta |
| `AUTORIZAR_ACCESO` por esta vía | Se rechaza con `CodigoInvalido` | El código del dueño (`docs/43` §5) tiene su propio flujo |
| `invalidarAnteriores` | En la base **marca usado**, no borra | Se conserva el histórico; el código viejo deja de servir igual |

### 6.9.8 🔒 Corrección de seguridad H-01: la respuesta neutra no puede llevar contadores

**Lo que encontró el revisor (05-12-2026) y era cierto:** la respuesta decía `codigosRestantesEnLaHora`.
Una cuenta real con 2 envíos previos devolvía `0`; un correo inexistente devolvía siempre `2`. **Con dos
peticiones se podía saber quién está registrado**, justo lo que la respuesta neutra quería evitar.

**Corrección:** el DTO pierde ese campo. Queda `{ enviado, canal }`, y **una sola función** arma la respuesta
para todas las ramas (real, inexistente, ilegible, dada de baja), de modo que sea **imposible** que difieran.

**La regla, escrita para que no vuelva a pasar:**

> En un endpoint **sin sesión**, la respuesta **no puede contener ningún dato que dependa de la cuenta**.
> Ni contadores, ni fechas, ni "ya te habíamos enviado uno", ni tiempos distintos.

Si algún día la pantalla necesita mostrar "te quedan 2 intentos", eso va **solo** en contexto autenticado
(con sesión), nunca en el de "mándame un código".

**Prueba obligatoria:** una cuenta con 2 envíos previos y un identificador inexistente deben devolver
**exactamente el mismo objeto** (mismo `enviado`, mismo `canal`).

### 6.9.9 ⚠️ Oráculo residual por los **errores** (decisión 136)

El revisor encontró que, aunque la **respuesta** ya es idéntica, **los errores sí delatan**:

| Situación | Hoy responde | ¿Delata que la cuenta existe? |
|---|---|---|
| Correo inexistente | neutro (`enviado: true`) | — |
| Cuenta `BAJA` | neutro | — |
| Cuenta **`BLOQUEADA`** | **`CuentaBloqueada`** | **Sí** |
| Cuenta real que **agotó su cuota** (4.º envío) | **`DemasiadosEnvios`** | **Sí** (basta pedir 4 veces) |

**Por qué importa:** con 4 peticiones a un correo cualquiera se sabe si está registrado y bloqueado. Es el
mismo problema de §6.9.8, por otra puerta.

| | Opción A — neutralidad estricta | Opción B — como está hoy |
|---|---|---|
| Qué hace | **Este endpoint nunca revela nada**: bloqueada y cuota agotada responden neutro (sin enviar) | Bloqueada dice "tu cuenta está bloqueada"; cuota agotada dice "espera" |
| Ventaja | Cierra el oráculo del todo | La persona entiende por qué no le llega el código |
| Desventaja | Quien está bloqueado **no se entera aquí** (se entera al intentar entrar, cuando ya probó su contraseña) | Cualquiera puede averiguar quién está registrado |

**Recomendación: A.** En una pantalla **sin sesión** no se revela nada; las explicaciones se dan **cuando
la persona ya demostró que es dueña de la cuenta** (al entrar con su contraseña o al verificar un código).

### ✅ Decisión 136 = **A** (aprobada por el dueño el 05-12-2026)

**Regla que queda:** el endpoint **sin sesión** de "mándame un código" **jamás** revela el estado de una
cuenta. Responde siempre lo mismo (neutro) y, cuando no debe enviar, **no envía nada**.

| Situación | Qué responde | ¿Envía? |
|---|---|---|
| Correo/teléfono inexistente | neutro | no |
| Identificador ilegible | neutro | no |
| Cuenta `BAJA` | neutro | no |
| Cuenta **`BLOQUEADA`** | **neutro** | **no** |
| Cuota agotada (4.º en la hora / 11.º en el día) | **neutro** | **no** |
| Envío normal | neutro | sí |

**Consecuencia asumida:** quien está bloqueado o agotó su cuota **no se entera en esta pantalla**. Se entera
**al intentar entrar con su contraseña** (`CuentaBloqueada`, `docs/55` §5) o al escribir un código, que son
pantallas donde ya demostró que es dueño de la cuenta.

**Lo único que sigue lanzando error** es un `tipo` inválido (`AUTORIZAR_ACCESO` o nulo): eso es un error de
quien llama, no información de la cuenta.

**Sitio donde queda escrito:** el javadoc de `SolicitarCodigo` cita esta sección, y las pruebas cubren las 5
ramas neutras. `[05-12-2026]` La comprobación del estado **no** se hace con `if (usuario.estado() == ...)` en el
caso de uso: el dominio expone **`puedeRecibirCodigo()`** (falso para `BLOQUEADO` y `BAJA`) y el caso de uso
solo pregunta (decisión 141).

---

## 7. Pruebas de esta capa

| Caso de uso | Qué se prueba | Estado |
|---|---|---|
| `RegistrarUsuario` | Correo repetido no crea · contraseña cifrada · nace `PENDIENTE` · se manda el código · publica después de guardar | ✅ |
| `VerificarCorreo` | Código vencido · 5 intentos agotan · correo inexistente da el mismo error · con ambas verificaciones pasa a `ACTIVO` | ✅ |
| `ConfirmarTelefono` | Igual que el anterior | ✅ |
| `SolicitarCodigo` | Neutra idéntica sin enviar · bloqueada se rechaza · 4.º/hora y 11.º/día rechazados · el anterior deja de servir · canal por tipo · se guarda hash | ✅ |
| `LimiteDeEnvios` | 3/h, 10/d, la hora manda sobre el día | ✅ |
| `CodigoAcceso` | Vigencia por tipo · intentos · usado · `reconstruir` rechaza filas imposibles | ✅ |
| `IniciarSesion` · `CerrarSesion` | Ver `docs/55` §9 | ⏳ entrega 2 |

**Total hoy: 178 pruebas.** El detalle de la entrega 2 está en `docs/55`.

## 8. Lo que sigue

| Entrega | Contenido | Documento |
|---|---|---|
| 2 | `Sesion`, `IniciarSesion`, `CerrarSesion`, `LimiteDeIntentos` | `docs/55` |
| 3 | Cambio de contraseña, cambio de correo, baja | `docs/50` §3.2 (el dominio ya lo tiene) |
| 4 | Adaptadores: JPA + Flyway (tablas de `docs/39`) y REST | `docs/40` §2 |
