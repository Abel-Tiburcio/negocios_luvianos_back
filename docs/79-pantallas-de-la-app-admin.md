# 79 — Pantallas de la app `admin` (quien administra la plataforma)

**Estado:** 🟡 borrador para revisión del dueño (22-12-2026) · **Base:** `dev` en `cbe7507` · **Va después de:** `docs/75` (acceso), `docs/76` (`cliente`), `docs/77` (`negocios`) y `docs/78` (`reparto`)

> **Para qué sirve.** Describe cada pantalla del **panel de administración**, con la misma ficha que `docs/76` a `docs/78`:
> qué muestra, qué datos usa, qué llamada hace al back, qué mensajes ve y a dónde lleva. Solo documentos: no se
> programa nada hasta que lo apruebes.
>
> **Quién entra aquí:** tú (el admin) y el personal de plataforma que tú crees: **operador**, **soporte** y
> **cobranza**. Cada uno ve **solo lo suyo** (`docs/46` §5 a §8).
>
> **Estado del back:** hoy solo existen los **roles** en `identidad`. El script que crea al primer admin, el segundo
> paso de seguridad (2 pasos), la auditoría, las aprobaciones, los planes y las disputas **no existen**. Lo que no
> existe va marcado ❌.

---

## 0. Glosario de esta parte

| Palabra | Qué es |
|---|---|
| **Admin** | Tú, dueño de la plataforma. No hay registro público de admin (`docs/52` §1). |
| **Personal de plataforma** | Operador (técnico), soporte (atención) y cobranza (planes y facturas). Los crea el admin. |
| **2 pasos** | Segundo código para entrar, además de la contraseña. **Obligatorio siempre** para el admin (decisión 64). |
| **Llave (código del dueño)** | Código de 6 dígitos que **el dueño de un negocio** genera en su panel para que el admin vea datos privados de **ese** negocio, un rato y solo lectura (`docs/42` §4). |
| **Orden de autoridad** | La segunda llave: un requerimiento legal que el admin registra (`docs/42` §4). |
| **Auditoría** | El registro de quién hizo qué y cuándo. **Nadie lo puede borrar**, ni el admin. |
| **Nodo** | Un servidor donde viven los negocios (`docs/36`). 🟡 Ver **A-C** en §4. |
| **Disputa** | Un reclamo del cliente o del negocio sobre una entrega, abierto hasta 72 h después (`docs/10` §8). |

---

## 1. Recorrido del admin, en la app

```
 [Entra por admin.rutaluvianos.com] ─► M1 Entrar con 2 pasos ─► M2 Inicio
                                                                  │
   ┌────────────┬─────────────┬────────────┬───────────┬──────────┼────────────┐
   ▼            ▼             ▼            ▼           ▼          ▼            ▼
 M3 Negocios  M4 Repartidores M5 Viajes  M6 Disputas M7 Planes  M8 Categorías  M9 Cobranza
 (aprobar)    (aprobar)       (asignar)  y soporte   y precios  y zonas        (suscripciones)
   │
   ├─► M10 Ver datos de un negocio (con la llave del dueño)
   ├─► M11 Mi equipo de plataforma
   ├─► M12 Salud del sistema
   └─► M13 Auditoría
```

| Pieza | Qué es | Dónde vive | Qué hace |
|---|---|---|---|
| **Persona** | El admin o su personal | Su navegador | Aprueba, asigna, revisa |
| **App `admin`** | Pantallas de la PWA (Angular) | `admin.rutaluvianos.com`, una dirección aparte | Muestra todo y llama al back |
| **`identidad`** | Servicio del back, 🛠️ ya existe | Tu PC | Roles y acceso |
| **`catalogo`, `envios`, `pedidos`, `pagos`** | Servicios del back, ❌ no existen | Tu PC | Negocios, viajes, pedidos, planes y cobros |
| **Auditoría** | Registro que **nadie borra** | Base de datos | Guarda cada acceso y cada cambio |

---

## 2. Reglas que ya están decididas y aplican a toda la app

| Regla | Fuente |
|---|---|
| **No hay registro público de admin**; el primero se crea **una vez** con un comando en el servidor | decisión 135, `docs/52` §1 y §2 |
| Se entra por **`admin.rutaluvianos.com`**, con **2 pasos obligatorio** | decisión 64, `docs/52` §1 |
| Una persona puede tener varios roles, pero **los contextos no se suman**: en modo admin **no** ves datos de un negocio sin llave | `docs/52` §3 |
| **Sin llave no hay acceso** a datos privados; ni el admin tiene un botón «ver todo» | `docs/42` §4.4 |
| El acceso con llave es **solo lectura**, con **límite de tiempo** y se **notifica al dueño** del negocio | `docs/42` §4.4 |
| Los **números sin nombres** (cuántos pedidos hubo hoy) **no** necesitan llave | `docs/42` §4.4 regla 5 |
| El **operador** no ve pedidos, clientes, precios ni dinero; **soporte** no toca dinero, planes ni nodos; **cobranza** no ve pedidos ni clientes | `docs/46` §6 a §8 |
| Solo el **admin** cambia planes y suspende definitivamente un negocio | `docs/46` §5 y §8 |
| **Suspender por impago:** lo hace cobranza, con **5 días de aviso** previo | `docs/46` §8 |
| **Disputas:** se abre en ≤72 h; soporte revisa; resolución en ≤48 h hábiles (reembolso total, parcial o rechazo); **una sola apelación** ante el admin | `docs/10` §8 |
| **Toda acción sensible** (aprobar, suspender, cambiar un precio, ver datos con llave) **queda en auditoría** | `AGENTS.md` regla 5 |
| **Pérdida de acceso:** códigos de recuperación → comando en el servidor por Tailscale. **Nada de esto funciona desde internet** | `docs/52` §6 |

---

## 3. Pantallas

### M1 — Entrar con 2 pasos

```
┌──────────────────────────────────────┐
│  Administración                      │
│  Correo        [__________________]  │
│  Contraseña    [__________________]  │
│            [ Continuar ]             │
│  ─── Segundo paso ───                │
│  Código de tu app  [_ _ _ _ _ _]     │
│            [ Entrar ]                │
└──────────────────────────────────────┘
```

| Dato | Regla |
|---|---|
| Correo y contraseña | Los mismos de la cuenta; la entrada normal de `docs/75` P1 |
| Segundo paso | **Obligatorio siempre** para admin y personal de plataforma |
| Recuperar | Códigos de recuperación (8, guardados fuera del teléfono); si se pierden, el comando del servidor |

**Llamadas:** ✅ `POST /v1/sesiones` (correo y contraseña) · ❌ el **segundo paso no existe** en el back; hay que construirlo (ver **A-A**).
**Errores:** los de `docs/75` P1 y «Código incorrecto» (texto propuesto).
**Lleva a:** M2.

### M2 — Inicio

| Bloque | Qué muestra | Necesita llave |
|---|---|---|
| Por aprobar | Negocios y repartidores esperando | No |
| Hoy | Cuántos pedidos hay (el número, no el detalle) | No |
| Disputas abiertas | Cuántas y las más viejas | No |
| Suscripciones | Pagadas, por vencer, vencidas | No |
| Salud | Estado de los servidores, errores | No |

**Llamadas:** ❌ varias (no existen los servicios que las responden).
**Regla:** cada persona ve **solo los bloques de su rol**; el operador no ve «Suscripciones» ni «Disputas».

### M3 — Negocios: aprobar y suspender

| Acción | Quién | Qué pasa |
|---|---|---|
| Ver solicitudes | Admin | Lista con nombre, categorías, domicilio, plan elegido (`docs/77` N1 a N3) |
| **Aprobar** | Admin | `puedeVender` pasa a `true`; el negocio aparece en el catálogo |
| **Rechazar** | Admin | Con **motivo escrito**, que el dueño ve en `docs/77` N4 |
| Activar una **categoría cerrada** | Admin | Solo si el negocio cargó su permiso (alcohol, medicamentos…); la evidencia queda en su expediente (`docs/05` §4 bis) |
| **Suspender** | Admin | Con motivo; los pedidos en curso se terminan |

**Llamadas:** ❌ `GET /v1/admin/negocios?estado=PENDIENTE`, `POST …/{id}/aprobar`, `…/rechazar`, `…/suspender` (no existen).
**Errores propuestos:** «Escribe el motivo del rechazo» · «Este negocio ya fue aprobado» (textos propuestos).

### M4 — Repartidores: aprobar

Igual que M3, para las solicitudes de `docs/78` R1: ver INE, licencia, vehículo y CLABE; **aprobar o rechazar con motivo**.
**Llamadas:** ❌ `GET /v1/admin/repartidores?estado=PENDIENTE`, `POST …/{id}/aprobar` (no existen).

### M5 — Viajes: asignar repartidor

| Bloque | Qué muestra |
|---|---|
| Pedidos `LISTO` | Los que el negocio ya armó y esperan repartidor (decisión 217) |
| Repartidores disponibles | Quién tiene el interruptor encendido (decisión 224), su zona y su vehículo |
| Asignar | `LISTO → ASIGNADO`; el repartidor puede rechazar y el admin reasigna (decisión 223) |
| Pedidos sin asignar | Con **alerta** si pasa mucho tiempo (el tiempo exacto no está fijado, ver **A-E**) |

**Llamadas:** ❌ `POST /v1/admin/viajes/{pedidoId}/asignar` (no existe; `envios` no se ha construido).
**Regla:** la asignación es **manual** en el MVP y automática en la fase 2 (`docs/08` §5).

### M6 — Disputas y soporte

| Bloque | Qué muestra |
|---|---|
| Lista | Disputas abiertas, con **cuánto falta** para el límite de 48 h hábiles |
| Detalle | La evidencia: código de entrega, foto, ubicación, hora, mensajes y el historial de ambas partes |
| Resolver | **Reembolso total, parcial o rechazo con motivo**; se registra y afecta la reputación de quien corresponda |
| Apelación | Una sola ante el admin |

**Llamadas:** ❌ `GET /v1/admin/disputas`, `POST …/{id}/resolver` (no existen).
**Regla:** **soporte** revisa y propone; **el dinero lo mueve el admin** (soporte no toca dinero, `docs/46` §7).
**Regla:** el soporte ve el pedido que reclaman **solo con llave del dueño** (`docs/46` §7).

### M7 — Planes y precios

| Bloque | Qué se configura |
|---|---|
| Planes | Los 5 de la decisión 43: precio, comisión, productos, unidades, fotos, envíos incluidos, bot, zonas (`docs/36` §4) |
| Tarifas de envío | La tabla del cotizador, incluido el recargo fuera de horario (**solo el admin**, `docs/08` §4 bis) |
| Promociones | Descuentos por evento del año (`docs/02` §4) |
| Aviso de cambios | Todo cambio de precio o límite se **avisa 30 días antes**, por correo y en el panel (`docs/07`) |

**Llamadas:** ❌ `PUT /v1/admin/planes/{id}` (no existe; `pagos` no se ha construido).
**Regla:** **ningún precio ni porcentaje va fijo en el código** (`AGENTS.md`); todo viene de aquí y cada cambio queda auditado con el valor anterior.

### M8 — Categorías y zonas

| Bloque | Qué se configura |
|---|---|
| Categorías | Árbol de 2 niveles, con sus **atributos obligatorios**; cuáles están abiertas, cerradas o prohibidas (`docs/05` §4 bis) |
| Zonas | Las zonas de entrega y su tarifa base |
| Lista de prohibidos | Lo que nunca se puede vender ni enviar |

**Llamadas:** ❌ `GET/PUT /v1/admin/categorias`, `/v1/admin/zonas` (no existen).

### M9 — Cobranza

| Bloque | Qué muestra |
|---|---|
| Suscripciones | Por negocio: plan, fecha de pago, monto, estado |
| Marcar pago | **Pagado** por transferencia, o efectivo **con recibo** (`docs/46` §8) |
| Facturas | Emitir o solicitar el CFDI |
| Vencidas | Negocios por suspender; se avisa **5 días antes** |
| Cortes y depósitos | Lo que se le debe a cada negocio y cada repartidor (`docs/09` §10) |

**Llamadas:** ❌ `GET /v1/admin/suscripciones`, `POST …/{id}/pago` (no existen).
**Quién:** **cobranza** ve nombre del negocio, plan, fechas, montos y RFC, **pero no** pedidos ni clientes. **Cambiar el plan** es solo del admin.

### M10 — Ver datos de un negocio con la llave

```
┌──────────────────────────────────────┐
│  Ver datos de "Florería La Rosa"     │
│  Alcance  ○ pedidos ○ clientes       │
│           ○ dinero ○ configuración   │
│  Código del dueño  [_ _ _ _ _ _]     │
│  Motivo   [______________________]   │
│        [ Canjear y ver (solo lectura)]│
└──────────────────────────────────────┘
```

| Regla | Detalle |
|---|---|
| Quién da la llave | **El dueño del negocio**, desde su panel, con alcance, vigencia y número de usos (`docs/42` §4.1) |
| Cuánto dura | 🟡 15 min o 30 min: los documentos no coinciden (**A-D**) |
| Qué ve el admin | **Solo lectura**, solo el alcance autorizado; el código sirve **una vez** |
| Aviso | Se **notifica al dueño** qué vio y cuándo salió |

**Llamadas:** ❌ `POST /v1/admin/accesos/canjear` (no existe).
**Errores propuestos:** «Ese código no es válido o ya caducó» (texto propuesto, igual al de `docs/75`: nunca decir cuál de los dos).
**Nota:** el **operador** no ve pedidos ni clientes **ni con llave**; solo puede diagnosticar en solo lectura lo técnico (`docs/46` §6).

### M11 — Mi equipo de plataforma

| Acción | Quién | Estado |
|---|---|---|
| Ver quién tiene qué rol de plataforma | Admin | ✅ la base existe en `identidad` (`GET /v1/negocios/{id}/roles` es de un negocio; falta la de plataforma) |
| **Crear** operador, soporte o cobranza | Solo admin; el nuevo **define su contraseña** al aceptar y debe activar **2 pasos** | ❌ no existe (`docs/52` §5) |
| **Revocar** | Solo admin; **cierra sus sesiones en el acto** (decisión 204) | ✅ el cierre ya existe; ❌ la pantalla |

**Regla:** nadie puede darse un rol a sí mismo, y un admin no puede crear a otro admin desde el panel: el primero se crea por comando (`docs/52`). 🟡 si se podrá crear **más de un admin** no está escrito.

### M12 — Salud del sistema

| Bloque | Qué muestra |
|---|---|
| Servidores | En línea o caído, último latido, disco, memoria, versión |
| Errores y velocidad | Cuántos errores y cuánto tarda en responder |
| Respaldos | Cuándo fue el último y si salió bien |

**Llamadas:** ❌ no existen; depende del plan de monitoreo (`docs/35`).
**Quién:** admin y operador; **sin** contenido de negocios.
**Nota:** con **una sola PC** hay un solo «nodo» (ver **A-C**).

### M13 — Auditoría

| Bloque | Qué muestra |
|---|---|
| Lista | Quién, qué hizo, sobre qué, cuándo, con qué llave y por cuánto tiempo |
| Filtros | Por persona, por negocio, por tipo de acción y por fechas |
| Exportar | 🟡 no está escrito; ver **A-F** |

**Llamadas:** ❌ `GET /v1/admin/auditoria` (no existe).
**Regla:** **solo lectura, para siempre**: nadie borra registros, ni el admin.

---

## 4. Lo que no cuadra con otros documentos

| # | Qué dicen los documentos | Qué hay que decidir |
|---|---|---|
| **A-A** | El **segundo paso (2 pasos)** es obligatorio para el admin (decisión 64), pero `identidad` **no lo tiene**: solo contraseña y código por correo | Qué se usa para el segundo paso y cuándo se construye |
| **A-B** | Decisión 103: **una sola aplicación** con selector de modo (Comprar / Mi negocio / Repartir) y admin aparte. `docs/40` y `docs/75` hablan de **4 apps** (`cliente`, `negocios`, `reparto`, `admin`) | ¿Una app para usuarios más la del admin, o cuatro apps? Cambia la estructura del front, pero **no** las pantallas |
| **A-C** | `docs/36` y `docs/46` §5 hablan de **mover negocios entre nodos** (PC ↔ servidor externo); `docs/75` y `docs/27` ya tienen **un solo servidor central** | Quitar M-nodos del MVP y dejarlo para la auditoría de coherencia |
| **A-D** | La llave del dueño dura **15 min** por defecto en `docs/42` §4.1 y **30 min** en `docs/42` §4.4 | Elegir uno |
| **A-E** | Cuánto tiempo puede estar un pedido en `LISTO` sin repartidor antes de alertar al admin | No está en ningún documento |
| **A-F** | Si la auditoría se puede **exportar** (por ejemplo para el abogado) | No está en ningún documento |
| **A-G** | `docs/52` y la decisión 135 mencionan `infra/scripts/crear-admin.sh`, pero **esa carpeta no existe** | Hay que construir el script; hoy no se puede crear el primer admin |

---

## 5. Preguntas para el dueño

| # | Pregunta | Opciones | Mi recomendación | Por qué |
|---|---|---|---|---|
| **A1** | ¿Cómo se hace el segundo paso del admin? | a) Código de una app autenticadora en el celular (TOTP) · b) Código por correo | **a) App autenticadora** | Si el admin entra con correo y el segundo código también llega al correo, quien robe el correo roba las dos cosas; con la app el segundo paso vive en otro dispositivo |
| **A2** | ¿Una sola app para usuarios más la de admin, o cuatro apps? (decisión 103 contra `docs/40`) | a) Una app de usuarios con selector de modo + la de admin · b) Cuatro apps | **a) Una app de usuarios con selector de modo + admin aparte** | Una persona ya puede ser cliente, vendedor y repartidor con la **misma cuenta** (decisión 218); con una sola app no hay que cerrar sesión para cambiar de papel, y es menos que mantener |
| **A3** | ¿Cuánto dura la llave del dueño por defecto? | a) 15 min · b) 30 min | **a) 15 min** | Es el valor de la definición original (decisión 115) y reduce el tiempo en que el admin puede ver datos privados; si no alcanza, el dueño genera otra |
| **A4** | ¿En el MVP puede haber **más de un admin**? | a) No, solo tú · b) Sí, pero solo los crea otro admin | **a) Solo tú** al inicio | Menos cuentas con el máximo poder mientras la plataforma es nueva; el personal ya cubre operador, soporte y cobranza |
| **A5** | ¿Cuánto tiempo sin repartidor antes de alertar? | a) 10 min · b) 15 min · c) Lo defino después de las 20 entregas de prueba | **c) Después de las entregas de prueba** | Igual que el pago del repartidor (decisión 227): fijar un número sin medir sería inventarlo |
| **A6** | ¿Se puede exportar la auditoría? | a) Sí, solo el admin y solo por rango de fechas · b) No en el MVP | **b) No en el MVP** | Sacar la auditoría del sistema es en sí mismo un acceso sensible; se agrega cuando el abogado lo pida |

---

## 6. Qué sigue

1. Contestas **A1 a A6**.
2. Registro las respuestas como decisiones **230 en adelante** en `docs/14` y corrijo `docs/40` o la decisión 103 (A-B), `docs/42` (A-D) y `docs/46` §5 (A-C).
3. Después: la **auditoría de coherencia** de los documentos y el **plan maestro** (servidor, front y back por fase, y regla de cambio controlado).
