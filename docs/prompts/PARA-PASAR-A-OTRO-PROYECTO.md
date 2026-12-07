# PARA PASAR A OTRO PROYECTO — arquitectura y carpetas

> **Cómo se usa:** copia este archivo entero y pégalo en la sesión del otro proyecto (o dáselo al agente que
> trabajará ahí). Está pensado para pegarse **tal cual**: no hace falta que quien lo reciba tenga este repo.
>
> Solo hay que reemplazar lo que va entre `⟨ ⟩`:
> `⟨NOMBRE DEL PROYECTO⟩`, `⟨ruta o URL del proyecto de referencia⟩`, `⟨identidad⟩` y la decisión de sistema.
>
> El texto está dividido en cuatro partes: **A** el prompt de trabajo, **B** la referencia de arquitecturas
> (para que el agente entienda el porqué, no solo el qué), **C** la variante para la app Flutter y **D** la
> checklist con la que se revisa su trabajo.

---

# PARTE A · PROMPT (esto es lo que se le pide al agente)

```text
Actúa como arquitecto de software senior con 15 años de experiencia, especializado en Java y en
arquitecturas hexagonales. Vas a dejar el proyecto ⟨NOMBRE DEL PROYECTO⟩ con la MISMA arquitectura y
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

---

# PARTE B · REFERENCIA DE ARQUITECTURA (por qué se pide todo eso)

Se incluye para que el agente no aplique reglas "porque sí": cada regla evita un defecto concreto.

## B.1 Las arquitecturas y la que se usa

| Arquitectura | Autor / año | Idea central | ¿Se usa? |
|---|---|---|---|
| **Capas (N-tier)** | clásica | UI → lógica → datos; **la dependencia apunta a la base** | ❌ se evita |
| **Hexagonal (puertos y adaptadores)** | Cockburn, 2005 | la aplicación funciona **sin UI y sin base**; los adaptadores se enchufan | ✅ |
| **Clean Architecture** | Martin, 2012 | **regla de dependencia**: los imports solo apuntan hacia adentro | ✅ |
| **Onion** | Palermo, 2008 | lo mismo que Clean, con anillos | ✅ (misma regla) |
| **DDD táctico** | Evans, 2003 | agregado, objeto de valor, evento, repositorio | ✅ ligero |
| **Microservicios / monolito modular** | — | **eje distinto**: cuántos despliegues hay | ✅ decisión aparte |

Citas que se pueden usar tal cual:
- Cockburn, 2005: *"Create your application to work without either a UI or a database…"*
- Martin, 2012: *"source code dependencies can only point inwards. Nothing in an inner circle can know anything
  at all about something in an outer circle."*

Y el motivo de fondo (Cockburn, 2005): *el intento de arreglar esto creando "una capa nueva" falla porque no hay
ningún mecanismo que detecte cuándo se rompe la promesa.* **De ahí que todo se verifique con comandos.**

## B.2 Los cinco niveles de decisión (no existe "una" arquitectura)

| Nivel | Pregunta | Decisión en este proyecto |
|---|---|---|
| 1 · Sistema | ¿cuántos despliegues? | microservicios desde el día 1 |
| 2 · Servicio | ¿cómo se organiza dentro? | hexagonal |
| 3 · Dependencia | ¿hacia dónde apuntan los imports? | regla de Clean |
| 4 · Modelo | ¿anémico o con reglas? | DDD táctico ligero |
| 5 · Empaquetado | ¿cómo se agrupan los archivos? | por capa, en un contexto delimitado |

## B.3 Las reglas de dependencia

| Desde | Puede usar | **Nunca** |
|---|---|---|
| `domain` | solo el JDK | `application`, `adapter`, Spring, JPA, HTTP, SQL |
| `application` | `domain` | `adapter`, Spring, JPA |
| `adapter` | `application`, `domain` | otro adaptador ajeno |
| `bootstrap` | todo | — |

## B.4 La regla de nombres (la que faltaba)

| Tipo | Nombre | Ejemplo |
|---|---|---|
| Agregado / objeto de valor | nombre del negocio, sin sufijo | `Usuario`, `Correo` |
| **Entidad JPA (la fila)** | **`…Fila`** | `UsuarioFila` |
| Mapeador | `Mapeador…` | `MapeadorUsuario` |
| Adaptador de un puerto | `…Jpa`, `…Argon2id`, `…Resend` | `RepositorioUsuariosJpa` |
| Caso de uso | verbo | `RegistrarUsuario` |
| Puerto | sustantivo | `RepositorioUsuarios` |

**Por qué:** en el proyecto de referencia la carpeta de persistencia tenía 13 archivos y 1,801 líneas mezclando
cuatro roles (entidad, mapeador, repositorio, utilidad), y el sufijo `Jpa` significaba **dos cosas opuestas**:

```java
UsuarioJpa              // ← es una FILA      (@Entity)
RepositorioUsuariosJpa  // ← es un REPOSITORIO (@Repository)
```

Al leer un `import` no se sabía qué era. Ese es el defecto que la regla de nombres evita.

## B.5 Cómo se migra sin romper nada (seis pasos, con verde en cada uno)

| Paso | Qué | Verde si |
|---|---|---|
| 0 | Añadir las reglas nuevas al verificador **en modo aviso** | pasa hoy y avisa de lo pendiente |
| 1 | Partir el adaptador mezclado (`entidad/`, `mapeo/`, `repositorio/`, `soporte/`) | la suite, igual |
| 2 | Renombrar la entidad `…Jpa` → `…Fila` | suite + gate de nombres |
| 3 | Renombrar la fuga semántica al concepto del dominio (`DatosPersistidosUsuario` → `EstadoDelUsuario`) | suite |
| 4 | Partir `domain/` (`modelo/`, `valor/`, `estado/`, `politica/`, `instantanea/`) | suite |
| 5 | Mover arranque y cableado a `bootstrap/` | arranca y responde salud |
| 6 | Volver las reglas nuevas **bloqueantes** y sellar | gate en el script de pruebas |

**Criterio de hecho:** el **mismo número de pruebas** antes y después, **sin editar ninguna prueba**, y la misma
sonda HTTP. Mover clases toca `src/main` **y** `src/test`: las pruebas que afirmaban el paquete anterior se
actualizan (el import), no se borran.

## B.6 Errores que ya costaron una revisión (no repetirlos)

| Error | Cómo se detecta |
|---|---|
| `.gitignore` con `out/` sin barra: se come `adapter/out/` y el código no entra al commit | `git check-ignore -v adapter/out/persistencia/UsuarioFila.java` |
| Una prueba que se "arregla" cambiando lo que afirma | el **total** de pruebas no cambia; si cambia, no es refactor |
| Un verificador que nunca falla | provocar la violación y ver el **exit 1** |
| `@PersistenceContext`/`EntityManager` mal inyectado en un singleton | el `EntityManager` debe llegar como proxy (no se guarda en un campo estático) |
| Argon2 con sal aleatoria comparado como texto | comparar con el servicio de hash, nunca recalculando |

---

# PARTE C · VARIANTE PARA LA APP FLUTTER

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

CUMPLIMIENTO OBLIGATORIO DE LA ARQUITECTURA (no puede quedar en «se me pasó»)
Antes de escribir y antes de terminar, corre estos comandos y PEGA la salida. Sin ella, la entrega no
cuenta.

A) AL EMPEZAR
   find lib -type d | sort
   grep -rl "package:flutter" lib/dominio/            (debe estar VACÍO)
   grep -rln "http\|dio" lib/dominio/                 (debe estar VACÍO)

B) AL TERMINAR (tabla obligatoria al final de la entrega)
   | # | Regla | Comando | Salida real | ✅/❌ | Si ❌: qué falta |
   |---|-------|---------|-------------|-------|------------------|
   | 1 | dominio sin Flutter | grep -rl "package:flutter" lib/dominio/ | vacío | | |
   | 2 | dominio sin red       | grep -rln "http\|dio" lib/dominio/ | vacío | | |
   | 3 | la UI no calcula precios ni totales | grep -rn "total\|precio" lib/ui/ (solo lectura de datos ya calculados) | sin aritmética de dinero | | |
   | 4 | token en almacenamiento seguro | grep -rn "SharedPreferences" lib/ | no se usa para el token | | |
   | 5 | token y contraseña nunca en logs | grep -rn "print(\|debugPrint(" lib/ | nada de credenciales | | |
   | 6 | 4 estados por pantalla | revisar cada pantalla: cargando, vacío, error, datos | completo | | |
   | 7 | imágenes reducidas y sin EXIF | revisar el flujo de subida | 1600 px, WebP, sin GPS | | |
   | 8 | analyzer limpio | flutter analyze | 0 issues | | |
   | 9 | pruebas | flutter test | mismo número, 0 saltadas | | |

C) REGLAS ANTI-OLVIDO
   - PROHIBIDO «se me pasó», «debería estar bien», «creo que sí». Si no lo comprobaste: «NO VERIFICADO».
   - Una ✅ sin salida real no cuenta como ✅; una ❌ sin plan no se acepta.
   - Si mueves un archivo entre capas, vuelve a correr los puntos 1 y 2.
   - La arquitectura manda sobre la prisa.
```

---

# PARTE D · CHECKLIST PARA REVISAR SU TRABAJO

No se revisa "a ojo". Se piden los comandos y se corren.

| # | Comprobación | Comando | Debe dar |
|---|---|---|---|
| 1 | **Trae la tabla de cumplimiento con salidas reales** | (pedirla) | si falta una fila, la entrega se devuelve |
| 2 | Cero imports del borde en el núcleo | `grep -rl "adapter\." domain/ application/` | vacío |
| 3 | Cero frameworks en el núcleo | `grep -rn "@Entity\|org.springframework\|jakarta.persistence\|java.sql" domain/ application/` | vacío |
| 4 | `@Transactional` solo en el borde | `grep -rn "@Transactional" application/ domain/` | vacío |
| 5 | El verificador muerde | provocar una violación | **exit 1** |
| 6 | Nombres | `grep -rl "@Entity" adapter/` | todas `…Fila` |
| 7 | Vocabulario del dominio | `grep -rni "tabla\|columna\|persistid\|\bRow\b" domain/` | vacío |
| 8 | Pruebas | `./scripts/test-todo.sh` | mismo número, 0 saltadas |
| 9 | Comportamiento | la sonda HTTP de antes | mismos códigos |
| 10 | Secretos | `git grep -i "password\|secret\|api_key"` | nada real |
| 11 | Árbol | `find . -type d \| sort` | coincide con el pedido |
| 12 | Informe | su diagnóstico | con `archivo:línea` y cifras, no impresiones |

**Y la regla que cierra el hueco:** si mueve o renombra un archivo, tiene que volver a correr los puntos 2 a 7.
Compila igual, pero la clase puede quedar en el paquete equivocado — y eso no lo ve el compilador.
