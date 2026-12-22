# 27 — Microservicios, arquitecturas, entornos, pruebas y Git

Decisión del dueño: **microservicios desde el inicio**, con **clean code**, **arquitectura
hexagonal** y **patrones de diseño**, tres ambientes (**dev, qa, prod**), Docker y Kubernetes.
Este documento lo define y dice **lo que cuesta** para que no haya sorpresas.

## 1. Los servicios (contextos delimitados)

Cada servicio es un **contexto de negocio** con su propia base lógica, su propio despliegue y su
propio equipo de código (aunque hoy seas tú).

| # | Servicio | Responsabilidad | Datos que le pertenecen |
|---|---|---|---|
| 1 | **identidad** | Usuarios, perfiles, roles, sesiones, verificación, ARCO | `usuario`, `sesion`, `perfil`, `api_key` |
| 2 | **catalogo** | Negocios *(decisión 209: el negocio vive aquí; la suscripción y los planes van en `pagos`)*, categorías, atributos, productos, precios, stock, búsqueda | `negocio`, `producto`, `categoria`, `atributo`, `stock` |
| 3 | **pedidos** | Carrito, pedido, máquina de estados, cancelaciones | `pedido`, `pedido_item`, `reserva_stock` |
| 4 | **pagos** | Cobros, comisión, liquidaciones, reembolsos, CFDI | `pago`, `liquidacion`, `corte_caja`, `cfdi` |
| 5 | **envios** | Zonas, cotizador, viajes, repartidores, OTP, evidencia | `zona`, `envio`, `viaje`, `otp`, `evidencia` |
| 6 | **notificaciones** | Correo, SMS/WhatsApp, push, plantillas | `notificacion`, `plantilla`, `supresion` |
| — | **gateway** | Puerta de entrada (enruta a cada servicio, valida JWT) | No tiene datos |
| — | **admin-bff** *(fase 2)* | Panel del administrador, agrega datos de varios servicios | No tiene datos |

**Regla:** un servicio **nunca** lee las tablas de otro. Se comunica por API o por eventos.

### ¿Cuántos servicios al inicio? (respuesta corta: tres)

La arquitectura **es de microservicios desde el día 1**, pero no se levantan los siete esqueletos
el primer día. Al inicio se construyen:

| Servicio | Qué entrega | Por qué primero |
|---|---|---|
| **gateway** | Puerta de entrada, validación de JWT, enrutado | Sin él no hay forma ordenada de exponer la API |
| **identidad** | Registro, login, roles, perfiles | Todo lo demás depende de saber quién eres |
| **catalogo** | Negocios, categorías, productos, stock, búsqueda | Es lo que se ve y con lo que se prueba el flujo |

## dudas
1. Que pasa aqui, que pasa con los roles y el permiso en el front, a que voy hace falta que me expliques como van a funcionar pero que va a poder a ser el perfil admin que sera el encargado de todo la plataforma es decir el dueño de la aplicacion y otra cosa como va funcionar los permisos y roles en el front pero cada dueño, es decir que va a poder ver en el front, porque no algun dueño va a poder ver cosas que no le corresponda, hace falta que se revise esa parte de la aplicacion y quiero que quede claro, si vamso a inicar con los usarios micro de usuarios primero vamso a hacer todo el esqueleto, es decir el READMI, los doucmentos que le perteneces a ese micro, despues los archicos CLUDE, AGENTS, SKILL, HOOKS para revisarlo antes de inicar, entonces iniciamos con las tablas por ejemplo revisar toda las anotaciones de esa tabla por ejemplo, despues hara hacemos algo, lo reviso para ir viendo, a que voy que te digo vamos a inicar con usuarios o los roles primero revisar las tablas las relaciones, despues que va a llevar una entidad y de ahi partimos no quiero que desarrolles todo de un una a menso que te diga proque primero quiero ir revisando como vamos a iniciar.

Después, en orden: **pedidos** → **envios** → **pagos** → **notificaciones** → **admin-bff**.

**Por qué no los seis de golpe:** cada servicio vacío consume RAM (≈384 MB), un despliegue, un
pipeline, un historial de migraciones y un lugar más donde buscar errores. Con un solo
desarrollador, seis esqueletos vacíos retrasan la primera pantalla útil.

### Orden de construcción (para no ahogarse)

| Fase | Servicios | Por qué |
|---|---|---|
| 1 | identidad + catalogo + gateway | Lo mínimo con lo que ya se ve algo |
| 2 | pedidos | El flujo de compra |
| 3 | envios | Cotizador, OTP, reparto |
| 4 | pagos | Cobros y liquidaciones |
| 5 | notificaciones | Correo y mensajes |
| 6 | admin-bff | Panel completo |

## 2. Arquitectura dentro de cada servicio

**Hexagonal (puertos y adaptadores) + clean code + DDD táctico.**

```
servicio/
 ├── domain/            ← Java puro: entidades, value objects, reglas, eventos
 │     ├── model/
 │     ├── event/
 │     └── exception/
 ├── application/       ← casos de uso + puertos (interfaces)
 │     ├── port/in/     (casos de uso)
 │     ├── port/out/    (repositorios, clientes, colas)
 │     └── service/
 ├── adapter/
 │     ├── in/web/      (REST controllers, DTOs, mappers)
 │     ├── in/messaging/(consumidores de eventos)
 │     ├── out/persistence/ (JPA, repositorios)
 │     └── out/client/  (clientes HTTP hacia otros servicios)
 └── config/            (Spring, seguridad, beans)
```

Reglas que se verifican con **ArchUnit** en CI:

1. `domain` no importa Spring, JPA, Jackson ni HTTP.
2. `application` solo depende de `domain` y de sus puertos.
3. `adapter` depende de `application`, nunca al revés.
4. Un servicio no importa clases de otro servicio: se usa su API o un contrato.

### Patrones y dónde se usan (los que sí aplican)

| Patrón | Dónde | Para qué |
|---|---|---|
| **Repository** | Adaptador de persistencia | Aislar la base del dominio |
| **Adapter** | Todo `out/` | Cambiar pasarela/base sin tocar reglas |
| **Factory** | Creación de pedidos | Construir un pedido válido de una vez |
| **Strategy** | Cálculo de envío, comisión, métodos de pago | Cambiar regla sin `if` gigantes |
| **State** | Estado del pedido y del envío | Transiciones válidas y auditables |
| **Observer / eventos** | `pedido.pagado`, `stock.descontado` | Desacoplar servicios |
| **Outbox** | Publicación de eventos | No perder eventos si falla la red |
| **Saga (coreografiada)** | Pedido → pago → envío | Transacción distribuida sin bloqueos |
| **Anti-corruption layer** | Integración con P1 y pasarela | Que su modelo no contamine el nuestro |
| **Circuit Breaker / Retry** | Llamadas a servicios externos | Que un fallo no se propague |
| **Idempotency key** | Crear pedido, cobrar, stock | Reintentos seguros |
| **CQRS ligero** | Reportes | Leer distinto de escribir, sin complicar el resto |

Lo que **no** se usa: event sourcing completo, CQRS con dos bases, microservicios por entidad.

## 3. Comunicación entre servicios

| Tipo | Cuándo | Ejemplo |
|---|---|---|
| **Síncrona (REST)** | Necesito respuesta ahora | Pedidos pregunta stock a Catálogo al confirmar |
| **Asíncrona (eventos)** | Puedo esperar y no quiero acoplarme | `pedido.pagado` → Pagos liquida, Envíos libera, Notificaciones avisa |

### La transacción distribuida (lo más delicado)

Un pedido toca tres servicios. No hay transacción única, así que se usa **saga coreografiada**:

```
1. pedidos crea el pedido (estado CREADO, idempotency key)
2. pedidos reserva stock en catalogo  → si falla, pedido CANCELADO
3. pagos cobra                      → si falla, se libera reserva
4. pagos emite pedido.pagado
5. envios asigna repartidor y genera OTP
6. envios emite envio.entregado → pagos libera al negocio, pedidos cierra
```

Cada paso tiene **compensación** (liberar reserva, reembolsar, devolver stock). Todo evento se
guarda en la tabla `outbox` del servicio que lo emite y se publica con reintentos.

## 4. Datos: una base física, esquemas separados

| Decisión | Por qué |
|---|---|
| **Un servidor PostgreSQL** con **un esquema por servicio** (`identidad`, `catalogo`, `pedidos`, `pagos`, `envios`, `notificaciones`) | Con un VPS pequeño, seis servidores de base es imposible |
| **Sin consultas entre esquemas** | Se respeta el aislamiento lógico desde el día 1 |
| **Sin `JOIN` entre servicios** | Si necesito datos de otro, los pido por API o guardo una copia |
| Migrar a base por servicio | Cuando el volumen o el equipo lo exijan; el código no cambia porque ya está aislado |

Excepción pragmática: **reportes** del admin pueden leer con un usuario de solo lectura y vistas
materializadas; eso no rompe la arquitectura porque es lectura, no lógica de negocio.

## 5. Entornos (dev, qa, prod)

| Entorno | Dónde | Para qué | Base de datos |
|---|---|---|---|
| **dev** | Tu laptop, Docker Compose | Desarrollar | Datos falsos (seeders) |
| **qa** | VPS, namespace `qa` | Probar antes de publicar | Copia anonimizada de prod |
| **prod** | VPS, namespace `prod` | Usuarios reales | Real |

Reglas:
1. **Nadie prueba en producción.** Nunca.
2. **Los datos de prod no se copian a qa sin anonimizar** (teléfonos, direcciones, RFC).
3. Cada entorno tiene su **propio `.env`**, su base y sus llaves. Las de prod no se usan en qa.
4. Migraciones corren primero en qa; si fallan, no pasan a prod.
5. El mismo artefacto (imagen Docker etiquetada por commit) se promueve: qa → prod. No se
   recompila.

## 5 quater. ¿Y una PC propia para los entornos?

Documentado aparte, con requisitos y riesgos: **`35-infraestructura-casera.md`**.
Resumen: **DEV y QA en la PC del dueño (sí)**; PROD en casa **solo** con UPS, túnel, respaldos fuera
de casa y monitoreo — y aun así la luz puede costar lo mismo que el VPS.

## 6. Docker y Kubernetes en el VPS

| Pieza | Decisión |
|---|---|
| **Imágenes** | Multi-stage: build con Maven, runtime con JRE slim, usuario no root |
| **Registro** | GitHub Container Registry (gratis en repo privado) |
| **Etiquetas** | `servicio:sha-<commit>` + `servicio:qa` / `servicio:prod` |
| **Kubernetes** | **k3s** (K8s ligero, ~400 MB) — no un cluster completo |
| **Ingress** | Traefik (viene con k3s) + cert-manager para TLS |
| **Namespaces** | `qa` y `prod` (y `monitoring`) |
| **Manifiestos** | YAML versionado; Helm cuando duela repetir |
| **Límites** | `requests`/`limits` de CPU y RAM por servicio (obligatorio) |
| **Salud** | `livenessProbe` y `readinessProbe` en cada servicio (`/actuator/health`) |
| **Secretos** | `Secret` de K8s + **SOPS/Sealed Secrets** cifrados en Git |
| **Persistencia** | PostgreSQL con `PersistentVolume` en el VPS (o base externa después) |

### Presupuesto de memoria de UN entorno completo [ESTIMACIÓN]

| Componente | RAM |
|---|---|
| k3s | 400 MB |
| Traefik | 120 MB |
| PostgreSQL + PostGIS | 700 MB |
| Redis | 200 MB |
| Gateway | 300 MB |
| identidad / catalogo / pedidos / pagos / envios | 5 × 384 = 1,920 MB |
| notificaciones | 256 MB |
| Observabilidad básica | 500 MB |
| Sistema + reserva | 500 MB |
| **Total** | **≈ 4,900 MB** |

Conclusión honesta: **un entorno de microservicios no cabe en 4 GB.**

| Opción | VPS | Qué cabe | Costo | Estado |
|---|---|---|---|---|
| A | VPS-1 4 GB (€4.49 ≈ $96) | 1 entorno apretado | $96/mes | Descartada |
| **B** | **VPS-2 8 GB (~€11 ≈ $236)** | **PROD completo + QA encendido solo al probar** | **~$236/mes** | ✅ **ELEGIDA** |
| C | b3-8 8 GB (€37.54 ≈ $806) | QA + PROD siempre encendidos | $806/mes | Descartada |
| D | b3-16 16 GB (€74.96 ≈ $1,610) | los 3 entornos | $1,610/mes | Futuro |

**Decidido (04-12-2026): opción B.** DEV en la PC del dueño, PROD siempre en el VPS y **QA se
levanta solo cuando se prueba** (se escala a cero el resto del tiempo). Ahorra ~$570/mes frente al
b3-8.

## 7. Pruebas: qué se prueba y con qué

### Pirámide (proporción objetivo)

| Nivel | Qué prueba | Herramienta | Proporción |
|---|---|---|---|
| **Unitarias** | Reglas del dominio (sin base ni red) | JUnit 5 + AssertJ | ~70 % |
| **Integración** | Adaptadores: base, repos, controllers | **Testcontainers** (Postgres real) | ~20 % |
| **Contrato** | Que un servicio no rompa a otro | **Pact** (o Spring Cloud Contract) | ~5 % |
| **E2E** | Flujos completos del usuario | **Playwright** en QA | ~5 % |

Reglas:

1. Las **unitarias son rapidísimas** (milisegundos): el dominio no toca Spring.
2. Las de **integración usan Postgres de verdad** (Testcontainers), no H2. H2 miente.
3. **Pruebas de aislamiento obligatorias**: un negocio no ve datos de otro (RLS y API).
4. **Pruebas de la máquina de estados**: no se puede saltar de `CREADO` a `ENTREGADO`.
5. **Pruebas de idempotencia**: pagar dos veces no cobra dos veces.
6. **Pruebas de cotizador**: cada banda de distancia y el recargo fuera de horario.
7. **Contrato entre servicios**: si Pedidos cambia un campo, el test rompe antes de producción.
8. **E2E solo de los 5 flujos críticos**: registro, buscar, pedir, pagar, entregar.
9. **Prueba de carga** con k6 antes de abrir a más negocios (no antes).
10. Cobertura: no es una meta en sí; se vigila el **dominio** (≥80 %) y no se persigue el 100 %.

### Cuándo se ejecuta cada una

| Momento | Qué corre |
|---|---|
| Al guardar (local) | Unitarias del módulo tocado |
| En cada PR (CI) | Unitarias + integración + contrato + ArchUnit + análisis |
| Al fusionar a `develop` | Todo + despliegue a **dev** |
| Al cortar release | Todo + despliegue a **qa** + E2E (Playwright) |
| Al publicar en `main` | Promoción del mismo artefacto a **prod** + smoke tests |

### Política de pruebas aprobada por el dueño (29-11-2026)

| Tipo de prueba | ¿Obligatoria? |
|---|---|
| **Contrato entre servicios** | ✅ **Sí, siempre** (un cambio de API no puede romper otro servicio) |
| **Aislamiento entre negocios** | ✅ **Sí, siempre** (un negocio no puede ver datos de otro) |
| Unitarias, integración, E2E | Solo cuando el dueño lo pida |

Razón: esas dos protegen **dinero y datos personales**. Las demás mejoran la calidad, pero su
ausencia no pone en riesgo legal ni económico inmediato. `AGENTS.md` se actualizó con esta
excepción.

## 8. Git: GitFlow simplificado

Con tres entornos, GitFlow encaja mejor que ramas sueltas:

| Rama | Vive en | Entorno | Regla |
|---|---|---|---|
| `main` | Producción | **prod** | Solo merges desde `release/*` o `hotfix/*`; etiquetada `vX.Y.Z` |
| `develop` | Integración | **dev** | Base del trabajo diario |
| `feature/*` | Una funcionalidad | — | Sale de `develop`, PR a `develop` |
| `release/*` | Preparación | **qa** | Sale de `develop`, recibe solo correcciones |
| `hotfix/*` | Urgencia | prod + dev | Sale de `main`, vuelve a `main` y a `develop` |

Flujo de una funcionalidad:

```
develop → feature/cotizador-bandas → PR → develop (CI verde) → release/0.3.0
   → despliegue qa → pruebas → main (tag v0.3.0) → producción → merge a develop
```

Reglas:

1. **Conventional Commits**: `feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`.
2. Un PR = un objetivo. Sin PRs de 40 archivos.
3. `main` y `develop` protegidas: nadie empuja directo (aunque seas tú).
4. Cada merge a `develop` despliega dev; cada `release/*` despliega qa.
5. `hotfix` se despliega a prod **y** se vuelve a integrar a `develop` (si no, el bug regresa).
6. **No `git push` sin aprobación del dueño** (regla de `AGENTS.md`).

Cuándo migrar a **trunk-based**: cuando haya CI rápido, pruebas confiables y despliegue continuo;
ahí las ramas largas estorban. Hoy, con agentes trabajando en paralelo, GitFlow evita que se
pisen.

## 9. Riesgos de microservicios en este proyecto (y su mitigación)

| Riesgo | Impacto | Mitigación |
|---|---|---|
| **Costo de infraestructura** | 3.4× más caro que monolito (8 GB vs 4 GB) | Aceptado por decisión del dueño; se mide cada mes |
| **Latencia entre servicios** | Una pantalla hace 3–5 llamadas | Gateway + caché + llamadas en paralelo |
| **Transacciones distribuidas** | Un pedido puede quedar a medias | Saga + outbox + idempotencia + reconciliación |
| **Depuración difícil** | "¿Dónde se perdió el pedido?" | Trace ID en todos los logs (OpenTelemetry) |
| **Más despliegues que cuidar** | 6 servicios × 2 entornos | k3s + Helm + CI/CD automatizado |
| **Sobre-ingeniería** | Meses sin usuarios | Construir en el orden de la §1, un servicio por fase |
| **Un solo desarrollador** | Tiempo | Agentes (Orca/Claude Code/dsh) con tareas acotadas y commits chicos |

## 10. Lo que hay que decidir de aquí en adelante

1. Confirmar el tamaño de VPS (A, B o C de la §6).
2. ✅ **Resuelto (decisión 238): Docker Compose en la PC durante el MVP; k3s después.** (k3s desde el inicio es
   coherente con microservicios, pero retrasa la primera pantalla).
3. ¿Contrato entre servicios con Pact o con Spring Cloud Contract?
4. ¿Redis compartido para sesiones y caché (recomendado) o sesiones solo con JWT?
5. ¿Se usa `admin-bff` desde el inicio o el panel consume las APIs directamente?

## dudas
1.  no veo SOLID para que lo anotes
2. hay que bloquear todo, por ejemplo que no se puda hacer push directo a las ramas por regla hayq ue decir cuales, tambien en la base de datos, nadie ejecuta por si en produccion, igual habra varias bases para prod y para qa no?

---

## 🗣️ Comentarios del dueño

> «yo quiero microservicios desde el inicio… ¿qué microservicios vamos a tener al momento?»

## 🤖 Respuesta del agente (Hermes)

Aplicado: arquitectura de microservicios completa. Al inicio solo **tres**: gateway, identidad y catalogo; después pedidos, envios, pagos, notificaciones y admin-bff (§1).

## 📌 Pendientes para cerrar este documento

- [x] Resuelto (decisión 238): Docker Compose en el MVP; k3s cuando haya VPS.
