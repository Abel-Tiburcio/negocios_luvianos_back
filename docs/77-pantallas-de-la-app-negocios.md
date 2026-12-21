# 77 — Pantallas de la app `negocios` (quien vende)

**Estado:** 🟡 borrador para revisión del dueño (21-12-2026) · **Base:** `dev` en `c13b7b7` · **Va después de:** `docs/75` (acceso) y `docs/76` (app `cliente`)

> **Para qué sirve.** Describe cada pantalla que ve **el dueño de un negocio y su equipo**, con la misma ficha que
> `docs/76`: qué muestra, qué datos pide, qué llamada hace al back, qué mensajes ve y a dónde lleva.
> Solo documentos: no se programa nada hasta que lo apruebes.
>
> **Estado del back:** de todo lo que hace esta app, hoy solo existen **los roles** (`identidad`, API 1.5.x) y el dato
> `puedeVender`. Alta de negocio, productos, pedidos, corte y plan **no existen** (`catalogo`, `pedidos`, `pagos`
> no se han construido). Lo que no existe va marcado ❌.

---

## 0. Glosario de esta parte

| Palabra | Qué es |
|---|---|
| **Negocio** | La tienda que vende (ej. «Florería La Rosa»). Un dueño puede tener **varios** (`docs/02` §4 bis). |
| **Producto** | Lo que el cliente busca (ej. «Refresco de cola»). |
| **Artículo** | La presentación concreta que se vende y tiene **precio y stock** (ej. «Refresco 2 L»). Nunca se dice «variante» (`AGENTS.md`). |
| **Plan** | Lo que paga el negocio cada mes y los límites que le da (productos, fotos, zonas…). |
| **Suscripción** | El plan **contratado** por ese negocio y su estado (`PRUEBA`, `ACTIVA`, `VENCIDA`…). Vive en `pagos` (decisión 209). |
| **Corte** | El resumen de lo vendido, la comisión y lo que se le deposita al negocio. |
| **Rol** | Qué hace una persona en un negocio: `dueno`, `encargado` o `empleado` (`docs/69`). |

---

## 1. Recorrido del negocio, en la app

```
 [Cuenta creada] ─► N1 Quiero vender (1) ─► N2 (2) ─► N3 (3: plan) ─► N4 Solicitud enviada
                                                                         │ el admin aprueba
                                                                         ▼
   N5 Inicio del negocio ─► N6 Mis productos ─► N7 Alta de producto y artículos
        │
        ├─► N8 Pedidos ─► N9 Detalle del pedido (aceptar / preparar / listo)
        ├─► N10 Corte y ventas
        ├─► N11 Mi plan
        ├─► N12 Mi equipo
        └─► N13 Mi negocio (datos, horario, zonas; elegir otro negocio)
```

| Pieza | Qué es | Dónde vive | Qué hace |
|---|---|---|---|
| **Persona** | El dueño o su empleado, en su celular o computadora | Su dispositivo | Registra, publica y atiende pedidos |
| **App `negocios`** | Pantallas de la PWA (Angular) | El navegador | Muestra todo y llama al back |
| **`identidad`** | Servicio del back, 🛠️ ya existe | Tu PC | Roles y `puedeVender` |
| **`catalogo`** | Servicio del back, ❌ no existe | Tu PC | Negocio, productos y artículos (decisión 209) |
| **`pedidos`, `pagos`, `envios`** | Servicios del back, ❌ no existen | Tu PC | Pedidos, plan y cobros, zonas |

---

## 2. Reglas que ya están decididas y aplican a toda la app

| Regla | Fuente |
|---|---|
| El negocio **no aparece en el catálogo hasta que el admin lo apruebe** | `docs/13` Fase 2, `docs/41` §2.2 |
| La **CLABE** se pide **antes del primer pago**, no para aprobar ni para dar de alta productos | `docs/41` §2.2 |
| **INE y CURP del dueño:** pospuestos. **RFC:** solo si va a facturar | `docs/41` §2.2 |
| **Producto ↔ artículo:** el precio y el stock viven en el **artículo**; un producto no se borra, se **desactiva** | `docs/05` §4 ter |
| Un producto es de **una** categoría y **un** negocio; sin los atributos obligatorios de la categoría no se publica | `docs/05` §4 |
| **Peso y dimensiones son obligatorios**: sin ellos no se puede cotizar el envío | `docs/05` §4 |
| **Fotos:** de 1 a 5 por producto, máx. 5 MB cada una (jpg, png, webp, heic); el back las reduce a WebP y quita la ubicación (EXIF) | `docs/05` §6 |
| **Categorías abiertas** desde el día 1; las que necesitan permiso (medicinas, alcohol, tabaco) **no se abren** hasta que el admin active la categoría con el permiso del negocio; las prohibidas nunca | `docs/05` §4 bis |
| **Un pedido = un negocio** | Decisión D3 (`docs/14`) |
| **Sin pago confirmado (o efectivo autorizado) el pedido no pasa a `PREPARANDO`** | `docs/04` RF-N04 |
| **Un dueño por negocio**; los empleados los invita el dueño, con techo: sin dinero ni permisos de plataforma | decisión 125, `docs/41` §2.3 |
| **Un dueño puede tener varios negocios**, cada uno con su plan y su catálogo | `docs/02` §4 bis |
| Cada dato de un negocio lleva `negocio_id`; la persona solo ve lo de **sus** negocios | `AGENTS.md` regla 4 |
| Los roles viajan en el acceso como `dueno:<negocioId>` (`docs/70` §0) y la app los lee de `GET /v1/usuarios/yo/roles` | `docs/59` §3.9 |

---

## 3. Pantallas

### N1 — Quiero vender · paso 1: datos del negocio

```
┌──────────────────────────────────────┐
│  Quiero vender            Paso 1 de 3│
│  Nombre del negocio  [______________]│
│  ¿Qué vendes? (elige categorías)     │
│  [Abarrotes] [Comida] [Panadería] …  │
│  Logo o foto de fachada (recomendado)│
│              [ Siguiente ]           │
└──────────────────────────────────────┘
```

| Campo | Regla |
|---|---|
| Nombre comercial | Obligatorio (`docs/41` §2.2). Ver pregunta **N3** sobre nombres repetidos |
| Categorías | Al menos una, de las **abiertas** (`docs/05` §4 bis). Las cerradas aparecen con «Requiere permiso» y no se pueden elegir |
| Logo o fachada | Recomendado; mismas reglas de foto que los productos |

**Llamada:** ❌ `POST /v1/negocios` (no existe; `catalogo` no se ha construido). Se puede guardar a medias (`docs/41` §5).
**Errores propuestos:** «Escribe el nombre de tu negocio» · «Elige al menos una categoría» · «Esa categoría necesita un permiso. Escríbenos» (textos propuestos).
**Lleva a:** N2. Se llega desde la tarjeta «Vender» de **S1** (`docs/75` §4.7); si `puedeVender` ya es `true`, esa tarjeta lleva a N5.

### N2 — Quiero vender · paso 2: dónde está y cuándo atiende

```
┌──────────────────────────────────────┐
│  Quiero vender            Paso 2 de 3│
│  Domicilio del local  [mapa con pin ]│
│  Calle y número [__________] Col. [_]│
│  Teléfono del local   [____________] │
│  Horario  Lun-Sáb [8:00] a [20:00]   │
│  ¿A qué zonas entregas?  ☑ Centro …  │
│              [ Siguiente ]           │
└──────────────────────────────────────┘
```

| Campo | Regla |
|---|---|
| Domicilio y pin en el mapa | Obligatorio; es el punto de recolección (`docs/41` §2.2) |
| Teléfono del local | Obligatorio; para avisos de pedidos |
| Horario | Obligatorio; define cuándo se aceptan pedidos |
| Zonas de entrega | Obligatorias; el plan limita cuántas (Gratis 1 · Básico 2 · Intermedio 3 · Pro y Ultra todas, `docs/36` §4) |

**Llamadas:** ❌ guardar domicilio, horario y zonas (`catalogo` y `envios`; no existen).
**Errores propuestos:** «Pon el pin de tu local en el mapa» · «Tu plan permite {n} zonas» (textos propuestos).
**Lleva a:** N3.

### N3 — Quiero vender · paso 3: plan y contrato

```
┌──────────────────────────────────────┐
│  Quiero vender            Paso 3 de 3│
│  Elige tu plan                       │
│  ○ Gratis $0   10 productos · 8%     │
│  ○ Básico $170 40 productos · 5%     │
│  ○ Intermedio $320 …  ○ Pro  ○ Ultra │
│  ☐ Acepto el contrato de intermediación│
│          [ Enviar solicitud ]        │
└──────────────────────────────────────┘
```

| Campo | Regla |
|---|---|
| Plan | Los 5 de la decisión 43; el Gratis es el inicio recomendado. Prepago −10 % (6 meses) y −20 % (12 meses) |
| Contrato aceptado | Obligatorio; se guarda como consentimiento (`docs/41` §2.2) |
| CLABE | **No** se pide aquí: se pide antes del primer pago (`docs/41` §2.2) |

**Llamadas:** ❌ crear la solicitud y la suscripción (`catalogo` y `pagos`; no existen).
**Errores propuestos:** «Acepta el contrato para continuar» (texto propuesto).
**Lleva a:** N4.

### N4 — Estado de mi solicitud

| Estado | Qué ve el dueño |
|---|---|
| Pendiente | «Estamos revisando tus datos» y qué falta, si falta algo |
| Aprobado | «¡Tu negocio ya está publicado!» → botón a N5 |
| Rechazado | El **motivo** que escribió el admin y cómo corregirlo |

**Llamada:** ❌ `GET /v1/negocios/{id}/solicitud` (no existe).
**Lleva a:** N5 (si se aprobó) o N1/N2 (para corregir).

### N5 — Inicio del negocio

Resumen de un vistazo:

| Bloque | Qué muestra |
|---|---|
| Pedidos nuevos | Cuántos esperan respuesta |
| Productos | «12 de 40 usados» (según el plan) |
| Plan | Nombre, vencimiento y aviso si está por vencer |
| Atajos | Agregar producto · Ver pedidos · Ver corte |

Si la persona tiene varios negocios, arriba hay un **selector de negocio** (se arma con `GET /v1/usuarios/yo/roles`, ✅ existe).
**Llamadas:** ✅ roles; ❌ el resumen (`pedidos`, `catalogo`, `pagos`).

### N6 — Mis productos

| Campo | Qué muestra |
|---|---|
| Lista | Foto, nombre, categoría, número de artículos, estado (`ACTIVO` / `INACTIVO`) |
| Contador | «12 de 40» según el plan; al llegar al tope el botón «Agregar» se bloquea con «Tu plan permite 40 productos. Mejora tu plan» (texto propuesto) |
| Acciones | Editar · Desactivar (**nunca borrar**, `docs/05` §4 ter) |

**Llamadas:** ❌ `GET /v1/negocios/{id}/productos` (no existe).
**Lleva a:** N7.

### N7 — Alta y edición de un producto, con sus artículos

```
┌──────────────────────────────────────┐
│  Nuevo producto                      │
│  Nombre [Refresco de cola]           │
│  Categoría [Bebidas ▾]               │
│  Atributos: Marca [Coca-Cola]        │
│  Fotos (1 a 5) [+] [+]               │
│  ── Artículos ──                     │
│  Refresco 600 ml   $18  stock 40     │
│    peso 0.65 kg · 6×6×22 cm          │
│  [ + Agregar otro artículo ]         │
│        [ Guardar y publicar ]        │
└──────────────────────────────────────┘
```

| Campo | Regla |
|---|---|
| Nombre, categoría | Obligatorios; una sola categoría (`docs/05` §4) |
| Atributos del **producto** y del **artículo** | Los que pida la categoría; los obligatorios deben ir completos para publicar |
| Fotos | 1 a 5 según el plan (Gratis 1 · Básico 3 · Intermedio y más 5), máx. 5 MB; la primera es la miniatura |
| Artículo | Nombre de la presentación, **precio**, **stock**, **peso** y **dimensiones** (obligatorios) |
| Stock total | Tope por plan (Gratis 50 unidades · Básico 500 · Intermedio 1,500 · Pro 5,000, `docs/36` §4) |
| Un solo artículo | Es lo normal al inicio (`docs/05` §4 ter) |

**Llamadas:** ❌ `POST /v1/negocios/{id}/productos` y `PUT …/{productoId}` (no existen).
**Errores propuestos:** «Falta el peso: sin él no podemos calcular el envío» · «Esa foto pesa más de 5 MB» · «Esa categoría necesita permiso» · «Llegaste al tope de unidades de tu plan» (textos propuestos).
**Lleva a:** N6.

### N8 — Pedidos

Lista de pedidos del negocio, separada por estado según `docs/06` §5:

| Pestaña | Estados que agrupa | Qué hace el negocio |
|---|---|---|
| Por aceptar | `PAGADO` | Aceptar o rechazar |
| En preparación | `PREPARANDO` | Armar el pedido |
| En camino | `ASIGNADO`, `EN_RUTA` | Solo ver |
| Entregados | `ENTREGADO`, `CERRADO` | Ver y responder calificaciones |
| Problemas | `CANCELADO`, `FALLIDO`, `EN_DISPUTA` | Ver motivo; responder disputas |

Cada pedido muestra: folio, productos, **total que le toca al negocio**, ventana de entrega, si es **efectivo al recibir**, y **el nombre de pila** del cliente (el teléfono solo si el dueño dio esa acción, `docs/46`).

**Llamada:** ❌ `GET /v1/negocios/{id}/pedidos?estado=…` (no existe; `pedidos` no se ha construido).
**Lleva a:** N9.

### N9 — Detalle del pedido: aceptar, preparar y «listo»

| Acción | Quién | Qué pasa |
|---|---|---|
| **Aceptar** | Dueño o encargado | `PAGADO → PREPARANDO` |
| **Rechazar** | Dueño o encargado, con motivo | `PAGADO → CANCELADO` y **se reembolsa al cliente** (`docs/06` §5) |
| **Marcar «listo»** | Quien prepara | 🟡 ver pregunta **N1**: hoy `docs/06` no tiene un estado «listo» |
| Ver código de recolección | Quien entrega al repartidor | Se lo da al repartidor al recogerlo (`docs/13` Fase 3) |

Sin pago confirmado (o efectivo autorizado) **no se puede aceptar** (`docs/04` RF-N04). Si el cliente cancela después de `PREPARANDO`, necesita la aprobación del negocio (`docs/04` RF-E07).

**Llamadas:** ❌ `POST /v1/pedidos/{id}/aceptar`, `…/rechazar`, `…/listo` (no existen).
**Errores propuestos:** «Este pedido ya no se puede cancelar» · «Escribe el motivo para rechazar» (textos propuestos).
**Lleva a:** N8.

### N10 — Corte y ventas

| Bloque | Qué muestra |
|---|---|
| Mes | Ventas, comisión de la plataforma, envíos, **neto** (`docs/30` §2.2) |
| Por día | Cobrado, comisión, monto a liquidar y diferencia (efectivo; `docs/09` §10) |
| Depósitos | Cuándo se le depositó y el comprobante (plazo fijo, ej. 24–48 h) |
| Datos de cobro | La **CLABE**: se pide **aquí**, la primera vez que va a recibir un pago (`docs/41` §2.2) |

**Llamadas:** ❌ `GET /v1/negocios/{id}/cortes` (no existe; `pagos` no se ha construido).
**Errores propuestos:** «Registra tu cuenta para recibir tu primer pago» (texto propuesto).

### N11 — Mi plan

| Bloque | Qué muestra |
|---|---|
| Plan actual | Nombre, precio, vencimiento, estado de la suscripción |
| Uso | Productos, unidades de stock, fotos y zonas **usados / límite**, y envíos incluidos del mes |
| Cambiar de plan | Subir o bajar; los cambios de precio se avisan **30 días antes** (`docs/07`) |
| Pagar la mensualidad | Por transferencia con referencia (el negocio paga por transferencia: `docs/09` §1) |
| Promociones | Descuentos que el admin pone por evento del año (`docs/02` §4) |

**Llamadas:** ❌ `GET /v1/negocios/{id}/suscripcion` (no existe; vive en `pagos`, decisión 209).
**Si la suscripción vence:** «Tu plan venció. Renueva para seguir recibiendo pedidos» (texto propuesto; la suspensión por falta de pago es de la Fase 4, `docs/13`).

### N12 — Mi equipo

```
┌──────────────────────────────────────┐
│  Mi equipo · Florería La Rosa        │
│  Ana  (encargada)           [ Quitar ]│
│  Luis (empleado)            [ Quitar ]│
│  [ + Agregar a alguien ]             │
└──────────────────────────────────────┘
```

| Acción | Llamada | Estado |
|---|---|---|
| Ver quién tiene qué en este negocio | `GET /v1/negocios/{negocioId}/roles` | ✅ existe |
| Dar un rol a alguien (por su **correo**) | `POST /v1/roles` con `{correo, rol, negocioId}` | ✅ existe |
| Quitar un rol (**cierra sus sesiones en el acto**) | `DELETE /v1/roles/{id}` | ✅ existe |
| Invitar a alguien que **todavía no tiene cuenta** | — | ❌ no existe (ver pregunta **N2**) |

**Errores reales del back:**

| Caso | Qué ve |
|---|---|
| El correo no tiene cuenta (404 `USUARIO_NO_ENCONTRADO`) | «No existe esa cuenta» |
| Ya tiene ese rol (409 `ROL_YA_ASIGNADO`) | «Ese rol ya está asignado» |
| Intentas darte un rol a ti (409 `NO_PUEDES_ASIGNARTE_ESE_ROL`) | «No puedes asignarte ese rol» |
| No eres dueño de ese negocio (403 `SIN_PERMISO_PARA_ASIGNAR`) | «No puedes gestionar esos roles» |

Los permisos de cada rol (`dueno`, `encargado`, `empleado`) y las plantillas están en `docs/44`, `docs/45` y `docs/69`; esta pantalla **no** edita permisos finos en el MVP.

### N13 — Mi negocio

| Bloque | Qué se edita |
|---|---|
| Datos | Nombre, logo o fachada, categorías (las cerradas solo con permiso del admin) |
| Local | Domicilio, pin, teléfono |
| Horario | Días y horas; excepciones (feriados) |
| Zonas de entrega | Las del plan |
| **Mis negocios** | Cambiar de negocio o **«Agregar otro negocio»** (mismo dueño, otro plan y otro catálogo) |

**Llamadas:** ❌ `PUT /v1/negocios/{id}` (no existe).
**Regla de seguridad:** cambiar el **domicilio** o las **categorías** vuelve a pedir aprobación del admin (propuesta mía, no está escrita en ningún documento).

---

## 4. Lo que no cuadra con otros documentos

| # | Qué dice cada documento | Qué hay que decidir |
|---|---|---|
| **N1** | `docs/30` §2.2 y `docs/46` dicen que el negocio «prepara y marca *listo*», pero `docs/06` §5 **no tiene un estado «listo»**: de `PREPARANDO` pasa a `ASIGNADO` por el admin o el sistema. Además `AGENTS.md` 12.1 dice que los estados del pedido **aún no están elegidos** | ¿Cómo se avisa que el pedido está listo? (pregunta N1) |
| **N2** | `docs/41` §2.3 dice que el dueño **invita** al empleado y este define su contraseña al aceptar; el back **solo** deja dar un rol a una cuenta que ya existe | ¿Cómo entra un empleado nuevo? (pregunta N2) |
| **N3** | `docs/02` §4 bis: el dueño puede tener varios negocios, «a lo mejor el mismo nombre para todos»; `docs/41` no dice si el nombre debe ser único | ¿Se pueden repetir nombres? (pregunta N3) |
| **N4** | `docs/36` §4 habla del **nodo** de cada plan (casa, VPS compartida, VPS propia) mientras `docs/75` y `docs/27` tienen un solo servidor central | Queda para la **auditoría de coherencia** (no cambia ninguna pantalla) |

---

## 5. Preguntas para el dueño

| # | Pregunta | Opciones | Mi recomendación | Por qué |
|---|---|---|---|---|
| **N1** | ¿Cómo avisa el negocio que el pedido está listo? | a) Un estado nuevo `LISTO` entre `PREPARANDO` y `ASIGNADO` · b) Una marca dentro de `PREPARANDO`, sin estado nuevo | **a) Estado `LISTO`** | El admin o el sistema asigna al repartidor **cuando** el negocio avisa; con un estado explícito no se asigna repartidor a un pedido que aún no está armado, y queda registro de cuánto tarda cada negocio |
| **N2** | ¿Cómo agrega el negocio a un empleado nuevo? | a) El empleado **crea su cuenta normal** y el dueño le da el rol con su correo (ya funciona) · b) Una **invitación** por correo que crea la cuenta (hay que construirla) | **a)** en el MVP | No hace falta construir nada en el back y respeta la verificación por código (decisión 210); la invitación queda para después |
| **N3** | ¿Dos negocios pueden llamarse igual? | a) Sí, cada uno con su dirección · b) No, el nombre es único | **a) Sí** | Lo planteaste en `docs/02` §4 bis (misma marca en distintos lugares); al cliente se le muestra el nombre **con la localidad** para distinguirlos |

---

## 6. Qué sigue

1. Contestas N1, N2 y N3.
2. Registro las respuestas como decisiones **217 a 219** en `docs/14` y corrijo `docs/06` §5 (si eliges el estado `LISTO`), `docs/30` y `docs/41` §2.3.
3. Después: las pantallas de la app **`reparto`** (con la misma ficha) y luego **`admin`**.
4. Más adelante, la auditoría de coherencia de los 76 documentos y el plan maestro.
