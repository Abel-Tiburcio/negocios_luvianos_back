# 43 — Especificación operativa: usuarios, roles, acciones y pantallas

> Documento pedido por el dueño (05-12-2026): *"mira, esto es lo que busco más o menos"* — con el nivel de
> detalle de la especificación de referencia. **Adaptado a Ruta Luvianos**: marketplace de pedidos y
> entregas en Luvianos, con nodos (PC + VPS), teléfono obligatorio y sin báscula.
>
> **NO se inventa nada de aquí:** si algo no está definido, se pregunta antes de escribirlo.

---

## 1. QUIÉN ES QUIÉN (7 tipos de persona)

| Tipo | Código de rol | Quién es |
|---|---|---|
| Dueño de la plataforma | `admin` | Tú y quien tú autorices |
| Empleado de plataforma | `operador` · `cobranza` · `soporte` | Tu equipo (sin datos personales salvo llave) |
| Dueño de un negocio | `dueno` | Cada tienda del catálogo |
| Empleado de un negocio | `encargado` · `empleado` | Persona del local |
| Repartidor | `repartidor` | Quien entrega (tú al inicio) |
| Transportista de fletes | `transportista` | Fase 2 (auto, camioneta, camión) |
| Comprador | `cliente` | **UNA cuenta para toda la plataforma** |

**REGLA:** una persona = **un perfil** (`usuario`). El perfil puede tener **varios roles en ámbitos
distintos**. Ejemplo real: tú eres `admin` de la plataforma **y** `dueno` de tu propio negocio **y**
`repartidor` de tus entregas. Son roles separados, con contextos separados, sobre **el mismo perfil**.

## 2. LAS 4 CAPAS DEL MODELO (no son 3)

```
PERFIL (quién es) → ROL (qué es en un ámbito) → ACCIONES (qué puede hacer)
                                                     ↓
                                       PANTALLAS (menú filtrado por acciones)
```

- Las pantallas **no se escriben por rol**: se arman con las **acciones** del usuario en el contexto activo.
- El dueño ve 9 pantallas y el empleado 3 porque es **el mismo menú filtrado**.
- **Ámbitos:** `plataforma` · `negocio` · `cliente` · `reparto`

## 3. JERARQUÍA: se ve HACIA ABAJO, nunca hacia arriba ni al lado

| Nivel | Rol | Alcance |
|---|---|---|
| **NIVEL 0** | `admin` | Todo, pero 🔑 para datos sensibles de un negocio |
| **NIVEL 1** | `operador` / `cobranza` / `soporte` / `repartidor` | Su función, **sin** dinero ajeno ni datos personales |
| **NIVEL 2** | `dueno` | **TODO su negocio**; **jamás** otro negocio |
| **NIVEL 3** | `encargado` / `empleado` | Día a día de su negocio, según sus acciones |
| **NIVEL 4** | `cliente` | **Sus** pedidos, **sus** direcciones, **sus** datos, catálogo público |

- Un negocio **NUNCA** ve a otro negocio.
- Un cliente **NUNCA** ve a otro cliente.
- Subir de nivel **nunca** es automático: lo da el admin y **queda auditado**.
- **El contexto manda:** en modo *Admin* no tienes poderes de dueño; en modo *Mi negocio* no tienes
  poderes de admin.

## 4. REGLA CRÍTICA: el admin NO entra "porque quiere"

Para ver **datos sensibles** de un negocio, el admin necesita **una de dos llaves**:

### (A) CÓDIGO DEL DUEÑO — el propio dueño lo genera

```
1. El dueño entra a su panel → "Autorizar acceso" y define:
      · ALCANCE:  pedidos | clientes | dinero | configuracion | inventario
      · VIGENCIA: 15 min por defecto (máximo: hoy 23:59)
      · USOS:     1 por defecto (máximo 3)
2. El sistema genera un código de 6 dígitos, lo muestra UNA sola vez y guarda
   solo su HASH (SHA-256).
3. El dueño se lo pasa al admin por donde quiera (teléfono, WhatsApp, en persona).
4. El admin lo canjea → acceso SOLO LECTURA, al alcance y por el tiempo definidos.
5. Todo queda en `auditoria`: quién, qué, sobre qué, cuándo, con qué permiso.
```

### (B) ORDEN DE AUTORIDAD

```
1. Se registra ANTES de abrir: autoridad, folio/expediente, fecha y vigencia.
2. Se sube el documento.
3. Con eso se abre el acceso, también solo lectura y con vencimiento.
4. `[VERIFICAR con abogado]` si en investigación se debe NO avisar al negocio.
```

### SIN llave, el admin solo ve **metadatos de salud**

| ✅ Sí puede ver | ❌ No puede ver |
|---|---|
| ¿El nodo está en línea? ¿hace cuánto late? | Pedidos detallados con nombres |
| ¿Cuántos pedidos hay hoy? (número, no detalle) | Teléfonos y direcciones de clientes |
| ¿La suscripción está pagada? | Precios configurados por el negocio |
| Errores y latencia del nodo | Mensajes del bot |
| Disco, RAM, versión desplegada | Calificaciones internas, INE, CLABE |

**Nadie borra su propio registro de auditoría. Ni el admin.**

## 5. DATOS SENSIBLES POR ROL

| Dato | admin | dueño | empleado | cliente | repartidor |
|---|---|---|---|---|---|
| Nombre de la persona | 🔑 | ✅ solo de sus pedidos | ✅ solo de sus pedidos | el suyo | 🔑 solo su entrega |
| **Teléfono** | 🔑 | ⚠️ **solo del pedido activo (hoy)** | ⚠️ solo del pedido activo | el suyo | ⚠️ solo su entrega (mientras dure) |
| **Correo** | 🔑 | ❌ **NUNCA** | ❌ | el suyo | ❌ |
| Dirección de entrega | 🔑 | ✅ del pedido pagado | ✅ del pedido activo | las suyas (máx. 5) | ✅ solo su entrega |
| INE / CURP | 🔑 | ❌ | ❌ | ❌ | ❌ (la propia, para su alta) |
| CLABE | 🔑 | ✅ la suya | ❌ | ❌ | la suya |
| Calificación **interna** | 🔑 | ❌ | ❌ | ❌ (no la ve nadie) | ❌ |
| Historial de compras | 🔑 | ✅ solo de su negocio | ✅ parcial | ✅ los suyos | ❌ |
| Reportes de dinero | 🔑 | ⚠️ **solo: pagó el cliente / le cayó a él** | ❌ | ❌ | sus viajes |
| Mensajes del bot | 🔑 | ❌ | ❌ | los suyos | ❌ |
| Datos del nodo | ✅ (metadatos) | ❌ | ❌ | ❌ | ❌ |

**Reglas de caducidad (equivalentes a "el teléfono caduca al terminar el día"):**

| Dato | Caduca |
|---|---|
| Teléfono del cliente visto por el negocio | **al cerrar el pedido** (no se puede exportar la lista) |
| Dirección del cliente vista por el repartidor | **al marcar entregado** |
| Acceso con código del dueño | a los **15 min** (o antes, si se agotan los usos) |
| Mensajes del bot | **90 días** y se anonimizan |

## 6. LAS 40 ACCIONES (catálogo cerrado v1 — no inventar otras)

### Pedidos
`pedido.ver` · `pedido.aceptar` · `pedido.preparar` · `pedido.asignar_reparto` · `pedido.cancelar` ·
`pedido.devolver` · `pedido.mostrador` · `pedido.cobrar`

### Catálogo
`producto.crear` · `producto.editar` · `producto.desactivar` · `articulo.stock` · `precio.editar` ·
`precio_evento.cargar` · `imagen.gestionar`

### Operación del negocio
`horario.editar` · `zona.editar` · `sucursal.editar` · `campana.crear` · `cupon.crear`

### Clientes
`cliente.ver` · `cliente.verificar` · `cliente.restringir` · `cliente.perdonar`

### Personal
`personal.invitar` · `personal.revocar` · `personal.cambiar_permisos`

### Dinero del negocio
`liquidacion.ver` · `reporte.dinero` · `clabe.editar` · `plan.cambiar`

### Reparto
`entrega.ver_asignadas` · `entrega.recoger` · `entrega.entregar` · `entrega.fallida` ·
`evidencia.subir`

### Plataforma (solo admin y su equipo)
`negocio.ver` · `negocio.aprobar` · `negocio.suspender` · `plan.definir` · `campana.global` ·
`soporte.responder` · `auditoria.ver` · `acceso.canjear` · `acceso.orden_autoridad` ·
`nodo.ver` · `nodo.migrar` · `config.editar` · `bot.configurar`

### Cliente
`perfil.editar` · `direccion.gestionar` · `pedido.crear` · `pedido.cancelar_propio` · `calificar` ·
`arco.ejercer`

**Estos roles son *plantillas*: se pueden duplicar y ajustar por persona sin afectar a los demás**
(ver `44-perfiles-configurables-plantillas.md`).

**Reparto por rol:**

| Rol | Acciones |
|---|---|
| `dueno` | Todas las del **negocio** (pedidos, catálogo, operación, clientes, personal, dinero) |
| `encargado` | `pedido.*` + `producto.editar` + `articulo.stock` + `precio.editar` + `cliente.ver` |
| `empleado` | `pedido.ver` · `pedido.preparar` · `pedido.cobrar` · `pedido.mostrador` |
| `repartidor` | `entrega.ver_asignadas` · `entrega.recoger` · `entrega.entregar` · `entrega.fallida` · `evidencia.subir` |
| `operador` | `nodo.ver` (metadatos) · `soporte.responder` · `acceso.canjear` |
| `cobranza` | `reporte.dinero` (solo lectura) · `negocio.suspender` (por impago) · `acceso.orden_autoridad` |
| `soporte` | `soporte.responder` · `negocio.ver` (metadatos) |
| `cliente` | `perfil.editar` · `direccion.gestionar` · `pedido.crear` · `pedido.cancelar_propio` · `calificar` · `arco.ejercer` |
| `admin` | Todo, **con 🔑** para lo sensible |

## 7. ENTIDADES (campos obligatorios — no agregar sin preguntar)

### `usuario` (el perfil, global)
`id` · `nombre` · `apellidos` · `telefono` (obligatorio, confirmado por SMS) · `correo` (obligatorio,
verificado) · `contrasena_hash` (Argon2id) · `correo_verificado_en` · `telefono_verificado_en` ·
`estado` (`PENDIENTE|ACTIVO|SUSPENDIDO|BLOQUEADO|BAJA`) · `nivel_confianza` (0–3) ·
`monto_comprado_total` · `pedidos_entregados` · `calificacion_interna` · `fecha_nacimiento` (opcional) ·
`acepta_marketing` · `creado_en` · `actualizado_en` · `baja_en` · `baja_motivo`

**PROHIBIDO guardar:** contraseña en claro · datos de tarjeta · foto de INE · geolocalización permanente.

### `usuario_rol` (qué es y en qué ámbito)
`id` · `usuario_id` · `rol` · `negocio_id` (NULL si es de plataforma) · `permisos_extra[]` ·
`desde` · `hasta` · `otorgado_por`

### `negocio_cliente` (relación cliente ↔ negocio)
`negocio_id` · `usuario_id` · `pedidos_totales` · `no_recogidos` · `verificado_por`
(`CORREO|NEGOCIO`) · `nota` (≤140, privada del negocio) · `primer_pedido_en` · `restringido_hasta`

### `codigo_acceso_negocio` (la llave del dueño)
`id` · `negocio_id` · `hash` (SHA-256) · `alcance[]` · `usos_maximos` · `usos_realizados` ·
`vence_en` · `revocado` · `generado_por` · `creado_en` · `usado_por[]`

### `orden_autoridad`
`id` · `negocio_id` · `autoridad` · `folio` · `documento_url` · `vigencia_desde` · `vigencia_hasta` ·
`registrado_por` · `creado_en`

### `auditoria` (**solo escribe el servidor**)
`id` · `quien` · `quien_correo` · `rol` · `accion` · `objeto` · `negocio_id?` ·
`permiso_usado{tipo, ref}?` · `resultado` (`ok|negado`) · `origen` (`web|android|ios|sistema`) ·
`cuando`

### `sesion` y `codigo_acceso`
Igual que en el doc 39 §4.1 y §4.2 (token hasheado, expiración, intentos).

### `pedido` (para que `identidad` no lo duplique)
Vive en el servicio `pedidos`: `id` · `negocio_id` · `cliente_id` · `estado` · `total` · `precio_congelado` ·
`pago_vence_en` · `creado_en`. **Nunca se borra: se cancela, expira o queda no entregado.**

## 8. LAS 18 OPERACIONES DEL MICROSERVICIO `identidad`

| # | Operación | Quién la ejecuta | Qué hace |
|---|---|---|---|
| 1 | `crearPerfil` | público | Crea la cuenta base (nombre, apellidos, teléfono, correo, contraseña) |
| 2 | `enviarCodigo` | público | Código por correo o SMS; límite 3/hora y 5/día por cuenta |
| 3 | `actualizarMiPerfil` | el propio usuario | Nombre, teléfono (con confirmación), correo (con confirmación), marketing |
| 4 | `obtenerMiPerfil` | el propio usuario | Perfil + roles + estado + nivel |
| 5 | `solicitarBorrado` | el propio usuario | Baja y anonimización en ≤ 30 días (conserva fiscal) |
| 6 | `cerrarSesiones` | el propio usuario | Cierra todas las sesiones (o una) |
| 7 | `verificarClienteAMano` | `dueno` | Marca `verificado_por = NEGOCIO` |
| 8 | `perdonarCliente` | `dueno` | Quita restricciones y reinicia contadores (auditado) |
| 9 | `listarClientesDelNegocio` | `dueno` | Paginado de 50 **sin correo** y sin poder exportar |
| 10 | `invitarEmpleado` | `dueno` | Nunca puede dar permisos que él no tiene ni el rol `admin` |
| 11 | `asignarRol` | `admin` | Cambia rol/ámbito, revoca tokens y audita |
| 12 | `revocarAcceso` | `dueno` / `admin` | Efecto inmediato en servidor; en token ≤ 1 h |
| 13 | `invitarPersonalPlataforma` | `admin` | Crea `operador`, `cobranza` o `soporte` |
| 14 | `cambiarPermisos` | `dueno` / `admin` | Acciones puntuales sin cambiar el rol |
| 15 | **`generarCodigoAcceso`** | `dueno` | 6 dígitos, alcance, vigencia y usos; guarda solo el hash |
| 16 | **`canjearCodigo`** | `admin` / `operador` | Abre acceso **solo lectura** + auditoría |
| 17 | `registrarOrdenAutoridad` | `admin` / `cobranza` | Folio y vigencia obligatorios antes de abrir |
| 18 | `verAuditoria` | `dueno` / `admin` | El dueño ve **lo suyo**; el admin ve todo (no borra nada) |

**Disparadores (triggers):** al crear cuenta · al verificar correo · al verificar teléfono · al dar de
baja (anonimiza) · al aprobar negocio · al asignar repartidor · al cerrar pedido (suma monto y nivel).

## 9. REGLAS TÉCNICAS QUE NO SE NEGOCIAN

| # | Regla | Cómo se aplica en **nuestro** stack (PostgreSQL + microservicios + k3s) |
|---|---|---|
| 1 | Los permisos gruesos viajan en el **token** | JWT con claims: `{ rol, negocios:["la-salida"], admin:false }` — `negocios` es **ARRAY** |
| 2 | Los permisos **finos** NO van en el token | Viven en `usuario_rol.permisos_extra` y se consultan al autorizar cada acción |
| 3 | ⚠️ **Las políticas no se suman como uno cree** | En Postgres las políticas RLS del mismo comando se combinan con **OR**: una permisiva anula a la estricta. Se usa **una política por comando** o `AS RESTRICTIVE` |
| 4 | La app **nunca** escribe directo en la base | Todo pasa por el gateway y el servicio dueño |
| 5 | La app **nunca** ve una llave | Secretos en variables de entorno del contenedor, jamás en el front |
| 6 | Los datos sensibles **caducan** (teléfono al cerrar pedido, acceso a 15 min) | Vistas restringidas y limpieza programada |
| 7 | **La búsqueda no muestra datos personales** | El índice central solo tiene catálogo y precio (§doc 36 §9) |
| 8 | **Nada de precios ni límites en el código** | Tabla `configuracion` (doc 29 §1) |
| 9 | Auditoría **de solo anexar** | Tabla sin UPDATE ni DELETE; el usuario de la app no tiene permiso de borrado |
| 10 | Un pedido **nunca se borra** | Estados: cancelado / expirado / no entregado |

## 10. LO QUE NO SE HACE (aunque parezca buena idea)

- ❌ **Inventar acciones o roles** fuera del catálogo del §6
- ❌ Que el admin lea datos de clientes **sin código del dueño u orden de autoridad**
- ❌ Que el negocio vea o **exporte correos** de clientes
- ❌ Que el negocio vea **calificaciones internas** o el teléfono del cliente después de cerrar el pedido
- ❌ Que el cliente pague con **tarjeta dentro de la app** sin pasarela (PCI)
- ❌ Guardar **foto de INE**, contraseñas en claro o **datos de tarjeta**
- ❌ **Borrar pedidos** (son la prueba en un reclamo)
- ❌ Poner precios, horarios o umbrales **en el código**
- ❌ **Cuentas duplicadas por negocio** (el cliente es global)
- ❌ Escribir código de una entidad **sin documento previo** (hay hook que lo bloquea)
- ❌ Modo oscuro, animaciones o "detalles" antes de que el flujo básico funcione

## 11. CÓMO SE SABE QUE ALGO ESTÁ TERMINADO

| Nivel | Criterio |
|---|---|
| **Historia** | Cumple **todos** sus criterios de aceptación |
| **Fase** | Pasan sus pruebas + documentos actualizados + bitácora |
| **Entrega** | Pruebas de regresión + desplegado en QA + probado con **otra cuenta** (no la del admin) + **tú lo aprobaste** |

**"Casi listo" no es un estado.**

## 12. ANTES DE ESCRIBIR CÓDIGO

1. Leer la documentación del repo (`docs/`), empezando por el `README.md` y el doc del tema.
2. Si vas a crear una **entidad nueva**: primero su documento (`docs/NN-diseno-bd-<servicio>.md`).
   **Hay un hook que bloquea el código si el documento no existe.**
3. Si algo del modelo no está claro: **preguntar**. No inventar campos, roles ni acciones.
4. Escribir la **prueba del caso** (doc 40 §3) antes del código.
5. **Ningún `push` sin autorización de Abel.**

---

## 13. Lo que necesito que confirmes de esta especificación

| # | Pregunta | Mi propuesta |
|---|---|---|
| 1 | ¿Los **7 tipos de persona** y sus códigos están bien? | Sí, con `soporte` incluido |
| 2 | ¿El catálogo de **40 acciones** es el correcto (falta o sobra alguna)? | Es la v1 cerrada |
| 3 | ¿El **código de acceso lo genera el dueño** (no el sistema)? | Sí, como en tu documento de referencia |
| 4 | ¿Vigencia del código **15 min, 1 uso**, ampliable a 3 usos? | Sí |
| 5 | ¿El teléfono del cliente **caduca al cerrar el pedido** para el negocio? | Sí |
| 6 | ¿Se incluye `soporte` como rol de plataforma (no estaba en el doc 03)? | Sí |

**Estado: 🟡 ABIERTO** — espera tu confirmación de la §13.
