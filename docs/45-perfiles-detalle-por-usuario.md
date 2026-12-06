# 45 — Qué puede hacer cada perfil en concreto (uno por uno)

> Pedido del dueño (05-12-2026): *"es de manera general; hace falta un diagrama de qué va a poder hacer
> [cada perfil] específicamente, y no va a poder ver los datos sensibles de sus empleados… y los
> repartidores son de la plataforma, no de un negocio. El admin, operador, cobranza y soporte son perfiles
> de plataforma, y también hay que definir qué puede hacer cada uno. ¿Lo hacemos de una vez o vamos paso a
> paso por usuario?"*
>
> **Respuesta: paso a paso, un perfil por documento de trabajo.** Este documento deja el panorama de los
> 9 y el **detalle completo del primero: Dueño del negocio**. Los demás se van cerrando igual, uno por
> conversación.
>
> Diagrama visual: `docs/diagramas/matriz-perfiles.html`

## Correcciones aplicadas (05-12-2026)

| Corrección | Antes | Ahora |
|---|---|---|
| **Repartidores** | Había un perfil "repartidor del negocio" | **Los repartidores son de la PLATAFORMA.** El negocio no los administra ni los ve |
| **Datos de empleados** | No estaba dicho | El dueño **administra** a su personal pero **no ve sus datos personales** |
| **Perfiles de negocio** | 5 | **4** (dueño, encargado, cajero, solo consulta) |

## Panorama de los 9 perfiles

| Ámbito | Perfiles |
|---|---|
| **Negocio** | Dueño · Encargado · Cajero/mostrador · Solo consulta |
| **Plataforma** | Admin · Operador · Cobranza · Soporte · Repartidor |
| **Cliente** | Cliente |

---

# 1. DUEÑO DEL NEGOCIO (primer perfil detallado)

**Quién es:** la persona que contrató el plan. Un negocio puede tener **un solo** dueño activo (se puede
transferir, con auditoría).

### 1.1 Qué SÍ puede hacer (31 acciones, todas dentro de SU negocio)

| Grupo | Acciones | Detalle |
|---|---|---|
| **Pedidos (8)** | `pedido.ver` · `aceptar` · `preparar` · `asignar_reparto` · `cancelar` · `devolver` · `mostrador` · `cobrar` | Ve y opera **todos** los pedidos de su negocio. Puede pedir reparto a la plataforma |
| **Catálogo (7)** | `producto.crear` · `editar` · `desactivar` · `articulo.stock` · `precio.editar` · `precio_evento.cargar` · `imagen.gestionar` | Con los límites de su plan (productos, unidades, imágenes) |
| **Operación (5)** | `horario.editar` · `zona.editar` · `sucursal.editar` · `campana.crear` · `cupon.crear` | Su horario, sus zonas de entrega, sus campañas |
| **Clientes (4)** | `cliente.ver` · `verificar` · `restringir` · `perdonar` | Solo **sus** clientes (los que le compraron) |
| **Personal (3)** | `personal.invitar` · `revocar` · `cambiar_permisos` | **Él crea los perfiles de su gente** (hasta 5 plantillas propias + ajustes por persona), siempre por debajo de su techo |
| **Dinero (4)** | `liquidacion.ver` · `reporte.dinero` · `clabe.editar` · `plan.cambiar` | Ve **solo dos números** por pedido: lo que pagó el cliente y lo que le cayó a él (§1.7) |

### 1.2 Qué NO puede hacer (nunca)

| ❌ No puede | Por qué |
|---|---|
| Ver **otro negocio** (ni su catálogo, ni sus pedidos, ni sus clientes) | Aislamiento por negocio (RLS) |
| Ver **calificaciones internas** | Solo el admin con llave (doc 09 §13) |
| Ver el **correo** de sus clientes | Decisión 117 |
| **Exportar** la lista de clientes o teléfonos | Decisión 117 |
| Ver el **teléfono o dirección** de un cliente **después de cerrar** el pedido | Caducidad (doc 43 §5) |
| Dar permisos de **plataforma** o **dinero de la plataforma** | Techo del negocio |
| **Crear o editar administradores** | Solo el dueño de la plataforma |
| Administrar **repartidores** | Los repartidores son de la plataforma |
| Ver **datos personales de sus empleados** | §1.3 |
| Cambiar el **plan a otro negocio** o suspenderlo | Eso es plataforma |

### 1.3 Datos de sus EMPLEADOS: qué ve y qué no (lo que pediste)

| Dato del empleado | ¿El dueño lo ve? |
|---|---|
| Nombre y apellidos | ✅ (es su trabajador) |
| Rol y permisos asignados | ✅ |
| Estado (activo / suspendido / dado de baja) | ✅ |
| Último acceso (fecha y hora) | ✅ (para saber si entra) |
| **Teléfono** | ⚠️ **Solo el que él mismo registró como contacto laboral** |
| **Correo personal** | ❌ **Nunca** |
| Sus **compras como cliente** en otros negocios | ❌ **Nunca** |
| Su **calificación interna** como cliente | ❌ |
| Su **INE, CURP, RFC** | ❌ |
| Sus **sesiones y dispositivos** | ❌ |
| Sus **mensajes con el bot** | ❌ |
| Su **nivel de confianza** y montos comprados | ❌ |

**Regla:** el dueño administra la **relación laboral**, no la **persona**. Si necesita un dato personal del
empleado, se lo pide él, no se lo da el sistema.

### 1.4 Datos de sus CLIENTES: qué ve y cuándo

| Dato | Mientras el pedido está activo | Al cerrarse el pedido |
|---|---|---|
| Nombre | ✅ | ✅ (queda en su historial) |
| Teléfono | ✅ | ❌ **se oculta** |
| Dirección de entrega | ✅ (para prepararlo) | ✅ solo como parte del registro del pedido, sin poder exportarlo |
| Correo | ❌ | ❌ |
| Historial de compras **en su negocio** | ✅ | ✅ |
| Historial **en otros negocios** | ❌ | ❌ |
| Nota privada que él escribió | ✅ | ✅ |

### 1.5 Su pantalla (menú)

```
Mi negocio
├── Pedidos            (hoy · pendientes · histórico)
├── Productos          (catálogo, stock, precios, imágenes)
├── Precios de evento  (campañas del calendario)
├── Operación          (horario, zonas, sucursal)
├── Clientes           (los suyos · verificar · restringir)
├── Personal           (invitar · perfiles · permisos)
├── Dinero             (liquidaciones · cortes · CLABE)
└── Mi plan            (límites · renovación · facturas)
```

**No aparece** (y no es que esté escondido: **no existe** para él): Nodos, Plataforma, Auditoría global,
Repartidores, Accesos con llave.

### 1.7 Dinero: exactamente qué ve el dueño (decisión 126)

| Lo que ve | Ejemplo |
|---|---|
| **Lo que pagó el cliente** | $130 (producto + envío) |
| **Lo que le cayó a él** | $96 |
| Su **corte** con el total del periodo | $4,320 depositados el 30 de noviembre |

| Lo que **NO** ve | Por qué |
|---|---|
| El **desglose** de comisión línea por línea | Así lo pidió: solo el monto que paga el cliente y el que recibe él |
| El **margen de la plataforma** (cuánto ganas tú) | Información interna del negocio de la plataforma |
| Cuánto se llevó el repartidor | Es de la plataforma |
| Lo que pagan **otros negocios** | Aislamiento |

> **Sugerencia mía (opcional, la decides tú):** que en el **corte mensual** sí aparezca el renglón
> "comisión del plan (4 %)" — porque ya está en su contrato y evita el reclamo *"¿por qué me descontaron
> tanto?"*. No mostraría tu margen, solo el porcentaje que él firmó. `[PENDIENTE]`

### 1.8 Rechazar un pedido: motivo obligatorio (decisión 127)

El negocio **puede rechazar** un pedido, pero el sistema **siempre** pregunta por qué. Con eso sabes qué
está pasando y qué mejorar.

| Motivo (lista cerrada) | Qué te dice a ti |
|---|---|
| `SIN_STOCK` | El stock de la app no refleja la realidad → revisar sincronización |
| `PRODUCTO_DANADO` | Problema de manejo o empaque |
| `NO_ALCANZA_EL_TIEMPO` | Demasiados pedidos a la vez → capacidad o ventanas |
| `DIRECCION_FUERA_DE_ZONA` | Zonas mal configuradas |
| `PRECIO_DESACTUALIZADO` | No cargó sus precios → aviso y ayuda |
| `NEGOCIO_CERRADO` | No respetó su horario o no avisó |
| `CLIENTE_PROBLEMATICO` | Reputación del cliente (alimenta su nivel) |
| `OTRO` (texto libre, mínimo 15 caracteres) | Casos raros |

**Qué pasa con ese motivo:**

| Efecto | Detalle |
|---|---|
| Queda en el pedido y en la auditoría | Nunca se borra |
| Se le muestra al cliente | "El negocio no pudo tomar tu pedido: sin stock" (sin datos internos) |
| Cuenta para el negocio | Se mide su **tasa de rechazo**; arriba del 10 % recibe aviso y ayuda |
| Alimenta un reporte para ti | Ranking de motivos por zona y por negocio → qué se arregla primero |
| Si es el **3.er rechazo del mes**, se pide además una nota | Para no quedarse en "OTRO" |

### 1.6 Lo que falta decidir del Dueño

| # | Pregunta | Mi propuesta |
|---|---|---|
| 1 | ¿Puede haber **dos dueños** en un negocio? | ✅ **DECIDIDO: uno solo.** El dueño es quien crea los perfiles de sus empleados |
| 2 | ¿Puede el dueño **quitarse** a sí mismo el rol? | No: para eso **transfiere la propiedad** (una vez, con confirmación por correo y auditoría) |
| 3 | ¿Ve **cuánto gana la plataforma** con su negocio? | ✅ **DECIDIDO: NO.** Solo ve **lo que pagó el cliente** y **lo que le cayó a él**. El margen de la plataforma es interno |
| 4 | ¿Puede **ocultar** productos del catálogo sin borrarlos? | Sí: `producto.desactivar` |
| 5 | ¿Puede **rechazar** un pedido sin motivo? | ✅ **DECIDIDO: no.** Puede rechazar, pero **el motivo es obligatorio siempre**: sirve para saber qué pasó y mejorar |

---

# 2. ENCARGADO (borrador — se detalla cuando aprobemos al Dueño)

| Sí puede | No puede |
|---|---|
| Pedidos completos (ver, aceptar, preparar, cancelar, cobrar, mostrador) | Ver dinero del negocio, liquidaciones |
| Editar productos, stock, precios e imágenes | Invitar o revocar personal |
| Ver clientes (con los mismos límites de caducidad) | Restringir o perdonar clientes |
| Editar horario y zonas | Cambiar el plan |

**Datos:** los mismos del Dueño **menos** dinero y menos datos de personal (no los ve en absoluto).

# 3. CAJERO / MOSTRADOR (borrador)

| Sí puede | No puede |
|---|---|
| Ver pedidos del día, preparar, cobrar, registrar venta de mostrador | Cancelar, devolver, editar precios o productos |
| Ver el nombre y teléfono del pedido **activo** | Ver historial, ver clientes, ver dinero |

# 4. SOLO CONSULTA (borrador)

Pensado para el contador o un familiar: `reporte.dinero` y `liquidacion.ver` **en solo lectura**, sin
pedidos ni catálogo.

# 5. ADMIN (borrador)

Todo, con **🔑 llave** para datos sensibles de un negocio. **No** puede borrar auditoría ni entrar sin
código del dueño u orden de autoridad.

# 6. OPERADOR (borrador)

Metadatos de nodos (`nodo.ver`), soporte técnico (`soporte.responder`) y canje de códigos
(`acceso.canjear`). **Nada** de dinero ni de datos personales.

# 7. COBRANZA (borrador)

`reporte.dinero` (solo lectura), `negocio.suspender` por impago y `acceso.orden_autoridad`. No ve pedidos
ni catálogo.

# 8. SOPORTE (borrador)

`soporte.responder` y `negocio.ver` **solo metadatos**. No ve dinero, ni pedidos, ni datos personales.

# 9. REPARTIDOR (de la plataforma — borrador)

| Sí puede | No puede | Datos que ve |
|---|---|---|
| Ver sus entregas asignadas, marcarlas recogidas/entregadas, subir evidencia | Elegir pedidos, ver otros repartidores, ver dinero del negocio | **Solo de su entrega en curso**: nombre, teléfono, dirección y referencia. **Caduca al entregar** |

# 10. CLIENTE (borrador)

`perfil.editar` · `direccion.gestionar` (máx. 5) · `pedido.crear` · `pedido.cancelar_propio` · `calificar` ·
`arco.ejercer`. Ve **solo** catálogo, sus pedidos y sus datos. Nunca ve a otros clientes.

---

## Cómo seguimos (orden propuesto)

| # | Paso | Estado |
|---|---|---|
| 1 | **Dueño del negocio** (este documento) | 🟡 para tu revisión |
| 2 | Encargado + Cajero | siguiente |
| 3 | Admin + Operador + Cobranza + Soporte | después |
| 4 | Repartidor | después |
| 5 | Cliente | al final (ya está casi cerrado) |

**Estado: 🟡 ABIERTO** — espera tu revisión del **Dueño** (§1) y las 5 preguntas del §1.6.
