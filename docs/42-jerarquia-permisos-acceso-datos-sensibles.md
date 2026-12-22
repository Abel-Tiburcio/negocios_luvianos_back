# 42 — Jerarquía de permisos, acceso a datos sensibles y menú configurable

> Planteamiento del dueño (04-12-2026): jerarquía **de arriba hacia abajo** (el admin de la plataforma
> puede ver todo lo que está abajo, nunca al revés); **auditoría obligatoria**; **no se entra "porque yo
> quiero"**: hace falta **orden de autoridad** o el **visto bueno del dueño del negocio con un código de
> verificación**; separar **usuarios de plataforma, de negocio y compradores**; y que **todo lo que hay en
> el back tenga su pantalla en el front** (ej.: tabla `usuario` → componente → entrada de menú).

---

## 1. Los cuatro universos de usuario (no se mezclan)

| Universo | Quién es | Dónde vive su cuenta | Alcance de lo que ve |
|---|---|---|---|
| **Plataforma** | Tú y tus colaboradores (soporte, contabilidad, operaciones) | `identidad.usuario` + rol de plataforma (`negocio_id = NULL`) | Todo **lo agregado** y, con autorización, lo de un negocio (§4) |
| **Negocio** | Dueño y empleados de un negocio | `identidad.usuario` + rol **dentro de ese negocio** | **Solo su negocio** |
| **Comprador** | Cualquier persona que compra | `identidad.usuario` + rol `CLIENTE` | Catálogo, sus pedidos y **sus** datos |
| **Repartidor** | Quien entrega | `identidad.usuario` + rol `REPARTIDOR` | Solo las entregas **asignadas a él** |

**Regla de oro:** una **persona puede estar en varios universos** (tú eres admin de la plataforma y
dueño de tu propio negocio), pero **los contextos nunca se suman**:

- En **modo Admin** no tienes poderes de dueño de negocio.
- En **modo Mi negocio** no tienes poderes de admin: no ves otros negocios ni datos de clientes.
- Es la misma cuenta, pero **el permiso se decide por el contexto activo**, no por "quién eres".

## 2. Jerarquía de alcance: de arriba hacia abajo, nunca al revés

```
NIVEL 1  PLATAFORMA        (tu equipo)
   │      · métricas globales, planes, nodos, campañas
   │      · NO ve datos privados de un negocio sin autorización (§4)
   ▼
NIVEL 2  NEGOCIO           (dueño y empleados de ESE negocio)
   │      · sus productos, pedidos, clientes de sus pedidos, su dinero
   ▼
NIVEL 3  PROPIO            (comprador / repartidor)
          · solo lo suyo: sus pedidos, sus datos, sus entregas
```

| Regla | Qué significa |
|---|---|
| **Hacia abajo sí** | Un permiso de nivel 1 **incluye** las acciones de nivel 2 y 3 **cuando el contexto lo permite** (ej.: admin puede suspender un negocio) |
| **Hacia arriba nunca** | Un empleado **no** puede tener permisos de plataforma; un comprador **no** puede ver pedidos de otro |
| **El techo del negocio** | El dueño reparte permisos **dentro de su negocio**, pero **no** puede dar dinero ni permisos de plataforma (decisión 52) |
| **Un permiso no es un pase libre** | Tener `negocio.ver` en plataforma **no** te deja leer teléfonos y direcciones: eso necesita autorización (§4) |

## 3. Los datos por nivel de sensibilidad

| Nivel | Ejemplos | Quién puede verlo | ¿Requiere autorización? |
|---|---|---|---|
| **Público** | Nombre del negocio, catálogo, precios, foto de fachada | Todos | No |
| **Interno** | Métricas agregadas (pedidos por zona, ticket promedio), estado de nodos | Plataforma | No (es agregado, no identifica personas) |
| **Sensible** | Teléfono y dirección del cliente, historial de compras, calificaciones internas | Negocio **solo de sus pedidos**; repartidor **solo de su entrega** | No (es su operación) |
| **Crítico** | INE/CURP, CLABE, mensajes del bot, datos de una persona que no es tu cliente | Plataforma **solo con autorización** | ✅ **Sí** (§4) |

## 4. Acceso excepcional auditado (la "llave" del dueño)

Nadie —ni el dueño de la plataforma— puede abrir los datos privados de un negocio **solo porque quiere**.
Se necesita **una de estas dos llaves**:

### 4.1 Llave A — **Código que genera el dueño** en su panel

(Decisión 115, alineada con la especificación de referencia del 05-12-2026.)

```
1. El DUEÑO entra a su panel → "Autorizar acceso" y define:
      · ALCANCE:  pedidos | clientes | dinero | configuracion | inventario
      · VIGENCIA: 15 minutos por defecto (máximo: hoy a las 23:59)
      · USOS:     1 por defecto (máximo 3)
2. El sistema genera un código de 6 dígitos, lo muestra UNA sola vez y guarda
   solo su HASH (SHA-256).
3. El dueño se lo pasa al admin por donde quiera.
4. El admin lo canjea → acceso SOLO LECTURA, al alcance y por el tiempo definidos.
5. Todo queda en `auditoria`: quién, qué, sobre qué, cuándo, con qué permiso.
```

**Por qué lo genera el dueño y no el sistema:** él decide **cuándo** y **para qué** se abre su información,
sin depender de aprobar una solicitud. El sistema solo garantiza que el código sea único, caduque y quede
registrado.

### 4.2 Llave B — Orden de autoridad

```
1. Llega un requerimiento (policía, fiscalía, juez, PROFECO).
2. El admin registra: autoridad, número de expediente, fecha, y sube el documento.
3. El sistema abre el acceso con ese respaldo y lo deja en la auditoría.
4. `[VERIFICAR con abogado]` si en investigaciones hay obligación de NO avisar al negocio.
```

### 4.3 Tabla que lo soporta

```
solicitud_acceso (
  id, admin_id, negocio_id, alcance (PEDIDOS|CLIENTES|DINERO|TODO),
  motivo, tipo (AUTORIZACION_DUENO | ORDEN_AUTORIDAD),
  evidencia_url (documento, solo en ORDEN_AUTORIDAD),
  codigo_hash, codigo_expira_en,
  estado (PENDIENTE|AUTORIZADA|RECHAZADA|USADA|EXPIRADA),
  autorizada_por (dueño), autorizada_en,
  acceso_inicia_en, acceso_termina_en, creada_en
)
```

### 4.4 Reglas duras

| # | Regla |
|---|---|
| 1 | **Sin llave no hay acceso.** Ni el admin más alto tiene un botón para "ver todo" |
| 2 | El acceso autorizado es **solo lectura** y **con límite de tiempo** (15 min por defecto, decisión 233) |
| 3 | Cada acceso **se notifica al dueño** del negocio (entró, qué vio, cuándo salió) |
| 4 | Todo queda en `auditoria` con: quién, a qué negocio, qué alcance, motivo, llave usada y duración |
| 5 | Los **agregados** (cuántos pedidos hubo en la zona) **no** requieren llave, porque no identifican a nadie |
| 6 | La llave **no se puede reutilizar**: el código sirve una vez y caduca |
| 7 | El propio dueño de la plataforma, si también es dueño de un negocio, **usa su contexto de negocio**, no su poder de admin |

## 5. Back configurable ↔ front (una pantalla por cada cosa)

Como pediste: **cada tabla/pantalla del back tiene su componente y su entrada de menú**, y el menú se
arma solo según los permisos del contexto.

```
pantalla (
  id, clave, titulo, ruta, icono, orden,
  permiso_requerido,            -- ej. negocio.usuarios.ver
  contexto (PLATAFORMA|NEGOCIO|COMPRADOR|REPARTIDOR),
  visible (bool), activa (bool)
)
```

| Back (tabla) | Front (componente) | Menú (ejemplo) | Permiso |
|---|---|---|---|
| `usuario` + `usuario_rol` (negocio) | `UsuariosNegocioComponent` | **Mi negocio → Usuarios** | `negocio.usuarios.ver` |
| `usuario` + roles de plataforma | `UsuariosPlataformaComponent` | **Admin → Usuarios de plataforma** | `plataforma.usuarios.ver` |
| `producto` / `articulo` | `CatalogoComponent` | **Mi negocio → Productos** | `negocio.catalogo.ver` |
| `pedido` | `PedidosComponent` | **Mi negocio → Pedidos** | `negocio.pedidos.ver` |
| `pago` / `liquidacion` | `DineroComponent` | **Mi negocio → Dinero** | `negocio.dinero.ver` |
| `solicitud_acceso` | `AccesosComponent` | **Admin → Accesos y auditoría** | `plataforma.accesos.ver` |
| `nodo` / `nodo_latido` | `NodosComponent` | **Admin → Nodos** | `plataforma.nodos.ver` |
| — (solo catálogo) | `TiendaComponent` | **Comprar** | `catalogo.publico` |

**El menú se genera desde esa tabla, no se escribe a mano en el front.** Si mañana agregamos una pantalla,
se agrega un registro y aparece — sin recompilar el menú.

## 6. Qué ve cada tipo de persona (resumen)

| Pantalla | Comprador | Repartidor | Empleado | Dueño | Admin plataforma |
|---|---|---|---|---|---|
| Catálogo / comprar | ✅ | — | — | ✅ | — |
| Mis pedidos | ✅ (suyos) | — | — | ✅ (del negocio) | — |
| Mis datos / direcciones | ✅ (suyos) | ✅ (suyos) | ✅ (suyos) | ✅ (suyos) | ✅ (suyos) |
| Usuarios del negocio | ❌ | ❌ | según permiso | ✅ | ✅ solo con llave |
| Productos del negocio | ❌ | ❌ | según permiso | ✅ | ✅ solo con llave |
| Pedidos del negocio | ❌ | solo los asignados | según permiso | ✅ | ✅ solo con llave |
| Dinero y liquidaciones | ❌ | sus viajes | ❌ (techo) | ✅ | ✅ solo con llave |
| Entregas asignadas | ❌ | ✅ (suyas) | — | — | ✅ agregado |
| Plataforma (nodos, planes, campañas) | ❌ | ❌ | ❌ | ❌ | ✅ |
| Accesos y auditoría | ❌ | ❌ | ❌ | ❌ | ✅ |

## 7. Lo que necesito que decidas

| # | Pregunta | Mi propuesta |
|---|---|---|
| 1 | ¿El código de autorización lo **genera el sistema** o el **dueño**? | ✅ **DECIDIDO: lo genera el dueño** desde su panel, con alcance, vigencia (15 min) y usos (1) |
| 2 | ¿Cuánto dura el acceso autorizado? | **15 minutos**, renovable con otra solicitud (decisión 233) |
| 3 | ¿Se avisa siempre al dueño cuando el admin entró? | **Sí**, salvo que el abogado diga lo contrario en casos de orden judicial |
| 4 | ¿El admin puede ver **agregados** sin llave? | Sí: totales por zona, ticket promedio, sin datos de personas |
| 5 | ¿Las pantallas del menú se configuran desde el panel o se fijan en código? | **Desde el panel** (tabla `pantalla`), con valores por defecto al instalar |

**Estado: 🟡 ABIERTO** — espera tu aprobación del modelo y de las 5 preguntas.
