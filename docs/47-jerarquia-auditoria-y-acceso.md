# 47 — Jerarquía, auditoría y acceso consentido a datos

**Fecha:** 05-12-2026 · **Estado:** ✅ modelo cerrado (mismo formato del proyecto de la tortillería,
adaptado a Ruta Luvianos).
**Complementa:** [43](43-especificacion-usuarios-roles-acciones.md) (acciones) · [46](46-diagramas-por-perfil.md) (fichas por perfil) · [42](42-jerarquia-permisos-acceso-datos-sensibles.md) (modelo de permisos).

---

## 1. La jerarquía: de arriba hacia abajo, **nunca al revés**

```
NIVEL 0   ADMIN DE PLATAFORMA (Abel y quien él autorice)
             ve: TODO lo de abajo (negocios, clientes, repartidores, compradores)
             pero NO entra a datos sensibles sin permiso (§2)
                 │
NIVEL 1   EQUIPO DE PLATAFORMA (operador · soporte · cobranza · repartidor)
             ve: lo que su rol permite
             NO ve: dinero de los negocios, ni datos personales, ni configuración
                 │
NIVEL 2   DUEÑO DEL NEGOCIO (uno solo por negocio)
             ve: TODO de SU negocio
             NO ve: otros negocios, ni la plataforma, ni datos sensibles de sus empleados
                 │
NIVEL 3   ENCARGADO / CAJERO / SOLO CONSULTA
             ve: lo del día a día de SU negocio, según sus acciones
             NO ve: dinero (cajero), personal (encargado), ni datos sensibles
                 │
NIVEL 4   CLIENTE (comprador)
             ve: SUS pedidos, SUS datos, SUS direcciones y el catálogo público
             NO ve: nada de otros clientes, ni el panel del negocio, ni la plataforma
```

**Las tres reglas de la jerarquía:**

1. **Se ve hacia abajo, no hacia arriba.** El cajero no ve lo del dueño; el dueño no ve lo de la
   plataforma; **la plataforma sí ve hacia abajo**, con las condiciones del §2.
2. **Nadie ve "al lado".** Un negocio no ve a otro negocio. Un cliente no ve a otro cliente. Un repartidor
   no ve las entregas de otro.
3. **Subir de nivel nunca es automático.** Se otorga a mano (admin) y queda registrado.

---

## 2. ⚠️ El admin **no** entra porque quiere

El dueño lo dijo así: *"no solo me puedo meter nada más porque yo quiera… tiene que llevar una seguridad:
que sea por orden de un juez, o que el dueño del negocio lo permita con un código de verificación que me
pase desde su plataforma"*.

**Dos caminos, y ninguno es libre:**

| Camino | Cuándo | Cómo funciona | Qué queda registrado |
|---|---|---|---|
| **A. Permiso del dueño** (el normal) | Soporte, revisar una falla, un pedido en disputa | El dueño genera un **código temporal** desde su panel y se lo pasa | Quién lo generó, para qué, cuándo se usó y **qué se vio** |
| **B. Orden de autoridad** | Requerimiento de policía, fiscalía, juez o PROFECO | Se registra **folio/expediente + autoridad + documento + vigencia** **antes** de abrir | Folio, autoridad, vigencia, quién accedió y qué consultó |

### Qué puede ver el admin **sin** permiso (metadatos de salud, no contenido)

| ✅ Sí, sin permiso | ❌ No, requiere código u orden |
|---|---|
| ¿El nodo está en línea? ¿hace cuánto late? | El detalle de los pedidos |
| ¿Cuántos pedidos hay hoy? (número) | Nombres, teléfonos y direcciones de clientes |
| ¿Está pagada la suscripción? | La configuración de precios del negocio |
| Estado del servidor, errores, latencia, versión | Conversaciones con el bot |
| Disco, RAM y respaldos de cada nodo | Calificaciones internas · INE · CLABE |

> **Por qué así:** el admin necesita saber **si el sistema funciona**, no **qué compró cada persona**. Si
> puede verlo todo sin freno, la promesa de privacidad es falsa.

---

## 3. El código de acceso temporal (camino A, paso a paso)

```
1. El dueño entra a su panel → "Autorizar acceso"
2. Elige QUÉ comparte:   ☐ pedidos   ☐ clientes   ☐ dinero   ☐ configuración   ☐ inventario
3. Elige CUÁNTO dura:    15 min (por defecto) · hasta hoy 23:59
4. Elige CUÁNTOS usos:   1 (por defecto, máximo 3)
5. El sistema genera un código de 6 dígitos:  4 8 2 9 1 7
6. El dueño se lo pasa a quien autorizó (WhatsApp, teléfono, en persona)
7. Esa persona lo captura en el panel → se abre SOLO lo autorizado, SOLO LECTURA
8. Al vencer o al agotar los usos, el código muere
```

**Reglas del código:**

| Regla | Valor |
|---|---|
| Largo | 6 dígitos |
| Vigencia | **15 min** por defecto (máximo hasta el fin del día) |
| Usos | **1** (configurable hasta 3) |
| Alcance | Solo lo marcado por el dueño, **un negocio, para un permiso** |
| Cómo se guarda | **Hasheado (SHA-256)**, nunca en texto plano; se muestra una sola vez |
| Se puede revocar | Sí, en cualquier momento desde el panel del dueño |
| Qué ve el dueño | Registro de **cuándo se usó y qué se consultó** |

**Lo que el código NO hace:** no da acceso permanente, no sirve para otro negocio, **no permite cambiar nada**
(es solo lectura) y **no da dinero** (ni planes, ni facturas, ni liquidaciones).

---

## 4. La auditoría: qué se registra y por qué

**Todo acceso a datos sensibles deja registro**, incluso el del dueño sobre sus clientes.

| Se registra | Ejemplo |
|---|---|
| **Quién** | `abel@rutaluvianos.com` · `dueno@abarrotes…` |
| **Qué hizo** | `ver_telefono_cliente` · `canjear_codigo` · `perdonar_cliente` · `cambiar_permiso` |
| **Sobre qué** | `negocio/el-elegante/pedido/P-1042` |
| **Cuándo** | Hora del servidor (nunca la del dispositivo) |
| **Con qué permiso** | `codigo:482917` · `orden:EXP-2026-114` · `rol:dueno` · `extra:+precio.editar` |
| **Desde dónde** | `web` · `android` · `ios` · `sistema` |
| **Resultado** | `ok` · `negado` (también se audita lo que se intentó y no se permitió) |

**Reglas de la auditoría:**

1. **Nadie puede borrar su propio registro. Ni el admin.**
2. Se conserva **mínimo 2 años** (`[VERIFICAR]` con contador si conviene más por lo fiscal).
3. El **dueño ve la auditoría de su negocio** (solo lectura); el admin ve la de toda la plataforma.
4. Si un registro falta, es **una falla grave**: se trata como incidente (doc 26 §7).
5. La tabla es **de solo anexar**: el usuario de la aplicación no tiene permiso de `UPDATE` ni `DELETE`.

---

## 5. Qué es sensible según el tipo de persona

| Dato | Admin | Equipo plataforma | Dueño | Encargado | Cajero | Cliente | Repartidor |
|---|---|---|---|---|---|---|---|
| Nombre del negocio, catálogo, precios públicos | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ público | ✅ |
| Pedidos **del** negocio | 🔑 | 👁 (su función) | ✅ | ✅ | ✅ del día | ❌ | ❌ |
| Pedidos **del** cliente | 🔑 | ❌ | ✅ del suyo | ✅ del suyo | ✅ del día | ✅ **solo los suyos** | 🔑 solo su entrega |
| Nombre del cliente | 🔑 | ❌ | ✅ | ✅ | ✅ (para llamarlo) | ✅ el suyo | 🔑 su entrega |
| **Teléfono** del cliente | 🔑 | ❌ | ⚠️ solo pedido activo | ⚠️ solo pedido activo | ❌ | ✅ el suyo | ⚠️ su entrega, caduca al entregar |
| **Dirección** del cliente | 🔑 | ❌ | ⚠️ pedido pagado, no exportable | ⚠️ pedido activo | ⚠️ pedido activo | ✅ las suyas (máx. 5) | ⚠️ su entrega |
| **Correo** del cliente | 🔑 | ❌ | ❌ | ❌ | ❌ | ✅ el suyo | ❌ |
| Historial de compras | 🔑 | ❌ | ✅ de su negocio | ✅ de su negocio | ❌ | ✅ el suyo | ❌ |
| **Dinero del negocio** | 🔑 | 👁 cobranza | ✅ **2 números** | ❌ | ❌ | ❌ | ❌ |
| **Margen de la plataforma** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Calificación interna** | 🔑 | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **INE / CURP / CLABE** | 🔑 | ❌ | ✅ la suya | ❌ | ❌ | ❌ | ✅ la suya |
| Mensajes del bot | 🔑 | ❌ | ❌ | ❌ | ❌ | ✅ los suyos | ❌ |
| Configuración (precios, zonas, horarios) | 🔑 | 👁 operador | ✅ | ⚠️ si tiene la acción | ❌ | ✅ lo público | ❌ |
| Estado de los nodos (PC / VPS) | ✅ | ✅ operador | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Correo de un empleado** | 🔑 | ❌ **NUNCA** | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Actividad de un empleado como cliente** | 🔑 | ❌ **NUNCA** | ❌ | ❌ | ❌ | ❌ | ❌ |

🔑 = **requiere código del dueño u orden de autoridad** · 👁 = solo lectura · ⚠️ = con límite de tiempo ·
❌ = nunca

---

## 6. Los tipos de persona en la plataforma (como los nombró el dueño)

| Tipo | Quién es | Rol | Dónde nace |
|---|---|---|---|
| **Dueño de la plataforma** | Abel y quien él autorice | `admin` | Alta manual, con **2 pasos** |
| **Empleado de la plataforma** | Técnico, soporte, cobranza | `operador` · `soporte` · `cobranza` | Lo crea el admin |
| **Repartidor** | Quien entrega | `repartidor` | Se registra y **el admin lo aprueba** |
| **Transportista de fletes** | Quien mueve cargas (fase 2) | `transportista` | Igual, con vehículo y capacidad |
| **Dueño de un negocio** | Cada tienda del catálogo | `dueno` | Se registra, pide "Quiero vender" y **el admin aprueba** |
| **Empleado de un negocio** | Cajero, encargado | `encargado` · `empleado` | Lo crea **su** dueño |
| **Comprador (cliente)** | Cualquiera que compra | `cliente` | Se registra solo, **una vez para toda la plataforma** |

**Lo que ve el comprador, en palabras del dueño:** *"solo los productos, sus datos y solo lo del comprador"*.
Se traduce así:

| Puede | No puede |
|---|---|
| Ver productos y precios de **cualquier** negocio que llegue a su zona | Ver pedidos de otros compradores |
| Comprar, cancelar antes de preparación y calificar | Ver la lista de clientes de un negocio |
| Ver **sus** pedidos, **sus** direcciones y **su** nivel | Ver dinero ni reportes de un negocio |
| Dar su código de entrega al repartidor | Cambiar precios, horarios o configuración |
| Pedir sus datos o su baja (ARCO) | Entrar al panel de ningún negocio |

---

## 7. Del back al front: tabla → componente → pantalla

El dueño: *"toda la configuración del back que sea configurable con el front; usuarios es una tabla en el
back y en el front es un componente y además una pantalla del menú"*.

| Tabla en el back | Componente en el front | Pantalla (menú) | Quién la ve |
|---|---|---|---|
| `usuario` + `usuario_rol` | `ListaPersonal` | **Mi negocio → Personal** | Dueño (todos), encargado (no) |
| `usuario` (clientes del negocio) | `ListaClientes` | **Mi negocio → Clientes** | Dueño, encargado |
| `pedido` | `ListaPedidos` + `TarjetaPedido` | **Mi negocio → Pedidos** | Dueño, encargado, cajero |
| `producto` / `articulo` | `ListaProductos` | **Mi negocio → Productos** | Dueño, encargado |
| `precio_evento` | `PreciosEvento` | **Mi negocio → Precios de evento** | Dueño |
| `configuracion` del negocio | `FormularioOperacion` | **Mi negocio → Operación** | Dueño, encargado |
| `liquidacion` / `corte` | `PanelDinero` | **Mi negocio → Dinero** | Dueño (2 números), solo consulta (lectura) |
| `suscripcion` | `MiPlan` | **Mi negocio → Mi plan** | Dueño |
| `auditoria` | `TablaAuditoria` | **Registro de accesos** | Dueño (su negocio), admin (todo) |
| `negocio` (todos) | `TablaNegocios` | **Admin → Negocios** | Admin, operador (lectura) |
| `nodo` / `nodo_latido` | `PanelNodos` | **Admin → Nodos** | Admin, operador |
| `codigo_acceso_negocio` | `AutorizarAcceso` | **Mi negocio → Autorizar acceso** | Dueño |
| `solicitud_acceso` | `Accesos` | **Admin → Accesos y auditoría** | Admin, soporte, operador |
| `pantalla` | `MenuDinamico` | (el menú completo) | Todos, filtrado por acciones |

**Regla:** ninguna pantalla lee la base directamente. Todas piden al microservicio, que aplica permisos y
deja auditoría. Así **el back manda** y el front solo dibuja.

---

## 8. Lo que esto obliga a cambiar en otros documentos

| Documento | Cambio |
|---|---|
| `43` (acciones) | La columna 🔑 "requiere código" queda ligada a las acciones sensibles |
| `46` (fichas por perfil) | Cada ficha ya menciona 🔑 y 🚫; este documento fija los criterios |
| `03` (roles) | El admin **deja** de tener acceso libre a datos de clientes |
| `39` (BD identidad) | Se agregan `codigo_acceso_negocio`, `orden_autoridad` y `auditoria` |
| `10` (seguridad) | Se suma auditoría obligatoria y acceso consentido |
| `26` (servidor) | Nueva falla grave: "acceso sin registro" = incidente |

---

## 9. Anotado para después (no bloquea)

| # | Tema | Nota |
|---|---|---|
| 1 | ¿Cuánto tiempo se guarda la auditoría? | Propuesto: **2 años** |
| 2 | ¿El dueño puede **exportar** su auditoría? | Propuesto: sí, en CSV |
| 3 | ¿Quién puede emitir "orden de autoridad"? | Propuesto: **solo `admin`** (y `cobranza` si es requerimiento de PROFECO) |
| 4 | ¿Soporte puede *cambiar* algo con el código? | Propuesto: **no**, solo lectura |
| 5 | ¿El repartidor ve el **teléfono** del cliente? | Propuesto: **sí, solo de su entrega y caduca al entregar** |
| 6 | ¿El dueño ve la auditoría de **cambios** de permisos de su personal? | Propuesto: **sí** (es su negocio), no la de otros negocios |

**Estado: 🟡 ABIERTO** — espera tu revisión de la §5 (qué es sensible) y de las 6 notas del §9.
