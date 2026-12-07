# 03 — Roles y permisos

**Estado:** ✅ **CERRADO** (04-12-2026) — **visto bueno final pendiente** (el dueño revisará todo al terminar).

## 1. Modelo de identidad (la clave de todo)

Un **usuario** es una persona con credenciales. **Una persona = un perfil** (`docs/43` §1); ese perfil puede
ejercer **varios roles en ámbitos distintos**:

- **`cliente`** — comprador (siempre puede comprar, aunque no tenga fila de rol: basta estar `ACTIVO`).
- **`dueno`** — dueño de uno o varios negocios (uno por negocio).
- **`repartidor`** — si opera contigo.
- **`admin` · `operador` · `cobranza` · `soporte`** — equipo de la plataforma.

Esto resuelve tu caso: "el mismo cliente puede tener un negocio o puede pedir cosas".
No se duplican cuentas: el mismo login ve su lado comprador y su lado negocio, cambiando
de **rol** (el perfil es el mismo).

```
Usuario (1) ──< PerfilComprador (0..1)
            └──< Negocio (0..N)         [cada uno con su propia suscripción]
            └──< PerfilRepartidor (0..1)
            └──< PerfilAdmin (0..1)
```

## 1 bis. Glosario de papeles (para evitar confusiones)

- **Negocio / dueño** = el que **vende** (publica productos, paga plan).
- **Cliente / comprador** = el que **pide y paga**.
- **Dueño de la plataforma** = tú, como administrador; tu negocio es uno más.
- **Repartidor** = el que entrega.

## 2. Roles del sistema

| Rol | Código | Quién es | Qué puede |
|---|---|---|---|
| Visitante | `GUEST` | Sin sesión | Ver catálogo público (productos, precios, categorías), no pedir.
| Comprador | `BUYER` | Cliente registrado | Buscar, filtrar, usar bot (con cupo), pedir, pagar, calificar, ver sus pedidos
| Dueño | `OWNER` | Negocio registrado | Todo lo del comprador + gestionar su negocio, productos, precios, stock, pedidos, responder calificaciones |
| Empleado de negocio | `STAFF` | Encargado del negocio | Ver y preparar pedidos, actualizar stock; **no** cambia precios ni datos fiscales (configurable) |
| Repartidor | `COURIER` | Quien entrega | Entra con **su propio usuario**; ve solo sus entregas asignadas, acepta/rechaza, marca en ruta, valida OTP y sube evidencia |
| Soporte | `SUPPORT` | Interno | Ver pedidos y usuarios, resolver disputas, **no** cambiar precios ni dinero
| Administrador | `ADMIN` | Tú | Todo: negocios, zonas, planes, tarifas, comisiones, usuarios, reportes |
| Superusuario técnico | `SYSADMIN` | Tú/dev | Operación e infraestructura; no debe usarse para tareas de negocio |

> Regla: **ningún rol ve datos que no necesita**. Soporte ve el pedido, no la INE del cliente.

## 3. Matriz de permisos (resumen)

| Acción | GUEST | BUYER | OWNER | STAFF | COURIER | SUPPORT | ADMIN |
|---|:--:|:--:|:--:|:--:|:--:|:--:|:--:|
| Ver catálogo | ✅ | ✅ | ✅ | ✅ | — | ✅ | ✅ |
| Ver precio | ✅ | ✅ | ✅ | ✅ | — | ✅ | ✅ |
| Ver stock exacto | — | aproximado | ✅ | ✅ | — | ✅ | ✅ |
| Crear pedido | — | ✅ | ✅ | — | — | — | ✅ |
| Ver pedido ajeno | — | — | solo su negocio | solo su negocio | solo asignado | ✅ | ✅ |
| Editar producto | — | — | ✅ | limitado | — | — | ✅ |
| Cambiar precio | — | — | ✅ | — | — | — | ✅ |
| Definir zonas | — | — | — | — | — | — | ✅ |
| Ver datos personales completos del cliente | — | propio | solo lo necesario para entregar | igual | igual | parcial | ✅ con registro de auditoría |
| Gestionar disputas | — | abrir | abrir | — | — | resolver | ✅ |
| Ver reportes financieros | — | — | su negocio | — | sus entregas | — | ✅ |

**"Solo lo necesario para entregar"** = nombre, teléfono, dirección y referencia. Nada de
INE, nada de historial de compras.

## 4. Reglas de autorización (para implementar, no para olvidar)

1. El negocio solo puede operar sobre **su** `negocio_id` (aislamiento por inquilino).
2. Un pedido pertenece a un negocio y a un comprador; el acceso se valida por ambos lados.
3. El repartidor solo ve pedidos **asignados a él** y solo en estado `ASIGNADO` en adelante.
4. Los cambios sensibles (ver datos personales, reembolsar, cambiar tarifas) generan
   **registro de auditoría** con quién, cuándo, desde dónde.
5. El soporte **no** puede mover dinero: solo proponer ajustes que aprueba el administrador. correcto
6. La elevación de rol (comprador → dueño) requiere datos de negocio completos + aceptación
   de términos de negocio + verificación de contacto.

## 5. Registro y verificación (tu requisito de "personas reales")

| Nivel | Qué se pide | Qué habilita |
|---|---|---|
| N0 | Correo + contraseña | Nada (solo explorar) |
| N1 | Teléfono verificado por OTP | Comprar con límite bajo, usar bot |
| N2 | Nombre completo + dirección | Comprar normal, recibir entregas |
| N3 | INE/CURP + comprobante de domicilio + datos fiscales | Ser negocio, cobrar, facturar |

- La INE y la CURP son **datos personales**; con la nueva ley de 2025 el aviso de privacidad
  y el consentimiento son obligatorios (ver doc 11). Guarda solo lo necesario: número,
  vigencia y resultado de la verificación; **no** la fotografía completa si no es indispensable.
- La verificación puede ser manual al inicio (tú revisas) y automatizarse después.
   -
## 6. Preguntas abiertas de este documento

- ¿El `STAFF` puede cambiar precios? (recomiendo no)
- ¿Un repartidor puede ser también cliente? (recomiendo sí, con perfiles separados)
- ¿Cuántos negocios puede tener un mismo dueño? (recomiendo hasta 3 en el MVP)

---

## 🗣️ Comentarios del dueño

> «falta como va a quedar los permisos roles configuraciones»

## 🤖 Respuesta del agente (Hermes)

El detalle técnico está en el doc 29 §2: rol + permiso por scope, validado en gateway, servicio y base (RLS). Este documento mantiene la matriz funcional rol × acción.

## 📌 Pendientes para cerrar este documento

- [ ] ¿STAFF puede cambiar precios? (hoy: no)
- [ ] ¿Un dueño puede tener más de 3 negocios?

---

## 🗣️ Comentarios del dueño (ronda 2)

> «Pero que todo sea configurable, que el admin pueda configurar todo y que en el front solo pueda ver lo que se le agregue al perfil o rol?» · «esto para que seria y porque el INE no?»

## 🤖 Respuesta del agente

**Todo configurable y el front mostrando solo lo permitido:** sí, así funciona:

| Capa | Qué hace |
|---|---|
| Admin | Crea roles y asigna **permisos** (`producto:editar`, `pedido:ver`, `dinero:reembolsar`) desde el panel |
| Token | Al iniciar sesión, el JWT trae `roles[]` y `permisos[]` |
| Front (Angular) | Muestra u oculta menús y botones según `permisos[]` — pero **solo como comodidad visual** |
| Backend | **Siempre valida** el permiso en cada endpoint (`@PreAuthorize`) |
| Base | RLS: aunque el código falle, no devuelve filas de otro negocio |

Regla: ocultar en el front no es seguridad. Si alguien llama la API directo, el backend responde
403 igual.

**Sobre el INE:** la regla "solo lo necesario para entregar" aplica al **repartidor**: necesita
nombre, teléfono y dirección para entregar; **no** necesita tu INE ni tu historial de compras.
El INE se pide **una vez al verificar identidad** (nivel N3, dueño de negocio) y se guarda **solo
el resultado** (verificado sí/no, fecha, quién), no la fotografía: es dato personal sensible
(doc 11).

## 📌 Pendientes para cerrar

- [ ] Confirmar la lista de permisos que el admin podrá repartir (propuesta en doc 29 §2).

---

## 🗣️ Comentarios del dueño (ronda 3 — 12 comentarios)

| # | Comentario | Respuesta | Estado |
|---|---|---|---|
| 1 | «correcto pero aquí hay que hacer que pueda agregar al carrito, pero cuando quiera generar el pago o el pedido mandar mensaje que tiene que registrarse… y que aparezcan las opciones de registrarse como cliente, negocio o repartidor… y no sé si el admin entre a otra URL para que los clientes y negocios no vean admin en el select… y si quiere registrarse como algo así para calar la app, que le pida los datos según lo que seleccione» | Se implementa tal cual: **invitado puede ver y llenar el carrito**; al pagar se le pide registrarse. Selector con **solo tres tipos** (cliente, negocio, repartidor). El **panel de admin vive en otra URL** (`/admin`) y no aparece en el sitio público. Registro "para probar" pide los datos del tipo elegido. Requisitos **RF-W01 a W03** | 🟡 Requisito nuevo |
| 2 | «igual un comprador lo tenemos que limitar, para que no se vaya a terminar los tokens, igual validar que esté diciendo las cosas bien, si no bloquearlo por un tiempo» | Cupo de 10 mensajes/día, y además **control de abuso**: mensajes repetidos, insultos o intentos de saltarse el sistema → aviso y **bloqueo temporal** del bot (no de la cuenta). Requisito **RF-W04** | 🟡 Requisito nuevo |
| 3 | «pero igual validar que esté por el camino correcto y no solo estar gastando los tokens de chatbot» | Soporte **no mueve dinero**, y su chat tiene **cupo propio** (no consume el del cliente ni el del negocio); toda acción de soporte queda auditada | ✅ Aclarado |
| 4 | «Es correcto, nadie puede ver lo de otros negocios» | Registrado | ✅ |
| 5 | «correcto» ×4 (aislamiento, pedido por ambos lados, auditoría, elevación de rol) | Registrados | ✅ |
| 6 | «es correcto, primero se envía las notificaciones a ver quién está disponible y con base en eso se le asigna solo a un repartidor» | Se implementa: al pagar, se **notifica a los repartidores disponibles** de esa zona y ventana; **el primero que acepta se queda** con el pedido; si nadie acepta en 10 min, el admin asigna manual. Requisito **RF-W05** | 🟡 Requisito nuevo |
| 7 | «sí y además todo lo tiene que aceptar para que no haya fallas» | Términos y aviso de privacidad de **aceptación obligatoria y versionada**: se guarda versión, fecha, IP y huella del documento (RF-A06 ya existía; queda reforzado) | ✅ |
| 8 | «aquí sería independiente: cada negocio es dueño de lo que quiere hacer, el dueño del negocio es admin de su negocio y puede crear los roles o dar permisos que él quiera, pero solo sobre su negocio» | **Cambio importante aceptado**: el dueño del negocio puede **crear roles y asignar permisos dentro de su negocio** (ej. "cajero", "bodeguero"), con un **techo**: no puede otorgar permisos de plataforma ni de dinero (reembolsos, tarifas). Se documenta en doc 29 §2 | 🟡 Cambio de diseño |
| 9 | «claro, un cliente o comprador puede ser repartidor» | Confirmado: mismo usuario con **perfiles separados** (comprador y repartidor), sin mezclar datos | ✅ |
| 10 | «máximo 3, pero aquí vamos a ver si tiene que pagar más por tener más negocios para que salga» | Máximo 3 en el MVP, y **cada negocio paga su propio plan** (no hay plan "multi-negocio" gratis). Precio del segundo/tercer negocio: pendiente con la escalera | 🟡 Pendiente precio |

## 📌 Pendientes para cerrar

- [ ] Definir el **techo de permisos** que un dueño puede repartir a su personal.
- [ ] Definir si el 2.º y 3.er negocio tienen descuento o pagan plan completo.
- [ ] Confirmar la lista de motivos de bloqueo temporal del bot.

---

## ✅ Cierre del documento (04-12-2026)

Cerrado con los valores acordados. **Pendiente tu visto bueno final** cuando terminemos de revisar
todos los documentos.


| Pendiente | Valor cerrado |
|---|---|
| Techo de permisos del dueño | Puede repartir **todo dentro de su negocio**, excepto permisos de **dinero** y de **plataforma** |
| 2.º y 3.er negocio | **Pagan plan completo** (sin descuento multi-negocio en el MVP) |
| Bloqueo temporal del bot | Se bloquea 1 h por: spam, insultos, intento de saltarse el sistema, o **20 mensajes en 5 minutos** |

**Estado: ✅ CERRADO** (con visto bueno final pendiente).

---

## 10. Una sola aplicación, varios roles (decidido 04-12-2026)

Pregunta del dueño: *"¿cómo determinamos cuándo un cliente ve la plataforma de cliente? ¿Todo es la misma
plataforma o puede elegir si quiere comprar, vender o repartir al entrar?"*

**Respuesta: una sola aplicación con un selector de modo.** Es lo que ya se había decidido (decisión 51)
y así se evita tener que mantener 3 apps separadas.

### 10.1 Qué ve cada persona al entrar

| Situación de la cuenta | Qué ve al entrar | Puede cambiar de modo |
|---|---|---|
| Solo comprador | Catálogo (modo **Comprar**) | Sí: puede pedir "Quiero vender" o "Quiero repartir" |
| Comprador **y** dueño de negocio | Pantalla *"¿Qué quieres hacer?"* con dos tarjetas | Sí, con un selector arriba: **Comprar / Mi negocio** |
| Comprador, dueño **y** repartidor | Las tres tarjetas | Sí: **Comprar / Mi negocio / Repartir** |
| Solo repartidor | Sus entregas asignadas | Sí |
| Admin (tú) | **No** entra por esta app: usa `admin.rutaluvianos.com` con 2 pasos | — |

### 10.2 Cómo se ve el selector (sin complicar)

```
┌─────────────────────────────────────────────┐
│  Ruta Luvianos        [Comprar ▾]  María ▾  │   ← selector de modo
├─────────────────────────────────────────────┤
│  Modo actual: Comprar                        │
│  · Buscar productos                          │
│  · Mis pedidos                               │
│  · Mi cuenta (direcciones, teléfono, correo) │
└─────────────────────────────────────────────┘
```

- El selector **solo muestra los modos que la cuenta tiene permiso**. Si no tienes negocio, no aparece
  "Mi negocio": aparece el botón **"Quiero vender"**.
- **Cambiar de modo no cambia de sesión**: es la misma cuenta y la misma contraseña.
- Si el usuario tiene **dos negocios**, al entrar a "Mi negocio" se elige cuál (y se recuerda el último).

### 10.3 Cómo se gana un rol nuevo (no se elige al registrarse)

| Rol | Cómo se obtiene | Aprobación |
|---|---|---|
| **Comprador** | Automático al registrarse | Ninguna |
| **Dueño de negocio** | Botón **"Quiero vender"** → datos del negocio | **El admin aprueba** (N2, doc 10). Hasta entonces su tienda no aparece |
| **Repartidor** | Botón **"Quiero repartir"** → INE, licencia, vehículo | **El admin aprueba** |
| **Empleado de negocio** | Lo invita el dueño del negocio con un rol y permisos | El dueño |
| **Admin** | **Solo tú**, desde el panel. Nunca hay registro público de admin | — |

**Regla importante:** nadie "elige" ser negocio al registrarse y aparece publicado. El rol se **solicita**
y se **aprueba**; mientras no se apruebe, la cuenta funciona solo como comprador.

### 10.4 Por qué una sola app y no tres

| Ventaja | Detalle |
|---|---|
| Una sola cuenta | La persona no se registra 3 veces; el mismo teléfono y correo |
| Menos código que mantener | Un solo front; los modos son pantallas con permisos |
| El comprador puede volverse vendedor sin fricción | Un botón, no otra app |
| Una sola identidad visual | La marca se siente igual en todos lados |

**Los subdominios del doc 38 no se eliminan:** `negocios.` y `reparto.` **abren la misma app** con el modo
ya seleccionado (sirven para un letrero, un QR o un enlace directo), y `admin.` sí es una aplicación
aparte porque maneja dinero y permisos de plataforma.
