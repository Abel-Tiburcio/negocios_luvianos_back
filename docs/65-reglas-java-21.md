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

Se corre junto con `check-arquitectura.sh` en `test-todo.sh`.

---

## 9. Deuda conocida (medida con el verificador, 06-12-2026)

`./scripts/check-java21.sh` → **56 violaciones**. No son bugs: es Java 8 escrito por costumbre.

| Regla | Cuántas | Dónde |
|---|---|---|
| **R2** `.get(0)` → `getFirst()` | **16** | casi todas en **pruebas** (`SolicitarCodigoTest`, `UsuarioEventosTest`, `RegistrarUsuarioTest`) |
| **R4** concatenación → text block | **38** | **29 en pruebas** + **9 en producción** (`RepositorioCodigosJpa` 4, `ServicioHashArgon2id` 3, `RepositorioSesionesJpa` 1, `CodigoAcceso` 1) |
| **R5** `Optional.get()` | **2** | producción: `SolicitarCodigo.java:104`, `IniciarSesion.java:106` (los dos **ya comprobados** con `isEmpty()`: no es bug, pero se moderniza a `orElseThrow`) |

**Se paga en una sola entrega mecánica (6e o 6d)**: no cambia comportamiento, así que la suite debe quedar
**igual de verde** (388) antes y después. Y a partir de ahí la regla se aplica sin deuda.

> Mientras exista deuda, `check-java21.sh` **no** se pone en `test-todo.sh` como bloqueante: sería un falso rojo
> permanente. Se añade el día que se pague.
