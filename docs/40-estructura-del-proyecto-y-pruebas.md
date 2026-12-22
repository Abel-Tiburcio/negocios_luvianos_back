# 40 — Estructura del proyecto, cómo se anota y qué se valida (pruebas)

## 0. Arquitecturas que se usan (las que ya leímos — no se inventa nada nuevo)

Todo lo de este documento **aplica** las arquitecturas ya aprobadas en los documentos anteriores. No hay
una arquitectura nueva: hay la misma, bajada a carpetas.

| Arquitectura / práctica | Qué significa aquí | Dónde se decidió |
|---|---|---|
| **Microservicios** desde el inicio (3 al arrancar: gateway, identidad, catalogo) | Cada servicio con su base y su despliegue | `27` §1, `12` §1 |
| **Hexagonal (puertos y adaptadores)** | `domain` (reglas) · `application` (casos de uso + puertos) · `adapter` (entrada/salida) | `27` §2, `12` §2 |
| **Clean code** | Nombres claros, funciones cortas, sin duplicar, dependencias hacia dentro | `27` §2 |
| **DDD táctico** | Entidades, objetos de valor (`Correo`), agregados (`Pedido`), eventos de dominio | `27` §2 |
| **DDD estratégico** | Contextos delimitados = los servicios; cada uno con su lenguaje | `27` §1 |
| **Un esquema de base por servicio** (sin JOIN entre esquemas) | Cada servicio dueño de sus tablas | `27` §4 |
| **RLS para aislar negocios** | La base misma impide ver datos de otro negocio | `06`, `27` §4 |
| **Outbox + webhooks** (sin Kafka) | Los eventos no se pierden si un servicio está caído | `23` §5 |
| **Docker Compose en la PC** (decisión 238; k3s cuando haya VPS) | Todo corre en contenedores con límites de CPU/RAM | `27` §6 |
| **Pruebas: contrato y aislamiento obligatorios** | Lo demás, cuando el dueño lo pida | `27` §7, `AGENTS.md` |
| **Flyway** para migraciones versionadas | La base se construye por versiones, nunca a mano | `12` §5 |
| **Angular + PWA** con 2 aplicaciones (decisión 232) | **usuarios** (con modos Comprar / Mi negocio / Repartir) y **admin** | `23` §3, `12` §3 |

Si en algún momento una decisión nueva choca con estas, **manda el documento del tema** y se corrige el
que se quedó atrás (regla ya vigente en `AGENTS.md`).

## 0 bis. Alcance del primer arranque (solo lo que dice el documento)

**No se construye todo de golpe.** El primer paso es **una sola tabla**:

| # | Paso | Estado |
|---|---|---|
| 1 | Ficha de `usuario` aprobada (doc 39 §2) | 🟡 esperando tus respuestas |
| 2 | Cerrar las 5 preguntas del doc 39 §7 | ⏳ |
| 3 | Aprobar esta estructura y la separación dominio/persistencia | 🟡 |
| 4 | Migración `V001__usuario.sql` | ⏳ no se escribe hasta el paso 1 |
| 5 | Entidad `domain/Usuario` + `UsuarioJpa` + repositorio | ⏳ |
| 6 | Casos de uso `RegistrarUsuario` y `IniciarSesion` | ⏳ |
| 7 | Pruebas: las obligatorias + las **Alta** del doc 39/40 | ⏳ |
| 8 | Tú lo ves funcionando y lo entiendes | ⏳ |

Nada de `catalogo`, `pedidos` ni `pagos` hasta que `usuario` esté cerrado y aprobado por ti.

> Pedido del dueño (04-12-2026): *"primero necesito la estructura del proyecto, pero con el documento de
> la entidad, y además cómo lo anotaremos y por qué, para validar cómo va a iniciar; y el documento con
> los tests en el mismo documento, para validar qué validaciones vas a hacer y ver si haría falta alguna
> prueba."*
>
> Este documento **no es código**: es el mapa de dónde va cada cosa y qué se va a comprobar. Sirve para
> que apruebes el arranque antes de escribir la primera línea.

---

### 0 ter. Orden de construcción dentro de cada entidad (hexagonal)

1. **Ficha de la tabla** en el documento de diseño
2. **Dominio**: entidad, objetos de valor y reglas (Java puro, **sin** Spring ni JPA)
3. **Pruebas del dominio** (las reglas se comprueban sin base de datos)
4. **Puertos** (interfaces) y **casos de uso**
5. **Adaptador JPA + migración Flyway**
6. **API REST** (controlador y DTOs)
7. Tú lo ves funcionando y lo entiendes

El dominio se puede escribir y probar **antes** de que exista la base de datos: esa es precisamente la
ventaja de hexagonal.

## Parte 1 — Estructura del proyecto

### 1.1 Cómo se llama y dónde vive

| Cosa | Valor |
|---|---|
| Carpeta del proyecto | `~/envios-articulos/` (donde ya están los 42 documentos) |
| Nombre del repo (decisión 93, propuesta) | **`rutaluvianos`** (monorepo) |
| Paquete Java base | `mx.rutaluvianos` |
| Workspace Angular | `rutaluvianos-web` |

### 1.2 Árbol de carpetas completo

```
envios-articulos/                      ← carpeta del proyecto (ya existe)
├── docs/                              ← TODA la documentación (42 documentos)
│   └── diagramas/
├── services/                          ← los microservicios (uno por carpeta)
│   ├── identidad/
│   │   ├── src/main/java/mx/rutaluvianos/identidad/
│   │   │   ├── domain/               ← Java puro: reglas y entidades del negocio
│   │   │   ├── application/          ← casos de uso + puertos (interfaces)
│   │   │   ├── adapter/
│   │   │   │   ├── in/rest/          ← controladores y DTOs de entrada
│   │   │   │   └── out/persistencia/ ← JPA, repositorios, mapeadores
│   │   │   └── config/               ← seguridad, beans, clientes HTTP
│   │   ├── src/main/resources/
│   │   │   ├── db/migration/         ← Flyway: V001__usuario.sql, V002__sesion.sql…
│   │   │   └── application.yml
│   │   └── src/test/java/mx/rutaluvianos/identidad/
│   │       ├── domain/               ← pruebas de reglas puras
│   │       ├── application/          ← pruebas de casos de uso
│   │       ├── contrato/             ← pruebas de contrato (obligatorias)
│   │       └── integracion/          ← Testcontainers con PostgreSQL real
│   ├── catalogo/ · pedidos/ · envios/ · pagos/ · notificaciones/
│   ├── gateway/ · indice/ · control/ · nodo-agente/ · bot/ · admin-bff/
│   └── compartido/                   ← lo que usan varios: dinero, ids, errores, eventos
├── web/                               ← Angular (2 aplicaciones en un workspace: usuarios y admin) — decisión 208: vive en el repo aparte `negocios_luvianos_front`, no aquí
│   └── projects/{cliente,negocios,reparto,admin}
├── infra/
│   ├── docker/compose.dev.yml         ← para la PC del dueño
│   ├── k3s/                           ← manifiestos del VPS y de los nodos
│   └── scripts/                       ← emergency.sh, respaldo.sh, alta-nodo.sh
├── .github/workflows/                 ← ci.yml, security.yml, release.yml, promote-prod.yml
├── AGENTS.md · CLAUDE.md · README.md · NOTAS-DEL-DUENO.md
└── 99-registro… (dentro de docs/)
```

### 1.3 Las tres capas de cada servicio (por qué así)

| Carpeta | Qué va dentro | Qué **no** puede hacer | Por qué |
|---|---|---|---|
| `domain/` | Entidades del negocio (`Usuario`, `Sesion`), reglas, eventos | **No** importa Spring, JPA ni HTTP | Las reglas se prueban sin base de datos ni servidor |
| `application/` | Casos de uso (`RegistrarUsuario`, `IniciarSesion`) y **puertos** (interfaces) | No sabe si la base es Postgres o un archivo | Cambiar la base o el correo no toca las reglas |
| `adapter/` | `rest` (entrada), `persistencia` (salida) | No contiene reglas del negocio | Cada adaptador se puede cambiar (o simular en pruebas) |

**Regla de oro:** el dominio **no** conoce la base de datos. Si una regla necesita saber si un correo ya
existe, se la pide a un puerto (`RepositorioUsuarios`) y el adaptador lo resuelve.

### 1.3 ter. Dónde va cada cosa dentro de `domain/`

Pregunta del dueño (05-12-2026): *"¿por qué en dominio tienes excepciones juntas con el dominio?"*

**Sí van ahí, y es correcto** — pero en su propia carpeta:

| Carpeta | Qué contiene | Por qué ahí |
|---|---|---|
| `domain/` | `Usuario` y los objetos de valor (`Correo`, `Telefono`, `Dinero`…) | Son las reglas del negocio |
| `domain/error/` | `ErrorDominio` + 15 excepciones (`CorreoInvalido`, `TransicionInvalida`…) | Una excepción de negocio **es** una regla: "esto no se permite" |
| `domain/evento/` | Los 6 eventos (`UsuarioRegistrado`, `UsuarioBloqueado`…) | Avisos de algo que ya pasó |
| `application/port/` | Interfaces (`RepositorioUsuarios`, `ServicioHash`…) | Promesas; el dominio no sabe con qué se cumplen |
| `adapter/` *(aún no existe)* | REST, JPA, correo, reloj real | Tecnología concreta |

**La regla de dependencia (quién puede mirar a quién):**

```
adapter  ──►  application  ──►  domain
   (sí puede mirar hacia adentro)     (NO mira hacia afuera, nunca)
```

**Lo que NO va en `domain/error/`:** errores técnicos (se cayó la base, se venció el tiempo de red, un JSON
mal formado). Esos viven en los adaptadores. Y el dominio **nunca** sabe qué es un código HTTP: la traducción
de `CorreoInvalido` a un `400` la hace el adaptador REST.

### 1.3 bis. Por qué el dominio **no** tiene setters (y los DTOs sí)

Pregunta del dueño (05-12-2026): *"¿por qué una clase del dominio no tiene setters ni getters? ¿eso es
buena práctica?"*

**Respuesta corta: setters no, getters sí.** La clase `Usuario` **sí expone lectura** (`id()`, `nombre()`,
`correo()`, `estado()`), pero **cero setters** y ningún campo público.

| Concepto | ¿En el dominio? | Por qué |
|---|---|---|
| **Setters** (`setEstado(...)`) | ❌ **Nunca** | Cualquiera podría dejar el objeto en un estado imposible: `setEstado(ACTIVO)` sin correo verificado |
| **Getters normales** (`estado()`, `nombre()`) | ✅ **Sí** | Otras capas necesitan leer para mostrar o decidir. Se nombran sin `get` (estilo `record`) |
| **Devolver listas internas** | ❌ | Se devuelve una **copia**: `List.copyOf(eventos)`. Si no, cualquiera modifica el estado desde fuera |
| **Setters y getters en DTOs y en JPA** | ✅ | Ahí son datos de transporte o de tabla, no reglas de negocio |

**Qué se gana sin setters:**

| Sin setters | Con setters |
|---|---|
| `usuario.suspender("no pagó la suscripción")` → valida, guarda motivo, fecha y **emite el evento** | `usuario.setEstado(SUSPENDIDO)` → no valida, no deja motivo, no avisa a nadie |
| El nombre del método dice **qué pasó en el negocio** | El nombre dice cómo se llama el campo |
| Es **imposible** dejar la cuenta activa sin verificar | Es posible, y el error aparece en producción |
| Las reglas viven en un solo lugar | Las reglas se reparten en los servicios que llaman al setter |

**La analogía:** un setter es como dejar la puerta de la caja fuerte abierta "por si alguien necesita
guardar algo". Los métodos de negocio son la ventanilla: tú pides, la ventanilla revisa y registra.

**El costo (honesto):** hay que escribir **mapeadores** entre el dominio y la tabla (el dominio tiene
`Usuario`, la base tiene `UsuarioJpa`). Es código extra, y es el precio de que las reglas no se puedan
saltar.

**Dónde sí hay setters en este proyecto:** en `adapter/out/persistencia` (las clases `*Jpa` que usa
Hibernate) y en los DTOs de `adapter/in/rest`. Ahí **no hay reglas de negocio**, solo datos.

### 1.4 Archivos que se crearán para `usuario` (todavía no existen)

| Archivo | Qué va dentro |
|---|---|
| `domain/Usuario.java` | La entidad del negocio: campos, `verificarCorreo()`, `suspender(motivo)`, `darDeBaja(motivo)`, `puedeComprar()` |
| `domain/Correo.java` | Objeto de valor: valida y normaliza el correo (minúsculas) |
| `domain/EstadoUsuario.java` | Los 5 estados (§3 del doc 39) |
| `application/RegistrarUsuario.java` | Caso de uso: valida correo único, crea, manda código, registra consentimiento |
| `application/IniciarSesion.java` | Contraseña o código, bloqueo progresivo, crea la sesión |
| `application/port/RepositorioUsuarios.java` | Interfaz: `buscarPorCorreo`, `guardar`, `existeCorreo` |
| `adapter/out/persistencia/UsuarioJpa.java` | La tabla real (anotaciones JPA) — **separada** de `domain/Usuario` |
| `adapter/out/persistencia/UsuarioRepositorio.java` | Implementa el puerto con SQL/JPA |
| `adapter/in/rest/UsuarioController.java` | POST /registro, POST /login, GET /yo |
| `adapter/in/rest/dto/*.java` | Lo que entra y sale por la API (nunca la entidad del dominio) |
| `resources/db/migration/V001__usuario.sql` | La tabla `usuario` |
| `src/test/java/.../domain/UsuarioTest.java` | Las reglas (estados, niveles, permisos) |

**Por qué la entidad se repite (`domain/Usuario` y `UsuarioJpa`):** porque la de la base tiene
anotaciones de Postgres y la del negocio tiene reglas. Si mañana cambia la base, la regla no se toca.

---

## Parte 2 — Cómo lo anotamos y por qué

### 2.1 Las reglas de documentación (ya vigentes)

| Regla | Dónde está | Por qué |
|---|---|---|
| Documentación **antes** que código | `AGENTS.md` | Los errores de diseño se pagan tres veces más caros |
| **Una tabla = una ficha** con: columna, tipo, qué guarda, por qué existe, regla | `docs/39` y los que siguen | Que puedas leer una tabla y explicarla sin preguntarme |
| **Toda decisión** se anota con número y documento | `docs/14` | No volver a discutir lo ya resuelto |
| **Todo cambio** se registra con fecha | `docs/99` | Saber qué se tocó y por qué |
| Terminología fija: **artículo** (no "variante"), **negocio** vs **cliente** | `AGENTS.md` | Evitar que el código y los documentos hablen distinto |
| **Regla de claridad**: cada caja de un diagrama dice si es persona, servicio o servidor | `AGENTS.md` | Ya nos pasó una confusión |
| **Nada de tests automáticos** salvo que lo pidas (excepto contrato y aislamiento) | `AGENTS.md` + doc 27 | No inflar el trabajo sin que lo pidas |

### 2.2 Qué se anota por cada tabla nueva (el "checklist de la entidad")

Cuando aprobemos una tabla, se anota **en este orden** y no se salta ninguno:

1. **Ficha en el documento de diseño** (doc 39, 41, 42…): columnas, tipos, reglas, índices.
2. **Dónde vive**: qué servicio es su dueño y qué servicios **no** la tocan.
3. **Estados y transiciones** (si tiene).
4. **Reglas de borrado** (qué pasa si se borra el padre).
5. **Pruebas que la cubren** (Parte 3 de este documento).
6. **Migración Flyway** con nombre `V0NN__tabla.sql`.
7. **Registro en la bitácora** `docs/99`.

### 2.3 Cómo se numera (para no perderse)

| Rango | Qué contiene |
|---|---|
| `00`–`29` | Documentos de negocio y arquitectura (los que ya revisamos) |
| `30`–`38` | Guías, operación, nombres, nodos |
| `39`+ | **Diseño de base de datos, tabla por tabla** |
| `98` | Control de cifras (todo número, con su fuente) |
| `99` | Bitácora de revisiones (qué se cambió y cuándo) |

---

## Parte 3 — Qué se valida y qué pruebas se hacen

### 3.1 Diferencia entre "validación" y "prueba" (para que quede claro)

| Concepto | Qué es | Dónde vive |
|---|---|---|
| **Validación** | Una regla que **impide** guardar algo malo (correo repetido, contraseña corta) | En el código y en la base (restricciones) |
| **Prueba (test)** | Un programa que **comprueba solo** que esa regla funciona | En `src/test/` |
| **Verificación manual** | Tú usándolo y viendo que se comporta bien | Antes de cada cierre de fase |

### 3.2 Las 6 clases de prueba del proyecto (y cuáles son obligatorias)

| # | Tipo | Qué comprueba | Herramienta | ¿Obligatoria? | Cuándo corre |
|---|---|---|---|---|---|
| 1 | **Dominio (unitaria)** | Reglas puras: estados, niveles, permisos | JUnit 5 | Recomendada | Cada push |
| 2 | **Aplicación** | Casos de uso con dobles (sin base) | JUnit + Mockito | Recomendada | Cada push |
| 3 | **Contrato entre servicios** | Que la API respeta el esquema publicado | Spring Cloud Contract / esquemas | ✅ **Obligatoria** | Cada push |
| 4 | **Aislamiento entre negocios** | Que el negocio A **no** ve datos del B | Testcontainers + RLS | ✅ **Obligatoria** | Cada push |
| 5 | **Integración con base real** | Migraciones y SQL funcionan en PostgreSQL | Testcontainers | Recomendada | Antes de release |
| 6 | **Extremo a extremo (E2E)** | Flujo completo: registro → compra → entrega | Playwright | Mínima (3 flujos) | Antes de release |

**Regla del proyecto:** las **3 y 4 son obligatorias siempre** (lo pediste en doc 27 y en `AGENTS.md`);
las demás se escriben **cuando tú lo pidas** — y aquí abajo está la lista para que elijas.

### 3.3 Pruebas propuestas para `identidad` (la primera entidad)

| # | Validación | Qué debe pasar | Tipo | Prioridad |
|---|---|---|---|---|
| V1 | Correo repetido | No se crea el segundo usuario; mensaje genérico (no revela si existe) | Dominio + integración | **Alta** |
| V2 | Correo con mayúsculas | `Maria@Correo.com` = `maria@correo.com`; no duplica | Dominio | **Alta** |
| V3 | Contraseña corta | Menos de 10 caracteres → rechazo con motivo | Dominio | **Alta** |
| V4 | Sin verificar correo | No puede comprar hasta verificar | Aplicación | **Alta** |
| V5 | Código de acceso | Vence a los 10 min; no se puede usar dos veces; 5 fallos lo invalidan | Dominio | **Alta** |
| V6 | Bloqueo progresivo | 5 intentos → 15 min; 10 → 1 h | Aplicación | **Alta** |
| V7 | Cambio de contraseña | Cierra **todas** las sesiones | Aplicación | **Alta** |
| V8 | Baja | Anonimiza nombre y teléfono, conserva folios fiscales | Integración | Media |
| V9 | Mismo usuario, dos roles | Puede ser cliente **y** dueño de negocio sin duplicar cuenta | Dominio | **Alta** |
| V10 | Permisos del negocio | Un rol de negocio **no** puede tener `dinero.ver` | Dominio | **Alta** |
| V11 | **Aislamiento** | Empleado del negocio A no ve usuarios del negocio B | **Contrato/aislamiento** | ✅ **Obligatoria** |
| V12 | Teléfono obligatorio | Registro sin teléfono → **no crea la cuenta**; teléfono sin confirmar por SMS → cuenta `PENDIENTE`; un número no puede tener dos cuentas activas | Dominio + integración | **Alta** |
| V16 | Nombre y apellidos | Registro sin apellidos → **no crea la cuenta**; no se aceptan solo espacios ni números | Dominio | **Alta** |
| V15 | Edad mínima | Comprar en categoría restringida sin fecha de nacimiento o siendo menor → se bloquea la compra (no la cuenta) | Dominio | **Alta** |
| V13 | Admin no público | No existe endpoint público para crear admin | Seguridad | **Alta** |
| V14 | Contraseña nunca visible | Ninguna respuesta de API devuelve el hash | Seguridad | **Alta** |

### 3.4 Pruebas del resto del proyecto (lista para que elijas)

| Módulo | Validación clave | Tipo | ¿La quieres? |
|---|---|---|---|
| `catalogo` | Precio y stock **nunca** del cliente | Contrato | Sí/No |
| `catalogo` | Producto con artículos: stock por artículo, no por producto | Dominio | Sí/No |
| `pedidos` | Máquina de estados: no se puede saltar de `PAGADO` a `ENTREGADO` | Dominio | **Recomendada** |
| `pedidos` | Reserva de stock 15 min y liberación | Integración | Sí/No |
| `envios` | Zona por círculo: dirección fuera → no cotiza | Integración | **Recomendada** |
| `envios` | Código de entrega válido solo en `EN_RUTA` | Dominio | Sí/No |
| `pagos` | Comisión se calcula sobre el valor de productos | Dominio | **Recomendada** |
| `pagos` | Prepago 12 meses aplica −20% y cancelación prorrateada a lista | Dominio | Sí/No |
| `indice` | Nodo caído → sus productos no aparecen | Integración | **Recomendada** |
| `control` | Revalidación antes de cobrar: precio cambiado → se avisa | Contrato | **Recomendada** |
| Transversal | **Aislamiento entre negocios en cada servicio** | RLS | ✅ **Obligatoria** |

### 3.5 Los 3 flujos E2E que sí valen la pena

| # | Flujo | Qué comprueba de verdad |
|---|---|---|
| E1 | Cliente se registra → verifica correo → compra → paga → recibe con código → califica | Que el camino principal no se rompa |
| E2 | Negocio publica producto con artículos → cliente lo compra → stock baja | Que el catálogo y el stock cuadran |
| E3 | Nodo caído → sus productos desaparecen → vuelve → reaparecen | Que el índice y el latido funcionan |

### 3.6 Lo que **no** se va a probar (para no inflar)

- Cada método por separado con cobertura del 100 % (se prueba la **regla**, no la línea).
- Interfaz de usuario pixel por pixel.
- Carga de 10,000 usuarios simultáneos (no es el escenario de un municipio).
- Pruebas de la pasarela real: se usa un doble; la pasarela se prueba una vez a mano antes de publicar.

### 3.7 Cómo queda el "listo" de cada entrega

Una tabla/entidad se considera **terminada** cuando:

1. Tiene su ficha en el documento de diseño ✅
2. Tiene su migración `V0NN__…sql` ✅
3. Tienen sus validaciones escritas (reglas en dominio y restricciones en base) ✅
4. Pasa las **pruebas obligatorias** (contrato y aislamiento) ✅
5. Tú la viste funcionando y la entendiste ✅ (regla de la Fase 0.5)

---

## 4. Lo que necesito que apruebes (en orden)

| # | Pregunta | Mi propuesta |
|---|---|---|
| 1 | ¿La **estructura de carpetas** de la §1.2 es la que quieres? | Sí, monorepo con `services/`, `web/`, `infra/`, `docs/` |
| 2 | ¿Aceptas **separar** `domain/Usuario` de `UsuarioJpa` (dos clases)? | Sí: las reglas no deben depender de la base |
| 3 | ¿Qué pruebas de las §3.3 y §3.4 quieres al inicio? | Las **obligatorias** + las marcadas **Alta** y **Recomendada** |
| 4 | ¿Los 3 flujos E2E de la §3.5? | Sí, en la fase de dinero/entrega |
| 5 | ¿Instalamos el **hook** que bloquea crear entidades sin documento (decisión pendiente 78)? | Sí |

**Estado: 🟡 ABIERTO** — espera tus respuestas de la §4.
