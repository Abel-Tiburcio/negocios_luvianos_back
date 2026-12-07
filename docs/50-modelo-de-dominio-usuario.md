# 50 — Modelo de dominio: `Usuario` (identidad)

> Último documento antes de escribir código (Fase 0.5, doc 13). Define **qué clases** existen en el dominio,
> **qué métodos** tienen, **qué reglas** no se pueden violar y **qué eventos** se emiten.
>
> **Regla dura:** nada de `@Entity`, `@Column`, `@Autowired` ni HTTP en el dominio. Java puro.


---

## 0. Glosario: las palabras raras de este documento (en simple)

| Palabra | Qué significa, sin tecnicismos | Ejemplo en este proyecto |
|---|---|---|
| **Agregado** | El objeto principal que manda sobre un grupo de datos y cuida que no se rompan las reglas | `Usuario` manda sobre el usuario, su contraseña y sus eventos |
| **Objeto de valor** | Un dato que se valida a sí mismo y no cambia | `Correo`, `Telefono`, `Dinero` |
| **Invariante** | Una regla que **nunca** se puede romper | "Un `ACTIVO` tiene correo y teléfono verificados" |
| **Puerto** | Una promesa ("necesito guardar usuarios") sin decir cómo | `RepositorioUsuarios` |
| **Adaptador** | El que cumple esa promesa con una tecnología concreta | `UsuarioRepositorio` con PostgreSQL |
| **Evento de dominio** | El aviso de que algo pasó | `UsuarioRegistrado`, `UsuarioBloqueado` |
| **Rehidratar** | **Reconstruir** un objeto desde lo que ya está guardado en la base, **sin** tratarlo como si fuera nuevo | Ver abajo |

### Qué es "reconstruir" (en simple)

Cuando el sistema lee una fila de la base de datos, tiene los datos **sueltos** (correo, estado, nivel,
monto…). Para poder usar las **reglas** de la clase `Usuario` hay que **armar el objeto otra vez** con
**exactamente** esos datos. Eso es reconstruir: pasar de una fila a un objeto, sin inventar nada.

> Antes este método se llamaba `rehidratar(...)`. **Se renombró el 05-12-2026** porque el término no se
> entendía: `rehidratar` es jerga de programación que significa "llenar un objeto vacío con datos". Aquí
> decimos **`reconstruir(...)`**.

**Por qué no sirve `registrar(...)` para eso:**

| Si uso `registrar(...)` al leer la base | Si uso `reconstruir(...)` |
|---|---|
| Crearía un usuario **nuevo** en estado `PENDIENTE` | Reproduce el usuario **tal como estaba** (`ACTIVO`, nivel 2, 15 pedidos…) |
| **Emitiría** el evento `UsuarioRegistrado` | **No emite** ningún evento (no pasó nada nuevo) |
| Mandaría otra vez el código de verificación | No manda nada |
| Perdería la fecha de baja, el bloqueo, la calificación | Los conserva todos |

**Ejemplo:** María está dada de baja (`BAJA`) y tenía $4,320 comprados. Cuando alguien consulta su historial,
el sistema lee la fila y **reconstruye** a María: dada de baja, con su monto intacto y su nombre ya
anonimizado. Si se hubiera usado `registrar`, aparecería como "María nueva, pendiente de verificar, sin
historial" — un desastre.

**Quién lo usa:** **solo** el adaptador de persistencia (`UsuarioRepositorio`), cuando trae filas de la base.
Ningún caso de uso reconstruye: los casos de uso crean (`registrar`) o cambian (`suspender`, `verificar`…).

**Qué valida:** aunque sea reconstruir, revisa que la fila tenga sentido; si en la base hay un `ACTIVO` sin
correo verificado, **no lo acepta**: eso es un dato corrupto y se avisa como error interno.

## 1. Dónde vive

```
domain/
├── Usuario.java · UsuarioId · NombrePersona · Correo · Telefono · Contrasena · Dinero
├── NivelConfianza · UmbralNivel · EstadoUsuario          ← reglas y valores
├── error/      ← las 26 excepciones de negocio (ErrorDominio + 25)
└── evento/     ← los 6 eventos (UsuarioRegistrado, UsuarioBloqueado…)

application/port/   ← las 6 promesas (RepositorioUsuarios, Reloj, ServicioHash…)
```

```
services/identidad/src/main/java/mx/rutaluvianos/identidad/domain/
├── Usuario.java              ← agregado raíz
├── UsuarioId.java            ← objeto de valor (identificador)
├── Correo.java               ← objeto de valor
├── Telefono.java             ← objeto de valor
├── NombrePersona.java        ← objeto de valor (nombre + apellidos)
├── Contrasena.java           ← objeto de valor (solo valida; el hash es de infraestructura)
├── EstadoUsuario.java        ← enumeración con transiciones
├── NivelConfianza.java       ← enumeración (la REGLA; los montos llegan por configuración)
├── UmbralNivel.java          ← objeto de valor: monto + entregas + días mínimos de un nivel
├── ErrorDominio.java         ← base de las excepciones
├── <15 excepciones>          ← CorreoInvalido, TelefonoInvalido, ContrasenaDebil, NombreInvalido,
│                                MontoInvalido, CorreoYaRegistrado, TelefonoYaRegistrado,
│                                TransicionInvalida, UsuarioNoActivo, UsuarioBloqueado,
│                                MotivoRequerido, FechaNacimientoRequerida, FechaNacimientoInvalida,
│                                HashInvalido, CalificacionInvalida
└── evento/
    ├── UsuarioRegistrado.java
    ├── CorreoVerificado.java
    ├── TelefonoConfirmado.java
    ├── UsuarioSuspendido.java
    └── UsuarioDadoDeBaja.java
```

---

## 2. Objetos de valor (lo que no puede existir "mal")

| Clase | Qué garantiza | Si viene mal |
|---|---|---|
| `Correo` | Formato válido y **normalizado a minúsculas** | Lanza `CorreoInvalido` |
| `Telefono` | 10 dígitos, formato **E.164 (+52…)** | Lanza `TelefonoInvalido` |
| `NombrePersona` | Nombre y apellidos con 2–60 caracteres, sin solo espacios ni números | Lanza `NombreInvalido` |
| `Contrasena` | Mínimo **10 caracteres**; no es igual al correo ni al teléfono | Lanza `ContrasenaDebil` |
| `UsuarioId` | UUID generado por la app (nunca por la base) | — |

**Por qué objetos de valor:** si el correo es un `Correo` y no un `String`, es **imposible** que exista en el
sistema un usuario con correo inválido. La validación no se repite en cada caso de uso.

---

## 3. El agregado `Usuario`

### 3.1 Estado interno (solo lo del negocio)

```java
UsuarioId id
NombrePersona nombre
Correo correo
Telefono telefono
String contrasenaHash             // el hash lo produce infraestructura; el dominio solo lo guarda
Instant correoVerificadoEn        // null si no se ha verificado
Instant telefonoVerificadoEn
EstadoUsuario estado
int pedidosEntregados
Dinero montoCompradoTotal
BigDecimal calificacionInterna    // null hasta tener calificaciones
LocalDate fechaNacimiento         // opcional
boolean aceptaMarketing
Instant creadoEn
Instant actualizadoEn
Instant contrasenaActualizadaEn
Instant correoPendienteVerificacionEn   // null si no hay cambio de correo en curso
Correo correoPendiente                  // el nuevo correo, antes de verificar
NivelConfianza nivelConfianza           // se persiste: la invariante 6 exige recordarlo
Instant bloqueadoEn
String bloqueoMotivo
Instant suspensionEn            // solo si el estado es SUSPENDIDO (decisión 138)
String suspensionMotivo         // para que la persona sepa por qué no puede operar
Instant bajaEn
String bajaMotivo
List<Object> eventos              // eventos de dominio pendientes de publicar
```

### 3.2 Métodos (con su regla)

| Método | Qué hace | Regla que aplica |
|---|---|---|
| `registrar(...)` (estático) | Crea el usuario en estado `PENDIENTE` | Correo, teléfono, nombre y contraseña válidos; emite `UsuarioRegistrado` |
| `verificarCorreo(Instant)` | Marca el correo verificado | Idempotente: si ya estaba, no falla |
| `confirmarTelefono(Instant)` | Marca el teléfono confirmado | Idempotente |
| `activar(Instant ahora)` | Pasa a `ACTIVO` | **Solo** si correo **y** teléfono están verificados; sella `actualizadoEn` |
| `iniciarSesion()` → `puedeIniciarSesion()` | Dice si puede entrar | `SUSPENDIDO` sí (para ver el motivo); `BLOQUEADO` y `BAJA` no |
| `puedeComprar()` | Dice si puede comprar | Requiere `ACTIVO` + correo y teléfono verificados |
| `puedeVender(boolean tieneRolDeNegocioAprobado)` | Dice si puede operar un negocio | `puedeComprar()` **y** el rol aprobado, que llega como parámetro (lo resuelve el caso de uso) |
| `suspender(String motivo, Instant)` | Pasa a `SUSPENDIDO` | Motivo obligatorio; no se puede suspender a un `BLOQUEADO`; emite `UsuarioSuspendido` |
| `reactivar(Instant ahora)` | Vuelve a `ACTIVO` | Solo desde `SUSPENDIDO`; sella `actualizadoEn` |
| `bloquear(String motivo, Instant ahora)` | Pasa a `BLOQUEADO` **guardando motivo y fecha** | Solo admin; emite `UsuarioBloqueado` (queda rastro para auditoría) |
| `darDeBaja(String motivo, Instant)` | Pasa a `BAJA` y **anonimiza** nombre y teléfono | No se puede volver atrás; emite `UsuarioDadoDeBaja` |
| `cambiarContrasena(String nuevoHash, Instant ahora)` | Guarda el hash nuevo | **`ahora` es obligatorio**: actualiza `contrasenaActualizadaEn` (no hay versión sin fecha; omitirla era un bug) |
| `solicitarCambioCorreo(Correo nuevo, Instant ahora)` | Guarda el correo pendiente + **la fecha de solicitud** | El correo **no** cambia hasta verificar el nuevo; es el único método que escribe `correoPendienteVerificacionEn` |
| `confirmarCambioCorreo(Instant)` | Aplica el correo nuevo | Emite aviso al correo anterior (lo hace el caso de uso) |
| `registrarPedidoEntregado(Dinero monto, Instant ahora, Map<NivelConfianza,UmbralNivel> umbrales)` | Suma pedidos y monto | **Recalcula el nivel** en la misma llamada (no se deja para después) |
| `calcularNivelConfianza(Map<NivelConfianza,UmbralNivel> umbrales, Instant ahora)` | Devuelve el nivel que le corresponde | Los umbrales **llegan por parámetro**: los montos y días viven en `configuracion` (doc 48), nunca en el código |
| `registrarFechaNacimiento(LocalDate fecha, Instant ahora)` | Guarda la fecha cuando se pide al comprar | **Se pide al comprar alcohol/tabaco**, no en el alta; fecha nula, futura o anterior a **120 años** = error; no pisa una fecha ya capturada |
| `reconstruir(DatosPersistidosUsuario datos)` (estático) | Reconstruye un usuario **desde la base** | **No emite eventos**; **permite `contrasenaHash` nulo** (cuenta que solo entra con código) y **valida las invariantes**: `ACTIVO` exige ambas verificaciones, `BAJA` exige `bajaEn` y `bajaMotivo`, y `BAJA` no puede tener correo pendiente |
| `actualizarCalificacion(BigDecimal calificacion, Instant ahora)` | Guarda el promedio interno | Solo la escribe el sistema; acepta **1–5 con máximo 2 decimales** (4.999 se rechaza, no se redondea) |
| `puedeComprarCategoriaRestringida(LocalDate hoy)` | Valida edad (**18 años**, dato legal) | Si falta `fechaNacimiento` lanza `FechaNacimientoRequerida` para que la app la pida |

### 3.3 Invariantes (si se rompe una, es un error de programación)

1. Un `Usuario` **nunca** existe sin `correo`, `telefono` y `nombre` válidos.
2. `correo` y `telefono` no cambian **sin** verificación del nuevo valor.
3. `estado = ACTIVO` exige correo **y** teléfono verificados.
4. `BAJA` es **terminal** (no hay vuelta).
5. El monto comprado **nunca** disminuye.
6. El nivel de confianza **solo** sube por las reglas de la §4; bajar requiere un incidente auditado.
7. Un usuario `BLOQUEADO` **no** puede iniciar sesión, ni con código por correo.
8. La contraseña en claro **no** se guarda nunca (solo el hash).

---

## 4. `EstadoUsuario` y `NivelConfianza`

```
PENDIENTE ──(verifica correo + teléfono)──► ACTIVO
ACTIVO ──(incidente/motivo)──► SUSPENDIDO ──(apelación)──► ACTIVO
ACTIVO ──(fraude / orden)──► BLOQUEADO
PENDIENTE ──(cuenta fraudulenta recién registrada)──► BLOQUEADO
ACTIVO · SUSPENDIDO · PENDIENTE ──(pide baja)──► BAJA  (terminal, anonimiza)
BLOQUEADO ──(baja forzada por el admin, tras orden)──► BAJA
```

| Nivel | Requisito | Qué desbloquea |
|---|---|---|
| **0 Nuevo** | $0 | Nada especial |
| **1 Confiable** | **$1,500** comprados + 5 entregas + 90 días sin incidentes | Efectivo contra entrega hasta **$300** |
| **2 Frecuente** | **$5,000** + 15 entregas + 180 días | Efectivo hasta **$500** |
| **3 Preferente** | **$15,000** + 30 entregas + 365 días | Efectivo hasta **$800** |

Los montos viven en `configuracion` (doc 48), **no** en el código: el enum solo conoce la **regla**, los
números los recibe.

---

## 5. Puertos que el dominio necesita (interfaces, sin implementación)

| Puerto | Para qué | Quién lo implementa |
|---|---|---|
| `RepositorioUsuarios` | `buscarPorCorreo`, `buscarPorTelefono`, `guardar`, `existeCorreo`, `existeTelefono` | `adapter/out/persistencia` |
| `ServicioHash` | `hash(contrasena)`, `coincide(contrasena, hash)` | Adaptador con Argon2id |
| `EnviadorCodigo` | Mandar código por correo o SMS | Adaptador de notificaciones |
| `Reloj` | Obtener "ahora" | Adaptador de tiempo (para poder probar sin esperar) |
| `GeneradorId` | Crear `UsuarioId` | UUID |
| `PublicadorEventos` | Publicar eventos al outbox | Adaptador de eventos |
| `RepositorioCodigos` ✅ | `buscarVigente`, `guardar`, `invalidarAnteriores`, `contarEnviados` para los códigos de 6 dígitos (decisión 133 = A, `docs/54` §6) | Adaptador de persistencia (tabla `codigo_acceso` de `docs/39` §4.2) |

> **Dónde van los puertos:** en `services/identidad/src/main/java/mx/rutaluvianos/identidad/application/port/`.
> El dominio los **necesita** pero no los declara: hexagonal pone los puertos en la capa de aplicación.
> `[CORREGIDO 05-12-2026]` la versión anterior de este documento los listaba dentro de `domain/`.

**Consecuencia:** el dominio se puede probar **sin base de datos, sin correo y sin reloj real**.

---

## 6. Eventos de dominio

| Evento | Cuándo | Quién lo escucha |
|---|---|---|
| `UsuarioRegistrado` | Al crear la cuenta | `notificaciones` (manda verificación) |
| `CorreoVerificado` | Al confirmar correo | `identidad` (intenta activar) |
| `TelefonoConfirmado` | Al confirmar teléfono | `identidad` (intenta activar) |
| `UsuarioSuspendido` | Suspensión | `notificaciones`, `admin-bff` |
| `UsuarioBloqueado` (evento) | Bloqueo | `notificaciones`, `admin-bff` |
| `UsuarioDadoDeBaja` | Baja | `identidad` (anonimiza), auditoría |

Se publican por **outbox** (doc 23 §5): si el servicio que escucha está caído, el evento no se pierde.

---

## 7. Qué **no** va en el dominio

| No va | Dónde va |
|---|---|
| El hash real de la contraseña | Adaptador `ServicioHash` (Argon2id) |
| SQL, JPA, columnas | `adapter/out/persistencia` |
| HTTP, JSON, DTOs | `adapter/in/rest` |
| Plantillas de correo | `notificaciones` |
| Reglas de permisos por acción | `application` (servicio de autorización) |
| Números de precios y umbrales | `configuracion` |

---

## 8. Errores de dominio (los que verá el front)

| Error | Mensaje al usuario | HTTP |
|---|---|---|
| `CorreoInvalido` | "Revisa tu correo" | 400 |
| `TelefonoInvalido` | "El teléfono debe tener 10 dígitos" | 400 |
| `ContrasenaDebil` | "Mínimo 10 caracteres" | 400 |
| `CorreoYaRegistrado` | "Si ese correo está registrado, te enviamos un mensaje" | 200 (no revela) |
| `TelefonoYaRegistrado` | "Ese teléfono ya tiene una cuenta" | 409 |
| `UsuarioNoActivo` | "Confirma tu correo y teléfono para continuar" | 403 |
| `CuentaBloqueada` (excepción) | "Tu cuenta está bloqueada. Escríbenos" | 403 |
| `TransicionInvalida` | (error interno, no se muestra) | 500 |
| `MotivoRequerido` | (error interno) | 500 |
| `FechaNacimientoRequerida` | "Para comprar este producto necesitamos tu fecha de nacimiento" | 422 |
| `FechaNacimientoInvalida` | "Revisa tu fecha de nacimiento" (incluye futura o > 120 años) | 400 |
| `HashInvalido` | (error interno) | 500 |
| `CalificacionInvalida` | (error interno) | 500 |

---

## 9. Casos de uso que usan este dominio (los primeros a construir)

| Caso de uso | Qué hace | Usa del dominio |
|---|---|---|
| `RegistrarUsuario` | Crea la cuenta y manda el código del **correo** | `Usuario.registrar` |
| `SolicitarCodigo` | Manda un código nuevo (SMS o correo) cuando la persona lo pide: confirmar teléfono, reenviar, entrar sin contraseña, recuperar | `CodigoAcceso.generar` — decisión 134 = B (`docs/54` §6.9) |
| `VerificarCorreo` | Confirma el correo y activa si ya hay teléfono | `verificarCorreo`, `activar` |
| `ConfirmarTelefono` | Confirma el teléfono y activa si ya hay correo | `confirmarTelefono`, `activar` |
| `IniciarSesion` | Contraseña o código + bloqueo progresivo | `puedeIniciarSesion` |
| `CambiarContrasena` | Cambia y cierra sesiones | `cambiarContrasena` |
| `SolicitarBaja` | Da de baja y anonimiza | `darDeBaja` |

---

## 10. Cómo se sabe que el dominio está bien hecho

1. Se ejecuta **sin base de datos y sin Spring** (una prueba de dominio corre en milisegundos).
2. **No** hay ninguna importación de `org.springframework`, `jakarta.persistence` ni `java.net.http`.
3. Los 16 casos de `docs/casos/01-identidad-usuario.md` pasan usando solo el dominio (los de dominio).
4. Cambiar PostgreSQL, el proveedor de correo o el de SMS **no** toca ni un archivo de `domain/`.

**Estado: ✅ CERRADO Y APROBADO** — el dominio se implementó y el revisor lo aprobó en tercera vuelta
(05-12-2026): puertas duras 8/8, reglas 10/10, calidad 7/7, 123 pruebas verdes.

---

## 11. Correcciones aplicadas tras la revisión del 05-12-2026

| # | Qué se corrigió en este documento | Motivo |
|---|---|---|
| 1 | Se agregaron `nivelConfianza`, `contrasenaActualizadaEn`, `correoPendiente`, `bloqueadoEn` y `bloqueoMotivo` al estado | El código los necesitaba y no estaban documentados |
| 2 | `cambiarContrasena` y `registrarPedidoEntregado` **exigen** la fecha (y el segundo recalcula el nivel) | Las versiones sin fecha omitían efectos que este documento exige |
| 3 | `puedeVender(boolean)` y `calcularNivelConfianza(umbrales, ahora)` con parámetros | Los montos no pueden estar en el código |
| 4 | Se agregan `registrarFechaNacimiento` y `reconstruir` | Sin ellos no se puede pedir la edad al comprar ni cargar desde la base |
| 5 | `bloquear` guarda motivo y fecha y emite evento | Auditoría de cambios de estado |
| 6 | Se permite `PENDIENTE → BLOQUEADO` | Una cuenta fraudulenta recién registrada debe poder bloquearse |
| 7 | Los puertos van a `application/port/` | Es donde manda hexagonal |
| 8 | Se documentan los 5 errores que faltaban | Estaban en el código sin ficha |

**Estado: ✅ CERRADO** (actualizado con la revisión del revisor).

---

## 12. Correcciones de la **segunda** revisión (05-12-2026)

| # | Decisión |
|---|---|
| 1 | **Sin nombre repetido:** la **excepción** se llama `CuentaBloqueada` y el **evento** `UsuarioBloqueado`. Antes había dos clases con el mismo nombre |
| 2 | **`reconstruir` permite `contrasenaHash` nulo** (cuenta que solo entra con código, como dice `docs/39` §2) **y valida invariantes**: `ACTIVO` exige ambas verificaciones; `BAJA` exige fecha y motivo y no puede tener correo pendiente |
| 3 | **Baja voluntaria permitida** desde `ACTIVO`, `SUSPENDIDO` y `PENDIENTE`; desde `BLOQUEADO` solo la hace el admin. Queda dibujado en la §4 |
| 4 | **Calificación** de 1 a 5 **con máximo 2 decimales**; `4.999` se rechaza (coincide con `numeric(3,2)` de la base) |
| 5 | **`solicitarCambioCorreo`** recibe `Instant` y escribe `correoPendienteVerificacionEn` (antes quedaba un campo sin productor) |
| 6 | Se documenta la regla de los **120 años** como control de dato imposible |

---

## 8 bis. Las 4 excepciones que **no** son de negocio (y por qué se quedan así)

Además de las 15 excepciones propias, en el dominio hay **4 `IllegalArgumentException`** de Java:

| Archivo | Cuándo | Por qué **no** es una excepción de negocio |
|---|---|---|
| `NivelConfianza.java:59` | Contadores de nivel negativos | Un contador negativo **no lo puede provocar un usuario**: es un error de programación |
| `UmbralNivel.java:16` | Entregas mínimas negativas | Los umbrales son configuración interna |
| `UmbralNivel.java:19` | Días mínimos negativos | Igual |
| `Usuario.java:665` | Pedidos entregados negativos | Solo pasa si el código está mal o la fila está corrupta |

**La regla que seguimos:**

| Si el que se equivoca es… | Excepción | Qué ve el usuario |
|---|---|---|
| **El usuario** (correo mal escrito, contraseña débil) | `ErrorDominio` → `CorreoInvalido`… | Mensaje claro (400) |
| **El programador** (contador negativo imposible) | `IllegalArgumentException` | Nada: es un bug y se arregla en código (500 + alerta) |

Meter estos 4 casos en `domain/error/` sería **peor**: un contador negativo terminaría mostrándole al
cliente "revisa tus datos", cuando el problema es nuestro. Se quedan como están, y esta sección deja
constancia de que es deliberado.

---

## 13. Correcciones de la tercera revisión (05-12-2026)

| # | Qué | Por qué |
|---|---|---|
| 1 | **`puedeEntrar()` y `exigirEntradaPermitida()`** en el agregado | El caso de uso `IniciarSesion` estaba mirando `usuario.estado() == BLOQUEADO` con un `if`: eso es una regla de negocio viviendo en la capa equivocada (decisión 137) |
| 2 | **La suspensión guarda su motivo y su fecha** (`suspensionEn`, `suspensionMotivo`); `reactivar()` los limpia y `reconstruir(...)` los acepta | Sin eso, una persona suspendida entra y **no puede saber por qué** (decisión 138) |
| 3 | **`puedeVender` necesita los roles** | Hoy devuelve `false` siempre porque no existe `usuario_rol`; se conecta en la entrega 3 (decisión 139) |

---

## 14. Qué se puede imprimir en un log (política de `toString`)

| Dato | ¿Se imprime? | Por qué |
|---|---|---|
| Contraseña en claro | **Nunca** | Es la llave de la cuenta |
| Token de sesión o su hash | **Nunca** | Con el token se entra sin contraseña |
| Hash de contraseña, código de 6 dígitos | **Nunca** | Sirven para atacar sin conocer el original |
| **Correo y teléfono** | **Enmascarados** (`ma***@correo.com`) | Son datos personales (LFPDPPP); el log no es un expediente |
| Nombre completo | **No** en DTOs de entrada | Basta el id |
| IP | Solo en el agregado `Sesion` y enmascarada | Se usa para seguridad, no para rastrear |

**Regla:** si un DTO o agregado lleva un secreto o un dato personal, **sobreescribe `toString()`** y tiene su
prueba `toStringNoLleva...`. Hoy cumplen las **9 clases** que manejan datos personales o secretos: `SolicitudRegistro`, `SolicitudInicio`,
`SolicitudCodigo`, `SesionIniciada`, `UsuarioCreado`, `Sesion`, `CodigoAcceso`, `Usuario` y `Contrasena`
(`[revisado 05-12-2026]`).

**Pendiente (decisión 145):** los **eventos de dominio** (`UsuarioRegistrado`, `CorreoVerificado`,
`TelefonoConfirmado`) llevan correo y teléfono y **no** enmascaran. Hoy no los escribe ningún log; cuando se
construya el publicador de eventos (outbox) deben pasar por el mismo enmascarador **o no registrarse**.

---

## 15. Decisión 142 aplicada: `DatosPersistidosUsuario` (05-12-2026)

`reconstruir(...)` tenía **25 parámetros posicionales**: un intercambio de orden entre dos `String` compila
igual y corrompe datos en silencio. Ahora recibe **un objeto**:

```java
public record DatosPersistidosUsuario(
        UsuarioId id, NombrePersona nombre, Correo correo, Telefono telefono, String contrasenaHash,
        Instant correoVerificadoEn, Instant telefonoVerificadoEn, EstadoUsuario estado,
        NivelConfianza nivelConfianza, int pedidosEntregados, Dinero montoCompradoTotal,
        BigDecimal calificacionInterna, LocalDate fechaNacimiento, boolean aceptaMarketing,
        Instant creadoEn, Instant actualizadoEn, Instant contrasenaActualizadaEn,
        Correo correoPendiente, Instant correoPendienteVerificacionEn,
        Instant bloqueadoEn, String bloqueoMotivo,
        Instant suspensionEn, String suspensionMotivo,
        Instant bajaEn, String bajaMotivo) { }
```

**Quién lo usa:** solo el adaptador de persistencia (`MapeadorUsuario`). El dominio sigue validando las mismas
invariantes (coherencia de estado) dentro de `reconstruir`.
