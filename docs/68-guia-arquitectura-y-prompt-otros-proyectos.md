# 68 — Arquitectura: las guías explicadas, lo que tenemos y el prompt para otros proyectos

> **Para leer de corrido, de principio a fin.** No es un resumen: es el documento que faltaba.
>
> Son cuatro partes y cada una responde una pregunta distinta:
>
> | Parte | Pregunta que responde |
> |---|---|
> | **I** | ¿Qué es cada arquitectura y en qué se diferencian? (explicado) |
> | **II** | ¿Qué tenemos nosotros y **está bien**? (revisión con evidencia) |
> | **III** | ¿Cómo queda de aquí en adelante? (estructura y reglas) |
> | **IV** | ¿Qué le doy al otro proyecto para que se base en este? (el prompt, explicado) |
>
> Todo está verificado contra el código de `services/identidad` (179 archivos, 17,801 líneas) y contra las
> fuentes originales de cada arquitectura, citadas al final.

---

# PARTE I · Las arquitecturas, una por una

## 1. El problema que todas intentan resolver

En 2005, Alistair Cockburn describió el problema con estas palabras (traducidas):

> Uno de los grandes dolores de cabeza de las aplicaciones ha sido la **infiltración de la lógica de negocio en
> el código de la interfaz**. Eso causa tres problemas: el sistema no se puede probar de forma automática porque
> parte de la lógica depende de detalles visuales que cambian; no se puede pasar de un uso humano a un uso por
> lotes; y no se puede dejar que **otro programa** maneje la aplicación.

Y añade el detalle más importante, el que explica por qué existen todas estas arquitecturas:

> El intento de solución repetido en muchas organizaciones es **crear una capa nueva**, prometiendo que esta vez
> sí, de verdad, no se meterá lógica de negocio en ella. Pero como **no hay ningún mecanismo que detecte cuándo se
> rompe la promesa**, unos años después la capa nueva está llena de lógica de negocio y el problema reaparece.

**De ahí sale la idea central de todo este documento:** una arquitectura no vale por cómo se dibuja, sino por
**si se puede comprobar**. Si nadie puede detectar la violación, la arquitectura se degrada sola. Por eso este
proyecto tiene verificadores (`check-arquitectura.sh`) y no solo un dibujo en la pared.

---

## 2. Capas (N-tier): el modelo clásico y el que se evita

**Cómo funciona:** la aplicación se apila en capas y cada una llama a la de abajo.

```
┌──────────────────────────────┐
│  Presentación (UI)           │
├──────────────────────────────┤
│  Lógica de negocio           │
├──────────────────────────────┤
│  Acceso a datos              │
├──────────────────────────────┤
│  Base de datos               │
└──────────────────────────────┘
      la flecha apunta hacia abajo
```

| Lo bueno | Lo malo |
|---|---|
| Conceptualmente simple | **Las dependencias apuntan a la base** |
| Todo el mundo la entiende | Probar la lógica exige la base |
| Suficiente para CRUD pequeño | Cambiar de base toca el negocio |
| | La lógica se filtra a la UI (el problema de Cockburn) |

**Cuándo sirve:** un formulario sobre una tabla, sin reglas. Un panel de administración. Un script.
**Cuándo no:** cuando hay reglas de negocio que deben sobrevivir a cambios de interfaz o de base — o sea, casi
siempre en un negocio real.

> **Este es el modelo que NO usamos.** Y no por moda: porque en un marketplace las reglas (quién puede comprar,
> cuándo se libera un cupo, cuándo vence un código) no pueden depender de que exista PostgreSQL.

---

## 3. Hexagonal (puertos y adaptadores) — Cockburn, 2005

**La idea en una frase:** la aplicación debe funcionar **sin interfaz y sin base de datos**; la interfaz y la base
se **enchufan** por los lados.

### 3.1 Qué es un puerto y qué es un adaptador

| Concepto | Qué es | En Java |
|---|---|---|
| **Puerto** | Una **interfaz** que declara lo que la aplicación necesita o lo que ofrece | `interface RepositorioUsuarios` |
| **Adaptador** | Una **clase** que implementa ese puerto con una tecnología concreta | `class RepositorioUsuariosJpa implements RepositorioUsuarios` |
| **Puerto de entrada** (primario) | Lo que **mueve** la aplicación desde fuera: HTTP, un bot, un CLI, una prueba | el controlador REST |
| **Puerto de salida** (secundario) | Lo que la aplicación **necesita** de fuera: base, correo, reloj, pagos | `RepositorioUsuarios`, `EnviadorCodigo`, `Reloj` |

La palabra "hexágono" es puramente visual: Cockburn dibujó seis lados para dejar claro que **no importa cuántos
lados haya**. Podrían ser cuatro o veinte. Lo que importa es que todo entra y sale por un puerto.

### 3.2 Cómo se ve esto en nuestro código (real, no de ejemplo)

| Puerto (interfaz, en `application/port/`) | Adaptador (clase, en `adapter/out/`) | Tecnología |
|---|---|---|
| `RepositorioUsuarios` | `RepositorioUsuariosJpa` | PostgreSQL + JPA |
| `RepositorioSesiones` | `RepositorioSesionesJpa` | PostgreSQL + JPA |
| `RepositorioCodigos` | `RepositorioCodigosJpa` | PostgreSQL + JPA |
| `ServicioHash` | `ServicioHashArgon2id` | Argon2id |
| `EnviadorCodigo` | `EnviadorCodigoDeDesarrollo` | consola (mañana Resend) |
| `Reloj` | `RelojDelSistema` | reloj del sistema |
| `GeneradorId` | `GeneradorUuid` | UUID |
| `Transaccion` | `TransaccionDeSpring` | Spring |
| `PublicadorEventos` | `PublicadorDeEventosDeSpring` | eventos |

**La prueba de que funciona:** el día que el correo pase de "consola" a Resend, se escribe **otra clase** que
implemente `EnviadorCodigo`. **No se toca ni un archivo del núcleo.** Lo mismo con la base, con el reloj o con el
generador de identificadores.

### 3.3 Qué **no** significa hexagonal

| Malentendido | Realidad |
|---|---|
| "Hay que hacer un hexágono de seis lados" | El número de lados es decorativo |
| "No se pueden usar frameworks" | No pueden estar en el **núcleo**. En los adaptadores sí, y es lo correcto |
| "Cada clase necesita su interfaz" | Solo lo que **cruza** el borde. Las clases internas del dominio no necesitan interfaz |
| "Hay que poner interfaces a los casos de uso" | Solo cuando haya **una segunda puerta** (bot, CLI) o un decorador — si no, es una interfaz con una sola implementación y cero valor |

---

## 4. Clean Architecture — Martin, 2012

Martin escribió en el primer párrafo de su artículo que su dibujo es un **intento de unificar** varias ideas que
ya existían: hexagonal, onion, DCI y BCE. O sea: **Clean no compite con hexagonal; la contiene.**

### 4.1 La regla de dependencia (textual)

> *"The overriding rule that makes this architecture work is The Dependency Rule. This rule says that source code
> dependencies can only point inwards. Nothing in an inner circle can know anything at all about something in an
> outer circle."*

Traducido: **los imports solo pueden apuntar hacia adentro**. Nada de un círculo interior puede nombrar algo de
un círculo exterior. Ni clases, ni funciones, ni variables — **ni formatos de datos**.

### 4.2 Los cuatro círculos, y cómo se llaman aquí

| Clean Architecture | Nombre en este proyecto | Qué contiene |
|---|---|---|
| **Entities** | `domain/` | Reglas del negocio que no cambian si cambia la app |
| **Use Cases** | `application/` | Orquesta: "registrar un usuario" = pedir, validar, guardar, avisar |
| **Interface Adapters** | `adapter/in/rest/`, `adapter/out/persistencia/` | Traduce entre el mundo y el núcleo |
| **Frameworks & Drivers** | Spring, JPA, PostgreSQL, Tomcat | Herramientas, no arquitectura |

**La consecuencia práctica más útil:** el dominio **no puede** conocer el formato de la base. Por eso
`Usuario` (con reglas) y `UsuarioJpa` (con columnas) son clases distintas, y hay un mapeador entre ellas.

### 4.3 Un detalle fino que casi nadie respeta

> *"data formats used in an outer circle should not be used by an inner circle"*

Esto es lo que hace ilegal que un tipo del dominio se llame `DatosPersistidosUsuario` — aunque no tenga ni una
anotación de JPA. **El nombre es el formato de un círculo exterior dentro del interior.** De ahí la decisión 188
de este proyecto (más adelante, en la Parte II).

---

## 5. Onion (cebolla) — Palermo, 2008

Lo mismo que Clean, con nombre de cocina y anillos: **Domain Model** en el centro, luego **Domain Services**,
**Application Services**, y fuera **Infrastructure**. Aporta un matiz que sí usamos: separa *servicios de dominio*
(reglas que no caben en una entidad) de *servicios de aplicación* (orquestación).

En este proyecto: `domain/politica/` (reglas como `LimiteDeEnvios`) hace de servicio de dominio, y
`application/caso/` es la capa de aplicación.

---

## 6. DDD táctico: el nivel del modelo (nivel 4)

No es una arquitectura de carpetas: es **cómo se modela**. Los cuatro conceptos que se usan aquí:

| Concepto | Qué es | En el código |
|---|---|---|
| **Agregado** | El objeto que protege las reglas y es la puerta de entrada a un grupo de datos | `Usuario` (nada modifica su estado sin pasar por sus métodos: `suspender(motivo)`, `verificarCorreo(...)`) |
| **Objeto de valor** | Un valor inmutable con reglas propias; dos con el mismo contenido son iguales | `Correo`, `Telefono`, `Dinero`, `Contrasena`, `NombrePersona` |
| **Evento de dominio** | "Algo pasó" (en pasado) | `UsuarioRegistrado`, `CorreoVerificado` |
| **Repositorio** | La ilusión de una colección en memoria; por debajo hay base | `RepositorioUsuarios` (puerto) |

**Por qué importa:** un `Usuario` con setters es un saco de datos; cualquiera puede ponerlo en un estado
imposible. Un `Usuario` con métodos y validaciones **no se puede dejar inválido** — y eso es lo que hace que las
405 pruebas sirvan de algo.

---

## 7. Microservicios y monolito modular: el eje que se confunde

| | Qué decide | En este proyecto |
|---|---|---|
| **Hexagonal / Clean** | Cómo se organiza **dentro** de un servicio | Sí, en cada servicio |
| **Microservicios / monolito modular** | **Cuántos despliegues** hay | Microservicios desde el día 1 (decisión 96) |

**Son ejes ortogonales.** Un microservicio puede ser un desastre en capas; un monolito puede ser hexagonal
perfecto. Y no se elige uno "en vez de" el otro.

**Monolito modular** = un solo despliegue, pero con módulos separados y verificados (Spring Modulith). Se usa
cuando los servicios comparten demasiado como para separarlos, pero se quiere orden. **Hoy no lo necesitamos**:
`identidad` es un solo contexto y se despliega solo.

---

## 8. Eventos y outbox (lo que viene)

Un evento de dominio dice *qué pasó*, no *qué hacer*. Con microservicios aparece el problema: si guardo el
usuario y Publico el evento, y falla el envío, ¿quedó registrado o no?

**Patrón outbox** (previsto, no implementado): el evento se guarda **en la misma transacción** en una tabla
`outbox`; un proceso aparte lo publica y lo marca como enviado. Así "guardar" y "avisar" no pueden quedar
desincronizados. Está en la lista de deudas (decisión 145).

---

## 9. Tabla comparativa final

| | Capas | Hexagonal | Clean / Onion | DDD táctico | Microservicios |
|---|---|---|---|---|---|
| **Resuelve** | ordenar | cambiar base/UI sin tocar negocio | hacia dónde apuntan los imports | que el modelo no sea un saco de datos | escalar equipos y despliegues |
| **Unidad** | capa | puerto | círculo | agregado | servicio |
| **Falla cuando** | la lógica se filtra | los puertos son de 40 métodos | nadie vigila la regla | hay setters por todos lados | se separa antes de tener límites claros |
| **Aquí** | ❌ | ✅ | ✅ | ✅ ligero | ✅ |

## 10. Las tres confusiones que hay que desarmar

1. **"Hexagonal y Clean compiten."** No: Clean **unifica** hexagonal + onion + DCI + BCE. Misma regla, distinto
   dibujo y distinto vocabulario.
2. **"Con microservicios ya no hace falta hexagonal."** Ejes distintos. Uno habla de despliegue, el otro de orden
   interno.
3. **"Hexagonal prohíbe frameworks."** Prohíbe que el **núcleo** dependa de ellos.

---

# PARTE II · Lo que tenemos, revisado

## 11. Los cinco niveles, con veredicto

| Nivel | Decisión tomada | Veredicto |
|---|---|---|
| **1 · Sistema** | Microservicios desde el día 1: gateway, identidad, catálogo, pedidos, envíos, pagos, notificaciones, admin | ✅ correcto para el objetivo (decisión 96) |
| **2 · Servicio** | Hexagonal: núcleo (`domain` + `application`) y adaptadores alrededor | ✅ correcto |
| **3 · Dependencia** | Solo hacia adentro; **10 reglas** verificadas por script (modo `--estricto`) | ✅ **verificado, no supuesto** |
| **4 · Modelo** | DDD táctico ligero: `Usuario` como agregado, objetos de valor, eventos | ✅ correcto |
| **5 · Empaquetado** | Por capa… pero `persistencia` mezcla cuatro roles y hay dos fugas | ❌ **aquí está el problema** |

**Ese es el veredicto completo, y es el que hay que entender:** la arquitectura está bien elegida y bien
respetada en las dependencias. Lo que está mal es **cómo se agrupan y se nombran los archivos** dentro de un
adaptador, y dos cosas que llevan vocabulario de base de datos al dominio.

## 12. La evidencia de que la arquitectura está bien

No es opinión: son comandos que se pueden volver a correr.

| Comprobación | Comando | Resultado real |
|---|---|---|
| Cero imports del borde en el núcleo | `grep -rl "adapter\." domain/ application/` | **vacío** |
| Cero frameworks en el dominio | `grep -rn "@Entity\|org.springframework\|jakarta.persistence" domain/` | **vacío** |
| Reglas de dependencia | `./scripts/check-arquitectura.sh` | **6/6, exit 0** |
| Entidad ≠ agregado | `domain/Usuario.java` vs `adapter/out/persistencia/UsuarioJpa.java` | dos clases distintas, decisión 97 |
| Puertos estrechos | `application/port/RepositorioUsuarios.java` | **6 métodos**, no 30 (decisión 180) |
| Transacciones solo en el borde | `grep -rn "@Transactional" application/ domain/` | **0** |
| Todo lo anterior, en cada cambio | `./scripts/test-todo.sh` | **405 pruebas verdes** |

## 13. Los defectos, con número y con línea

### 13.1 `adapter/out/persistencia`: cuatro roles en una carpeta

**13 archivos, 1,801 líneas** — el paquete más grande y el más heterogéneo del servicio:

| Rol | Archivos | Qué es | Anotación |
|---|---|---|---|
| **Entidad JPA** | `UsuarioJpa`, `SesionJpa`, `CodigoAccesoJpa`, `IntentoLoginJpa` | la fila | `@Entity`, `@Column`, `@Version` |
| **Mapeador** | `MapeadorUsuario`, `MapeadorSesion`, `MapeadorCodigoAcceso`, `MapeadorIntentoLogin` | dominio ⇄ fila | ninguna |
| **Repositorio** | `RepositorioUsuariosJpa`, `RepositorioSesionesJpa`, `RepositorioCodigosJpa`, `RepositorioIntentosLoginJpa` | implementa el puerto | `@Repository`, `@Transactional` |
| **Utilidad** | `VersionesOptimistas` | apoyo | — |

**El defecto concreto que hace ilegible el paquete:**

```java
UsuarioJpa              // ← es una FILA      (@Entity)
RepositorioUsuariosJpa  // ← es un REPOSITORIO (@Repository)
```

**Mismo sufijo, roles opuestos.** Al leer un `import`, el nombre no dice qué es. En una revisión, esa ambigüedad
es la diferencia entre detectar un error y no verlo.

**Y el efecto secundario:** al estar juntos, cualquier clase del paquete puede usar cualquiera. Los límites
existen en la cabeza del que lo escribió, no en el código.

### 13.2 `DatosPersistidosUsuario` dentro de `domain/` (fuga semántica)

```java
// domain/DatosPersistidosUsuario.java
/** Todo el estado de un Usuario tal como está guardado en la base … */
```

- **No** tiene `@Entity`: el verificador no lo detecta, y sin embargo **es una fuga**. El núcleo está hablando el
  idioma del adaptador (el punto 4.3 de los círculos de Clean).
- **No se puede simplemente mover** a `application/`: `Usuario.reconstruir(...)` lo recibe, y entonces `domain`
  tendría que importar hacia afuera → **violaría la regla de dependencia**. Es el caso donde la solución fácil
  rompe la arquitectura.
- **Solución:** el concepto que el dominio necesita **no es "datos persistidos"**: es **una instantánea de su
  estado**. Se queda en el dominio, se llama `domain/instantanea/EstadoDelUsuario` y se redocumenta. Conserva el
  motivo original (evitar 25 parámetros posicionales que se confunden entre sí) sin vocabulario de base de datos.

### 13.3 Dos ubicaciones por costumbre

| Archivo | Está en | Debería estar en | Por qué |
|---|---|---|---|
| `Enmascarador` | `application/dto` | `application/soporte` | Enmascarar correo/teléfono/IP es **presentación** (para los logs), no caso de uso |
| `HuellaDeToken` | `application/caso` | `application/soporte` | Es una política criptográfica (SHA-256), no un caso de uso |
| `AplicacionIdentidad`, `ConfiguracionDeCasosDeUso` | raíz de `adapter/` | `bootstrap/` | Son arranque y cableado; al leerlas parece que la aplicación *es* un adaptador |

## 14. Veredicto

| Aspecto | Estado |
|---|---|
| Elección de arquitectura (hexagonal + regla de Clean) | ✅ correcta |
| Cumplimiento de la regla de dependencia | ✅ **verificado en cada ejecución** |
| Modelo de dominio (agregado, valores, eventos) | ✅ correcto y probado |
| Nombres | ❌ `Jpa` significa dos cosas |
| Agrupación de archivos en el adaptador | ❌ 4 roles en una carpeta |
| Vocabulario del dominio | ❌ una fuga (`DatosPersistidosUsuario`) |

**Frase para recordar:** *la arquitectura está bien; el empaquetado y los nombres no.*

---

# PARTE III · Cómo queda

## 15. Estructura objetivo

```
mx.rutaluvianos.identidad
├── AplicacionIdentidad.java          ← ARRANQUE (@SpringBootApplication): va en la RAÍZ
├── bootstrap/                        ← cableado (NO es un adaptador)
│   └── ConfiguracionDeCasosDeUso.java
├── domain/                           ← Java puro. Cero frameworks
│   ├── modelo/                       Usuario · Sesion · CodigoAcceso        (agregados)
│   ├── valor/                        Correo · Telefono · Dinero · NombrePersona · Contrasena · …Id
│   ├── estado/                       EstadoUsuario · NivelConfianza · TipoCodigo
│   ├── politica/                     LimiteDeEnvios · LimiteDeIntentos · UmbralNivel
│   ├── instantanea/                  EstadoDelUsuario   ← antes «DatosPersistidosUsuario»
│   ├── error/                        26 excepciones de negocio
│   └── evento/                       UsuarioRegistrado · CorreoVerificado …
├── application/                      ← casos de uso: orquestan, no deciden reglas
│   ├── port/salida/                  RepositorioUsuarios · Reloj · ServicioHash · Transaccion …
│   ├── port/entrada/                 (cuando exista el bot)
│   ├── caso/                         RegistrarUsuario · IniciarSesion · ServicioConsultarPerfil …
│   ├── dto/                          lo que cruza un puerto
│   └── soporte/                      HuellaDeToken · Enmascarador
└── adapter/                          ← tecnología: se puede cambiar
    ├── in/rest/                      controladores · dto/ · seguridad/
    └── out/
        ├── persistencia/
        │   ├── entidad/              UsuarioFila · SesionFila …        (@Entity)
        │   ├── mapeo/                MapeadorUsuario …
        │   ├── repositorio/          RepositorioUsuariosJpa …
        │   └── soporte/              VersionesOptimistas
        ├── seguridad/                Argon2id · generador de tokens
        ├── codigos/                  generación y envío de códigos
        ├── notificacion/             correo / SMS
        ├── eventos/                  publicador
        ├── identificadores/          UUID
        ├── tiempo/                   reloj
        └── transaccion/              transacciones
```

## 16. Las reglas que se vigilan

### 16.1 Dependencia

| Desde | Puede usar | Nunca |
|---|---|---|
| `domain` | solo el JDK | `application`, `adapter`, Spring, JPA, HTTP, SQL |
| `application` | `domain` | `adapter`, Spring, JPA |
| `adapter` | `application`, `domain` | otro adaptador ajeno |
| `bootstrap` | todo | — |

> `AplicacionIdentidad` se queda en la **raíz del paquete** (no en `bootstrap/`): Spring Boot arranca el
> *component scan* desde su paquete y, si se mueve a un subpaquete, deja de ver los adaptadores (decisión 190).

### 16.2 Nombres (la que faltaba)

| Tipo | Nombre | Ejemplo |
|---|---|---|
| Agregado / objeto de valor | nombre del negocio, sin sufijo | `Usuario`, `Correo` |
| **Entidad JPA (la fila)** | **`…Fila`** | `UsuarioFila` |
| Mapeador | `Mapeador…` | `MapeadorUsuario` |
| Adaptador de un puerto | `…Jpa`, `…Argon2id`, `…Resend` | `RepositorioUsuariosJpa` |
| Caso de uso | verbo | `RegistrarUsuario` |
| Puerto | sustantivo | `RepositorioUsuarios` |

**Regla dura:** nunca dos roles con el mismo sufijo, y nunca el nombre de una tabla o columna dentro de `domain/`.

## 17. El plan: seis pasos, con verde en cada uno

| Paso | Qué | Verde si |
|---|---|---|
| **0** | Añadir las reglas nuevas al verificador **en modo aviso** | pasa hoy y avisa de lo pendiente |
| **1** | `persistencia/` → `entidad/` · `mapeo/` · `repositorio/` · `soporte/` | 405 pruebas |
| **2** | Renombrar la entidad `*Jpa` → `*Fila` | 405 + gate de nombres |
| **3** | `DatosPersistidosUsuario` → `EstadoDelUsuario` | 405 |
| **4** | `domain/` → `modelo/` · `valor/` · `estado/` · `politica/` | 405 |
| **5** | Arranque y cableado → `bootstrap/` | arranca y responde salud |
| **6** | Reglas nuevas **bloqueantes** + sello + commit | todo |

**Criterio de hecho:** el **mismo número de pruebas** antes y después, **sin editar ninguna prueba**, y la misma
sonda HTTP. Un refactor que cambia una prueba para que pase no es un refactor.

---

# PARTE IV · El prompt para el otro proyecto

## 18. El prompt (copiar y pegar)

> Se copia entero. Los valores entre `⟨ ⟩` se reemplazan. Al final hay una variante para la app Flutter.

```text
Actúa como arquitecto de software senior con 15 años de experiencia, especializado en Java y en
arquitecturas hexagonales. Vas a dejar el proyecto ⟨TORTILLERÍAS / NOMBRE⟩ con la MISMA arquitectura y
la MISMA estructura de carpetas que el proyecto de referencia, sin inventar conceptos nuevos.

PROYECTO DE REFERENCIA (léelo antes de escribir nada)
- Repositorio: ⟨ruta o URL del proyecto de referencia⟩
- Documentos obligatorios: docs/67 (revisión de arquitectura), docs/68 (este documento),
  AGENTS.md (reglas), scripts/check-arquitectura.sh y scripts/check-java21.sh (verificadores).
- Estructura de referencia: services/⟨identidad⟩.

DECISIONES QUE YA ESTÁN TOMADAS (no las reabras, solo documéntalas si el proyecto difiere)
1. Sistema: ⟨microservicios desde el día 1 | monolito modular⟩.
2. Servicio: HEXAGONAL — núcleo (domain + application) y adaptadores alrededor.
3. Dependencia: regla de Clean — los imports solo apuntan hacia adentro.
4. Modelo: DDD táctico ligero — agregado + objetos de valor + eventos de dominio.
5. Empaquetado: por capa dentro de un contexto delimitado (no package-by-feature mientras haya un
   solo contexto).

ESTRUCTURA DE CARPETAS EXACTA (adáptala solo en el nombre del servicio)
⟨pegar aquí el árbol de la sección 15 de este documento, cambiando «identidad» por el nombre del servicio⟩

REGLAS DURAS (si una se incumple, la revisión se rechaza)
- domain/ es Java puro: PROHIBIDO Spring, JPA, HTTP, SQL, @Autowired, @Entity, lombok.
- application/ no conoce adapters ni frameworks. Depende solo de domain.
- Los adaptadores implementan puertos (interfaces) que viven en application/port/salida/.
- @Transactional SOLO en adapter/out/persistencia (el núcleo usa el puerto Transaccion).
- NO se extiende JpaRepository en el adaptador: el puerto declara lo que el negocio necesita (6
  métodos, no 30). Si hace falta, se usa una interfaz PRIVADA del adaptador.
- La entidad JPA se llama …Fila (UsuarioFila), NUNCA …Jpa: «Jpa» se reserva para el adaptador del
  puerto. Nunca dos roles con el mismo sufijo.
- Nada de vocabulario de base de datos en domain/: prohibido «tabla», «columna», «Persistid», «Row»
  en nombres o javadoc. Si el dominio necesita reconstruirse, se llama Estado⟨Agregado⟩ (instantánea).
- Java 21 obligatorio: prohibido concatenar cadenas ("… %s".formatted(x)); SQL/JPQL en text block
  ("""); switch con flechas y patrones; getFirst()/getLast(); .toList(); orElseThrow(); record para
  datos; nada de Lombok en el dominio.
- N+1 prohibido: toda relación @OneToMany/@ManyToOne trae una prueba que CUENTA consultas
  (getPrepareStatementCount); una pantalla se resuelve en 1–3 consultas; open-in-view: false.
- Una persona = un perfil. Terminología del negocio en el código (nunca «variante» si el negocio dice
  «artículo»).

REGLAS DE PROCESO
- Documento antes que código: toda pieza nueva se documenta (ficha de tabla, contrato del endpoint,
  reglas del dominio) antes de implementarse.
- Nada de código sin revisión: se entrega, otro agente revisa con lista de verificación y evidencia, y
  solo entonces se sella y se commitea.
- Si un documento contradice al código, PARA y repórtalo. No ajustes el documento para que cuadre ni
  inventes el código que falta.
- No inventes datos: lo que no esté verificado se marca «sin confirmar».

CUMPLIMIENTO OBLIGATORIO DE LA ARQUITECTURA
Esto NO puede quedar en «se me pasó» ni en «lo di por hecho». La arquitectura se demuestra con
comandos, no con afirmaciones.

A) AL EMPEZAR (antes de tocar un archivo) corre estos comandos y pega su salida en tu primer mensaje:
   1. find . -type d | sort                          (la forma real del árbol)
   2. grep -rl "adapter\." domain/ application/      (debe estar VACÍO)
   3. grep -rn "@Entity\|org.springframework\|jakarta.persistence\|java.sql\|@Autowired" domain/ application/
   4. grep -rn "@Transactional" application/ domain/  (debe estar VACÍO)
   5. ./scripts/check-arquitectura.sh                (si no existe, lo creas en el entregable 3)

B) AL TERMINAR (antes de decir que acabaste) corre los 10 y pega la salida TAL CUAL:

   #  Regla                                  Comando                                                     Esperado
   1  árbol real                             find . -type d | sort                                       coincide con la estructura pedida
   2  tamaño por paquete                     (archivos y líneas de domain, application y el adaptador)   con cifras, no impresiones
   3  cero imports del borde en el núcleo    grep -rl "adapter\." domain/ application/                   vacío
   4  cero frameworks en el núcleo           grep -rn "@Entity\|org.springframework\|jakarta.persistence\|java.sql" domain/ application/   vacío
   5  transacciones solo en el borde         grep -rn "@Transactional" application/ domain/               vacío
   6  entidades con nombre de fila           grep -rln "@Entity" adapter/                                 todas terminan en …Fila
   7  vocabulario limpio en el dominio       grep -rni "tabla\|columna\|persistid\|\bRow\b" domain/   vacío
   8  Java 21                                ./scripts/check-java21.sh                                   exit 0
   9  arquitectura                           ./scripts/check-arquitectura.sh                             exit 0
  10  pruebas                               ./scripts/test-todo.sh                                      mismo número que antes, 0 saltadas

C) TABLA DE CUMPLIMIENTO (obligatoria al final de CADA entrega; va en tu mensaje final y se guarda en
   docs/auditoria-arquitectura.md):

   | # | Regla | Comando | Salida (resumen real) | ✅/❌ | Si ❌: qué falta y en qué paso se arregla |
   |---|-------|---------|-----------------------|-------|------------------------------------------|
   | 1 | …     | …       | …                     | ✅    | —                                        |

   Reglas de la tabla:
   - Si una fila falta, la entrega está INCOMPLETA: no se revisa.
   - Una ✅ sin la salida real del comando no cuenta como ✅.
   - Una ❌ sin plan concreto (qué archivo, qué paso) no se acepta.
   - Si una regla no aplica al proyecto, se deja la fila y se explica por qué (no se borra).

D) REGLAS ANTI-OLVIDO (prohibiciones explícitas)
   - PROHIBIDO decir «se me pasó», «lo doy por hecho», «debería estar bien» o «creo que sí».
     Si no corriste el comando, escribes «NO VERIFICADO» y por qué. Nada más.
   - PROHIBIDO afirmar que una regla se cumple sin pegar la salida que lo demuestra.
   - Cada vez que muevas o renombres un archivo, vuelve a correr los puntos 3 a 7 antes de terminar:
     mover una clase puede romper una regla sin que nada deje de compilar.
   - Si al terminar queda alguna ❌, la entrega se declara INCOMPLETA (no «terminada con detalles»).
   - La arquitectura manda sobre la prisa: si no hay tiempo, se entrega menos funcionalidad,
     nunca menos cumplimiento.
   - Al empezar una sesión nueva, lo PRIMERO es leer docs/67 y docs/68 y correr el bloque A. Si no lo
     haces, no estás autorizado a escribir código.


ENTREGABLES (en este orden)
1. DIAGNÓSTICO del estado actual del proyecto: árbol real, número de archivos y líneas por paquete,
   y una lista de defectos con archivo:línea (paquete mezclado, sufijos repetidos, fugas de
   vocabulario, frameworks en el núcleo).
2. PROPUESTA de estructura objetivo (árbol completo) con la tabla de nombres y las reglas de
   dependencia, y qué se mueve de dónde a dónde.
3. VERIFICADORES: script(s) que comprueben las reglas (dependencia + nombres + Java 21), con las
   violaciones provocadas a propósito para demostrar que fallan.
4. MIGRACIÓN en pasos pequeños y mecánicos (uno por commit conceptual), cada uno con la suite verde.
   Nunca edites una prueba para que pase: si una prueba afirma el paquete anterior, se actualiza el
   import y el número total de pruebas queda igual.
5. RESUMEN final: pruebas antes/después, salida de los verificadores, y lista de lo que quedó
   pendiente con su motivo.

CRITERIOS DE ACEPTACIÓN (no se negocia)
- 0 imports de adapter en domain/ y application/ (demuéstralo con un comando).
- 0 anotaciones de framework en domain/ (demuéstralo con un comando).
- El script de arquitectura devuelve 0 y falla cuando se provoca una violación (demuéstralo).
- Las pruebas: el mismo número antes y después, 0 saltadas.
- La aplicación arranca y responde la misma sonda HTTP que antes (mismos códigos).
- Ningún secreto en el repositorio, en la terminal ni en el chat.

EMPIEZA ASÍ
1. Lee los documentos de referencia y muestra el árbol real del proyecto (no lo supongas).
2. Entrega el diagnóstico con archivo:línea y cifras.
3. Espera mi visto bueno antes de mover un solo archivo.
```

## 19. Qué hace cada parte del prompt (y por qué está así)

| Bloque | Por qué existe |
|---|---|
| **"Léelo antes de escribir nada"** | Sin esto, el agente empieza a mover archivos con una idea inventada de la arquitectura. El error más caro de todos |
| **"No las reabras, solo documéntalas si difiere"** | Evita la discusión eterna de "¿hexagonal o capas?" en cada sesión. Si el otro proyecto necesita otra cosa, se anota y se decide, no se improvisa |
| **Estructura exacta pegada** | Un agente sigue mucho mejor un árbol literal que una descripción. Y así los dos proyectos se ven iguales |
| **Reglas duras con el "por qué" implícito** | Cada línea evita un defecto real que ya nos costó una revisión: `@Transactional` fuera del adaptador, `JpaRepository` con 30 métodos, el sufijo `Jpa` para dos roles, el N+1 |
| **"La entidad se llama `…Fila`"** | Es la corrección concreta del defecto que abrió todo esto |
| **"Nada de vocabulario de base de datos en domain"** | Cierra la fuga que ningún verificador detecta (el caso `DatosPersistidosUsuario`) |
| **"Si un documento contradice al código, PARA"** | Es la instrucción que evita el peor fallo: que el agente "arregle" el documento para justificar lo que hizo |
| **Entregables numerados** | Obliga a un orden: diagnóstico → propuesta → verificadores → migración → resumen. Sin orden, el agente mueve archivos antes de entender |
| **"Provoca la violación para demostrar que falla"** | Un verificador que nunca falla no vigila. Ya pasó: una regla que no mordía dejaba la suite verde |
| **Criterios de aceptación medibles** | "Que quede bien" no se puede revisar. "0 imports de adapter, mismo número de pruebas, misma sonda HTTP" sí |
| **Cumplimiento obligatorio (A/B/C/D)** | Es el bloque que hace que la arquitectura **no dependa de la memoria del agente**. Sin comandos y sin tabla, "revisar la arquitectura" es una intención |
| **Tabla de cumplimiento** | Obliga a pegar la salida real de cada regla. Una palomita sin comando no cuenta: así no se puede decir "lo di por hecho" |
| **"Prohibido decir *se me pasó*"** | Nombra la excusa exacta y la prohíbe. Si no se verificó, se escribe «NO VERIFICADO» — que es información; una excusa no lo es |
| **"Re-corre 3–7 después de mover un archivo"** | El caso que de verdad falla: el código compila, pero la clase quedó en el paquete equivocado |
| **`docs/auditoria-arquitectura.md`** | La tabla queda escrita en el repo: la siguiente sesión ve la última auditoría sin preguntar |
| **"Si no hay tiempo, menos funcionalidad, nunca menos cumplimiento"** | Convierte la arquitectura en condición de entrega, no en un adorno para el final |
| **"Espera mi visto bueno antes de mover"** | Convierte al agente en arquitecto primero y albañil después. Sin esto, mueve 130 archivos y luego justifica |

## 20. Cómo saber si lo cumplió (checklist para revisar su trabajo)

**Antes de mirar nada más: pídele su tabla de cumplimiento.** Si no la trae, o trae palomitas sin la salida
del comando, la entrega está incompleta y no se revisa.

| # | Comprobación | Comando |
|---|---|---|
| 1 | **Trae la tabla de cumplimiento con salidas reales** | (pedirla; si falta, se devuelve) |
| 2 | Cero imports del borde en el núcleo | `grep -rl "adapter\." domain/ application/` → vacío |
| 3 | Cero frameworks en el dominio | `grep -rn "@Entity\|org.springframework\|jakarta.persistence" domain/` → vacío |
| 4 | El verificador muerde | provoca tú una violación: debe devolver **exit 1** |
| 5 | Nombres | `grep -rn "@Entity" adapter/` → todas terminan en `Fila` |
| 6 | Vocabulario | `grep -rni "tabla\|columna\|persistid" domain/` → vacío |
| 7 | Pruebas | el **mismo número** antes y después, **0 saltadas** |
| 8 | Comportamiento | la misma sonda HTTP con los mismos códigos |
| 9 | Secretos | `git grep -i "password\|secret\|api_key"` → nada real |
| 10 | El árbol | `find . -type d \| sort` coincide con la estructura pedida |
| 11 | El informe | trae diagnóstico con `archivo:línea`, no impresiones |

## 21. Variante para la app Flutter (si el otro proyecto es la app)

La app no es un servicio con puertos, pero **el mismo principio aplica**: la interfaz no decide reglas.

```text
Aplica la misma idea de arquitectura a la app Flutter, con esta estructura por funcionalidad:

lib/
├── main.dart
├── core/                  ← lo compartido, sin pantallas
│   ├── error/             fallas y cómo se muestran
│   ├── red/               cliente HTTP, interceptores, manejo de 401
│   ├── configuracion/     entornos, sin secretos en el código
│   └── tema/              colores, tipografía, tamaños
├── dominio/               ← reglas del negocio, Dart puro, SIN Flutter
│   ├── modelo/            Pedido, Articulo, Negocio  (inmutables, con reglas)
│   ├── repositorio/       interfaces (puertos): PedidoRepositorio
│   └── caso/              ConfirmarPedido, CalcularEnvio  (una clase por caso)
├── datos/                 ← implementaciones de los puertos
│   ├── remoto/            PedidoRemoto implements PedidoRepositorio (HTTP)
│   ├── local/             caché, preferencias
│   └── dto/               JSON ⇄ modelo (a mano, sin generadores mágicos)
└── ui/                    ← pantallas y widgets
    ├── pedidos/           pantalla + widgets + estado de ESA pantalla
    ├── catalogo/
    └── cuenta/

Reglas duras:
- dominio/ NO importa flutter/material.dart ni http. Si lo importa, no es dominio.
- La pantalla no calcula precios, envíos ni totales: pide el cálculo al servidor. La app NUNCA manda
  precios ni totales calculados (regla de la plataforma).
- El token se guarda en almacenamiento seguro (keychain/keystore), nunca en SharedPreferences ni en
  el código; no se imprime en logs (ni detrás de kDebugMode).
- Los errores del servidor se muestran por su código (CORREO_YA_REGISTRADO), no por el texto.
- Toda pantalla tiene sus 4 estados: cargando, vacío, error y datos.
- Imágenes: se suben ya reducidas (máx 1600 px, WebP) y sin EXIF.

CUMPLIMIENTO OBLIGATORIO (no se puede quedar en «se me pasó»)
- Al empezar: `find lib -type d | sort`, `grep -rl "package:flutter" lib/dominio/` (vacío),
  `grep -rln "http\|dio" lib/dominio/` (vacío).
- Al terminar, tabla con salida real de: dominio sin Flutter, dominio sin red, la UI no hace aritmética de
  dinero, token en almacenamiento seguro, nada de credenciales en logs, 4 estados por pantalla, imágenes
  reducidas sin EXIF, `flutter analyze` en 0 y `flutter test` con el mismo número de pruebas.
- Prohibido «se me pasó» / «debería estar bien»: si no se corrió, se escribe «NO VERIFICADO».
- Si mueves un archivo entre capas, vuelve a correr las dos primeras comprobaciones.
```

---

# PARTE V · Anexos

## 22. Comandos de verificación (para copiar)

```bash
# 1) La forma real del árbol
find . -type d | sort

# 2) Tamaño real por paquete (el argumento, no la impresión)
for d in domain application/port application/caso adapter/out/persistencia; do
  n=$(find $d -maxdepth 1 -name '*.java' 2>/dev/null | wc -l | tr -d ' ')
  l=$(cat $(find $d -maxdepth 1 -name '*.java' 2>/dev/null) 2>/dev/null | wc -l | tr -d ' ')
  echo "$d: $n archivos, $l líneas"
done

# 3) La regla de dependencia (debe salir vacío)
grep -rl "adapter\." domain/ application/
grep -rn "@Entity\|org.springframework\|jakarta.persistence" domain/ application/

# 4) Los verificadores del proyecto
./scripts/check-arquitectura.sh --estricto   # 10 reglas
./scripts/check-java21.sh            # 5 reglas
./scripts/test-todo.sh               # 406 pruebas
```

## 23. Referencias (verificadas, no de memoria)

| Fuente | Qué aporta |
|---|---|
| Cockburn, *Hexagonal Architecture*, **2005** — `alistair.cockburn.us/hexagonal-architecture` | Definición original; el problema de la lógica que se filtra a la UI y la falta de mecanismo que detecte la violación |
| Martin, *The Clean Architecture*, **2012** — `blog.cleancoder.com` | La **regla de dependencia**; unifica hexagonal, onion, DCI y BCE; los cuatro círculos |
| Palermo, *Onion Architecture*, 2008 | Anillos; separación entre servicios de dominio y de aplicación |
| Drotbohm, *Architecturally evident code with jMolecules*, 2021 | Que la arquitectura se **vea** en el código |
| Spring Modulith, *Fundamentals* | Verificación estructural de módulos (cuando haya varios) |
| Evans, *Domain-Driven Design*, 2003 | Agregados, objetos de valor, repositorios, eventos |

## 24. Glosario mínimo

| Término | Qué es |
|---|---|
| **Puerto** | Interfaz que declara lo que la aplicación necesita u ofrece |
| **Adaptador** | Clase que implementa un puerto con una tecnología concreta |
| **Núcleo** | `domain` + `application`: lo que no sabe de tecnologías |
| **Borde** | `adapter`: lo que sí sabe (HTTP, SQL, correo) |
| **Agregado** | Objeto que protege las reglas de un grupo de datos y es su única puerta |
| **Objeto de valor** | Valor inmutable con reglas; igual por contenido |
| **Fuga semántica** | Un tipo del núcleo con nombre o documentación del borde |
| **N+1** | Una consulta para la lista y una más por cada elemento |
| **Outbox** | Guardar el evento en la misma transacción para publicarlo después, sin desincronizar |
