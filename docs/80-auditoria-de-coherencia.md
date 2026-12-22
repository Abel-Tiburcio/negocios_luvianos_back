# 80 — Auditoría de coherencia de los documentos

**Estado:** ✅ Q1 a Q7 contestadas (decisiones 236–242) y correcciones aplicadas (22-12-2026) · **Base:** `dev` en `5bdff9a`

> **Para qué sirve.** Encontrar los lugares donde dos documentos dicen cosas distintas **antes de programar**, para que
> después no haya que rehacer código. Cada hallazgo dice **dónde está**, **qué dice cada documento**, **qué
> recomiendo** y **qué necesito que decidas**. Solo documentos: no se cambia nada hasta que contestes.

---

## 0. Qué revisé y qué no (para que sepas hasta dónde llega)

**Revisé** con búsquedas dirigidas en los 86 archivos de `docs/`, más lectura de las partes que salieron:
- los **planes y precios** (`07`, `14`, `23`, `36`, `98`);
- la **infraestructura** (`23`, `27`, `35`, `36`, `37`, `40`);
- los **estados del pedido y del envío** (`06`, `18`, `20`, `43`) y `AGENTS.md` 12.1;
- la **sesión y el JWT** (`55`, `59`, `70`, `71`);
- las **marcas de «no aprobado»** (`[POR APROBAR]`, `[SUPUESTO]`, `[VERIFICAR]`, `[FALTA]`);
- las **reglas del repositorio** (`AGENTS.md`, `CLAUDE.md`).

**No revisé** línea por línea los 86 documentos. Puede haber más choques en temas que no busqué (por ejemplo textos
de pantallas o ejemplos numéricos sueltos). Si quieres, una segunda pasada cubre el resto.

---

## 1. Resumen

| # | Hallazgo | Gravedad | Qué cambia si no se corrige |
|---|---|---|---|
| **H1** | `docs/98` (control de cifras) tiene **planes viejos** marcados como aprobados | 🔴 Alta | Se programarían precios y comisiones equivocados |
| **H2** | k3s o Docker Compose: **sigue sin decidirse** y tres documentos dicen cosas distintas | 🔴 Alta | Cambia cómo se empaqueta y se despliega todo |
| **H3** | Los **nodos** y los planes «VPS» no existen con una sola PC | 🟡 Media | Se prometería algo que no se puede cumplir |
| **H4** | Los **estados del pedido y del envío** están repartidos en cuatro documentos y `AGENTS.md` 12.1 sigue abierto | 🔴 Alta | `pedidos` y `envios` se construirían sobre estados que se contradicen |
| **H5** | **HS256 o RS256** cuando haya un segundo servicio que valide tokens | 🟡 Media | Cambiar después obliga a tocar `identidad` |
| **H6** | `CLAUDE.md` dice «no escribir pruebas», `AGENTS.md` exige pruebas | 🟡 Media | Un agente puede hacer lo contrario de lo que otro espera |
| **H7** | Hay **cifras que son supuestos** y puntos **pendientes del abogado** repartidos en 15 documentos | 🟡 Media | Fijar precios o promesas legales sin base |
| **H8** | Quedan marcas `[POR APROBAR]` y «visto bueno pendiente» en documentos que ya se usan | 🟢 Baja | Confusión sobre qué está decidido |

---

## 2. Hallazgos

### H1 — Planes y precios: `docs/98` contradice lo aprobado

| Documento | Qué dice |
|---|---|
| `docs/36` §4 (aprobado 04-12-2026, opción A) | Gratis **$0**, Básico **$170**, Intermedio **$320**, Pro **$520**, Ultra **$900**; comisiones 8 / 5 / 4 / 2 / 0 %; **«La escalera B y el +25 % quedaron sin efecto»** |
| `docs/23` §10 | **Los mismos precios** que `docs/36`, pero el encabezado todavía dice «**[POR APROBAR — decisión 43]**» |
| `docs/98` (control de cifras) línea 161 | «Escalera **B** (elegida): Gratis $0/8 % · Básico **$100**+4 % · Negocio **$300**+2 % · Pro **$700**+0 % — **[APROBADO 04-12-2026]**» y «Lista con prepago (+25 %): $125 · $375 · $875» |
| `docs/14` P5 | «Precios y límites de los planes pagados: **Pospuesto al final** (decisión 43)» |
| Envíos de cortesía del plan gratis | `docs/98`: **5** (primer mes) · `docs/36` §4: **1** (primer mes) |

**Por qué importa.** `docs/98` es el documento que dice «de dónde sale cada cifra». Si alguien programa desde ahí, usaría
cuatro planes con precios que ya no existen.
**Recomiendo:** que `docs/36` sea la fuente (es la más reciente y dice expresamente que reemplaza a las anteriores),
corregir `docs/98`, el encabezado de `docs/23` y la fila P5 de `docs/14`.

### H2 — k3s contra Docker Compose

| Documento | Qué dice |
|---|---|
| `docs/27` §6 y §10 | Propone **k3s** (Kubernetes ligero), y **deja abierta** la pregunta «¿k3s desde el día 1 o Docker Compose en la fase 1 y k3s en la fase 2?» |
| `docs/40` §1 | «**k3s de un nodo**» como si ya estuviera decidido |
| `docs/14` línea 157 | «**k3s en el VPS**» |
| `docs/35` y decisión 213 | El servidor es **tu PC con Linux**, sin VPS todavía |
| `docs/72` línea 123 | Hoy ya se levanta PostgreSQL con **`docker compose`** (`infra/docker-compose.yml`) |

**Por qué importa.** Es la forma de empaquetar y desplegar todo. Con k3s hay que aprender y mantener Kubernetes; con
Compose es un archivo por entorno.
**Recomiendo:** **Docker Compose en la PC durante el MVP**, y pasar a k3s solo cuando haya VPS o más de un servidor. Los
servicios no cambian: lo que cambia es solo cómo se lanzan.

### H3 — Nodos y planes «VPS»

| Documento | Qué dice |
|---|---|
| `docs/36` §4 | Pro → **«VPS compartida»**, Ultra → **«VPS propia»** como parte del plan |
| `docs/36` y `docs/37` | Un **nodo** por negocio y conectividad entre nodos |
| `docs/46` §5 | El admin «mueve negocios entre nodos (PC ↔ VPS)» |
| `docs/75`, `docs/27`, decisión 213 | Hay **un solo servidor central** (tu PC) |

**Por qué importa.** Con una sola PC no puedes ofrecer «VPS propia» a un cliente Ultra. Es una promesa comercial.
**Recomiendo:** dejar los nodos y las VPS para **después del MVP**. Los planes mantienen sus límites de productos y
envíos, pero **sin ofrecer VPS** hasta que exista. Se quita «mover entre nodos» de las pantallas del admin (M12 queda
como un solo servidor).

### H4 — Estados del pedido y del envío

| Dónde | Qué estados hay |
|---|---|
| `docs/06` §5 (pedido) | `CREADO → PAGADO → PREPARANDO → LISTO → ASIGNADO → EN_RUTA → ENTREGADO → CERRADO`; además `CANCELADO`, `FALLIDO`, `EN_DISPUTA`, `REINTENTO`, `DEVUELTO` |
| `docs/06` línea 123 (**envío**) | `POR_ASIGNAR`, `ASIGNADO`, `ACEPTADO`, `EN_RUTA`, `ENTREGADO`, `FALLIDO` |
| `docs/20` (programados) | Agrega **`PROGRAMADO`** entre `PAGADO` y `PREPARANDO` |
| `docs/32` (pruebas) | (Retirado) Había anotado `RECHAZADO` como estado; es parte de `PAGO_RECHAZADO`, un error de pago, no un estado del pedido |
| `AGENTS.md` 12.1 | «**Aún hace falta elegir los estatus de un pedido**» |

**Por qué importa.** `ASIGNADO` aparece **en el pedido y en el envío** con significados que se pueden confundir. Y hay
estados (`ACEPTADO`, `PROGRAMADO`) que solo viven en un documento. `pedidos` y `envios` se construyen
justo sobre esto.
**Recomiendo:** escribir **un solo documento** de la máquina de estados (pedido y envío, con quién puede hacer cada
cambio y qué lo dispara) y que el resto lo cite. Es lo siguiente que conviene escribir.

### H5 — HS256 o RS256

| Documento | Qué dice |
|---|---|
| `docs/55`, `59`, `70`, `71` | El acceso se firma con **HS256** (una clave secreta compartida) |
| `docs/70` y `71` | «Si el gateway valida sin el secreto, se pasa a **RS256**» (clave pública) |
| `docs/71` | La lista de sesiones cerradas pasa a **Redis** cuando haya más de una instancia |

**Por qué importa.** Con HS256, **cada servicio que valide un token necesita la clave secreta**: mientras más servicios
(`catalogo`, `pedidos`…), más lugares donde puede filtrarse. Con RS256 solo `identidad` tiene la clave que firma; los
demás tienen la pública, que no se puede usar para falsificar.
**Recomiendo:** pasar a **RS256 antes de construir el segundo servicio**. Hoy cuesta poco (solo `identidad` firma);
después hay que coordinar todos los servicios.

### H6 — Reglas del repositorio: pruebas

| Documento | Qué dice |
|---|---|
| `CLAUDE.md` línea 15 | «**No escribir pruebas automatizadas** salvo que el dueño lo pida» |
| `AGENTS.md` líneas 39 y 40 | La consulta nueva trae **«su prueba»** y toda relación nueva **«trae su prueba que cuenta consultas»** |

**Por qué importa.** Un agente que lea solo `CLAUDE.md` no escribe pruebas, y uno que lea `AGENTS.md` sí.
**Recomiendo:** aclarar en `CLAUDE.md` que, en esta fase, **las pruebas que pide `AGENTS.md` sí se escriben** (ya existen
520 `@Test` en `identidad`) y que lo que no se hace son pruebas **extra** que nadie pidió.

### H7 — Cifras supuestas y puntos pendientes del abogado

| Marca | Dónde | Qué significa |
|---|---|---|
| `[SUPUESTO]` | `docs/98`: **31**; también `07`, `08`, `09`, `17`, `34`, `35` | Número de ejemplo, no medido: **no sirve para fijar precios finales** (gasolina, rendimiento de la moto, velocidad, topes de efectivo) |
| `[VERIFICAR]` (abogado o contador) | `11`: 8 · `21`: 5 · `24`: 5 · `22`: 3 · `10`: 2 · `19`: 2 · `14`: 2 · `38`: 2 · y otros | Punto legal o fiscal sin confirmar |
| `[FALTA]` | `docs/35`: 2 | Tamaño del SSD y otro dato de tu PC |

**Para el abogado**, la lista consolidada que ya tenemos: (a) la decisión 228, el reparto a cargo del negocio, por la
reforma de plataformas digitales; (b) la **carta responsiva** del repartidor; (c) medicamentos y COFEPRIS (`docs/11`);
(d) perecederos pagados por transferencia o tarjeta (`docs/11`); (e) lo fiscal de `docs/21`.
**Recomiendo:** que las 20 entregas de prueba (decisiones 227 y 235) sean el primer paso real, porque fijan **a la vez**
el pago del repartidor, las tarifas de envío y la alerta de viaje sin repartidor, y convierten los `[SUPUESTO]` de
`docs/98` en cifras medidas.

### H8 — Marcas viejas

- `docs/00` marca los documentos 01 a 04 como «**cerrado (visto bueno pendiente)**» (4 filas).
- `docs/07` y `docs/23` tienen un `[POR APROBAR]` cada uno (el de `docs/23` es parte de H1).
- Los documentos de revisión (`docs/72`, `docs/74`, `docs/99`) ya están al día.

**Recomiendo:** darles su estado real al cerrar H1 (el de `docs/07` línea 1060 es una propuesta que hay que aprobar o
retirar).

---

## 3. Lo que sí está en orden

- **Terminología:** la palabra «variante» no se usa donde no debe (solo en el historial que explica el cambio a «artículo»).
- **Sesión y roles:** `docs/55`, `59`, `61`, `67`, `69` y `70` ya reflejan el código de `identidad` (API 1.5.1).
- **Un pedido = un negocio:** corregido en `docs/02` y consistente con `docs/06`.
- **Código de entrega de 5 dígitos, un solo precio por artículo, empleado que compra y no califica, dos apps:** todo
  registrado en `docs/14` (decisiones 214 a 235) y reflejado en `docs/40`, `docs/42`, `docs/46`, `docs/75` y
  `docs/76` a `docs/79`.
- **Documentos de tortillería** (`61`, `62`, `68`) mencionan Flutter porque hablan de **otro proyecto**; no son una
  contradicción.

---

## 4. Preguntas para el dueño

| # | Pregunta | Opciones | Mi recomendación | Por qué |
|---|---|---|---|---|
| **Q1** | ¿Los precios vigentes son los de `docs/36` ($0 / $170 / $320 / $520 / $900)? | a) Sí, corrijo `docs/98`, `docs/23` y `docs/14` · b) No, valen los de `docs/98` | **a) Sí** | Es lo más reciente y dice que reemplaza a lo anterior |
| **Q2** | ¿Cuántos envíos de cortesía tiene el plan gratis? | a) **1** (primer mes), como `docs/36` · b) **5**, como `docs/98` | **a) 1** | Dijiste que los envíos gratis son pocos y solo para probar; `docs/36` es el aprobado más reciente |
| **Q3** | ¿Docker Compose o k3s para el MVP? | a) Docker Compose en tu PC; k3s después · b) k3s desde ya | **a) Docker Compose** | Un archivo por entorno, sin aprender Kubernetes, y los servicios no cambian cuando pases a k3s |
| **Q4** | ¿Los nodos y las «VPS» de los planes Pro y Ultra quedan para después del MVP? | a) Sí · b) No, los quiero en el MVP | **a) Sí, después** | Con una sola PC no se pueden ofrecer; no cambia los límites de productos ni de envíos |
| **Q5** | ¿Escribo ahora **un solo documento de estados** del pedido y del envío? | a) Sí, es lo siguiente · b) Después | **a) Sí, ahora** | `pedidos` y `envios` se construyen encima; con los estados repartidos habría que rehacer código |
| **Q6** | ¿Se pasa el JWT a **RS256** antes del segundo servicio? | a) Sí · b) No, se queda HS256 | **a) Sí, antes de `catalogo`** | Hoy solo `identidad` firma; con más servicios, la clave secreta se copia a cada uno |
| **Q7** | ¿Aclaro en `CLAUDE.md` que las pruebas que exige `AGENTS.md` sí se escriben? | a) Sí · b) No toco `CLAUDE.md` | **a) Sí** | Dos reglas contradictorias confunden a quien trabaje en el repositorio |

---

## 5. Qué sigue

1. Contestas **Q1 a Q7**.
2. Registro las respuestas como decisiones **236 en adelante** en `docs/14`, corrijo `docs/98`, `docs/23`, `docs/36`,
   `docs/40`, `docs/46`, `CLAUDE.md` y lo que corresponda, y cierro H8.
3. Escribo el documento de **estados del pedido y del envío** (si contestas Q5 que sí).
4. Después: el **plan maestro** (servidor, front y back por fase, y la regla para que nada congelado cambie sin tu
   aprobación).
