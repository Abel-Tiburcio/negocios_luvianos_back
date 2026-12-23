# AGENTS.md — Reglas para agentes de código

Este repositorio ya tiene el servicio **`identidad`** (`services/identidad`); el resto de servicios aún no existe.
Estas reglas aplican a todo el código, el que hay y el que venga.

## Regla de claridad (pedida por el dueño el 04-12-2026)

El dueño corrigió una explicación confusa: en un diagrama se mezclaron **personas** con **servidores**
y no quedó claro dónde vive cada quién. Reglas para todas las explicaciones y documentos:

1. En **cada diagrama**, toda caja dice qué es: **persona** (cliente, negocio, admin), **servicio**
   (Cloudflare, correo) o **servidor** (nodo, plano de control). Nunca mezclarlos sin etiquetar.
2. Debajo de cada diagrama, una tabla **"qué es / dónde está / qué hace"**.
3. Cuando se explique un dato, decir **dónde vive** (qué servidor o base) y **por qué** ahí.
4. Nada de términos sin glosario: si aparece una palabra técnica nueva (nodo, plano de control,
   túnel, latido, índice), se explica en una línea antes de usarla.
5. Explicar con **su caso real** (Luvianos, su moto, sus 4 negocios), no con ejemplos abstractos.
6. Si una explicación anterior provocó "no entendí", **se reescribe el documento**, no solo se
   contesta en el chat: la corrección queda en el archivo.

## Cómo se escribe el código: dos agentes y una verificación

1. **Agente desarrollador**: implementa una capa a la vez, leyendo los documentos del tema.
2. **Agente revisor**: audita contra `docs/53-lista-de-verificacion-del-revisor.md` y entrega veredicto
   (`APROBADO` / `CAMBIOS NECESARIOS` / `RECHAZADO`) con hallazgos en `archivo:línea` y **evidencia**
   (sondas, mutaciones), nunca opiniones.
3. **El coordinador (Hermes) verifica con sus propios comandos** antes de dar nada por bueno: correr las
   pruebas, `grep` de imports prohibidos, `scripts/check-docs.sh`.
4. Un cambio **no se da por terminado** hasta que el revisor aprueba **y** el coordinador lo comprobó.
5. Si el desarrollador y el revisor no se ponen de acuerdo, **decide el dueño**.

Corolario: el agente que escribe nunca se autoproclama terminado, y el que revisa nunca aprueba sin
evidencia.

## Acceso a datos: JPA primero, N+1 prohibido (decisiones 178/179)

- **JPA primero:** `persist` / `merge` / `find` para el ciclo de vida; **JPQL** para consultas.
- **SQL nativo solo** cuando el tipo de PostgreSQL no se expresa en JPQL (`citext`, `inet`, `timestamptz`), siempre
  con `CAST(...)` y **con su prueba**.
- **N+1:** toda relación nueva (`@OneToMany`/`@ManyToOne`) **trae su prueba que cuenta consultas**; una pantalla se
  resuelve en **1–3 consultas**. Si la prueba cuenta 20, hay N+1.
- **`open-in-view: false`** no se cambia. Nada de colecciones perezosas fuera de la transacción.
- Prohibido `@Data`/`@ToString` de Lombok en entidades con relaciones.
- Detalle y ejemplo de la prueba: `docs/64`.

## API: versión y contrato (decisión 176)

- Todas las rutas nacen en **`/v1`**. La versión va **en la ruta**, no en una cabecera.
- **Nunca** se rompe el contrato dentro de la misma versión: un campo que se quiere renombrar se **añade** y el
  viejo se marca obsoleto; el `/v2` llega cuando ya no queden clientes.
- El **dominio y los casos de uso no se versionan**; el adaptador REST es el que tiene `v1/` y, algún día, `v2/`.
- **Un DTO por versión**; no se reutilizan.
- Todo cambio visible se anota en **`CHANGELOG.md`** antes de publicarse.
- Política completa: `docs/63-versionado-de-la-api.md`.

## README de arranque (decisión 174)

Todo proyecto debe poder levantarse con **tres comandos copiados del README**: base de datos, aplicación y una
llamada de ejemplo. El README lleva **tabla de puertos** (con los reservados a otros proyectos), **tabla de
problemas comunes** y dónde van las credenciales (`.env`, nunca en el README). Plantilla en `docs/62` §6.

**Puertos:** Ruta Luvianos usa **5423** (base) y **8070** (API). Verificado en la máquina: **Tortillerías** ya ocupa **5434** y **8080**, así que esos no se tocan.

## Interfaces primero (decisión 173)

- **Todo lo nuevo que el núcleo necesita o expone nace como interfaz**: puerto en `application/port/` y la clase
  la implementa. Aplica a casos de uso nuevos, servicios y adaptadores de salida.
- **Exentos**: DTO (`record`), entidades `*Jpa`, mapeadores, controladores, configuración, arranque y excepciones.
- Un hook (`interfaces-primero.py`) **bloquea** crear una clase concreta en zona exigida sin implementar un puerto.
- Los casos de uso **existentes** se quedan como están (decisión 172): son clases concretas con un `ejecutar`.

## Secretos y datos sensibles (regla dura, `docs/60`)

- **Ningún secreto entra al repositorio**: ni contraseñas, ni API keys, ni llaves. Van en `.env` (ignorado) o
  en variables de entorno del servidor.
- **Ningún secreto se imprime**: lo que se muestra en pantalla queda en el historial y en los registros.
- Las credenciales de ejemplo son `cambiar_en_produccion`, nunca un valor real "porque es de prueba".
- Si un secreto se filtra: **se cambia primero**, se documenta en `docs/99` (sin escribirlo) y luego se limpia.
- Dos hooks lo hacen cumplir: `candado-secretos.py` (no entra) y `protector-de-secretos.py` (no se muestra).

## Candado de revisión (installado 05-12-2026)

Un **hook** (`~/.hermes/agent-hooks/candado-commit.py`, evento `pre_tool_call` sobre `terminal`) **bloquea
`git commit`** si hay archivos de `services/` cuyo contenido no coincide con el último veredicto **APROBADO**.

- El sello vive en `docs/.revision-aprobada.json` y se escribe **solo** con `./scripts/sellar-revision.sh "<veredicto>"`,
  después de que el agente revisor aprobó.
- Si el código se edita después del sello, el commit se bloquea hasta que se revise otra vez.
- Los commits que **no** tocan `services/` (solo docs) pasan siempre.
- Saltárselo a propósito requiere borrar el sello a mano: si alguien lo hace, queda en el historial de git y es
  una violación del proceso, no un atajo.

## Terminología obligatoria

- **Nunca** usar "variante" ni "variantes". Se dice **artículo** / **artículos**.
- Un **producto** agrupa uno o varios **artículos** (presentaciones), y el **precio y el stock
  viven en el artículo**, no en el producto.
- Tampoco se dice "cliente" para el vendedor: **negocio** = el que vende; **cliente** = el que
  compra.
- Si aparece "variante" en un documento antiguo, se corrige al tocarlo y se anota en
  `docs/99-registro-de-revisiones.md`.

## Anotaciones de Spring: sí en el borde, cero en el núcleo (decisión 191)

| Anotación | Dónde | Para qué |
|---|---|---|
| `@RestController` / `@RestControllerAdvice` | `adapter/in/rest` | registrar endpoints y el traductor de errores |
| `@Repository` | `adapter/out/persistencia/repositorio` | registrar el bean **y** traducir excepciones de base a `DataAccessException` |
| `@Component` | los demás adaptadores de salida | registrar el bean, sin más |
| `@Configuration` + `@Bean` | `bootstrap/` y configuraciones del borde | declarar objetos que se construyen a mano (los casos de uso) |

- **En `domain/` y `application/`: cero anotaciones de framework.** Lo verifica la regla 3 del verificador.
- **`@Service` no se usa**: es un alias de `@Component` sin comportamiento propio. Los casos de uso no pueden
  llevarlo (están en el núcleo) y los adaptadores usan `@Component`.

## Java 21 obligatorio (decisión 181)

El proyecto usa **Java 21**: se prohíbe escribir Java 8 cuando el lenguaje ya tiene una forma mejor.
**El incumplimiento rechaza la revisión.**

- **Prohibido concatenar cadenas**: `"… %s".formatted(x)`. En `log.*`, placeholders `{}`. Consultas SQL/JPQL
  siempre en **text block** (`"""`).
- `switch` con **flechas** y **patrones**; exhaustivo y **sin `default`** sobre `sealed`.
- `instanceof` con patrón (nunca castear después).
- `getFirst()`/`getLast()` en vez de `.get(0)`/`.get(size()-1)`; `.toList()` en vez de `Collectors.toList()`;
  `orElseThrow` en vez de `Optional.get()`.
- `record` para datos, `sealed` para jerarquías cerradas, `var` solo cuando el tipo está a la vista.
- Verificador: `./scripts/check-java21.sh`. Reglas y ejemplos: `docs/65`.

## Estructura y nombres de paquetes (decisión 187)

- `domain/`: `modelo/` · `valor/` · `estado/` · `politica/` · `instantanea/` · `error/` · `evento/`.
- `application/`: `port/salida/` (y `port/entrada/` cuando haya segunda puerta) · `caso/` · `dto/` · `soporte/`.
- `adapter/out/persistencia/`: `entidad/` · `mapeo/` · `repositorio/` · `soporte/`.
- Arranque `Aplicacion*.java` en la **raíz** del paquete (Spring escanea desde ahí); cableado en `bootstrap/`
  — decisión 190.

| Tipo | Nombre | Ejemplo |
|---|---|---|
| Agregado / objeto de valor | nombre del negocio | `Usuario`, `Correo` |
| Entidad JPA (la fila) | **`…Fila`** | `UsuarioFila` |
| Mapeador | `Mapeador…` | `MapeadorUsuario` |
| Adaptador de un puerto | `…Jpa`, `…Argon2id` | `RepositorioUsuariosJpa` |

**Nunca** dos roles con el mismo sufijo; **nunca** el nombre de una tabla o columna dentro de `domain/`.

## Auditoría de arquitectura obligatoria (decisión 189)

**Toda entrega termina con la tabla de `docs/auditoria-arquitectura.md` actualizada**, con la salida real de los
10 comandos. Sin esa tabla, la entrega está **incompleta** y no se revisa.

- Prohibido «se me pasó», «lo di por hecho», «debería estar bien», «creo que sí». Lo no comprobado se escribe
  **«NO VERIFICADO»** y por qué.
- Si se mueve o renombra un archivo, **volver a correr los puntos 3 a 7**: compila igual, pero la clase puede
  quedar en el paquete equivocado.
- Verificador: `./scripts/check-arquitectura.sh --estricto` (9 reglas, bloqueante en `test-todo.sh`).

## Explicar lo que no es obvio (skill `explicar-codigo`)

Cuando el dueño diga **«explícame»**, «no entiendo» o «qué es esto» — y **también cuando se escriba algo que no se
lee solo** (regex, anotación, *stream*, `CAST` de SQL, truco de JPA) — se explica **en el código**: `archivo:línea`,
desarme pieza por pieza, un caso que sí y uno que no **verificados**, por qué así y qué rompería.
Formato y plantilla: skill compartida `explicar-codigo` (`~/.hermes/skills/software-development/`).

## Contexto

Plataforma de pedidos y entregas locales: negocios publican productos, clientes piden a
domicilio, hay reparto por zonas y cobro de suscripción. Toda la documentación vive en
`docs/`; **`docs/` manda sobre el código**.

## Flujo de ramas (pedido por el dueño el 23-12-2026, `docs/89`)

`main` es producción, `dev` es desarrollo y `release` junta todo lo que se va a liberar. **Cada punto de desarrollo es una
rama** (`feat/…`, `fix/…`, `docs/…`) que sale de `release`, lleva **su documentación y sus pruebas** y se une a `release`
con `git merge --no-ff`. Si las pruebas de `release` fallan por algo de una rama, **se corrige en esa rama** y se vuelve a
unir. `release` completa se une a `dev`; `dev` con todo probado se une a `main`. Nadie hace commit directo en `main`, `dev`
ni `release`. Los hooks de `scripts/hooks/` lo hacen cumplir (`./scripts/instalar-hooks.sh` los activa). Vale para el back
y para el front. `git push` sigue necesitando autorización explícita (regla 10).

## Reglas obligatorias

1. **Leer antes de tocar.** Antes de modificar un módulo, leer `docs/` correspondiente
   (`06-modelo-de-datos.md`, `04-requisitos.md`, `12-arquitectura-tecnica.md`).
2. **No inventar requisitos.** Si algo no está en `docs/`, se pregunta al dueño del proyecto;
   no se asume.
3. **No tocar dinero ni datos personales sin registro.** Toda operación sobre pagos, montos,
   estados de pedido o datos personales genera entrada en auditoría.
4. **Aislamiento por negocio.** Toda consulta a tablas de negocio filtra por `negocio_id` y
   respeta RLS. Nunca consultas "globales" en endpoints públicos.
5. **Sin datos sensibles en logs** (contraseñas, tokens, OTP, tarjetas, INE).
6. **El dominio no depende de Spring/JPA/HTTP.** Las dependencias apuntan hacia adentro
   (arquitectura hexagonal).
7. **Migraciones versionadas** (Flyway). Prohibido cambiar tablas a mano en cualquier entorno.
8. **Dinero en `DECIMAL`, nunca `float`.**
9. **Commits pequeños por objetivo**, con mensaje en español que explique el "por qué".
10. **No hacer `git push`, `git switch`, reiniciar servicios ni tocar producción** sin
    autorización explícita del dueño.
11. **No escribir pruebas automatizadas salvo que el dueño lo pida**; si se piden, van donde
    el repositorio lo indique. **Excepción obligatoria:** las pruebas de **contrato entre
    servicios** y de **aislamiento entre negocios** siempre se escriben y deben pasar en CI.
11.1 Yo agregaria que en esta ocacion si se haran testing para todo pero antes tenemos que generar cuales serian los test o que esperamos de esa duncion o de algun servicio, controlador etc, para ver todas las opciones porque lo mas complicado es los detalles porque aun no vemos como van a quedar en si.
12. **Estados del pedido**: solo por las transiciones del doc 06. Nunca "saltar" estados.
12.1 Aun hace falta elegir lso estatus de un pedido

## Convenciones técnicas

- Java 21, Spring Boot 3, PostgreSQL 16 + PostGIS, Angular + PWA.
- Paquetes por módulo de negocio, no por capa técnica.
- Nombres de tablas y columnas en español, `snake_case`.
- Nombres de clases y métodos en español para conceptos de negocio (`Pedido`, `Envio`).
- Variables de entorno para todo secreto; `.env.example` documentado, `.env` ignorado.
- Formato de fecha en API: ISO-8601 UTC.

## Definición de "terminado"

Un cambio está terminado cuando: compila, la regla de negocio del documento se cumple, el
flujo se puede recorrer en local y no rompe el aislamiento entre negocios. "Escribí el
código" no es terminado.

## Dónde está cada cosa

| Tema | Documento |
|---|---|
| Requisitos y criterios de aceptación | `docs/04-requisitos.md` |
| Categorías y atributos | `docs/05-catalogo-y-categorias.md` |
| Tablas y reglas de integridad | `docs/06-modelo-de-datos.md` |
| Precios y límites por plan | `docs/07-monetizacion-y-precios.md` |
| Zonas, OTP, fallos de entrega | `docs/08-envios-y-logistica.md` |
| Pagos y CFDI | `docs/09-pagos-y-facturacion.md` |
| Seguridad, KYC, disputas | `docs/10-seguridad-y-confianza.md` |
| Legal México | `docs/11-legal-mexico.md` |
| Stack y estructura | `docs/12-arquitectura-tecnica.md` |
| Fases y orden de construcción | `docs/13-roadmap-mvp.md` |
| Decisiones abiertas | `docs/14-decisiones-pendientes.md` |
| API pública (keys, scopes, webhooks) | `docs/15-api-publica.md` |
| Importación de catálogo y sincronización de stock | `docs/16-sincronizacion-catalogo-stock.md` |
| Cotización del envío y reglas de cobro | `docs/17-cotizador-y-cobro-envio.md` |
| Devoluciones y garantías | `docs/18-devoluciones-y-garantias.md` |
| Calendario comercial y campañas | `docs/19-calendario-comercial.md` |
| Pedidos programados | `docs/20-pedidos-programados.md` |
| Fiscal, cuentas y dinero de terceros | `docs/21-fiscal-y-dinero-de-terceros.md` |
| Fletes y transportistas | `docs/22-fletes-y-transportistas.md` |
| Stack completo, CI/CD, escalado y precios | `docs/23-stack-y-recursos.md` |
| Documentación oficial de cada herramienta | `docs/24-herramientas-con-documentacion.md` |
| Correo, respaldos y monitoreo | `docs/25-operacion-correo-respaldos-monitoreo.md` |
| Seguridad del servidor y accesos | `docs/26-seguridad-servidor-accesos.md` |
| Microservicios, entornos, pruebas y GitFlow | `docs/27-microservicios-arquitecturas-entornos-pruebas.md` |
| Promoción entre entornos y registro de cambios | `docs/28-promocion-entornos-y-registro.md` |
| Configuración, permisos y campañas | `docs/29-configuracion-permisos-campanas.md` |



cambios realizados 
AGENTS, CALUDE NOTAS DEL DUEÑO Y README
00
01
02
03
04
06
07
08
09
10
12
13
14
16
19
22
23
24
26
28

---

## 🗣️ Comentario del dueño (ronda 2)

> «Tambien he visto que existen unas son como calificadores del negocio y que aparecen en google con referencial algo asi es como una card mas o menos eso es lo que quiere ver para ver si lo implementamos para calificar el negocio igual venderlos lo he visto como ves o como funciona mas bien para saber si me conviene venderlos o si se puede hacer y como lo podria hacer?»

## 🤖 Respuesta del agente

Lo que viste son **fichas de Google (Google Business Profile)** con estrellas y reseñas, y a veces
estrellas en los resultados de búsqueda (datos estructurados `AggregateRating`).

- **Sí conviene**: puedes vender "te creo y administro tu ficha de Google" como servicio extra del
  plan (fotos, horario, categoría, respuesta a reseñas). Costo casi cero, ingreso adicional.
- **Las reseñas las escribe el cliente en Google**, no la plataforma: no se inventan ni se compran.
- **Mostrar nuestras estrellas en Google no se promete**: requiere datos estructurados y que Google
  decida mostrarlos; además Google prohíbe reseñas "autoservidas". `[VERIFICAR]` políticas.
- El detalle está en `docs/10-seguridad-y-confianza.md` §5 quater.

Este archivo (`AGENTS.md`) es de **reglas para los agentes**; las decisiones de producto no se
guardan aquí, sino en el documento del tema.

## Revisión obligatoria: un agente desarrolla y OTRO revisa

**Ningún código se commitea sin revisión.** Un subagente desarrolla; **Hermes revisa** con el
checklist de `docs/73` (corre las pruebas, repite los comandos y muta el código). Lo vigila el hook
`dev-y-revisor.py` (pre_tool_call): bloquea el `git commit` que toca `services/**/*.java|sql` si no
hay sello, si el sello no dice **APROBADO**, o si el código cambió después de revisarlo.

El ciclo completo y quién hace qué está en `docs/72` §4. El sello
(`scripts/sellar-revision.sh`) no sustituye a la revisión: son dos candados distintos.

**El checklist de revisión y el formato fijo del veredicto están en `docs/73`** (y en la skill
`revisor-de-entregas`). Ahí se revisa: alcance, evidencia reproducible, commit, pruebas, honestidad y
reglas del repo. Una ✅ sin la salida del comando no cuenta.
