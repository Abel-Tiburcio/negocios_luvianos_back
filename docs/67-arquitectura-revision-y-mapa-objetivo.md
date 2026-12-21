# 67 — Revisión de arquitectura: qué usamos, qué está mal y cómo queda de aquí en adelante

> Revisión hecha con el código delante (`services/identidad`, 179 archivos, 17,801 líneas) y contra las
> fuentes originales de cada arquitectura, no de memoria.
>
> **Veredicto corto:** la arquitectura elegida es la correcta (hexagonal con regla de dependencia de Clean).
> Lo que está mal es **el empaquetado dentro de un adaptador** (`persistencia` mezcla cuatro cosas) y **dos
> fugas** que llevan vocabulario de base de datos al dominio. Nada de eso exige rehacer la arquitectura:
> exige mover archivos y poner reglas que lo vigilen.

---

## 1. Las arquitecturas que existen (y en qué se diferencian de verdad)

| Arquitectura | Autor / año | Idea central | Cómo se ve |
|---|---|---|---|
| **Capas (N-tier)** | clásica (Petstore, J2EE) | UI → lógica → datos | Cajas apiladas; **la dependencia apunta a la base** |
| **Hexagonal (puertos y adaptadores)** | Alistair Cockburn, **2005** | La aplicación funciona **sin UI y sin base**; los adaptadores se enchufan | Hexágono con puertos a los lados |
| **Clean Architecture** | Robert C. Martin, **2012** | **Regla de dependencia**: el código solo apunta hacia adentro | Círculos concéntricos |
| **Onion** | Jeffrey Palermo, **2008** | Lo mismo que Clean, con nombres de cebolla | Anillos |
| **Microservicios / monolito modular** | – | **Eje distinto:** cómo se despliega, no cómo se organiza dentro | Servicios separados |

**Cockburn, textual (2005):** *"Create your application to work without either a UI or a database so you can
run automated regression-tests against the application, work when the database becomes unavailable…"* — o
sea, el objetivo **no** es dibujar un hexágono: es poder probar y cambiar la base sin tocar el negocio.

**Martin, textual (2012):** *"The overriding rule that makes this architecture work is The Dependency Rule.
This rule says that source code dependencies can only point inwards. Nothing in an inner circle can know
anything at all about something in an outer circle."*

### Y aquí está la confusión más común (que conviene dejar escrita)

| Confusión | Realidad |
|---|---|
| "Hexagonal y Clean son arquitecturas distintas que compiten" | **Misma regla, distinto dibujo y distinto vocabulario.** Clean es un intento explícito de unificar hexagonal + onion + DCI + BCE (lo dice Martin en el primer párrafo del artículo) |
| "Si uso microservicios ya no necesito hexagonal" | Son **ejes distintos**: microservicios dice *cuántos despliegues*; hexagonal dice *cómo se organiza dentro de cada uno*. Un microservicio puede ser un desastre en capas |
| "Hexagonal prohíbe usar frameworks" | No: prohíbe que el **núcleo** dependa de ellos. Spring, JPA y PostgreSQL viven en los adaptadores, y está bien |

---

## 2. Qué usamos nosotros, nivel por nivel

Esto es lo que hay que tener claro: **no hay "una" arquitectura**, hay decisiones en cinco niveles.

| Nivel | Decisión tomada | Dónde está escrito |
|---|---|---|
| **1. Sistema** | **Microservicios desde el día 1** (gateway, identidad, catálogo, pedidos…) | decisión 96 |
| **2. Servicio** | **Hexagonal**: núcleo (`domain` + `application`) y adaptadores alrededor | decisión 97, `docs/40` |
| **3. Dependencia** | **Regla de Clean**: solo hacia adentro; nada de Spring/JPA/HTTP en el núcleo | `scripts/check-arquitectura.sh` (**10 reglas**, modo `--estricto`) |
| **4. Modelo** | **DDD táctico ligero**: agregado (`Usuario`) + objetos de valor (`Correo`, `Telefono`, `Dinero`) + eventos de dominio | `docs/50` |
| **5. Empaquetado** | **Por capa dentro de un contexto delimitado** (un solo `identidad`) | este documento |

**Por qué el nivel 5 así y no "por funcionalidad" (package-by-feature):** el empaquetado por funcionalidad sirve
cuando un servicio tiene **varios módulos** (facturación, inventario, envíos…) y quieres que cada uno tenga su
propia puerta. `identidad` es **un** contexto; partir `usuario` en su propia carpeta solo añadiría un nivel de
anidamiento. Cuando el servicio crezca a varios módulos, la herramienta es **Spring Modulith**, que además
**verifica** que un módulo no toque las tripas de otro. Hoy no hace falta; queda anotado.

---

## 3. El problema que viste: `adapter/out/persistencia`

Tienes razón, y no es cosmético. **13 archivos, 1,801 líneas, cuatro responsabilidades distintas en la misma
carpeta plana:**

| Rol | Archivos | Qué es |
|---|---|---|
| **Entidad JPA** (la fila) | `UsuarioJpa`, `SesionJpa`, `CodigoAccesoJpa`, `IntentoLoginJpa` | Mapa de columnas. `@Entity`, `@Column`, `@Version` |
| **Mapeador** (traductor) | `MapeadorUsuario`, `MapeadorSesion`, `MapeadorCodigoAcceso`, `MapeadorIntentoLogin` | Dominio ⇄ fila |
| **Adaptador de repositorio** (implementa el puerto) | `RepositorioUsuariosJpa`, `RepositorioSesionesJpa`, `RepositorioCodigosJpa`, `RepositorioIntentosLoginJpa` | `em.persist`/`merge`/`find`, `@Transactional`, traduce errores |
| **Utilidad** | `VersionesOptimistas` | Apoyo al bloqueo optimista |

### Los tres defectos concretos

**1. El sufijo `Jpa` significa dos cosas distintas.** Este es el que duele al leer:

```java
UsuarioJpa            // ← es una FILA (entidad). Lleva @Entity
RepositorioUsuariosJpa // ← es un REPOSITORIO (adaptador). Lleva @Repository
```

Mismo sufijo, roles opuestos. Al ver `AlgoJpa` en un `import` **no se sabe qué es**. En una revisión, esa
ambigüedad es la diferencia entre detectar un error y no verlo.

**2. Cuatro roles en el mismo paquete = nadie ve los límites.** La entidad solo debería ser tocada por su
mapeador y su repositorio; el mapeador, por el repositorio. Al estar juntos, **cualquier clase del paquete puede
usar cualquiera**, y no hay forma de vigilarlo.

**3. Es el paquete más grande del servicio** (1,801 de ~6,300 líneas del adaptador). Cuando un paquete es el más
grande y el más heterogéneo, es donde se acumulan los atajos.

### Cómo queda (esto no cambia la arquitectura: la hace visible)

```
adapter/out/persistencia/
├── entidad/        UsuarioJpa, SesionJpa, CodigoAccesoJpa, IntentoLoginJpa   (@Entity, solo columnas)
├── mapeo/          MapeadorUsuario, MapeadorSesion, …                        (dominio ⇄ fila)
├── repositorio/    RepositorioUsuariosJpa, …                                 (implementan los puertos)
└── soporte/        VersionesOptimistas                                       (apoyo)
```

Y además: renombrar las entidades para que el nombre diga qué son. **`UsuarioFila`** (o `UsuarioEntity`) en vez de
`UsuarioJpa`. El repositorio conserva `…Jpa` porque **sí** es el adaptador de JPA.

---

## 4. Otras dos fugas que encontré (estas sí son de diseño, no de orden)

### 4.1 `DatosPersistidosUsuario` vive en `domain/` y habla de base de datos

```java
// domain/DatosPersistidosUsuario.java
/** Todo el estado de un Usuario tal como está guardado en la base (decisión 142) … */
```

El dominio tiene un tipo cuyo **nombre y documentación** dicen "guardado en la base". No tiene `@Entity` (el
verificador no lo detecta), pero **es una fuga semántica**: el núcleo está hablando el idioma del adaptador.

**Y hay un detalle que obliga a pensarlo bien:** `Usuario.reconstruir(...)` lo recibe. Si el record se mueve a
`application/`, el dominio tendría que importar hacia afuera → **violación de la regla de dependencia**. Así que
no se puede simplemente mover.

**Solución correcta:** el concepto que el dominio necesita **no es "datos persistidos", es "una instantánea del
estado del usuario"**. Se queda en el dominio pero se renombra y se redocumenta:

```
domain/instantanea/EstadoDelUsuario.java      ← 25 campos con nombre; el adaptador lo construye
domain/Usuario.java  →  Usuario.reconstruir(EstadoDelUsuario estado)
```

Mismo código, misma seguridad (nada de 25 posicionales), **sin vocabulario de base de datos** en el núcleo.

### 4.2 `Enmascarador` está en `application/dto`

Enmascarar correo/teléfono/IP para los registros es una **política de presentación**, no del caso de uso.
Hoy está en `application/dto` porque lo usan los `toString()` de los DTO. Se mueve a
`application/soporte/Enmascarador` (o se queda, pero **sabiendo** que es presentación). Está en la lista de
"aceptable con nota", no es urgente.

### 4.3 `AplicacionIdentidad` y `ConfiguracionDeCasosDeUso` están en la raíz de `adapter/`

Son **arranque y cableado**, no un adaptador. Deberían estar en `bootstrap/` (o en la raíz del paquete). Menor,
pero al leer `adapter/AplicacionIdentidad` parece que la aplicación *es* un adaptador.

---

## 5. Lo que está bien (y conviene no tocar)

En una revisión honesta esto también se dice:

| Bien | Evidencia |
|---|---|
| **Cero fugas reales de dependencia** | `grep` de `adapter.` en `domain/` y `application/`: **0 resultados** |
| **Dominio sin frameworks** | 0 `@Entity`, 0 Spring, 0 JPA en `domain/` y `application/`; lo vigila `check-arquitectura.sh` (10 reglas) |
| **Entidad separada del agregado** | `Usuario` (reglas) ≠ `UsuarioJpa` (columnas) — decisión 97, la correcta |
| **Puertos estrechos** | 6 métodos en `RepositorioUsuarios`, no 30 (decisión 180) |
| **Mapeo explícito** | `aFila`/`aDominio` a mano, no reflexión: el revisor ve cada campo |
| **Transacciones en el borde** | `@Transactional` solo en el adaptador; el núcleo usa el puerto `Transaccion` |
| **Errores de negocio en el dominio** | `domain/error/` con 26 excepciones; la traducción a HTTP vive en el borde |

**La arquitectura está bien. El desorden está en cómo se agrupan los archivos dentro de un adaptador.**

---

## 6. Estructura objetivo (completa)

```
mx.rutaluvianos.identidad
│
├── AplicacionIdentidad.java         ← ARRANQUE (@SpringBootApplication): va en la RAÍZ
├── bootstrap/                       ← cableado (no es un adaptador)
│   └── ConfiguracionDeCasosDeUso.java
│
├── domain/                          ← NÚCLEO · reglas del negocio · Java puro
│   ├── modelo/                      Usuario, Sesion, CodigoAcceso        (agregados)
│   ├── valor/                       Correo, Telefono, Dinero, NombrePersona,
│   │                                Contrasena, UsuarioId, SesionId, CodigoId
│   ├── estado/                      EstadoUsuario, NivelConfianza, TipoCodigo
│   ├── politica/                    LimiteDeEnvios, LimiteDeIntentos, UmbralNivel
│   ├── instantanea/                 EstadoDelUsuario   (antes DatosPersistidosUsuario)
│   ├── error/                       26 excepciones de negocio
│   └── evento/                      UsuarioRegistrado, CorreoVerificado, …
│
├── application/                     ← NÚCLEO · casos de uso · orquesta, no decide reglas
│   ├── port/                        los puertos (interfaces) — 13
│   │   ├── entrada/                 (cuando exista el bot: IniciarSesion, ConsultarPerfil…)
│   │   └── salida/                  RepositorioUsuarios, Reloj, ServicioHash, Transaccion…
│   ├── caso/                        RegistrarUsuario, IniciarSesion, ServicioConsultarPerfil…
│   ├── dto/                         los datos que cruzan el puerto
│   └── soporte/                     HuellaDeToken, Enmascarador
│
└── adapter/                         ← BORDE · tecnología
    ├── in/rest/
    │   ├── UsuarioControlador, SesionControlador, PerfilControlador…
    │   ├── dto/                     JSON de entrada y salida
    │   ├── seguridad/               ConfiguracionDeSeguridad, IdentidadDelToken  (FiltroDeToken se retiró en 7b-1)
    │   └── ManejoDeErrores
    └── out/
        ├── persistencia/
        │   ├── entidad/             UsuarioFila, SesionFila…   (antes *Jpa)
        │   ├── mapeo/               MapeadorUsuario…
        │   ├── repositorio/         RepositorioUsuariosJpa…
        │   └── soporte/             VersionesOptimistas
        ├── codigos/                 generador y enviador de códigos
        ├── notificacion/            correo/SMS
        ├── seguridad/               Argon2id, EmisorDeTokensJwt, GeneradorRefrescoSeguro
        ├── eventos/                 publicación de eventos
        ├── identificadores/         generación de UUID
        ├── tiempo/                    reloj
        └── transaccion/              transacciones
```

### Las reglas de dependencia (las que se vigilan)

| Desde | Puede depender de | **Nunca** de |
|---|---|---|
| `domain` | nada (solo JDK) | `application`, `adapter`, Spring, JPA |
| `application` | `domain` | `adapter`, Spring, JPA |
| `adapter` | `application`, `domain` | otro adaptador que no sea de su mismo tipo |
| `bootstrap` | todo | – |

> **Ojo (decisión 190):** `AplicacionIdentidad` **no** va en `bootstrap/`. Spring Boot busca la configuración y
> arranca el *component scan* en el paquete de la clase `@SpringBootApplication`; si se mueve a un subpaquete deja
> de ver los adaptadores y las pruebas `@WebMvcTest` fallan. La clase de arranque se queda en la **raíz**.

Y una regla de nombres, que es la que faltaba:

| Tipo | Sufijo / prefijo | Ejemplo |
|---|---|---|
| Agregado / objeto de valor | ninguno (nombre del negocio) | `Usuario`, `Correo` |
| Entidad JPA | **`Fila`** (o `Entity`) | `UsuarioFila` |
| Mapeador | `Mapeador…` | `MapeadorUsuario` |
| Adaptador de puerto | `…Jpa`, `…Argon2id`, `…Resend` | `RepositorioUsuariosJpa` |
| Caso de uso | verbo | `RegistrarUsuario` |
| Puerto | sustantivo | `RepositorioUsuarios` |

---

## 7. Plan de migración (mecánico, con verde en cada paso)

Nada de "refactor grande". Seis pasos, cada uno con su verificación:

| Paso | Qué | Cómo se comprueba que quedó bien |
|---|---|---|
| **0** | Actualizar `check-arquitectura.sh` con las reglas nuevas (nombres y subpaquetes) **en modo aviso** | El script pasa hoy y avisa de lo que falta |
| **1** | `persistencia/` → `entidad/`, `mapeo/`, `repositorio/`, `soporte/` | 405 pruebas verdes; `git diff` solo mueve imports |
| **2** | Renombrar `*Jpa` (entidad) → `*Fila` | 405 verdes + el checker de nombres activo |
| **3** | `DatosPersistidosUsuario` → `domain/instantanea/EstadoDelUsuario` | 405 verdes; `docs/50` actualizado |
| **4** | `domain/` → `modelo/`, `valor/`, `estado/`, `politica/` | 405 verdes |
| **5** | `AplicacionIdentidad` + cableado → `bootstrap/` | La app arranca en 8070 y responde salud |
| **6** | Activar las reglas nuevas como **bloqueantes** y sellar | `check-arquitectura.sh` en `test-todo.sh`; commit con revisión |

**Criterio de "hecho":** las 405 pruebas verdes **sin tocarlas** y el comportamiento HTTP idéntico (misma
sonda `curl` que en 6d). Un refactor que cambia una prueba para que pase **no es un refactor**.

---

## 8. Lo que NO haremos (y por qué)

| Idea tentadora | Por qué no |
|---|---|
| **jMolecules** (`@AggregateRoot`, `@ValueObject`) | Buena idea — hace la arquitectura *evidente* en el código —, pero añade una dependencia al **núcleo** y hoy los nombres y el checker ya lo cubren. Se reevalúa cuando haya 3 servicios |
| **Spring Modulith** | Sirve para **módulos** dentro de un servicio. `identidad` es uno solo. Cuando entre `catálogo` con inventario y precios, sí |
| **ArchUnit** | Es la forma "de verdad" de vigilar reglas de dependencia en Java. Hoy el script de bash basta; ArchUnit entra cuando las reglas superen ~10 (más expresivas y no dependen de rutas de texto) |
| **Partir `application` en puertos de entrada ahora** | Solo hay una puerta. Se crean cuando llegue el bot (decisión 172) |
| **Mover todo a package-by-feature** | Un solo contexto delimitado. Añadiría anidamiento sin beneficio |

---

## 9. Referencias (verificadas)

| Fuente | Qué aporta |
|---|---|
| Cockburn, *Hexagonal Architecture*, 2005 — `alistair.cockburn.us/hexagonal-architecture` | Definición original de puertos y adaptadores; el objetivo es probar y cambiar la base sin tocar el negocio |
| Martin, *The Clean Architecture*, 2012 — `blog.cleancoder.com` | **Regla de dependencia**; unifica hexagonal + onion + DCI + BCE |
| Drotbohm, *Architecturally evident code with jMolecules*, 2021 | Que la arquitectura se **vea** en el código, no solo en la cabeza del equipo |
| Spring Modulith, *Fundamentals* | Verificación estructural de módulos en Spring Boot |
| `AGENTS.md` + `scripts/check-arquitectura.sh` de este repo | Las **9** reglas que hoy se verifican en cada ejecución |
