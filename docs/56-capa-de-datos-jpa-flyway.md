# 56 — Capa de datos: adaptador JPA + Flyway (entrega 5)

> **Alcance: solo `usuario` y sus tablas compañeras.** Nada de catálogo, pedidos ni negocio.
> **Estado:** 📝 documento listo para programar.

---

## 1. Qué se construye y por qué ahora

Hasta hoy `identidad` funciona **en la memoria del proceso**: al reiniciar, todo desaparece. Esta entrega
conecta el dominio con **PostgreSQL de verdad**.

| Pieza | Qué hace |
|---|---|
| **Migración Flyway** | Crea las tablas en PostgreSQL, versionadas en SQL |
| **Entidades JPA** (`*Jpa`) | Representan las tablas (no son el dominio) |
| **Mapeadores** | Traducen fila ↔ objeto de dominio |
| **Repositorios** | Implementan los puertos que ya existen (`RepositorioUsuarios`, `RepositorioCodigos`, `RepositorioSesiones`, `RepositorioIntentosLogin`) |

**Lo que NO cambia:** ni una línea de `domain/` ni de `application/caso/` (salvo la decisión 142, abajo). El
dominio **no se entera** de que existe PostgreSQL.

---

## 2. Herramientas (según `docs/23`, ya aprobado)

| Herramienta | Cómo se usa aquí |
|---|---|
| **Maven con wrapper** (`./mvnw`) | Se versiona el wrapper; no hace falta instalar Maven. `~/.m2` ya tiene caché en esta máquina |
| **Spring Boot 3.x** | **Solo en los adaptadores**: `spring-boot-starter-data-jpa` + configuración. El núcleo sigue siendo Java puro |
| **Flyway** | `flyway-core` + `flyway-database-postgresql`; un archivo `V1__identidad.sql` |
| **PostgreSQL 16** | En pruebas, un contenedor (Testcontainers); en desarrollo, el `docker-compose.yml` de `infra/` |
| **Testcontainers** | Las pruebas de persistencia corren contra PostgreSQL real, no contra una base falsa |

> ⚠️ **Requisito de esta máquina:** Docker está instalado pero **el servicio está apagado**. Las pruebas de
> integración se saltan con un mensaje claro si no hay Docker (`@Testcontainers(disabledWithoutDocker = true)`),
> y el script avisa. Nunca se finge que pasaron.

---

## 3. Migración `V1__identidad.sql` (la ficha hecha SQL)

Esquema `identidad`. Extensiones: `citext` (correo sin distinguir mayúsculas).

### 3.1 `usuario`

| Columna | Tipo | Regla |
|---|---|---|
| `id` | `uuid` | PK |
| `correo` | `citext` | **UNIQUE**, NOT NULL |
| `telefono` | `text` | NOT NULL; único **parcial** (ver índice) |
| `nombre` | `text` | NOT NULL |
| `apellidos` | `text` | NOT NULL (decisión 107: obligatorio desde el registro). **`NombrePersona` los guarda separados**; colapsarlos en un solo campo haría perder el apellido al mapear |
| `contrasena_hash` | `text` | **NULL permitido** (cuenta que solo entra con código) |
| `correo_verificado_en` | `timestamptz` | NULL hasta verificar |
| `telefono_verificado_en` | `timestamptz` | NULL hasta confirmar |
| `estado` | `text` | NOT NULL; `CHECK` en (`PENDIENTE`,`ACTIVO`,`SUSPENDIDO`,`BLOQUEADO`,`BAJA`) |
| `nivel_confianza` | `smallint` | NOT NULL DEFAULT 0; `CHECK` 0–3 |
| `pedidos_entregados` | `integer` | NOT NULL DEFAULT 0; `CHECK >= 0` |
| `monto_comprado_total` | `numeric(12,2)` | NOT NULL DEFAULT 0; `CHECK >= 0` |
| `calificacion_interna` | `numeric(3,2)` | NULL; `CHECK` 1.00–5.00 |
| `fecha_nacimiento` | `date` | NULL |
| `acepta_marketing` | `boolean` | NOT NULL DEFAULT false |
| `creado_en` / `actualizado_en` | `timestamptz` | NOT NULL |
| `contrasena_actualizada_en` | `timestamptz` | NULL |
| `correo_pendiente` | `citext` | NULL |
| `correo_pendiente_verificacion_en` | `timestamptz` | NULL |
| `bloqueado_en` / `bloqueo_motivo` | `timestamptz` / `text` | NULL |
| `suspension_en` / `suspension_motivo` | `timestamptz` / `text` | NULL (decisión 138) |
| `baja_en` / `baja_motivo` | `timestamptz` / `text` | NULL |

**Índices**

```sql
CREATE UNIQUE INDEX uq_usuario_correo ON usuario (correo);
CREATE UNIQUE INDEX uq_usuario_telefono_activo ON usuario (telefono) WHERE estado <> 'BAJA';
CREATE INDEX idx_usuario_estado ON usuario (estado);
```

**Por qué el índice de teléfono es parcial:** una persona dada de baja libera su número; otra persona puede
registrarse con él. Si fuera único global, el número quedaría cautivo para siempre (`docs/39` §3 bis).

**Reglas de coherencia (se validan en el dominio al reconstruir, no solo en la base):**

| Regla | Check en la base |
|---|---|
| `estado = 'ACTIVO'` ⇒ ambas verificaciones no nulas | `CHECK (estado <> 'ACTIVO' OR (correo_verificado_en IS NOT NULL AND telefono_verificado_en IS NOT NULL))` |
| `estado = 'BAJA'` ⇒ `baja_en` y `baja_motivo` no nulos | `CHECK (estado <> 'BAJA' OR (baja_en IS NOT NULL AND baja_motivo IS NOT NULL))` |
| `estado = 'SUSPENDIDO'` ⇔ motivo y fecha | `CHECK ((estado = 'SUSPENDIDO') = (suspension_en IS NOT NULL AND suspension_motivo IS NOT NULL))` |

### 3.2 `sesion`

`id uuid` PK · `usuario_id uuid` NOT NULL (FK `usuario(id)` **ON DELETE CASCADE**) · `token_hash text` NOT NULL
**UNIQUE** · `dispositivo text` · `ip inet` · `creado_en`, `expira_en` NOT NULL · `revocada_en` NULL.
Índice: `idx_sesion_usuario ON sesion (usuario_id) WHERE revocada_en IS NULL`.

### 3.3 `codigo_acceso`

`id uuid` PK · `usuario_id uuid` NOT NULL (FK, `ON DELETE CASCADE`) · `tipo text` NOT NULL con `CHECK` en
(`LOGIN`,`VERIFICAR_CORREO`,`VERIFICAR_TELEFONO`,`RECUPERAR`,`AUTORIZAR_ACCESO`) · `hash text` NOT NULL ·
`expira_en timestamptz` NOT NULL · `usado_en timestamptz` NULL · `intentos smallint` NOT NULL DEFAULT 0
`CHECK (intentos >= 0)` · `creado_en timestamptz` NOT NULL.
Índice: `idx_codigo_vigente ON codigo_acceso (usuario_id, tipo, creado_en DESC) WHERE usado_en IS NULL`.

### 3.4 `intento_login`

`id uuid` PK · `correo citext` NOT NULL · `ip inet` NULL · `exito boolean` NOT NULL · `creado_en timestamptz`
NOT NULL. Índice: `idx_intento_login_correo ON intento_login (correo, creado_en DESC)`.
**Se limpia sola a las 24 h** (tarea programada; en esta entrega solo se deja el índice y se anota).

### 3.5 Qué **no** lleva la V1

Roles/permisos (`usuario_rol`, `rol_plantilla`…), `verificacion_identidad`, `direccion`, `consentimiento`,
`api_key`, `auditoria`. Van en `V2` cuando entren esos módulos, con su propia ficha.

---

## 4. Mapeo dominio ↔ tabla

| Dominio (puro) | Tabla (JPA) | Nota |
|---|---|---|
| `Usuario` | `UsuarioJpa` | Clase **distinta** en `adapter/out/persistencia` (decisión 97) |
| `EstadoUsuario` (enum) | `estado text` | Se guarda el **nombre** (`ACTIVO`), no el ordinal: si mañana se reordena el enum, la base no se corrompe |
| `NivelConfianza` (enum) | `nivel_confianza smallint` | Se guarda el número (0–3) |
| `Dinero` | `numeric(12,2)` | Escala 2 obligatoria; el mapeador rechaza más decimales |
| `Correo` / `Telefono` / `NombrePersona` | `text` / `citext` | Los objetos de valor validan al construirse |
| `Instant` | `timestamptz` | Se guarda en UTC; sin zona local |

**Regla del mapeador:** `aDominio(fila)` usa `Usuario.reconstruir(...)`; **nunca** `registrar(...)` ni setters.
`aFila(dominio)` lee con los accesores.

### Decisión 142 aplicada aquí: fin de los 25 parámetros

`Usuario.reconstruir(...)` recibe hoy 25 parámetros posicionales (fácil equivocarse de orden). Antes de
escribir el mapeador se cambia a **un objeto de parámetros**:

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

public static Usuario reconstruir(DatosPersistidosUsuario datos)
```

Las **4** llamadas que había en pruebas se actualizan; el comportamiento no cambia.

---

## 5. Entregas (para cerrar cada una con revisión)

| # | Contenido | Criterio de terminado |
|---|---|---|
| **5a** | `pom.xml`, `mvnw`, `docker-compose.yml` de `infra/`, migración `V1`, script `scripts/test-persistencia.sh` | `./mvnw -q flyway:migrate` aplica la V1 en un PostgreSQL real y las 232 pruebas del núcleo siguen verdes |
| **5b** | `UsuarioJpa` + `MapeadorUsuario` + `RepositorioUsuariosJpa` + decisión 142 | Pruebas de integración: guardar y leer de vuelta **todo** el estado, correo único sin distinguir mayúsculas, teléfono único parcial, enums y `timestamptz` |
| **5c** | `SesionJpa`, `CodigoAccesoJpa`, `IntentoLoginJpa` y sus repositorios | Pruebas: token único, código vigente por tipo, conteo de intentos por correo + IP |

---

## 6. Pruebas de integración obligatorias (5b y 5c)

| Prueba | Por qué |
|---|---|
| Guardar un usuario y leerlo: **los 25 campos vuelven iguales** | El mapeador es el punto donde se pierden datos en silencio |
| Insertar `ANA@Correo.com` y luego `ana@correo.com` | `citext` debe rechazar el duplicado |
| Dos usuarios `BAJA` con el **mismo teléfono** | El índice parcial debe permitirlo |
| Un `ACTIVO` con el mismo teléfono de un `BAJA` | Debe permitirlo; con otro `ACTIVO`, rechazarlo |
| Guardar `estado` y leerlo | El enum viaja por nombre, no por posición |
| Fecha con microsegundos | `timestamptz` conserva el instante |
| Sesión: dos con el mismo `token_hash` | Rechaza (UNIQUE) al segundo |
| Código: `buscarVigente` con dos códigos del mismo tipo | Devuelve el más reciente y **no usado** |
| Intentos: contar por correo **+ IP** | Un ataque desde otra IP no frena a la persona legítima |

**Sobre la base de pruebas:** Testcontainers levanta un PostgreSQL 16 desechable. Si Docker no está
encendido, la prueba se **salta** y el script lo dice en grande; nunca se reporta como aprobada.

---

## 7. Reglas que no se rompen

| Regla | Cómo se vigila |
|---|---|
| `domain/` y `application/` sin Spring ni JPA | `./scripts/check-arquitectura.sh` (ya lo verifica) |
| El adaptador **sí** puede usar Spring y JPA | Es su capa; se anota para que nadie lo "arregle" |
| Ningún `@Entity` fuera de `adapter/out/persistencia` | `grep` en el script de arquitectura (se amplía en 5a) |
| La contraseña y el token se guardan como **hash** | Prueba de integración que lee la fila y comprueba que no está el valor en claro |
| La base **no** inventa reglas | Los `CHECK` son una red de seguridad; la verdad está en el dominio |

---

## 8. Correcciones de la revisión de 5a (05-12-2026)

| # | Qué pasó | Corrección |
|---|---|---|
| 1 | **Faltaba `apellidos`** en la ficha (y por tanto en la migración): `docs/39` y el dominio `NombrePersona` lo tienen separado | Añadido a `V1`. Se permite tocar `V1` **porque nunca ha estado en producción**; a partir de la primera instalación real, todo cambio va en `V2`, `V3`… |
| 2 | **`ultimo_acceso_en`** existe en `docs/39` pero no en el dominio ni en la migración | **Decisión 146:** entra cuando `IniciarSesion` lo escriba (necesita campo en `Usuario`); hasta entonces no se crea la columna para no tener datos que nadie llena |
| 3 | **Testcontainers se saltaba en silencio** con Docker 29 (exige API ≥1.40 y el cliente negociaba 1.32) | `api.version=1.41` en surefire, y **los scripts tratan cualquier prueba saltada como "no verificado"**, no como éxito |

**Regla nueva del proyecto:** una prueba **saltada** nunca cuenta como aprobada. Si el entorno no permite
correrla, se dice en voz alta y queda registrado.

### 8.1 Correcciones obligatorias detectadas al revisar 5a

| # | Problema | Corrección |
|---|---|---|
| 1 | **La `V2` habría caído en `public`**: el `SET search_path` de `V1` no sobrevive porque Flyway abre otra conexión | Fijar `schemas` y `defaultSchema = identidad` en el plugin de Maven **y** en `Flyway.configure()` de las pruebas (decisión 149). Una migración futura ya no depende de repetir el `SET` |
| 2 | **`chk_usuario_baja_coherente` sin prueba**: quitar el `CHECK` dejaba las 6 pruebas en verde | Añadir la prueba que lo cubre, y también para los dos `CHECK` nuevos |
| 3 | Faltaban dos reglas que sí están en los documentos: `BLOQUEADO` sin motivo y `BAJA` con correo pendiente | Nuevos `CHECK`: `chk_usuario_bloqueo_motivo`, `chk_usuario_baja_sin_correo_pendiente` (decisión 148) |
| 4 | `test-persistencia.sh` sale con **0** cuando no ejecutó nada | Sale con **3** = "no verificado", para que un CI no lo confunda con éxito |

---

## 9. Correcciones de la revisión de 5b (05-12-2026)

| # | Qué encontró el revisor | Corrección |
|---|---|---|
| 1 | El marcador de teléfono anonimizado del dominio es **`+520****0000`**, pero `docs/39` decía solo `0000000000`. Una fila vieja con `0000000000` haría que el mapeador **lance `TelefonoInvalido` al leerla** | `docs/39` corregido con las dos formas; el mapeador aceptará **ambas** (decisión 152) |
| 2 | `Instant` con nanosegundos se **redondea** a microsegundos al guardar | Se trunca explícitamente a microsegundos en el mapeador, para que el valor sea predecible y no dependa de la base (decisión 153) |
| 3 | Una carrera de dos registros con el mismo correo acaba en **error 500** (`DataIntegrityViolationException`), no en error de negocio | El adaptador traduce la violación de unicidad a `CorreoYaRegistrado` / `TelefonoYaRegistrado` (decisión 154) |
| 4 | `guardar` no tiene `@Version`: dos escrituras simultáneas, gana la última | Se anota (decisión 155); hoy no hay operación que lo necesite |

---

## 10. Correcciones de la revisión de 5c (05-12-2026)

| # | Qué encontró el revisor | Corrección |
|---|---|---|
| 1 | **`guardar` resucita lo cerrado**: guardar una sesión que ya se había revocado la **reactiva** (`revocada_en = NULL`); lo mismo borraría `usado_en` de un código ya usado. Hoy es latente porque nadie llama a `revocarTodasDe` todavía — pero **se activaría al implementar el cambio de contraseña** (que revoca todas las sesiones) | `guardar` **no pisa** un `revocada_en`/`usado_en` que ya tenga valor en la fila: si en la base está cerrado y el objeto llega abierto, se conserva cerrado (decisión 156) |
| 2 | El truncado a microsegundos estaba probado en 2 de los 4 mapeadores; quitarlo en `MapeadorCodigoAcceso` y `MapeadorIntentoLogin` no tumbaba ninguna prueba | Pruebas con `.123456789` también para código e intentos (decisión 157) |
| 3 | La entrega decía 19 pruebas nuevas; eran 20 | corregido |

### 10.1 La red quedó, pero hay una pregunta de fondo (decisión 158)

Al cerrar la 156 se añadió `conservarCierres(...)`: el adaptador **impide** que una copia vieja borre una baja,
un bloqueo, una revocación o un "usado". Funciona y está probado.

**Pero eso es una red, no un diseño.** El adaptador está decidiendo cosas del negocio ("una baja es terminal",
"un bloqueo no se borra") que ya viven en el dominio. Dos caminos:

| | Opción A — `@Version` (bloqueo optimista) | Opción B — puertos con operaciones explícitas |
|---|---|---|
| Cómo | La fila guarda una versión; si alguien la cambió mientras tanto, el guardado **falla** (`OptimisticLockException`) y el caso de uso reintenta con datos frescos | En vez de `guardar(agregado)` para todo, el puerto expone `revocar`, `marcarUsado`, `darDeBaja`… y cada uno escribe **solo** sus columnas |
| Ventaja | Una línea en la entidad; detecta **cualquier** escritura concurrente, no solo los cierres | Es lo más limpio: imposible pisar lo que no te toca |
| Desventaja | Obliga a manejar el reintento en los casos de uso | Cambia los puertos y varias pruebas; más trabajo |
| Cuándo | Al haber **dos usuarios editando el mismo dato** (negocios, catálogo, inventario) | Si aparecen más casos como este |

**Decisión 158 — APROBADA (opción C del revisor, 05-12-2026):** se mantiene `conservarCierres` como cinturón
**y** se añade `@Version` a `usuario`, `sesion` y `codigo_acceso` **antes** de escribir el cambio de contraseña.

### Por qué la red no alcanza (lo que demostró el revisor con sondas)

`conservarCierres` solo protege **cierres** (baja, bloqueo, revocación, usado). Una copia obsoleta **sí** puede
revertir:

| Dato | Qué pasaría |
|---|---|
| `contrasena_hash` | **La contraseña vieja volvería a servir** — es exactamente lo que la 156 quería evitar |
| `pedidos_entregados` y `monto_comprado_total` | Rompería la invariante 5 ("el monto nunca disminuye") |
| `suspension_en` | Se perdería el castigo del admin (el adaptador no puede distinguir "reactivar" de "copia vieja") |

Con `@Version`, la escritura obsoleta **falla** en vez de adivinar.

---

## 11. Transacciones: quién las abre (decisión 167)

**Lo que encontró el revisor en 6b:** registrar una cuenta escribe **dos veces** (el usuario y su código), y cada
`guardar` abre **su propia** transacción. Si el segundo falla, la cuenta queda creada **sin código**, el cliente
recibe un 500, y al reintentar recibe un **409** ("ese correo ya tiene cuenta") sin poder activarla.

### La regla

| Capa | Puede abrir transacciones |
|---|---|
| `domain/` | **No** (no sabe que existe una base) |
| `application/` | **Solo** a través de un **puerto** (`Transaccion`), nunca con `@Transactional` |
| `adapter/` | **Sí**: es donde vive Spring |

### El puerto `Transaccion`

```java
public interface Transaccion {
    <T> T ejecutar(Supplier<T> trabajo);   // todo o nada
}
```

- El **adaptador** lo implementa con `TransactionTemplate` de Spring (una sola transacción real).
- El caso de uso lo envuelve: si algo falla **dentro**, no queda nada a medias.
- El núcleo sigue sin Spring y las pruebas pueden usar una implementación que solo ejecuta (sin base).

**Dónde se usa:** en todo caso de uso que escriba **más de una cosa**.

| Caso de uso | Estado |
|---|---|
| `RegistrarUsuario` | ✅ dentro de una transacción (167) |
| `SolicitarCodigo` | ✅ dentro de una transacción (168) |
| `VerificarCorreo`, `ConfirmarTelefono`, `IniciarSesion` | ⏳ escriben dos veces y **aún no** están envueltos: **hay que envolverlos antes de exponerlos por HTTP** (entrega 6c) |
| Pedidos, pagos, inventario | Más adelante |

### 11.1 Eventos y outbox (decisión 169)

Hoy el publicador de eventos es **un no-op**: los eventos se publican **después** del commit, para no avisar de
algo que luego no se guardó. Eso está bien mientras no haya outbox.

**Cuando exista el outbox real (decisión 145), el orden cambia:**

| Paso | ¿Dentro de la transacción? | Por qué |
|---|---|---|
| Guardar el agregado | **Sí** | Es el dato de negocio |
| **Insertar la fila del outbox** | **Sí** | Si se guarda el usuario pero no el aviso, el aviso se pierde para siempre |
| Publicar (enviar al broker) | No | Un servicio externo lento o caído no debe bloquear ni revertir la operación |

**Regla:** el evento se guarda en la misma transacción que el cambio; se **publica** después. Nunca al revés.

---

## 12. Puertos y entornos (decisión 174)

| Entorno | Base de datos | API | Cómo |
|---|---|---|---|
| **Desarrollo (esta Mac)** | `localhost:5423` | `localhost:8070` | `infra/docker-compose.yml` + `./mvnw spring-boot:run` |
| **Pruebas (Testcontainers)** | puerto aleatorio, desechable | no aplica | `./scripts/test-todo.sh` |
| **Producción** | la cadena de `IDENTIDAD_DB_URL` | 8080 detrás de Nginx (443 público) | pendiente: `docs/58` §1 y la puerta |

**Por qué 5423 y 8070:** el proyecto de **Tortillerías** ya usa `5434` y `8080` en esta misma máquina (verificado
con `docker port`), así que aquí se usan 10 menos para no chocar. Se restan 10 a propósito y se anota en `docs/62` §6 para que el
siguiente proyecto tome el hueco siguiente.
