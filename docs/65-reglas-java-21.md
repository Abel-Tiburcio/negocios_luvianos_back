# 65 — Reglas de Java 21 (obligatorias)

> **Regla dura (decisión 181):** el proyecto usa **Java 21**. Se prohíbe escribir Java 8 cuando el lenguaje ya
> tiene una forma mejor. No es estilo: es menos código, menos errores y menos cosas que revisar.
>
> **Si una regla de este documento se incumple, la revisión se rechaza.** No hay "ya funciona así".

---

## 1. Cadenas: prohibido concatenar

| ❌ No | ✅ Sí |
|---|---|
| `"Hola " + nombre + ", tienes " + n + " pedidos"` | `"Hola %s, tienes %d pedidos".formatted(nombre, n)` |
| `"SELECT a FROM A a " + "WHERE a.x = :x"` | text block `"""` (abajo) |
| `String.format("…", …)` | `"…".formatted(…)` |
| `"a" + b` dentro de un bucle | `StringBuilder` o `Collectors.joining` |

### Consultas (SQL y JPQL): **text block**, siempre

```java
// ❌ como estaba
private static final String BUSCAR_VIGENTE =
        "SELECT c FROM CodigoAccesoJpa c "
                + "WHERE c.usuarioId = :usuarioId AND c.tipo = :tipo "
                + "ORDER BY c.creadoEn DESC";

// ✅ Java 21
private static final String BUSCAR_VIGENTE = """
        SELECT c FROM CodigoAccesoJpa c
        WHERE c.usuarioId = :usuarioId AND c.tipo = :tipo
        AND c.usadoEn IS NULL
        ORDER BY c.creadoEn DESC
        """;
```

**Si el texto no debe llevar salto final**, se cierra en la misma línea con `\`:

```java
String mensaje = """
        El código no es válido. \
        Revisa e intenta de nuevo""";
```

### La única excepción: registros (logs)

```java
log.info("usuario {} no pudo entrar", usuarioId);   // ✅ placeholders de SLF4J
log.info("usuario " + usuarioId + " no pudo entrar"); // ❌ y además concatena siempre
```

**En logs se usan placeholders `{}`.** Nunca `+`, nunca `.formatted` (obligaría a construir el texto aunque el
nivel esté apagado).

---

## 2. `switch`: flechas y patrones

| ❌ No | ✅ Sí |
|---|---|
| `case X:` … `break;` | `case X ->` |
| `switch` + `instanceof` dentro | `switch` con **patrón** (`case UsuarioNoActivo e ->`) |
| `if/else` sobre un `enum` | `switch` **exhaustivo** (sin `default`) |
| `default` en un `switch` sobre un `sealed` | **Quitarlo**: si se añade un caso, el compilador avisa |

```java
// ✅ exhaustivo sobre sealed: si mañana se añade un estado, ESTO NO COMPILA (y debe ser así)
return switch (estado) {
    case PENDIENTE -> "pendiente de verificar";
    case ACTIVO -> "activa";
    case SUSPENDIDO -> "suspendida";
    case BLOQUEADO -> "bloqueada";
    case BAJA -> "dada de baja";
};
```

---

## 3. `instanceof` con patrón (y nada de castear)

```java
// ❌
if (causa instanceof SQLException) {
    var sql = (SQLException) causa;
}

// ✅
if (causa instanceof SQLException sql && "23505".equals(sql.getSQLState())) { … }
```

---

## 4. Colecciones y `Optional`

| ❌ No | ✅ Sí |
|---|---|
| `lista.get(0)` | `lista.getFirst()` *(Sequenced Collections, Java 21)* |
| `lista.get(lista.size() - 1)` | `lista.getLast()` |
| `stream().collect(Collectors.toList())` | `stream().toList()` |
| `Collections.unmodifiableList(x)` | `List.copyOf(x)` |
| `Arrays.asList(...)` | `List.of(...)` |
| `optional.get()` | `optional.orElseThrow(() -> new …)` |
| `map.get(k) == null ? 0 : …` | `map.getOrDefault(k, 0)` |

---

## 5. Tipos: `record`, `sealed`, `var`

| ❌ No | ✅ Sí |
|---|---|
| Clase DTO con getters, `equals`, `hashCode` | **`record`** |
| Jerarquía abierta de estados/errores | **`sealed`** + `record` por caso |
| `Map<String, Object>` para devolver datos | `record` (el compilador lo revisa) |
| `Iterator` explícito | `for (var x : lista)` |
| `List<Usuario> l = new ArrayList<>()` | `var l = new ArrayList<Usuario>()` *(`var` solo cuando el tipo está a la vista)* |

> **`var` no se usa para esconder el tipo.** Si al leer la línea no sabes qué es, se escribe el tipo.

---

## 6. Otras de Java 21 que sí se usan

| Necesidad | Java 21 |
|---|---|
| Limitar un valor a un rango | `Math.clamp(x, 0, 100)` |
| Comparar sin distinguir mayúsculas | `a.equalsIgnoreCase(b)` (no `toLowerCase().equals`) |
| Texto vacío | `s.isBlank()` (no `s.trim().isEmpty()`) |
| Repetir | `"-".repeat(40)` |
| Recorrer líneas | `texto.lines()` |
| Tareas de I/O concurrentes | `Executors.newVirtualThreadPerTaskExecutor()` — **solo I/O**; para CPU, hilos normales |

---

## 7. Excepciones (lo único permitido)

| Caso | Por qué |
|---|---|
| `log.info("… {}", x)` | Placeholders de SLF4J |
| `StringBuilder` dentro de un bucle | Concatenar en bucle es O(n²) |
| Concatenación de **dos** literales constantes | El compilador la une en tiempo de compilación: no hay coste |
| `String.format` con `Locale` específico | Cuando el formato numérico debe ser fijo (`Locale.ROOT`) |
| Mensaje de `IllegalArgumentException` de una línea | Se permite `+` si **no** hay más de una variable *(y aun así se prefiere `formatted`)* |

**Todo lo demás se considera Java 8 y se rechaza en revisión.**

---

## 8. Cómo se vigila

`scripts/check-java21.sh` revisa 5 reglas y devuelve **1** si alguna falla:

| Regla | Qué busca |
|---|---|
| R1 | `switch` clásico (`case X:` con dos puntos) |
| R2 | `.get(0)`, `.get(size() - 1)` — **no** `.get(1)`: en Java 21 no tiene sustituto |
| R3 | `Collectors.toList()` |
| R4 | Concatenación multilínea de cadenas (`^\s*\+ "`) |
| R5 | `Optional.get()` sin comprobar |

Se corre en `test-todo.sh` como **paso 4, bloqueante**. `check-arquitectura.sh` sigue siendo una
puerta aparte (6/6).

---

## 9. Deuda pagada (6e): 0 violaciones (06-12-2026)

`./scripts/check-java21.sh` → **0 violaciones, exit 0**. Las 56 se pagaron en una sola entrega
mecánica (**6e**) sin cambiar comportamiento: misma suite, **388 pruebas verdes** (238 núcleo + 72
persistencia + 78 API) antes y después.

| Regla | Cuántas | Qué se hizo | Dónde |
|---|---|---|---|
| **R2** `.get(0)` → `getFirst()` | **16** | `getFirst()` (Sequenced Collections). **No** se tocó `.get(1)`: en Java 21 no tiene sustituto y el verificador ya no lo marca | 8 archivos de prueba: `RegistrarUsuarioTest` 2, `SolicitarCodigoTest` 2, `UsuarioEstadoTest` 6, `UsuarioVerificacionTest` 2, `UsuarioEventosTest`, `UsuarioCorreoYContrasenaTest`, `UsuarioRegistroTest`, `UsuarioBajaTest` |
| **R4** concatenación → text block | **38** | Text block en las consultas (SQL/JPQL) y `formatted(...)` en los mensajes con valores interpolados; mismo texto byte a byte | **28 en producción** (`RepositorioCodigosJpa` 4, `ServicioHashArgon2id` 3, `SesionIniciada` 3, `UsuarioCreado` 3, `SolicitudInicio` 3, `SolicitudDeRegistro` 2, `SolicitudRegistro` 2, `Sesion` 2, `RepositorioSesionesJpa`, `CodigoAcceso`, `SolicitudDeVerificacion`, `SolicitudDeCodigo`, `SolicitudCodigo`, `DemasiadosIntentos`) + **10 en pruebas** (`VerificacionApiTest` 4, `MigracionTest` 3, `ErroresDelFrameworkTest`, `IntentoLoginRepositorioTest`, `CodigoRepositorioTest`) |
| **R5** `Optional.get()` → `orElseThrow()` | **2** | `orElseThrow()` sin argumentos (los dos ya venían comprobados con `isEmpty()`) | `SolicitarCodigo.java:104`, `IniciarSesion.java:106` |

> La medición anterior decía «29 pruebas / 9 producción»: el reparto real era **10 pruebas / 28
> producción** (las cadenas de los `toString` de los DTO también contaban). El total, 38, no cambió.

También se cerró el **aviso** (no era violación): los 2 `String.format` numéricos de formato fijo
(`%06d` del código, `%08x` de la traza) llevan ya `Locale.ROOT` (`GeneradorCodigoSeguro`,
`FiltroDeTraza`).

**A partir de aquí la regla se aplica sin deuda:** `test-todo.sh` corre `check-java21.sh` como
**paso 4 bloqueante**, así que una violación nueva pone la suite en rojo.

---

## 10. Dos matices que salieron en la revisión de 6e (06-12-2026)

| Matiz | Detalle |
|---|---|
| **El text block añade un `\n` final** | El SQL/JPQL resultante lleva un salto al final que antes no tenía. Es **inerte** (probado: la mutación que añade otro `\n` no tumba ninguna prueba y el SQL que llega a PostgreSQL es idéntico). Pero **no** es "idéntico byte a byte": es *el mismo SQL*. En mensajes de usuario **sí** importa: ahí se cierra con `\` para no arrastrar el salto |
| **`Locale.ROOT` sí cambia comportamiento** | Bajo un locale con dígitos no ASCII (`ar_EG`) `String.format` imprimía `٧٢٥١٧٠` y con `Locale.ROOT` imprime `416237`. Es una **corrección** (la traza debe ser ASCII), y con `es_MX` el resultado es idéntico. Queda así |
