# 82 — Plan maestro: línea base, servidor, back y front por fase

**Estado:** 🟡 borrador para revisión del dueño (22-12-2026) · **Base:** `dev` en `917fc9d` · **Cierra:** la planificación de `docs/74` (pasos 1 a 3 y la auditoría de `docs/80`)

> **Para qué sirve.** Es lo que pediste desde el principio: **planificar para no estar cambiando cosas en el futuro**.
> Junta en un solo lugar (1) qué queda **congelado**, (2) la **regla para cambiarlo** si hace falta, (3) cómo se
> arma el **servidor**, y (4) qué se construye del **back** y del **front**, fase por fase.
> Solo documentos: no se programa nada hasta que lo apruebes.

---

## 0. Glosario

| Palabra | Qué es |
|---|---|
| **Línea base** | La lista de lo que ya está decidido y **no se cambia sin pasar por la regla de §2**. |
| **Congelado** | Una decisión que ya tiene número en `docs/14` y cuyos documentos están al día. |
| **Configurable** | Un valor que el admin cambia desde su panel **sin tocar el código** (precios, comisiones, límites). Cambiarlo **no** es un cambio de la línea base. |
| **Contrato** | Lo que dos partes se prometen: una llamada del back, una tabla de la base, un estado del pedido. Cambiarlo obliga a cambiar código. |
| **Fase** | Un bloque de trabajo con su criterio de terminado (`docs/13`). |

---

## 1. La línea base congelada (qué ya no se discute)

| Tema | Qué quedó decidido | Decisiones | Documentos al día |
|---|---|---|---|
| **Qué es** | Mercado en línea para los negocios de Luvianos; el negocio paga mensualidad por plan; reparto de la plataforma | 43, 69 | `02`, `07`, `36` |
| **Planes** | $0 / $170 / $320 / $520 / $900, **configurables** | 43, 236, 237 | `36`, `98` |
| **Acceso** | Solo correo + contraseña; correo verificado con código de 6 dígitos; teléfono se pide y se confirma al final; código por correo para entrar, después del MVP | 205, 206, 207, 210 | `41`, `75` |
| **Sesión** | Acceso en memoria, refresco con «recordarme»; JWT que pasa a RS256 antes de `catalogo` | 194, 211, 241 | `55`, `59`, `70`, `71` |
| **Negocio** | Negocio y productos juntos en `catalogo`; suscripción y planes en `pagos`; nombres repetibles con su ubicación | 209, 219 | `27`, `77` |
| **Precios** | **Un solo precio por artículo**; el envío lo suma el sistema; el costo y la ganancia son privados del dueño y entran en el MVP | 220, 221 | `05`, `77` |
| **Pedido** | Un pedido = un negocio; estados y reglas de `docs/81`; solo a domicilio | D3, 243–248 | `04`, `06`, `81` |
| **Pagos del MVP** | Transferencia para todos; efectivo al recibir solo para quien se lo ganó (tope $300); tarjeta después | 215, 229 | `09`, `46` |
| **Entrega** | Código de entrega de 5 dígitos; foto obligatoria; código de recolección con 3 intentos | 214, 225, 226 | `08`, `13`, `46` |
| **Repartidor** | Puede rechazar un viaje; interruptor disponible; modelo a cargo del negocio al inicio (falta el abogado) | 223, 224, 228 | `78` |
| **Empleados** | Alta por invitación; puede comprar pero no calificar su negocio | 218, 222 | `41`, `77` |
| **Admin** | Un solo admin; 2 pasos (app o correo); llave del dueño de 15 min; auditoría sin exportar | 230–235 | `42`, `46`, `79` |
| **Front** | Repositorio aparte; **dos apps** (usuarios con modos, y admin) | 208, 232 | `40`, `75` |
| **Servidor** | Tu PC con Linux; Cloudflare Tunnel por la IP que cambia; Docker Compose; nodos y VPS después del MVP | 212, 213, 238, 239 | `27`, `35`, `40` |
| **Reglas del repositorio** | Las pruebas de `AGENTS.md` sí se escriben; nada de pruebas extra | 242 | `CLAUDE.md` |

---

## 2. Regla de cambio controlado

> **Nada de la tabla de §1 se cambia «porque sí».** Se cambia solo con este proceso, que cuesta poco si se hace al
> principio y mucho si se hace después de programar.

**Tres tipos de cambio:**

| Tipo | Ejemplo | Qué se hace |
|---|---|---|
| **Texto** | Una frase que dice distinto a otro documento | Se corrige y se anota en `docs/99`. No pide permiso |
| **Configurable** | Cambiar el precio del plan Básico | Se cambia en el panel del admin (`docs/79` M7), con **30 días de aviso** y auditoría. **No es** un cambio de línea base |
| **Contrato** | Agregar un estado del pedido, cambiar una tabla o una llamada del back, o quitar una pantalla | **Ficha de cambio** (abajo) y **tu aprobación** |

**Ficha de cambio de contrato** (se escribe antes de tocar nada):

| Campo | Qué dice |
|---|---|
| Qué cambia | En una frase |
| Por qué | El problema que resuelve, con un caso real de Luvianos |
| Qué toca | Documentos, tablas, llamadas, pantallas y servicios afectados |
| Qué ya está construido | Si hay código hecho, cuánto hay que rehacer |
| Alternativa más barata | La opción que no cambia el contrato, si existe |

**Reglas:**
1. Sin ficha aprobada, **no se escribe código** que cambie un contrato.
2. Todo cambio aprobado se registra como **decisión nueva** en `docs/14` (no se edita la vieja: se anota que la
   reemplaza) y en `docs/99`.
3. Si el cambio toca dinero, estados del pedido, permisos o aislamiento entre negocios, **pasa además por el revisor**
   (`AGENTS.md`, regla 3).
4. Un documento nuevo de un servicio (como el de `catalogo`) **se aprueba antes** de programar (decisión 99).

---

## 3. El servidor

### 3.1 Etapas

| Etapa | Dónde corre | Cómo | Quién lo usa |
|---|---|---|---|
| **DEV** | Tu PC con Linux | Docker Compose (decisión 238) | Solo tú y los agentes |
| **QA** | Tu PC con Linux | Docker Compose, se enciende al probar | Tú, para aprobar cada fase |
| **PROD** | 🟡 por decidir (ver **P1**) | Docker Compose | La gente de Luvianos |

### 3.2 Qué ya está decidido

| Tema | Decisión |
|---|---|
| IP que cambia | **Cloudflare Tunnel**: tu PC sale hacia Cloudflare, no se abre ningún puerto del módem (decisión 212) |
| Administrar la PC | **Tailscale**, solo para ti |
| Dominio | `rutaluvianos.com`; el admin en `admin.rutaluvianos.com` |
| Disco | SSD (confirmado). Tamaño: **`[FALTA]`** en `docs/35` |
| PC solo para servidor | Sí, nadie más la usa |
| No-break | **No hay.** Por eso PROD en casa espera (decisión 213) |

### 3.3 Los 9 requisitos de `docs/35` §4 para poner PROD en casa

| # | Requisito | Estado hoy |
|---|---|---|
| 1 | No-break para PC y módem | ❌ No hay |
| 2 | IP dinámica con túnel | ✅ Decidido (Cloudflare Tunnel); falta instalarlo |
| 3 | No abrir puertos en el módem | ✅ Lo cumple el túnel |
| 4 | Respaldo diario **fuera de casa** | ❌ Sin definir dónde |
| 5 | Monitoreo con aviso | ❌ Sin definir |
| 6 | Reinicio automático | ❌ Por configurar |
| 7 | SSD + `pg_dump` diario | 🟡 SSD sí; falta el respaldo |
| 8 | Parcheo y usuario sin privilegios | ❌ Por configurar |
| 9 | Bitácora de caídas | ❌ Por armar |

**Hoy ninguno está instalado:** 2 están decididos (el túnel y no abrir puertos) y 1 está a medias (el SSD). Mientras no estén los 9, PROD no va en casa.

### 3.4 Corrección que hay que hacer en `docs/13`

La Fase 1 de `docs/13` todavía dice «**k3s local**», «**VPS-2 contratado (~$236)**» y «login con código por correo»; eso
contradice las decisiones 207, 238 y 239. Lo corrijo en esta misma entrega: Compose en tu PC, sin VPS en la fase 1.

---

## 4. El back, fase por fase

Las fases son las de `docs/13`. Lo nuevo es la columna **«Qué hay que tener listo antes»**.

| Fase | Qué se construye en el back | Qué hay que tener listo antes | Criterio de terminado |
|---|---|---|---|
| **1 · Esqueleto** | Gateway · CI · RLS · `identidad` completa | Los **4 cambios pendientes de `identidad`** (§5); la prueba de aislamiento con dos negocios | Dos negocios no se ven los datos entre sí (prueba automática) |
| **2 · Catálogo** | `catalogo`: negocio, solicitud y aprobación, categorías, productos y artículos, fotos, costo privado | **Documento de `catalogo` aprobado** (decisión 99); JWT en RS256 (decisión 241) | Un negocio real sube 5 productos en menos de 30 minutos |
| **3 · Pedidos y entrega** | `pedidos` · `envios`: carrito, cotizador, estados de `docs/81`, asignación manual, códigos, foto | Documentos de `pedidos` y `envios` aprobados; **las 20 entregas de prueba empezadas** | Una entrega real de principio a fin, con código |
| **4 · Dinero** | `pagos`: transferencia con referencia, efectivo con corte, suscripciones, planes configurables | Documento de `pagos` aprobado; qué es el **corte** del repartidor y del negocio | Cobras la primera mensualidad y la primera entrega sin tocar la base a mano |
| **5 · Confianza** | Calificaciones anónimas, disputas, antifraude, consentimientos, bajas | Revisión del **abogado** (aviso de privacidad, términos, decisión 228) | Una disputa simulada se resuelve en menos de 48 h |
| **6 · Bot y pulido** | Bot, cupo de mensajes, métricas | Decidir si el bot entra o se recorta (`docs/13`, «orden de riesgo») | El bot solo responde con productos que existen |
| **7 · Piloto** | 10 a 20 negocios, 20 entregas medidas | Servidor de PROD decidido (**P1**) | Las decisiones de precio salen de costo medido |

**Antes de cada servicio nuevo** (`catalogo`, `pedidos`, `envios`, `pagos`): su documento aprobado, la lista de qué se espera de
cada prueba (`AGENTS.md` 11.1), y el revisor independiente.

---

## 5. Lo que hay que construir en `identidad` antes de la fase 2

Todo esto está **decidido** y **no existe en el código**:

| # | Qué | Decisión | Por qué va antes |
|---|---|---|---|
| 1 | **JWT con RS256** | 241 | Lo usarán todos los servicios; cambiarlo después es más caro |
| 2 | **Segundo paso del admin** (app o correo) | 231 | Sin esto no se puede crear al admin con seguridad |
| 3 | **Invitación de empleados** por correo | 218 | La necesita la pantalla «Mi equipo» |
| 4 | **Script del primer admin** (`infra/scripts/crear-admin.sh`) | 135 | La carpeta `infra/scripts` ni existe |

Y dos cosas que ya dicen los documentos como faltantes: el **envío real de correos** (hoy el código solo se imprime, falta
Resend) y la **persistencia de la lista de sesiones cerradas** cuando haya más de una instancia (decisión 194).

---

## 6. El front, fase por fase

El repositorio `negocios_luvianos_front` está vacío. Se arma con **Angular + PWA**, con **dos apps**: **usuarios** (modos
Comprar, Mi negocio y Repartir) y **admin**.

| Fase | Pantallas | Documento | Depende de |
|---|---|---|---|
| **1** | Librería de sesión; **P1 a P6, S1 a S3** (acceso y cuenta); **M1** (entrar al admin) | `docs/75`, `docs/79` | `identidad` y sus 4 cambios |
| **2** | Catálogo, búsqueda y ficha del producto; **N1 a N7** (alta de negocio, productos y artículos); **M3** y **M8** (aprobar y categorías) | `docs/76`, `docs/77`, `docs/79` | `catalogo` |
| **3** | Carrito, dirección, envío, ventana y confirmación; **N8** y **N9** (pedidos del negocio); **R1 a R8** (reparto); **M4** y **M5** (aprobar repartidores y asignar) | `docs/76`, `docs/77`, `docs/78`, `docs/79` | `pedidos`, `envios` |
| **4** | Pago; **N10**, **N11** (corte y plan); **R9**, **R10** (efectivo y ganancias); **M7**, **M9** (planes y cobranza) | `docs/77` a `docs/79` | `pagos` |
| **5** | Código de entrega del cliente, calificar y devolver; **M6**, **M13** (disputas y auditoría) | `docs/76`, `docs/79` | `pedidos`, calificaciones |
| **6** | Bot de ayuda; **M2**, **M12** (inicio y salud) | `docs/76`, `docs/79` | el bot y las métricas |
| **7** | Ajustes del piloto | — | datos reales |

**Regla del front:** una pantalla **no se construye** si la llamada que usa (marcada ❌ en `docs/76` a `docs/79`) todavía no
existe en el back. Primero el contrato, después la pantalla.

---

## 7. Lo que depende de gente o cosas de afuera

| Qué | Quién | Cuándo se necesita |
|---|---|---|
| Revisar la decisión 228 (reparto a cargo del negocio) y la carta responsiva del repartidor | **Abogado** | Antes del piloto (Fase 5 y 7) |
| Puntos legales y fiscales de `docs/11` y `docs/21` (medicinas, perecederos, factura) | Abogado y contador | Antes de abrir al público |
| **20 entregas de prueba** cronometradas | Tú y un repartidor | Define el pago del repartidor, las tarifas y la alerta de viaje sin repartidor (decisiones 227 y 235) |
| Cuenta de **Mercado Pago** | Tú | Solo cuando entre la tarjeta (después del MVP) |
| Proveedor de **correo** (Resend) y su dominio | Tú | Fase 1: sin esto no llega ningún código |
| **No-break** y respaldo fuera de casa | Tú | Antes de PROD en casa (§3.3) |

---

## 8. Preguntas para el dueño

| # | Pregunta | Opciones | Mi recomendación | Por qué |
|---|---|---|---|---|
| **P1** | ¿Dónde corre PROD cuando se abra al público? | a) En un VPS (`docs/35` §6 lo estima en ~$236) y tu PC queda para DEV y QA · b) En tu PC, cuando cumpla los 9 requisitos | **a) VPS** al abrir al público | Hoy no hay ninguno de los 9 requisitos instalado y no tienes no-break; es lo que ya recomendaba `docs/35` §6. Tu PC sigue siendo DEV y QA |
| **P2** | ¿Empezamos por los 4 cambios pendientes de `identidad` antes de `catalogo`? | a) Sí · b) Empezamos `catalogo` en paralelo | **a) Sí, primero `identidad`** | `catalogo` depende del JWT en RS256 y de la invitación de empleados; así no se construye sobre algo que luego cambia |
| **P3** | ¿Arrancamos el front en la Fase 1 junto con el back? | a) Sí: librería de sesión y pantallas de acceso · b) Hasta la Fase 2 | **a) Sí** | `identidad` ya existe, así que hay algo real que probar desde el primer día |
| **P4** | ¿Apruebas la regla de cambio controlado de §2 tal como está? | a) Sí · b) Con cambios | **a) Sí** | Cuesta una ficha corta por cada cambio de contrato y evita rehacer código |

---

## 9. Qué sigue

1. Contestas **P1 a P4**.
2. Registro las respuestas como decisiones **249 en adelante** en `docs/14` y dejo `docs/13` al día con ellas.
3. Con el plan aprobado, el siguiente trabajo real es el **documento de `catalogo`** (paso 8a de `docs/72`) y los 4 cambios de
   `identidad`, cada uno con su revisor independiente.
