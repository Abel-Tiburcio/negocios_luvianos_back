# 38 — Nombres: dominio, aplicaciones, servicios y convenciones

> Documento pedido por el dueño (04-12-2026): *"anota un documento con los nombres de cómo van a quedar
> las aplicaciones, los nombres de todo, para decidir por ejemplo el nombre del dominio, el nombre de los
> proyectos, de cada cosa, para ver cómo le ponemos."*
>
> **Para qué sirve:** que ningún nombre se invente a la mitad del desarrollo. Aquí se decide una vez y
> todos los documentos y el código usan lo mismo.

## 1. Marca y dominio

| Cosa | Nombre | Estado |
|---|---|---|
| **Marca / producto** | **Ruta Luvianos** | ✅ Decidido |
| Dominio principal | **rutaluvianos.com** | ✅ **Verificado libre hoy (whois, 04-12-2026)** |
| Dominio de respaldo | **ruta-luvianos.com** → redirige 301 al principal | ✅ Verificado libre |
| Dominio `.mx` (opcional) | `rutaluvianos.mx` | `[VERIFICAR]` en nic.mx (el whois de `.mx` no responde por consola) |
| Cómo se dice | "Ruta Luvianos" (nunca "RutaLuvianos" ni "Ruta Luvianos app") | Convención |

**Por qué sin guion el principal:** se dicta más fácil por teléfono ("ruta luvianos punto com") y el
guion solo se queda como respaldo de quien se equivoque al escribirlo.

## 2. Subdominios (qué vive en cada uno)

| Subdominio | Qué es | Quién entra |
|---|---|---|
| `www.rutaluvianos.com` | Tienda del cliente (la PWA) | Cliente |
| `rutaluvianos.com` | Lo mismo que `www` (sin redirección molesta) | Cliente |
| `negocios.rutaluvianos.com` | Panel del negocio | Negocio |
| `reparto.rutaluvianos.com` | App del repartidor | Repartidor |
| `admin.rutaluvianos.com` | Panel de administración | **Solo tú** (2 pasos obligatorio) |
| `api.rutaluvianos.com` | API pública del gateway (para la P1 y futuros integradores) | Sistemas con API key |
| `estado.rutaluvianos.com` | Página de estado (¿está arriba el servicio?) | Cliente y negocio |
| `qa.rutaluvianos.com` | Entorno de pruebas (se apaga cuando no se usa) | Tú |
| `nodos.rutaluvianos.com` | Registro interno de nodos (`casa.nodos…`, `vps1.nodos…`) | Solo el plano de control |

## 3. Correos del dominio

| Correo | Para qué |
|---|---|
| `hola@rutaluvianos.com` | Contacto general (el que se publica) |
| `soporte@rutaluvianos.com` | Quejas, dudas, devoluciones |
| `facturas@rutaluvianos.com` | CFDI y cobranza a negocios |
| `alertas@rutaluvianos.com` | Alertas técnicas (caídas, respaldos) |
| `no-responder@rutaluvianos.com` | Envíos automáticos (con SPF/DKIM/DMARC) |

## 4. Aplicaciones que ve la gente (nombres visibles)

| Nombre visible | Para quién | Tipo técnico |
|---|---|---|
| **Ruta Luvianos** | Cliente: buscar y comprar | PWA Angular |
| **Ruta Luvianos Negocios** | Negocio: catálogo, pedidos, campañas | Web Angular |
| **Ruta Luvianos Reparto** | Repartidor: entregas asignadas | PWA Angular |
| **Ruta Luvianos Admin** | Tú: nodos, dinero, planes, soporte | Web Angular (protegida) |

> Todos comparten el mismo diseño (una sola identidad visual), pero se sienten distintas: el negocio no
> ve precios de comisión del cliente, y el repartidor no ve dinero.

## 5. Servicios (nombres técnicos, los que van en el código)

| Servicio | Qué hace | Nombre del repo/imagen |
|---|---|---|
| `gateway` | Puerta única: valida sesión, enruta, limita peticiones | `rl-gateway` |
| `identidad` | Registro, login, sesiones, permisos, KYC | `rl-identidad` |
| `catalogo` | Productos, artículos, categorías, precios, imágenes | `rl-catalogo` |
| `pedidos` | Carrito, pedido, estados, devoluciones | `rl-pedidos` |
| `envios` | Zonas, cotización, asignación, códigos, evidencia | `rl-envios` |
| `pagos` | Cobros, suscripciones, cortes, liquidación | `rl-pagos` |
| `notificaciones` | Correo y avisos | `rl-notificaciones` |
| `indice` | Índice del catálogo para el buscador (doc 36 §9) | `rl-indice` |
| `control` | Plano de control: nodos, métricas, panel admin | `rl-control` |
| `nodo-agente` | Agente que corre en cada nodo (túnel, latido, respaldos) | `rl-nodo-agente` |
| `bot` | Bot de búsqueda (filtros + respuestas cortas) | `rl-bot` |
| `admin-bff` | Datos agregados para el panel de administración | `rl-admin-bff` |

**Regla:** el prefijo `rl-` es para repos, imágenes de contenedor y nombres de servicio en k3s. En la
base de datos y en las URLs **no** se usa prefijo (ver §7).

## 6. Repositorios (una decisión pendiente)

| Opción | Cómo queda | Cuándo conviene |
|---|---|---|
| **A. Un solo repositorio (monorepo)** ⭐ | `rutaluvianos/` con `/services`, `/web`, `/docs`, `/infra` | Un solo desarrollador (tu caso); cambios que tocan varios servicios a la vez |
| B. Un repo por servicio | `rutaluvianos-identidad`, `-catalogo`… | Varios equipos; despliegues independientes |

**Recomendación: A (monorepo)**, con cada servicio en su carpeta y su propio despliegue. Se puede
partir después sin perder historia.

## 7. Base de datos y convenciones de nombres

| Elemento | Convención | Ejemplo |
|---|---|---|
| Cluster / instancia | `rl-pg` | — |
| Esquemas (uno por servicio) | `identidad`, `catalogo`, `pedidos`, `envios`, `pagos`, `notificaciones`, `indice` | — |
| Tablas y columnas | **snake_case, singular** | `producto`, `articulo`, `precio_evento` |
| Llaves | `id`, `<tabla>_id` | `producto_id` |
| Fechas | sufijo `_en` / `_desde` / `_hasta` | `creado_en`, `vigente_hasta` |
| Booleanos | prefijo `es_` / `requiere_` | `es_fragil`, `requiere_refrigeracion` |
| Dinero | `DECIMAL(12,2)` + moneda cuando aplique | `total`, `moneda` |
| Índices | `idx_<tabla>_<columna>` | `idx_pedido_negocio_id` |
| Restricciones | `fk_`, `uq_`, `ck_` | `uq_articulo_sku` |

## 8. Código: paquetes y proyectos

| Elemento | Nombre | Ejemplo |
|---|---|---|
| Paquete Java base | `mx.rutaluvianos` | `mx.rutaluvianos.catalogo.domain` |
| Workspace Angular | `rutaluvianos-web` | — |
| Proyectos Angular | `cliente`, `negocios`, `reparto`, `admin` | `ng build cliente` |
| Variables de entorno | prefijo `RL_` | `RL_DB_URL`, `RL_HMAC_SECRET` |
| Buckets de almacenamiento | `rl-imagenes`, `rl-respaldos` | — |
| Volúmenes Docker | `rl-datos-<servicio>` | `rl-datos-pg` |

## 9. Nodos (las máquinas)

| Nodo | Nombre | Hostname interno | Dónde |
|---|---|---|---|
| Tu PC | `nodo-casa` | `casa.nodos.rutaluvianos.com` | Casa |
| Primera VPS de negocio | `nodo-vps-1` | `vps1.nodos.rutaluvianos.com` | Nube |
| Segunda VPS de negocio | `nodo-vps-2` | `vps2.nodos.rutaluvianos.com` | Nube |
| Plano de control | `control` | (su propio subdominio: `api.` y `admin.`) | Nube |

## 10. Apps móviles (fase 3, nombres reservados)

| App | Identificador | Nombre en la tienda |
|---|---|---|
| Cliente | `com.rutaluvianos.cliente` | Ruta Luvianos |
| Negocio | `com.rutaluvianos.negocios` | Ruta Luvianos Negocios |
| Repartidor | `com.rutaluvianos.reparto` | Ruta Luvianos Reparto |

## 11. Versiones y ramas

| Cosa | Convención |
|---|---|
| Versión de servicio | **SemVer** `1.4.2` (mayor.cambio menor.parche) |
| Etiqueta de imagen | `rl-catalogo:1.4.2` y `:sha-<8 caracteres>` |
| Ramas | `main` (producción) · `develop` (integración) · `feature/<tema>` · `fix/<tema>` |
| Commits | `tipo(alcance): qué hace` — ej. `feat(catalogo): agrega precio de evento` |

## 12. Nombre del bot (para decidir)

| Opción | Cómo se siente |
|---|---|
| **Ruti** | Corto, cariñoso, fácil de recordar; "escribe a Ruti y te encuentra" |
| Ruta Bot | Claro pero frío |
| Luví | Muy local (de "Luvianos"); puede confundirse con la marca |

**Recomendación: "Ruti"** — se puede decir en voz alta, y no choca con la marca.

## 13. Resumen: lo que ya está fijado y lo que falta

| Ya fijado | Pendiente de tu aprobación |
|---|---|
| Marca: Ruta Luvianos | ¿Te gustan los nombres de las 4 aplicaciones (§4)? |
| Dominio: rutaluvianos.com (+ respaldo con guion) | ¿Registramos también el `.mx`? (`[VERIFICAR]` disponibilidad) |
| Subdominios (§2) y correos (§3) | ¿Monorepo o un repo por servicio? (§6) |
| Nombres de servicios con prefijo `rl-` (§5) | ¿El bot se llama **Ruti**? (§12) |
| Convenciones de tablas y código (§7 y §8) | ¿Empezamos con `feature/` o `git switch` directo en `develop`? (§11) |
| Nodos: `nodo-casa`, `nodo-vps-1` (§9) | — |

## 14. Plantilla para nombrar **cualquier** proyecto nuevo

Para cuando tengas otro proyecto (otra app, otro giro, otro municipio) y no haya que inventar nombres
cada vez. Se llena esta tabla y queda igual de ordenado que este.

| # | Cosa | Regla | Ejemplo (este proyecto) |
|---|---|---|---|
| 1 | **Marca** | Dos palabras, la segunda es el lugar o el giro. Se escribe normal, sin mayúsculas raras | Ruta Luvianos |
| 2 | **Dominio** | La marca sin espacios ni acentos, `.com`; si está ocupado, se agrega el giro | rutaluvianos.com |
| 3 | **Dominio de respaldo** | La misma marca con guion, redirigiendo 301 al principal | ruta-luvianos.com |
| 4 | **Prefijo corto** | 2–3 letras para código, imágenes y variables | `rl` |
| 5 | **Apps visibles** | `<Marca>` (cliente), `<Marca> Negocios`, `<Marca> Reparto`, `<Marca> Admin` | Ruta Luvianos Negocios |
| 6 | **Servicios** | `<prefijo>-<función>` en kebab-case | `rl-catalogo` |
| 7 | **Repos** | `<marca>` (monorepo) con `/services`, `/web`, `/docs`, `/infra` | `rutaluvianos` |
| 8 | **Paquete de código** | Dominio invertido + nombre del servicio | `mx.rutaluvianos.catalogo` |
| 9 | **Base de datos** | `<prefijo>-pg`; esquemas por servicio; tablas **snake_case singular** | `rl-pg` → `catalogo.producto` |
| 10 | **Variables de entorno** | `<PREFIJO_MAYÚSCULAS>_` | `RL_DB_URL` |
| 11 | **Buckets** | `<prefijo>-imagenes`, `<prefijo>-respaldos` | `rl-imagenes` |
| 12 | **Nodos** | `nodo-casa`, `nodo-vps-1`, `nodo-vps-2` | nodo-casa |
| 13 | **Correos** | `hola@`, `soporte@`, `facturas@`, `alertas@` | hola@rutaluvianos.com |
| 14 | **Apps móviles** | `<dominio invertido>.<app>` | `com.rutaluvianos.cliente` |
| 15 | **Versiones** | SemVer + etiqueta con `sha-<8>` | `1.4.2` / `sha-3f9a1c22` |

### Ejemplo aplicado a un proyecto distinto (para que se vea la regla)

Si mañana abres, por ejemplo, un servicio de paquetería para otro municipio:

| Cosa | Quedaría |
|---|---|
| Marca | Ruta Tejupilco |
| Dominio | rutatejupilco.com |
| Prefijo | `rt` |
| Servicios | `rt-catalogo`, `rt-pedidos`… |
| Base | `rt-pg`, esquema `pedidos.pedido` |
| Nodos | `nodo-casa`, `nodo-vps-1` (se pueden compartir las máquinas, con cuotas separadas) |

**Regla de oro:** si dos proyectos comparten máquina (tu PC), cada uno con **su prefijo, su base, su
carpeta y su usuario** (doc 35 §8). Nunca dos proyectos en la misma base con las mismas tablas.

## 🗣️ Comentario del dueño

> «Anota un documento con los nombres de cómo van a quedar las aplicaciones, los nombres de todo, para
> decidir por ejemplo el nombre del dominio, el nombre de los proyectos de cada cosa, para ver cómo le
> ponemos.»

## 🤖 Respuesta

Documento creado con **todas** las categorías de nombres: marca y dominio (verificado libre hoy),
subdominios, correos, aplicaciones visibles, servicios técnicos, repos, base de datos, paquetes de
código, nodos, apps móviles, versiones y hasta el nombre del bot. Al final, la §13 separa lo ya fijado
de lo que falta que apruebes.

**Estado: 🟡 ABIERTO** — espera aprobación de nombres (§13).

---
