# 75 — Cómo es Ruta Luvianos, qué se usa, cómo funciona y cada pantalla (empezando por el acceso)

**Estado:** ✅ las 9 preguntas del §6 **contestadas el 21-12-2026** (decisiones 205–213 en `docs/14`) · **Base:** rama `dev` en `cf1a70e`

> **Resumen de lo decidido:** solo correo para entrar · teléfono se pide y se confirma al final · entrar con código
> después · front en repositorio aparte · negocio y productos en `catalogo`, suscripción en `pagos` · correo con
> código de 6 dígitos · regla de sesión aprobada · Cloudflare Tunnel · PC con SSD y **sin no-break**: DEV y QA sí,
> PROD en casa **no** hasta tener no-break.

> **Para qué sirve.** Antes de seguir programando, una sola descripción de **cómo es** el proyecto, **qué se va a
> usar**, **cómo funciona** y **cada pantalla**. Empieza por el bloque de **acceso** (entrar, crear cuenta,
> verificar…) porque es el único que ya tiene back construido, y al describirlo salieron cosas que no cuadran
> (§4.10). Las demás pantallas quedan en índice (§5) y se detallan después, **un bloque por app, con tu revisión
> antes del siguiente**.
>
> **Regla:** si algo de aquí choca con el código, manda el código y este documento se corrige. Si choca con otro
> documento, queda como pregunta en el §6 hasta que tú decidas.

---

## 0. Glosario (palabras que aparecen abajo)

| Palabra | Qué es, en una línea |
|---|---|
| **Front** | Lo que la persona ve en su celular o computadora (las pantallas). |
| **Back** | Los programas en el servidor que guardan datos y deciden las reglas. |
| **PWA** | Página web que se puede «instalar» en el celular como si fuera app, sin pasar por la tienda. |
| **Endpoint** | Una dirección del back que el front llama, ej. `POST /v1/sesiones` para entrar. |
| **Token de acceso** | El «gafete» que el front manda en cada llamada; dura **15 min**. |
| **Token de refresco** | Sirve solo para pedir otro gafete cuando el primero vence; dura **12 h** (o **30 días** con «recordarme»). |
| **Túnel** | Conexión que la PC del servidor abre **hacia** Cloudflare; por ahí entra el tráfico sin abrir puertos del módem. |
| **IP pública** | La dirección de tu casa en internet; tu proveedor te la cambia de vez en cuando. |
| **Gateway** | La puerta de entrada del back: recibe todo y lo manda al servicio que toca. |

---

## 1. Qué es y quién lo usa

**Ruta Luvianos** (`rutaluvianos.com`) es una plataforma donde los **negocios de Luvianos** publican sus productos y
los **clientes** los piden a domicilio. El reparto lo hace la plataforma (moto, hasta 10 kg) dentro de las colonias y
localidades habilitadas. El negocio paga un **plan mensual**; el cliente paga **producto + envío**; el dinero del
producto se le entrega al negocio **después** de la entrega confirmada con código (`docs/02`, `docs/30` §1).

| Perfil | Quién es (caso real) | Qué gana | App que usa |
|---|---|---|---|
| **Cliente** | Una señora de la cabecera que quiere refrescos y tortillas sin salir | Un solo lugar para pedir a varios negocios, precio claro, entrega con código | `cliente` |
| **Negocio** (dueño y empleados) | La tienda de abarrotes o la florería del centro | Catálogo propio, pedidos ordenados, cobro y reparto sin tener moto | `negocios` |
| **Repartidor** | Quien maneja la moto de la plataforma | Ve solo sus entregas, con ruta, referencia y código | `reparto` |
| **Admin** | Tú (y quien tú autorices) | Planes, zonas, aprobación de negocios, reportes | `admin` |

**Planes vigentes** (decisión 43, `docs/07` §26): Gratis $0 (8 %) · Básico **$170** (5 %) · Intermedio **$320** (4 %) ·
Pro **$520** (2 %) · Ultra **$900** (0 %). Prepago −10 % (6 meses) y −20 % (12 meses).

---

## 2. Qué se va a usar

Estado: ✅ decidido · 🛠️ ya construido · 🟡 por decidir (va como pregunta en el §6).

### 2.1 Back (servidor de reglas y datos)

| Qué | Para qué | Estado | Fuente |
|---|---|---|---|
| Java 21 + Spring Boot 3 | Los servicios del back | ✅ · 🛠️ en `identidad` | `docs/12`, `65` |
| PostgreSQL 16 (+ PostGIS para mapas) | Base de datos | ✅ (decisión 47) | `docs/06`, `14` |
| Flyway | Cambios de tablas numerados (`V1`, `V2`…) | ✅ · 🛠️ 4 migraciones | `docs/56` |
| JWT + Spring Security | Gafete de acceso + refresco que rota | ✅ (decisión 192) · 🛠️ | `docs/70`, `71` |
| Servicio **`identidad`** | Registro, códigos, verificación, entrar, salir, perfil, roles | 🛠️ API **1.5.1** | `docs/59`, `69` |
| Servicios `catalogo`, `pedidos`, `pagos`, `envios`, `notificaciones`, `gateway` | El resto del negocio | ✅ definidos · ❌ no construidos | `docs/27` §1 |
| ¿Negocio dentro de `catalogo` o servicio aparte? | Quién es dueño del dato «negocio» | 🟡 (P5) | `docs/27` vs `docs/72` |

### 2.2 Front (pantallas)

| Qué | Para qué | Estado | Fuente |
|---|---|---|---|
| Angular (LTS) + PWA | Web que se instala en el celular | ✅ | `docs/12`, `23`, `40` |
| 2 apps: **usuarios** (con modos `cliente`, `negocios` y `reparto`) y **admin** | Mismo espacio de trabajo; el admin aparte en `admin.rutaluvianos.com` | ✅ decisión 232 | `docs/40` |
| Librería compartida de sesión | Guarda y renueva los tokens igual en las 2 apps | ✅ propuesto aquí (§4.0) | este documento |
| Repositorio: `negocios_luvianos_front` aparte, o `web/` dentro del back | Dónde vive el código del front | 🟡 (P4) | decisión 96 vs repo existente |

### 2.3 Servidor (dónde corre todo)

| Qué | Para qué | Estado | Fuente |
|---|---|---|---|
| **Tu PC con Linux** | El servidor: DEV y QA; PROD solo si cumple `docs/35` §7 (no-break, respaldo fuera de casa, monitoreo) | ✅ tú lo indicaste (decisión 70 🟡 casi cerrada) | `docs/35` |
| Docker (+ Traefik si conviven varios proyectos) | Cada servicio en su contenedor; Tortillerías ya usa 5434/8080 | 🟡 decisión 71 | `docs/35` §8 |
| **Cloudflare Tunnel** | Resuelve la **IP que cambia**: la PC abre la conexión hacia Cloudflare, no se abre ningún puerto del módem y `rutaluvianos.com` sigue llegando aunque cambie tu IP | ✅ propuesto (`docs/35` §4 requisito 2, `docs/26` §2 bis) · por confirmar contigo | `docs/35`, `26`, `37` |
| Tailscale | Entrar a administrar la PC (SSH) desde fuera, sin abrir puertos | ✅ propuesto | `docs/26` |
| Reserva de IP en tu red local (DHCP) | Que la PC tenga siempre la misma IP **dentro** de tu casa | ✅ propuesto | `docs/35` §8 |

### 2.4 Servicios de fuera (cuentas)

| Servicio | Para qué | Costo de arranque | Estado | Fuente |
|---|---|---|---|---|
| Cloudflare (dominio + DNS + túnel) | `rutaluvianos.com` y el túnel | ~$220 MXN/año | ✅ | `docs/57` §3 |
| Resend | Mandar los **códigos de 6 dígitos** por correo | Gratis hasta 100/día | ✅ · ❌ aún no conectado (hoy el código **no sale**: `EnviadorCodigoDeDesarrollo`) | `docs/57`, `58` |
| SMS (Twilio) / WhatsApp | Confirmar el teléfono | ~$3.57 MXN por SMS | 🟡 (P2: tú pediste dejar el teléfono para el final) | `docs/57` §6, `docs/02` §4 |
| Mercado Pago | Cobrar con tarjeta, SPEI y OXXO | 2.95–3.79 % + $4 | ✅ · fase 4 | `docs/57` §4 |
| PAC (Facturama u otro) | Facturar las mensualidades | ~$200–500/mes | ✅ · fase 4 | `docs/57` §4 |
| MapTiler · Cloudflare R2 · UptimeRobot | Mapas · fotos · aviso si se cae | Gratis al inicio | ✅ · fases 2–3 | `docs/57` §5 |

---

## 3. Cómo va a funcionar

### 3.1 Diagrama general

```
 [PERSONA] Cliente / Negocio / Repartidor / Admin
        │  celular o computadora (front: PWA Angular)
        ▼  HTTPS
 [SERVICIO] Cloudflare  (dominio, candado TLS, filtro de ataques)
        │  ▲
        │  │  túnel: la PC lo abrió HACIA Cloudflare → la IP de tu casa no importa
        ▼  │
 [SERVIDOR] Tu PC con Linux (en tu casa)
        ├─ cloudflared ........ mantiene el túnel abierto
        ├─ Nginx .............. entrega las pantallas (front ya compilado)
        ├─ gateway ............ recibe las llamadas al back y valida el gafete
        ├─ identidad (8070) ... 🛠️ ya existe
        ├─ catalogo, pedidos, pagos, envios, notificaciones ... ❌ por construir
        └─ PostgreSQL (5423) .. una base por servicio
```

| Caja | Qué es | Dónde está | Qué hace |
|---|---|---|---|
| Cliente / Negocio / Repartidor / Admin | **Personas** | En su celular o computadora | Usan las pantallas |
| Cloudflare | **Servicio** de fuera | En internet | Recibe `rutaluvianos.com`, pone el candado y manda el tráfico por el túnel |
| Túnel (`cloudflared`) | Programa | En tu PC | Abre la conexión **de salida**; por eso no importa que cambie tu IP |
| Nginx | Programa | En tu PC | Entrega los archivos del front |
| gateway | **Servicio** del back | En tu PC | Puerta única al back; revisa el gafete |
| identidad, catalogo… | **Servicios** del back | En tu PC (contenedores) | Cada uno hace una cosa y tiene sus propios datos |
| PostgreSQL | Base de datos | En tu PC (idealmente en disco SSD) | Guarda los datos; **cada servicio solo lee los suyos** (`docs/27`) |

**Dónde vive cada dato y por qué:** las cuentas, sesiones y roles viven en la base de `identidad`, en tu PC; ahí
porque solo `identidad` decide quién eres. Los productos vivirán en la base de `catalogo`, los pedidos en la de
`pedidos`, etc. Un servicio **nunca** lee las tablas de otro: le pregunta por API (`docs/27` §1).

### 3.2 Los 4 recorridos (de `docs/30` §2)

| # | Cliente pide | Negocio vende | Repartidor entrega | Admin configura |
|---|---|---|---|---|
| 1 | Entra a `rutaluvianos.com`; **sin cuenta ya ve el catálogo** | Crea cuenta y pide «Quiero vender» (3 pasos) | Entra y ve **solo sus entregas** | Habilita colonias, localidades y zonas con tarifa |
| 2 | Busca o le escribe al bot | Espera aprobación del admin | Ve origen, destino, pin, referencia y teléfono | Crea planes y límites |
| 3 | Agrega al carrito | Carga productos y artículos (fotos, peso, medidas) | Marca «en ruta» y «llegué» | Revisa y activa negocios |
| 4 | Pone dirección → se calcula el envío | Recibe pedidos pagados | Pide el **código** al cliente y lo valida | Asigna pedidos a repartidores |
| 5 | Elige ventana (hoy o programada) | Acepta, prepara y marca «listo» | Sube foto si aplica | Ve reportes |
| 6 | Paga (contra entrega / transferencia en el MVP) | Ve su corte mensual | Registra cobro si fue efectivo | Carga eventos y campañas |
| 7 | Recibe avisos y el código de entrega | — | — | — |
| 8 | Da el código y califica | — | — | — |

**Servicios que intervienen:** el paso de «entrar/crear cuenta» de los cuatro recorridos es `identidad` (lo único
construido). Catálogo y búsqueda → `catalogo`; carrito y pedido → `pedidos`; cobro → `pagos`; zonas, viajes y
códigos de entrega → `envios`; avisos → `notificaciones`.

---

## 4. Pantallas de acceso y cuenta (detalle completo)

Son las mismas en las 2 apps (`docs/41` §3). Cada ficha dice: boceto · datos · llamada al back · errores que ve la
persona · a dónde lleva.

### 4.0 Cómo maneja la sesión el front (aplica a todas las pantallas con sesión)

| Tema | Regla propuesta | Por qué |
|---|---|---|
| Gafete de acceso (`token`, 15 min) | Se guarda **solo en memoria** de la app | Si alguien roba el almacenamiento del navegador, no se lo lleva |
| Refresco (`tokenDeRefresco`) | Se guarda en el almacenamiento del navegador (`localStorage`) solo si la persona marcó «recordarme»; si no, en memoria de la pestaña | Con «recordarme» la sesión sobrevive 30 días; sin él, 12 h o hasta cerrar |
| Renovar | Cuando una llamada responde **401** o falta 1 min para `expiraEn`, la librería llama **una sola vez** a `POST /v1/sesiones/refrescar` y repite la llamada | El refresco **cambia en cada uso**: si se usara dos veces, el back lo toma como robo y cierra todo (`docs/59` §3.8) |
| Si el refresco falla (401 `SESION_INVALIDA`) | Borra todo y manda a **P1 Entrar** con el aviso «Tu sesión se cerró. Vuelve a entrar» | Ya no hay forma de renovar |
| Salir | `DELETE /v1/sesiones/actual` y borra todo; aunque falle la red, se borra en el teléfono | El back responde 204 siempre |
| Varias pestañas | Solo **una** renueva a la vez (bloqueo entre pestañas) | Evitar el «reuso» por dos pestañas a la vez |

> 🟡 Esto es propuesta mía (no estaba escrito en ningún documento). Pregunta P7.

### 4.1 P1 — Entrar

```
┌──────────────────────────────────────┐
│  Ruta Luvianos                       │
│                                      │
│  Correo        [________________]    │
│  Contraseña    [________________] 👁 │
│  ☐ Recordarme en este dispositivo    │
│                                      │
│            [ Entrar ]                │
│                                      │
│  ¿Olvidaste tu contraseña?           │
│  ¿No tienes cuenta? Crear cuenta     │
└──────────────────────────────────────┘
```

| Campo | Regla (del back) |
|---|---|
| Correo | Obligatorio, formato de correo, máx. 254 |
| Contraseña | Obligatoria, máx. 200 |
| Recordarme | Sí/no → refresco de 30 días o 12 h |
| Dispositivo | No se pregunta: la app manda algo como «Chrome en Android» (máx. 120) |

**Llamada:** `POST /v1/sesiones` → **200** con `token`, `expiraEn`, `tokenDeRefresco`, `expiraRefresco`, `estado`,
`puedeComprar`, `puedeVender`, `motivoSuspension` (`docs/59` §3.5).

| Caso | Qué ve la persona (texto real del back) | A dónde va |
|---|---|---|
| Bien, cuenta `ACTIVO` | — | **S1 ¿Qué quieres hacer?** |
| Bien, cuenta `PENDIENTE` (no ha verificado correo) | Aviso (texto propuesto) «Verifica tu correo para poder comprar» | **P3 Verificar correo** |
| Bien, cuenta `SUSPENDIDO` | El motivo (`motivoSuspension`) | S1, con compra deshabilitada |
| Correo no existe o contraseña mala | «El correo o la contraseña no son correctos» (igual en los dos casos, a propósito) | Se queda en P1 |
| Cuenta bloqueada (403) | «Tu cuenta está bloqueada. Escríbenos» | Se queda, con enlace a soporte |
| 5 fallos en 15 min / 10 en 1 h (429) | «Intentaste muchas veces. Espera un momento» + cuenta regresiva (`reintentarEnSegundos`) | Se queda; si `requiereCaptcha: true`, muestra captcha |

**No cuadra con otros documentos** (ver §4.10): `docs/41` P1 dice «teléfono **o** correo» y un botón «entrar con
código». El back **solo acepta correo** y **no** tiene entrada con código.

### 4.2 P2 — Crear cuenta

```
┌──────────────────────────────────────┐
│  Crear cuenta                        │
│  Nombre        [________________]    │
│  Apellidos     [________________]    │
│  Correo        [________________]    │
│  Teléfono      [__________]          │
│  Contraseña    [________________] 👁 │  mínimo 10
│  Fecha de nacimiento (opcional) [  ] │
│  ☐ Quiero recibir promociones        │
│  ☐ Acepto términos y aviso (ver)     │  ← no se guarda hoy (§4.10)
│         [ Crear mi cuenta ]          │
└──────────────────────────────────────┘
```

| Campo | Regla (del back) | Texto si falla |
|---|---|---|
| Nombre | 2–80 | «El nombre debe tener entre 2 y 80 caracteres» |
| Apellidos | 2–80, obligatorios (decisión de `docs/41` §5) | «Los apellidos deben tener entre 2 y 80 caracteres» |
| Correo | Formato, máx. 254 | «El correo no tiene un formato válido» |
| Teléfono | **Obligatorio**, 10–20 dígitos (decisión 102) | «El teléfono debe tener entre 10 y 20 dígitos» |
| Contraseña | Mínimo **10**; no igual al correo ni al teléfono | «Mínimo 10 caracteres» · «La contraseña no puede ser igual a tu correo» · «…a tu teléfono» |
| Fecha de nacimiento | Opcional, no futura | «La fecha de nacimiento no puede estar en el futuro» |
| Promociones | Sí/no (`aceptaMarketing`) | — |

**Llamada:** `POST /v1/usuarios` → **201** «Te enviamos un código a tu correo para activar la cuenta». La cuenta
nace `PENDIENTE`.

| Caso | Qué ve | A dónde va |
|---|---|---|
| Bien | El mensaje de arriba | **P3 Verificar correo** |
| Teléfono ya usado (409) | «Ese teléfono ya tiene una cuenta» | Se queda |
| Correo ya usado (409) | «Si ese correo está registrado, te enviamos un mensaje» (neutral, para no delatar quién existe) | Se queda, con enlace a P1 |
| Datos mal escritos (400) | El texto del campo | Se queda, marcando el campo |

### 4.3 P3 — Verificar correo

```
┌──────────────────────────────────────┐
│  Revisa tu correo                    │
│  Te mandamos un código de 6 dígitos  │
│  a m***@correo.com                   │
│     [_] [_] [_] [_] [_] [_]          │
│          [ Verificar ]               │
│  ¿No llegó? Reenviar (en 60 s)*      │
└──────────────────────────────────────┘
```

\* Los 60 s son regla del front (propuesta); el back limita por hora y por día (`LimiteDeEnvios`).

**Llamadas:**
- Verificar: `POST /v1/usuarios/correo/verificacion` con `{correo, codigo}` (6 dígitos) → `{estado}`.
- Reenviar: `POST /v1/codigos` con `{identificador: correo, tipo: VERIFICAR_CORREO}` → **202** `{enviado, canal: CORREO}`. El código dura **24 h**.

| Caso | Qué ve | A dónde va |
|---|---|---|
| Bien | Texto propuesto: «¡Listo! Tu correo quedó verificado» | Si ya tiene sesión → **S1**; si no → **P1** |
| Código mal, vencido, ya usado o con demasiados intentos (400 `CODIGO_INVALIDO`) | **Siempre el mismo texto:** «El código no es válido. Revisa e intenta de nuevo» (el back no distingue, a propósito) | Se queda; ofrece «Reenviar» |
| Reenviar | **Siempre** responde 202, aunque se haya pasado del límite de envíos: el back no lo dice para no delatar si la cuenta existe | La pantalla espera 60 s antes de dejar reenviar otra vez (regla del front, propuesta) |

**No cuadra:** `docs/41` P3 dice «te mandamos una **liga**»; el back usa **código** (§4.10).

### 4.4 P4 — Verificar teléfono

Igual que P3, con 6 casillas. Reenviar: `POST /v1/codigos` `{identificador: teléfono, tipo: VERIFICAR_TELEFONO}`
(canal **SMS**, dura **10 min**). Verificar: `POST /v1/usuarios/telefono/verificacion`.

> 🟡 Tú pediste (en `docs/02` §4) **empezar solo con el correo**, que es gratis, y dejar el teléfono con WhatsApp
> para el final. El back ya tiene la pantalla resuelta, pero **no hay proveedor de SMS**. Pregunta P2.

### 4.5 P5 — Recuperar contraseña

```
┌──────────────────────────────────────┐
│  Recuperar contraseña                │
│  Correo   [________________]         │
│        [ Enviarme un código ]        │
│  Código   [_][_][_][_][_][_]         │
│  Nueva contraseña  [__________] 👁   │
│        [ Cambiar contraseña ]        │
└──────────────────────────────────────┘
```

- Pedir código: `POST /v1/codigos` `{identificador, tipo: RECUPERAR}` ✅ existe (dura **30 min**; responde
  igual exista o no la cuenta).
- Cambiar la contraseña con ese código: **❌ no existe aún** ningún endpoint. Hoy el código se puede pedir pero
  **no sirve para nada**.

### 4.6 P6 — Aceptar términos y aviso de privacidad

Casilla en P2 + enlace al texto completo. Debe guardar **versión, fecha e IP** (`docs/41` §3.1, `docs/11`).
**❌ no existe aún** ni el campo en el registro ni un endpoint de consentimientos.

### 4.7 S1 — ¿Qué quieres hacer?

```
┌──────────────────────────────────────┐
│  Hola, María                         │
│  ┌────────┐ ┌────────┐ ┌──────────┐  │
│  │Comprar │ │ Vender │ │ Repartir │  │
│  └────────┘ └────────┘ └──────────┘  │
└──────────────────────────────────────┘
```

**Llamadas:** `GET /v1/usuarios/yo` (nombre, `puedeComprar`, `puedeVender`) y `GET /v1/usuarios/yo/roles`.

| Tarjeta | Cuándo se muestra | A dónde lleva |
|---|---|---|
| Comprar | Siempre; deshabilitada si `puedeComprar = false` (cuenta `PENDIENTE` o suspendida) | App `cliente` |
| Vender | Si `puedeVender = true` → «Mi negocio»; si no → «Quiero vender» | App `negocios` o S5 (❌ por construir) |
| Repartir | Si tiene rol de repartidor; si no → «Quiero repartir» | App `reparto` o S9 (❌ por construir) |

### 4.8 S2 — Mi cuenta

Muestra lo de `GET /v1/usuarios/yo`: nombre, apellidos, correo y teléfono **completos** (es su cuenta), si están
verificados, fecha de nacimiento, promociones, desde cuándo es cliente.
**Editar** cualquiera de esos datos o **cambiar la contraseña**: **❌ no existe aún** endpoint.

### 4.9 S3 — Seguridad

| Acción | Llamada | Estado |
|---|---|---|
| Salir de este dispositivo | `DELETE /v1/sesiones/actual` → 204 | ✅ |
| Ver mis sesiones abiertas (celular, computadora…) | — | ❌ no existe aún |
| Cerrar sesión en todos los dispositivos | — (el back tiene `revocarTodasDe`, pero no está expuesto) | ❌ no existe aún |
| Ver mis roles | `GET /v1/usuarios/yo/roles` | ✅ |

### 4.10 Tabla «pantalla ↔ back»: lo que falta o no cuadra

| # | Pantalla | Qué dice el documento | Qué hace el back hoy | Opciones (tú eliges en §6) |
|---|---|---|---|---|
| A1 | P1 | Entrar con **teléfono o correo** (`docs/41`; decisión 102: el teléfono «sirve para entrar») | Solo **correo** | P1 |
| A2 | P1 | Botón «entrar con código» | El código `LOGIN` se puede **pedir**, pero **no hay** endpoint para entrar con él | P3 |
| A3 | P3 | Verificar correo con **liga** | Con **código de 6 dígitos** | P6 |
| A4 | P4 | Teléfono confirmado por SMS | Listo en el back, **sin proveedor de SMS**; tú pediste dejarlo al final | P2 |
| A5 | P5 | Recuperar contraseña | Se pide el código; **no hay** endpoint para poner la nueva contraseña | Falta construir |
| A6 | P6 | Guardar aceptación de términos (versión, fecha, IP) | **No** se guarda | Falta construir |
| A7 | S2 | Editar datos y cambiar contraseña | **No** hay endpoint | Falta construir |
| A8 | S3 | Ver sesiones y cerrar en todos | **No** hay endpoint | Falta construir |
| A9 | Todas | Mandar el código por correo | `EnviadorCodigoDeDesarrollo`: **no sale** a ninguna parte hasta conectar Resend | Falta conectar Resend (`docs/58` §2) |

**Lo que sí está completo de punta a punta:** crear cuenta, verificar correo (cuando se conecte Resend), entrar,
renovar la sesión, salir, ver mi perfil y mis roles.

---

## 5. Índice del resto de pantallas (se detallan después, un bloque por app)

| App | Pantallas | Fase (`docs/13`) | Fuente |
|---|---|---|---|
| **`cliente`** | Inicio y catálogo · búsqueda y filtros · bot · ficha de producto · carrito · dirección y envío · ventana de entrega · pago · seguimiento · código de entrega · calificar · mis pedidos · mis direcciones (S4) | 2–6 | `docs/30` §2.1, `05`, `08`, `09`, `41` |
| **`negocios`** | Quiero vender 1-2-3 (S5–S7) · solicitud enviada (S8) · estado de verificación (S10) · mis productos y artículos · alta de producto con fotos · pedidos entrantes · aceptar/preparar/listo · corte mensual · mi plan · empleados y permisos | 2–4 | `docs/30` §2.2, `05`, `16`, `44` |
| **`reparto`** | Quiero repartir (S9) · mis entregas · hoja de ruta · en ruta / llegué · validar código · foto de evidencia · cobro en efectivo | 3 | `docs/30` §2.3, `08` |
| **`admin`** | Aprobación de negocios y repartidores · zonas y tarifas · planes y límites · categorías y atributos · precios configurables · asignación de pedidos · disputas · reportes · eventos y campañas · acceso con código del dueño | 2–6 | `docs/30` §2.4, `29`, `42`, `47`, `48`, `52` |
| **Todas** | Dar de baja mi cuenta (S11) · mis datos ARCO (S12) | 5 | `docs/41`, `11` |

---

## 6. Preguntas para ti (cada una con mi recomendación)

| # | Pregunta | Opciones | Mi recomendación | Por qué |
|---|---|---|---|---|
| **P1** | ¿Se entra con teléfono además de correo? | a) Solo correo · b) Correo o teléfono | **a) Solo correo** en el MVP | Ya funciona; entrar con teléfono exige verificar teléfono primero (SMS, cuesta) |
| **P2** | ¿Cuándo se confirma el teléfono? | a) Desde el registro · b) Se pide el número pero se confirma al final (WhatsApp) · c) Se pide solo al comprar | **b)** | Respeta tu nota de `docs/02` §4: correo gratis primero; el repartidor igual necesita el número |
| **P3** | ¿Entrar con código (sin contraseña) en el MVP? | a) Sí · b) Después | **b) Después** | No existe en el back; quitar el botón de P1 por ahora |
| **P4** | ¿Dónde vive el código del front? | a) Repo `negocios_luvianos_front` · b) `web/` dentro del back (decisión 96) | **a) Repo aparte** | Ya existe, tiene su propio ciclo y no dispara los candados del back |
| **P5** | ¿El dato «negocio» vive en `catalogo` o en un servicio aparte? | a) En `catalogo` (`docs/27`) · b) Servicio `negocios` | **a) En `catalogo`** | Es lo que dice el documento de arquitectura; un servicio menos que montar en tu PC |
| **P6** | ¿Verificar correo con liga o con código? | a) Código (ya hecho) · b) Liga | **a) Código** | Ya funciona y sirve igual en celular |
| **P7** | ¿Apruebas la regla de sesión del §4.0? | Sí / cambios | **Sí** | Evita cerrar sesión por error y protege el gafete |
| **P8** | ¿El túnel para la IP que cambia es Cloudflare Tunnel? | a) Cloudflare Tunnel · b) DDNS + abrir puertos · c) Solo Tailscale | **a)** | No abre puertos de tu casa, es gratis y ya está en `docs/35` y `docs/26` |
| **P9** | Datos de tu PC | Disco (SSD o HDD, espacio libre) · qué Linux tiene · RAM · ¿hay no-break? · ¿la usa alguien más? | — | Para decidir si PROD puede vivir ahí (`docs/35` §7) |

### Respuestas del dueño (21-12-2026)

| # | Respuesta | Decisión |
|---|---|---|
| P1 | Solo correo | 205 |
| P2 | Se pide, se confirma al final | 206 |
| P3 | Entrar con código, después | 207 |
| P4 | Repositorio aparte | 208 |
| P5 | Negocio y productos en `catalogo`; suscripción en `pagos` | 209 |
| P6 | Código de 6 dígitos | 210 |
| P7 | Regla de sesión aprobada | 211 |
| P8 | Cloudflare Tunnel | 212 |
| P9 | SSD, sin no-break, solo servidor | 213 |

**Qué cambia por la P9:** sin no-break, un apagón apaga el servidor y puede dañar la base. Por eso `docs/35` §4 no
permite PROD en casa todavía. Mientras tanto, DEV y QA corren en la PC; para el piloto con clientes reales hace falta
el no-break (~$1,200–$2,500) o un VPS.

*(Texto original, ya contestado:)* cada respuesta se registra numerada en `docs/14`, se corrigen `docs/41` y los demás que
choquen, y seguimos con el bloque de pantallas de la app **`cliente`**.
