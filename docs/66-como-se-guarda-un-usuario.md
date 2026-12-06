# 66 — Cómo se guarda un usuario hoy, paso a paso

> Documento para leer de corrido. Explica **qué pasa desde que llega un `POST /v1/usuarios` hasta que la fila
> existe en PostgreSQL**, con el código real del proyecto (archivo y línea), y por qué no usamos
> `repositorio.save()`.

---

## 1. Primero: la respuesta corta a "¿por qué no `save()`?"

Hay dos motivos, y ninguno es capricho.

### Motivo 1: `save()` esconde una decisión del negocio

`save()` **no dice** si va a insertar o a actualizar: lo decide él mirando si el id ya existe. En este proyecto
insertar y actualizar son cosas **distintas**:

| | Insertar | Actualizar |
|---|---|---|
| ¿Qué se ejecuta? | `INSERT` | `SELECT` + `UPDATE` |
| ¿Qué puede fallar? | correo o teléfono repetido → **409 de negocio** | versión desactualizada → **409 de concurrencia** |
| ¿Se publica evento? | `UsuarioRegistrado` | no |

Si el adaptador dice `save()`, esa decisión se vuelve **invisible**. Al leer el código no sabes qué pasó, y cuando
aparece un error en los registros tampoco.

### Motivo 2: "tendría más métodos" — qué significa exactamente

`RepositorioUsuarios` (el puerto) tiene **6 métodos**. Si el adaptador extendiera `JpaRepository`, la clase pasaría a
tener **unos 30 métodos públicos** heredados:

```java
// lo que heredaría, además de los 6 que el negocio pidió:
save · saveAll · saveAllAndFlush · saveAndFlush
findAll · findAllById · findAll(Pageable) · findAll(Sort)
findById · getReferenceById · getOne
delete · deleteById · deleteAll · deleteAllById · deleteAllInBatch · deleteAllByIdInBatch
count · existsById · flush
findBy(Example) · findBy(Example, Function) · count(Example) · exists(Example) · …
```

**El problema no es que existan: es que quedan disponibles.** El puerto es el **contrato** entre el negocio y la
base. Si el contrato tiene 30 métodos, entonces:

- Un caso de uso puede llamar `findAll()` y traer la tabla completa — y **compila**.
- Puede llamar `deleteAll()` — y en este proyecto **no se borra nunca**: una cuenta pasa a `BAJA`.
- Puede llamar `save()` y saltarse la traducción de "correo repetido" a un error de negocio.

Y en revisión **nadie lo vería**: la línea dice `usuarios.findAll()` y parece normal.

Con 6 métodos, el contrato se lee en 6 líneas y cualquier cosa rara salta a la vista:

```java
public interface RepositorioUsuarios {
    Optional<Usuario> buscarPorId(UsuarioId id);
    Optional<Usuario> buscarPorCorreo(Correo correo);
    Optional<Usuario> buscarPorTelefono(Telefono telefono);
    boolean existeCorreo(Correo correo);
    boolean existeTelefono(Telefono telefono);
    void guardar(Usuario usuario);
}
```

**Resumen:** no es que `save()` esté mal. Es que aquí **la decisión importa** y el contrato debe ser estrecho.

---

## 2. La cadena completa

```
POST /v1/usuarios
   │
   ▼
UsuarioControlador           adapter/in/rest/UsuarioControlador.java
   │  valida el JSON, lo pasa a un record
   ▼
RegistrarUsuario             application/caso/RegistrarUsuario.java
   │  reglas del negocio: correo libre, teléfono libre, contraseña fuerte
   │  crea el objeto de dominio: Usuario.registrar(...)
   ▼
RepositorioUsuarios          application/port/RepositorioUsuarios.java   ← el PUERTO (6 métodos)
   │  "guarda esto" — el negocio no sabe cómo
   ▼
RepositorioUsuariosJpa       adapter/out/persistencia/RepositorioUsuariosJpa.java  ← el ADAPTADOR
   │  mapeador.aFila(usuario)      dominio → fila
   │  em.find / em.persist / em.merge / em.flush
   ▼
UsuarioJpa                   adapter/out/persistencia/UsuarioJpa.java   ← la FILA (26 columnas)
   │  Hibernate genera el SQL
   ▼
PostgreSQL                   tabla identidad.usuario
```

**Regla de oro:** el negocio (arriba) **nunca** ve `EntityManager`, `@Entity`, SQL ni `@Transactional`. Todo eso
vive abajo.

---

## 3. El código real de `guardar`, línea por línea

```java
public void guardar(Usuario usuario) {                              // :141
    UsuarioJpa fila = mapeador.aFila(usuario);                      // ①
    try {
        UsuarioJpa existente = em.find(UsuarioJpa.class, fila.getId());  // ②
        if (existente == null) {
            em.persist(fila);                                       // ③ nuevo
            em.flush();                                             // ④
            versiones.anotar(usuario, fila.getVersion());           // ⑤
        } else {
            conservarCierres(existente, fila);                      // ⑥
            fila.setVersion(versionParaGuardar(usuario, existente));// ⑦
            UsuarioJpa gestionada = em.merge(fila);                 // ⑧
            em.flush();                                             // ④
            versiones.anotar(usuario, gestionada.getVersion());     // ⑤
        }
    } catch (PersistenceException | DataIntegrityViolationException error) {
        if (VersionesOptimistas.esConflicto(error)) {
            throw new ConcurrenciaEnConflicto();                    // ⑨
        }
        throw traducirViolacionDeUnicidad(error);                   // ⑩
    } catch (OptimisticLockingFailureException error) {
        throw new ConcurrenciaEnConflicto();                        // ⑨
    }
}
```

### ① `mapeador.aFila(usuario)` — del objeto del negocio a la fila

```java
// MapeadorUsuario.java:80
public UsuarioJpa aFila(Usuario usuario) {
    UsuarioJpa fila = new UsuarioJpa();
    fila.setId(usuario.id().valor());
    fila.setCorreo(usuario.correo().valor());
    fila.setNombre(usuario.nombre().nombre());
    fila.setApellidos(usuario.nombre().apellidos());
    fila.setEstado(usuario.estado());
    …
}
```

- Se hace **a mano**, campo por campo: **26 líneas**. Nada de reflexión ni de magia.
- Ventaja: si mañana se añade una columna, el compilador **no** te salva, pero el revisor sí ve la línea que falta.
- `Usuario` (dominio) y `UsuarioJpa` (fila) son **dos clases distintas a propósito** (decisión 97): el dominio tiene
  reglas (`suspender(motivo)`), la fila solo tiene columnas.

### ② `em.find(...)` — ¿ya existe?

Es un `SELECT` por la llave primaria. **Aquí se decide** si es alta o modificación, en el adaptador, no escondido
dentro de un `save()`.

### ③ `em.persist(fila)` — alta

`fila` pasa de **"nueva"** (transient) a **"gestionada"** (managed) por Hibernate. **Todavía no se ejecuta el
`INSERT`**: Hibernate lo apunta y lo lanza al hacer *flush*.

### ④ `em.flush()` — que el `INSERT`/`UPDATE` se ejecute **ahora**

Esto es lo importante. Sin `flush`, el SQL sale al **hacer commit**, que es *después* de que `guardar` devolvió. Y
entonces:

| Sin `flush` | Con `flush` |
|---|---|
| El correo repetido revienta en el **commit**, cuando el caso de uso ya terminó | Revienta **dentro de `guardar`**, donde se puede traducir |
| El error sale como `DataIntegrityViolationException` genérico → **500** | Se traduce a `CorreoYaRegistrado` → **409 de negocio** |
| La prueba tiene que adivinar dónde falla | La prueba dice: *"revienta al guardar"* |

Por eso el comentario del código dice: *"Se vacía aquí para que un CHECK de la base falle dentro de guardar y no en
el commit"* (decisión 154).

### ⑤ `versiones.anotar(...)` — recordar la versión para la próxima

Guarda, junto al objeto del negocio, la versión que quedó escrita en la fila. Sirve para el **bloqueo optimista**:
si dos personas editan a la vez, la segunda dice "yo leí la versión 3" y la base ya está en 4 → **conflicto**.

### ⑥ `conservarCierres(...)` — la red de seguridad

```java
if (existente.getEstado() == BAJA && entrante.getEstado() != BAJA) {
    entrante.setEstado(BAJA);
    entrante.setBajaEn(existente.getBajaEn());
    …
}
```

Si en la base la cuenta ya está **de baja** o **bloqueada**, y el objeto en memoria (viejo) dice otra cosa, **manda
la base**. Es una defensa contra una copia obsoleta que "resucitaría" una cuenta dada de baja.

### ⑦ `fila.setVersion(versionParaGuardar(...))` — la versión que **leí**

```java
Long leida = versiones.versionDe(usuario);
return leida != null ? leida : existente.getVersion();
```

Se escribe **la versión que se leyó**, no la última de la base. Si se pusiera la última de la base, el `UPDATE`
siempre coincidiría y **el bloqueo no serviría para nada** (esa fue la desviación T3 que aceptó el revisor).

### ⑧ `em.merge(fila)` — modificación

`fila` es una copia **suelta** (detached). `merge` la compara con la que Hibernate tiene y programa el `UPDATE`.
**Devuelve otra instancia** (la gestionada): por eso se captura en `gestionada` y de ahí se lee la versión, en vez
de leerla de `fila`.

### ⑨ `ConcurrenciaEnConflicto` — dos escribieron a la vez

Se traduce a **HTTP 409 `DATOS_DESACTUALIZADOS`** (decisión 159). El mensaje al cliente: *"alguien más cambió estos
datos; recarga y vuelve a intentar"*. **El servidor no reintenta solo**: reintentar sin saber qué quiso el usuario
puede pisar datos buenos.

### ⑩ `traducirViolacionDeUnicidad(...)` — el error técnico se vuelve error de negocio

```java
// SQLSTATE 23505 es "unique violation" de PostgreSQL
if (causa instanceof SQLException sql && "23505".equals(sql.getSQLState())) { … }
```

Y se mira **qué** restricción se violó, para no mentir:

| Restricción | Error de negocio | HTTP |
|---|---|---|
| `uq_usuario_correo` | `CorreoYaRegistrado` | 409 |
| `uq_usuario_telefono_activo` | `TelefonoYaRegistrado` | 409 |

**Sin esto**, el cliente recibiría un **500 "error interno"** por algo que es culpa de los datos, no del sistema.

---

## 4. Los 4 estados de una entidad (el modelo mental)

| Estado | Qué significa | Cómo llega ahí |
|---|---|---|
| **Nueva** (*transient*) | Hibernate no la conoce | `new UsuarioJpa()` |
| **Gestionada** (*managed*) | Hibernate la vigila; cualquier cambio se guarda solo | `persist`, `find`, `merge` |
| **Suelta** (*detached*) | Tiene id, pero Hibernate no la vigila | terminó la transacción |
| **Borrada** (*removed*) | Marcada para `DELETE` | `remove` — **aquí no se usa** |

```
new ──persist──► gestionada ──commit──► suelta
                     ▲                     │
                     └──────merge──────────┘
```

**La clave:** `merge` **no** convierte la tuya en gestionada; **copia** los valores a la que él tiene. De ahí que
devuelva otro objeto.

---

## 5. ¿Y el `@Transactional`? ¿Quién hace el commit?

| Capa | Quién abre la transacción |
|---|---|
| Controlador / caso de uso | **No lo sabe** (solo sabe que todo o nada) |
| `Transaccion` (puerto) | Permite al caso de uso decir "esto junto" (`docs/56` §11) |
| Adaptador JPA | **`@Transactional`** en los métodos del repositorio |

Flujo real de un alta:

```
1. Spring abre transacción
2. em.find    → SELECT (no hay fila)
3. em.persist → INSERT en cola
4. em.flush   → INSERT ejecutado ✅ (aquí muerde el CHECK o el unique)
5. caso de uso publica el evento UsuarioRegistrado (fuera de la transacción)
6. Spring hace commit
```

Si algo revienta entre 3 y 5, **el `INSERT` no queda**: se revierte completo. Eso está probado con triggers reales
en `VerificacionAtomicaTest` y `SesionAtomicaTest`.

---

## 6. Qué haría `save()` en este mismo flujo (comparación directa)

| Paso | Hoy (`guardar` explícito) | Con `save()` |
|---|---|---|
| ¿Insertar o actualizar? | Se ve en el `if` | Lo decide Spring Data **por dentro** |
| Error de correo repetido | `flush` dentro de `guardar` → **409** | Sale en el commit → normalmente **500** |
| Versión para el `UPDATE` | La **leída** (bloqueo real) | La que traiga la entidad; fácil que sea la última |
| ¿Se puede llamar `findAll()`? | No existe en el puerto | Sí, y compila |
| ¿Se puede `delete()`? | No existe | Sí, y compila |
| Líneas escritas | ~20 | 0 (pero 30 métodos heredados) |

---

## 7. Compruébalo tú mismo (5 minutos)

```bash
# 1) Base y API
docker compose -f infra/docker-compose.yml up -d
cd services/identidad && ./mvnw spring-boot:run          # puerto 8070

# 2) Ver el SQL que genera Hibernate: añade a application.yml (solo desarrollo)
#    spring.jpa.show-sql: true

# 3) Crear una cuenta
curl -i -X POST http://localhost:8070/v1/usuarios \
  -H 'Content-Type: application/json' \
  -d '{"nombre":"Ana","apellidos":"López","correo":"ana@correo.com",
       "telefono":"+527891234567","contrasena":"una frase muy larga 2026"}'

# 4) En la consola de la API verás, en orden:
#    select ... from identidad.usuario where id=?        ← em.find
#    insert into identidad.usuario (id, correo, ...) values (...)
#    (y ningún segundo insert: el flush no duplica)

# 5) Repetir el MISMO curl → 409 correo-ya-registrado (no 500)

# 6) Ver la fila real
docker exec -it rutaluvianos-postgres psql -U rutaluvianos_dev -d rutaluvianos \
  -c "select correo, estado, contrasena_hash like '\$argon2id\$%' as hash_ok, version
      from identidad.usuario where correo='ana@correo.com';"
```

---

## 8. Errores típicos y qué significan

| Ves | Significa | Qué hacer |
|---|---|---|
| `409 CORREO_YA_REGISTRADO` | El índice `uq_usuario_correo` mordió | Es lo correcto: la traducción del ⑩ funcionó |
| `409 DATOS_DESACTUALIZADOS` | Dos editaron a la vez | Recargar y reintentar |
| `500` con `ConstraintViolationException` | Una regla de la base que **no** está traducida | Añadir su traducción y su prueba |
| `Schema-validation: missing table` | Flyway no corrió | Revisar el arranque |
| `LazyInitializationException` | Se tocó una relación fuera de la transacción | Traer el dato en la consulta (`docs/64` §5) |

---

## 9. Resumen en seis líneas

1. El negocio pide `guardar(usuario)` a un **puerto de 6 métodos**.
2. El adaptador **mapea a mano** el objeto a una fila de 26 columnas.
3. `find` decide si es alta o modificación — **la decisión se ve**.
4. `persist`/`merge` preparan el SQL; **`flush` lo ejecuta ya**, para que los errores de la base se puedan traducir.
5. Los errores técnicos se vuelven **errores de negocio** (409), no 500.
6. Todo dentro de **una transacción**: o queda completo, o no queda nada.

**Si algún día se quiere `save()`,** se puede — pero entonces hay que aceptar que el puerto tenga 30 métodos y que los
errores de la base lleguen al commit.
