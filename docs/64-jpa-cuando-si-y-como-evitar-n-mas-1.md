# 64 — JPA: cuándo sí, cuándo SQL nativo, y cómo evitar N+1

> Dos preguntas que se hacen siempre: *"¿por qué no usas JPA para todo?"* y *"¿cómo evito el N+1?"*.
> Aquí quedan las dos respuestas, con lo que hay hoy en el código.

---

## 1. Sí usamos JPA (y mucho)

| Operación | Cómo se hace hoy | Dónde |
|---|---|---|
| **Insertar** | `em.persist(...)` | `RepositorioSesionesJpa`, `RepositorioIntentosLoginJpa`, `RepositorioUsuariosJpa` |
| **Actualizar** | `em.merge(...)` | todos los repositorios |
| **Leer por id** | `em.find(...)` | `guardar` de sesión y de código (para conservar cierres) |
| **Consultas** | **JPQL** (`em.createQuery`) | `SELECT_POR_TELEFONO_VIGENTE`, `BUSCAR_VIGENTE`, `BUSCAR_POR_TOKEN`, `INVALIDAR_ANTERIORES`, `CONTAR_ENVIADOS`, `REVOCAR_VIGENTES` |
| **Transacciones** | `@Transactional` en el adaptador | los 4 repositorios |

**JPA es el camino por defecto.** El ORM se encarga del ciclo de vida del agregado.

---

## 2. Dónde usamos SQL nativo, y por qué

Solo en **tres casos**, y cada uno tiene motivo técnico:

| Caso | Por qué JPQL no basta | Dónde |
|---|---|---|
| **Comparar `citext`** (correo sin distinguir mayúsculas) | JPQL trata la columna como `varchar` y compara **sensible a mayúsculas**. Nos pasó de verdad: `ANA@` no encontraba `ana@` | `RepositorioUsuariosJpa` (`SELECT_POR_CORREO`), `RepositorioIntentosLoginJpa` (`CAST(? AS citext)`) |
| **Fechas con zona en agregados** | El conteo por ventanas necesita `CAST(? AS timestamptz)` para que el plan use el índice | `RepositorioIntentosLoginJpa` |
| **Subconsulta sobre "el último éxito"** | Contar desde el último login correcto: en JPQL queda ilegible y sin control de tipos | `RepositorioIntentosLoginJpa` |

**Regla del proyecto (decisión 178):**

1. **JPA primero.** Insertar, actualizar y leer por id: `persist` / `merge` / `find`.
2. **JPQL** para consultas que no dependan de tipos exóticos de PostgreSQL.
3. **SQL nativo solo** cuando el tipo de la columna (`citext`, `inet`, `timestamptz`) no se puede expresar fielmente,
   **siempre** con `CAST(...)` explícito y **con una prueba que lo cubra** (el bug de `citext` lo destapó una prueba,
   no la lectura).

---

## 3. Qué es el problema N+1 (con un ejemplo de este proyecto)

Todavía **no puede pasar** aquí: el servicio `identidad` no tiene relaciones entre tablas (usuario, sesión, código e
intento son independientes). Pero va a pasar en cuanto lleguen catálogo y pedidos.

**Ejemplo del futuro:**

```java
// Pinta 20 pedidos con el nombre del negocio y sus artículos
List<Pedido> pedidos = repo.buscarUltimos(20);       // 1 consulta
for (Pedido p : pedidos) {
    p.getNegocio().getNombre();                      // +1 consulta por pedido  → 20
    for (Articulo a : p.getArticulos()) {            // +1 consulta por pedido  → 20
        a.getNombre();
    }
}
```

**41 consultas para pintar una pantalla.** Con 200 pedidos son **401**. La base va lenta, el servidor se satura y
nadie sabe por qué: en el código **no hay ningún bucle de SQL**, solo *getters*.

**Por qué se llama N+1:** 1 consulta para la lista + N consultas para los datos de cada elemento.

---

## 4. Cómo se detecta (no por intuición)

| Herramienta | Cómo se usa |
|---|---|
| **Contar consultas en una prueba** | `hibernate.generate_statistics=true` y leer `SessionFactory.getStatistics().getPrepareStatementCount()`. **Es la forma correcta: una prueba que cuenta.** |
| **Registro de SQL** | `spring.jpa.show-sql=true` en desarrollo y mirar la salida de **una** petición |
| **Estadísticas de Hibernate** | `hibernate.session.events.log.LOG_QUERIES_SLOWER_THAN_MS` para ver las lentas |
| **`EXPLAIN ANALYZE`** | Para una consulta concreta, cuando ya se sabe cuál es |

**Nunca** se detecta "mirando el código": el N+1 no se ve, aparecen solo *getters*.

---

## 5. Cómo se evita (en orden de preferencia)

| Técnica | Cuándo | Cómo |
|---|---|---|
| **Carga explícita en la consulta** (`JOIN FETCH`) | La pantalla necesita la relación **siempre** | `SELECT p FROM Pedido p JOIN FETCH p.negocio` |
| **`@EntityGraph`** | Lo mismo, pero declarativo y reutilizable | `@EntityGraph(attributePaths = {"negocio"})` en el método del repositorio |
| **Proyección a DTO** | La pantalla necesita **tres campos** de veinte | `SELECT new PedidoResumen(p.id, p.total, n.nombre) FROM …` — trae solo lo que se pinta |
| **Dos pasos + mapa** | Se necesitan dos listas relacionadas | 1) traer los ids; 2) traer los hijos con `IN (:ids)` y agrupar en memoria |
| **`@BatchSize` / `default_batch_fetch_size`** | Colecciones perezosas que no se pueden unir | Agrupa las cargas en lotes de 20-50 en vez de una por fila |
| **`open-in-view: false`** (ya está) | Siempre | Obliga a resolver las relaciones **dentro** de la transacción: el error se ve en desarrollo, no en producción |

### Reglas del proyecto (decisión 179)

1. **Toda relación nueva (`@OneToMany`, `@ManyToOne`) trae su prueba que cuenta consultas.** Es la única forma de
   que no vuelva.
2. **Umbral por caso de uso:** una pantalla debe resolverse en **1–3 consultas**. Si la prueba cuenta 20, hay N+1.
3. **Nada de colecciones perezosas fuera de la transacción.** `open-in-view: false` ya lo impide; no se cambia.
4. **El adaptador no "adivina"**: la consulta dice qué se trae. Si un mapeador necesita un dato que la consulta no
   trajo, se arregla **la consulta**, no se añade un `get` perezoso.
5. **Prohibido `@Data`/`toString` de Lombok en entidades con relaciones**: imprimir una colección perezosa dispara
   justo las consultas que queremos evitar (y además filtra datos, `docs/50` §14).

---

## 6. Lo que ya está bien configurado aquí

| Configuración | Valor | Por qué |
|---|---|---|
| `spring.jpa.open-in-view` | **`false`** | Sin sesión abierta durante la respuesta: el N+1 se ve en las pruebas, no en producción |
| `spring.jpa.hibernate.ddl-auto` | **`validate`** | El esquema lo manda Flyway |
| `@Transactional` | Solo en el **adaptador** | El dominio no sabe de transacciones (`docs/56` §11) |
| Mapeadores explícitos | `MapeadorUsuario`, etc. | Controla **exactamente** qué se lee y qué se escribe |
| `hibernate.jdbc.time_zone` | `UTC` | Fechas sin sorpresas |

---

## 7. Ejemplo de la prueba que exigiremos (para cuando llegue catálogo)

```java
@Test
@DisplayName("la pantalla de pedidos se resuelve en 3 consultas o menos (no N+1)")
void laPantallaDePedidosNoHaceN1() {
    sembrarPedidosConNegocioYArticulos(50);

    var antes = estadisticas().getPrepareStatementCount();
    var pagina = repositorio.buscarUltimos(20);
    pagina.forEach(p -> p.getNegocio().getNombre());
    var consultas = estadisticas().getPrepareStatementCount() - antes;

    assertTrue(consultas <= 3, "se hicieron " + consultas + " consultas: hay N+1");
}
```

**Esa prueba es el candado.** Sin ella, el N+1 vuelve en el primer cambio que "solo añade un campo a la pantalla".

---

## 8. Por qué no usamos `JpaRepository` (`save`, `findAll`, `getOne`)

Es lo primero que uno espera al ver Spring Data. Aquí el adaptador **no extiende** `JpaRepository`, y es a propósito.

| Método de Spring Data | Qué problema trae aquí |
|---|---|
| `save(entidad)` | **Esconde** si inserta o actualiza. `merge` hace un `SELECT` antes y devuelve **otra instancia**; con `@Version` una copia obsoleta puede **pisar** datos sin avisar. Nosotros necesitamos `persist` cuando es nuevo y `merge` con la **versión leída** (decisión 158) |
| `saveAll(...)` | Igual, multiplicado, y con el `flush` al final: los `CHECK` de la base no se ven hasta el commit |
| `findAll()` | Carga **la tabla entera** en memoria. Prohibido por diseño |
| `findById(id)` | Devuelve `Optional`, está bien… pero nuestro puerto pide cosas que Spring Data no deriva: buscar por teléfono **ignorando las BAJA**, por correo **con `citext`**, por token **hasheado** |
| `getOne(id)` / `getReferenceById(id)` | Devuelve un **proxy perezoso sin ir a la base**: no distingue "no existe" hasta que tocas un campo, y fuera de la transacción revienta con `LazyInitializationException` |
| `delete(...)` | Aquí **no se borra**: una cuenta pasa a `BAJA` con sus datos anonimizados. Un `delete` disponible es un accidente esperando |

### La razón de fondo: el puerto manda

```java
public interface RepositorioUsuarios {          // 6 métodos, los que el dominio necesita
    Optional<Usuario> buscarPorId(UsuarioId id);
    Optional<Usuario> buscarPorCorreo(Correo correo);
    Optional<Usuario> buscarPorTelefono(Telefono telefono);
    boolean existeCorreo(Correo correo);
    boolean existeTelefono(Telefono telefono);
    void guardar(Usuario usuario);
}
```

Si el adaptador extendiera `JpaRepository`, el puerto expondría **decenas** de métodos que el dominio nunca pidió:
`findAll`, `deleteAll`, `deleteAllInBatch`, `count`, `existsById`, `flush`, `saveAndFlush`… **Cualquiera podría
llamarlos** y nadie lo notaría en revisión.

**Regla:** el puerto declara lo que el negocio necesita; el adaptador lo cumple como quiera. Un puerto de 6 métodos
se lee y se revisa; uno de 40 esconde errores.

### Se paga algo a cambio (honestidad)

| Se pierde | Se gana |
|---|---|
| Escribir a mano `em.persist`/`em.merge` (~10 líneas por repositorio) | Control exacto de insertar vs actualizar y del `flush` |
| `findByCorreo(...)` automático | Consultas **visibles** en el archivo, con su `citext` y su prueba |
| Paginación gratis (`Pageable`) | Nada que cargue una tabla entera por accidente |

### Opción híbrida (si algún día hace falta)

Se puede tener lo mejor de los dos **sin ensuciar el puerto**: una interfaz **privada** del adaptador que extienda
`JpaRepository` y se use **solo dentro** de él:

```java
// dentro del adaptador, no se sale de aquí
interface FilaDeUsuario extends JpaRepository<UsuarioJpa, UUID> { }

// el puerto sigue teniendo 6 métodos
public final class RepositorioUsuariosJpa implements RepositorioUsuarios { … }
```

Hoy **no hace falta** (son 4 entidades y las consultas son pocas). Si el catálogo llega con 12 tablas y mucho CRUD,
esta es la puerta de entrada, y el puerto sigue estrecho.
