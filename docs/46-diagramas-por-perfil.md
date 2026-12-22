# 46 — Diagramas por perfil: qué puede hacer y qué NO puede ver

**Fecha:** 05-12-2026 · **Estado:** ✅ catálogo visual por perfil (mismo formato que el proyecto de la
tortillería, adaptado a Ruta Luvianos).
**Base:** [43](43-especificacion-usuarios-roles-acciones.md) (acciones) · [44](44-perfiles-configurables-plantillas.md) (plantillas) · [45](45-perfiles-detalle-por-usuario.md) (detalle del Dueño).

> **Cómo se lee cada ficha:** ✅ = lo que hace · 👁 = lo que ve · 🔑 = solo con código del dueño u orden de
> autoridad · 🚫 = lo que **no** ve ni hace (y por qué).

---

## 0. El mapa general (dónde vive cada quién)

```
┌──────────────────────────── PLATAFORMA ────────────────────────────┐
│  admin ──► operador ──► soporte ──► cobranza                       │
│                    └── repartidor (entrega los pedidos)             │
│                    └── transportista (fletes · fase 2)              │
│  Ven: todos los negocios, con límites y con 🔑                      │
└───────────────────────────────┬─────────────────────────────────────┘
                                │  aprueba negocios
        ┌───────────────────────┴────────────────────────┐
        │                                                │
┌───────▼──────────┐                        ┌────────────▼───────────┐
│ NEGOCIO          │                        │ NEGOCIO                │
│ dueno            │                        │ dueno                  │
│  └ encargado     │                        │  └ encargado           │
│     └ cajero     │                        │     └ cajero           │
└──────────────────┘                        └────────────────────────┘
        ▲                                            ▲
        └────────── CLIENTES (globales) ─────────────┘
              compran en cualquier negocio, UNA cuenta
```

**Los repartidores son de la plataforma** (no de un negocio): el negocio no los administra ni los ve.

---

## 1. DUEÑO DEL NEGOCIO

```
╔══════════════════════════════════════════════════════════════════╗
║ DUEÑO DEL NEGOCIO — "Abarrotes El Elegante"                      ║
║ Ámbito: SU negocio · Ámbito ajeno: NADA                          ║
║ Solo hay UNO por negocio (se puede transferir la propiedad)      ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE (todo dentro de su negocio)
   · Ver, aceptar, preparar, cancelar y devolver pedidos
   · Pedir reparto a la plataforma · venta de mostrador
   · Cobrar (efectivo autorizado / verificar transferencia)
   · Crear y editar productos, artículos, stock, precios e imágenes
   · Cargar precios de evento (Navidad, Día de la Madre, Feria…)
   · Editar horario, zonas de entrega y sucursal
   · Crear campañas y cupones
   · Verificar, restringir o perdonar a SUS clientes
   · Crear perfiles para su personal, invitar, revocar y ajustar permisos
   · Ver su dinero (dos números) y su corte · editar su CLABE
   · Cambiar su plan
   · Generar código de acceso para que el admin vea su información

👁 VE de sus clientes
   · Nombre y apellidos · sus pedidos en su negocio · su historial aquí
   · Teléfono ⚠️ SÓLO mientras el pedido está activo
   · Dirección ⚠️ sólo del pedido pagado, sin poder exportarla

👁 VE de su personal
   · Nombre y apellidos · perfil y ajustes que tiene
   · Estado (activo/suspendido) · último acceso
   · Su actividad operativa: quién cobró qué y cuándo
   · Teléfono ⚠️ solo el de contacto laboral que él registró

🚫 NO VE — datos sensibles
   · ❌ El CORREO de sus clientes
   · ❌ El CORREO PERSONAL de sus empleados
   · ❌ La vida de un empleado COMO CLIENTE
        (sus pedidos en otros negocios, su nivel, sus chats con el bot)
   · ❌ La calificación interna de nadie
   · ❌ La lista de teléfonos exportable (caduca al cerrar el pedido)
   · ❌ Datos de otro negocio (ni del mismo dueño)
   · ❌ El margen de la plataforma ni lo que gana el repartidor
   · ❌ Métricas de la plataforma (otros negocios, ingresos totales)

🚫 NO HACE
   · Suspender un negocio · definir planes · suspender a otro
   · Administrar repartidores
   · Dar un permiso que él no tiene
   · Borrar registros de auditoría (nadie puede)
```

---

## 2. ENCARGADO (segundo de confianza)

```
╔══════════════════════════════════════════════════════════════════╗
║ ENCARGADO — turno o sucursal                                     ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE
   · Todo el día a día: aceptar, preparar, cancelar, cobrar, mostrador
   · Pedir reparto a la plataforma
   · Editar productos, stock, precios e imágenes
   · Editar horario y zonas
   · Ver clientes de sus pedidos

👁 VE
   · Pedidos del negocio · nombre y teléfono ⚠️ del pedido activo
   · Su stock y su catálogo

🚫 NO VE
   · ❌ Dinero: liquidaciones, cortes, cuánto le cayó al negocio
   · ❌ Datos de personal (ni los de sus compañeros)
   · ❌ La auditoría del negocio
   · ❌ Correo de clientes · calificaciones internas · otro negocio

🚫 NO HACE
   · Restringir o perdonar clientes (solo el dueño)
   · Invitar o revocar personal · crear perfiles
   · Cambiar el plan · editar la CLABE
```

---

## 3. CAJERO / MOSTRADOR

```
╔══════════════════════════════════════════════════════════════════╗
║ CAJERO — atiende el mostrador y los pedidos del día              ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE
   · Ver los pedidos del día
   · Prepararlos y marcarlos listos
   · Cobrar el pedido y registrar la venta de mostrador

👁 VE
   · Folio, productos, hora y dirección del pedido activo
   · Nombre de pila del cliente (para llamarlo)

🚫 NO VE
   · ❌ Teléfono del cliente (salvo que el dueño le dé la acción extra)
   · ❌ Correo · historial · nivel de confianza
   · ❌ Dinero del negocio, reportes, precios configurados
   · ❌ Datos de sus compañeros

🚫 NO HACE
   · Cancelar ni devolver pedidos (afecta dinero de alguien)
   · Cambiar productos, precios, horario ni zonas
   · Nada de personal
```

> **Variante "reponedor":** igual que cajero, sin `pedido.cobrar` ni `pedido.mostrador` — se crea
> creando una copia de la plantilla ([44](44-perfiles-configurables-plantillas.md)).

---

## 4. SOLO CONSULTA (contador o familiar)

```
╔══════════════════════════════════════════════════════════════════╗
║ SOLO CONSULTA — ve números, no toca nada                         ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE
   · Ver reportes de dinero y liquidaciones del negocio
   · Descargar su corte del periodo

👁 VE
   · Montos: lo que pagaron los clientes y lo que cayó al negocio
   · Fechas, folios y totales

🚫 NO VE
   · ❌ Pedidos con datos del cliente · teléfonos · direcciones
   · ❌ Catálogo ni configuración
   · ❌ Nada de personal

🚫 NO HACE
   · Nada de escritura: ninguna acción que modifique datos
```

---

## 5. ADMIN (dueño de la plataforma)

```
╔══════════════════════════════════════════════════════════════════╗
║ ADMIN DE PLATAFORMA                                              ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE
   · Aprobar, suspender y cambiar de plan a un negocio
   · Crear y revocar personal de plataforma (operador, soporte, cobranza)
   · Ver y mover negocios entre nodos (PC ↔ VPS) — **después del MVP** (decisión 239)
   · Configurar planes, campañas globales, zonas y el calendario de eventos
   · Ver la auditoría de TODA la plataforma
   · Canjear el código del dueño o registrar una orden de autoridad

👁 VE SIN LLAVE (salud, no contenido)
   · Estado de cada nodo: en línea, último latido, disco, RAM, versión
   · Cuántos pedidos hay hoy (número, no detalle)
   · Suscripciones pagadas o vencidas · errores y latencia

🔑 VE CON CÓDIGO DEL DUEÑO O ORDEN DE AUTORIDAD
   · Pedidos detallados · nombres y teléfonos · direcciones
   · Configuración de precios · mensajes del bot (solo con código)

🚫 NO VE / NO HACE
   · ❌ Datos sensibles "porque sí": cada acceso queda auditado
   · ❌ Cambiar el contenido de un negocio sin autorización
   · ❌ Borrar registros de auditoría (nadie puede, ni él)
   · ❌ Ver contraseñas (no existen en ningún lado)
```

---

## 6. OPERADOR (técnico de la plataforma)

```
╔══════════════════════════════════════════════════════════════════╗
║ OPERADOR — mantiene el sistema funcionando                       ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE
   · Ver salud de los nodos (PC del dueño y VPS)
   · Revisar errores y logs · reiniciar un servicio
   · Acompañar la mudanza de un negocio de nodo — **después del MVP** (decisión 239)
   · Canjear el código del dueño para diagnosticar (solo lectura)

👁 VE
   · Estado técnico: en línea / caído / último latido / latencia
   · Versión desplegada, disco, RAM, respaldos

🚫 NO VE
   · ❌ Pedidos, clientes, teléfonos, direcciones
   · ❌ Precios, dinero, comisiones
   · ❌ Mensajes del bot

🚫 NO HACE
   · Cambiar planes ni suspender negocios
   · Editar configuración de un negocio
   · Nada de dinero
```

---

## 7. SOPORTE (atención a la gente)

```
╔══════════════════════════════════════════════════════════════════╗
║ SOPORTE — atiende dudas, quejas y devoluciones                   ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE
   · Ver el estado de un pedido cuando el cliente reclama
   · Confirmar que un negocio existe y está activo
   · Explicar cómo comprar, cómo vender, cómo va una entrega
   · Escalar a operador (falla técnica) o a admin (dinero/plan)

🔑 VE CON CÓDIGO DEL DUEÑO
   · El pedido que reclaman (solo lectura)

👁 VE SIN LLAVE
   · Si el negocio está activo y en el catálogo
   · Estado general de la plataforma

🚫 NO VE
   · ❌ Listas de clientes ni teléfonos
   · ❌ Datos de pago o facturación del negocio
   · ❌ Nada de otro negocio que no sea el del reclamo

🚫 NO HACE
   · Cambiar estados de pedidos (eso es del negocio)
   · Tocar dinero, planes o nodos
```

---

## 8. COBRANZA (suscripciones y facturación)

```
╔══════════════════════════════════════════════════════════════════╗
║ COBRANZA — cobra los planes y factura                            ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE
   · Ver facturas y estado de suscripción por negocio
   · Marcar un pago como recibido (transferencia, efectivo con recibo)
   · Emitir o solicitar CFDI
   · Suspender por impago (con aviso previo de 5 días)
   · Registrar orden de autoridad si un requerimiento llega por esa vía

👁 VE
   · Nombre del negocio, plan, fecha de pago, montos, RFC

🚫 NO VE
   · ❌ Pedidos ni clientes del negocio
   · ❌ Datos personales de compradores
   · ❌ Configuración del negocio

🚫 NO HACE
   · Cambiar el plan (solo admin)
   · Dar de alta o suspender definitivamente un negocio
```

---

## 9. REPARTIDOR (de la PLATAFORMA)

```
╔══════════════════════════════════════════════════════════════════╗
║ REPARTIDOR — es de la PLATAFORMA, no de un negocio               ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE
   · Ver SUS entregas asignadas (de cualquier negocio)
   · Marcar "recogido" (con código del negocio) y "entregado" (con código del cliente)
   · Subir la foto de la entrega (**siempre**, decisión 226)
   · Cobrar en efectivo **solo** a quien se lo ganó (decisión 229): registra monto, cambio y folio
   · Rechazar un viaje asignado (decisión 223)
   · Reportar entrega fallida con motivo

👁 VE
   · Nombre de pila, teléfono y dirección del cliente de ESA entrega
   · Negocio de origen, productos, peso, hora
   · ⚠️ Todo eso caduca al marcar entregado

🚫 NO VE
   · ❌ Pedidos que no son suyos
   · ❌ Cuánto pagó el cliente ni cuánto ganó el negocio (solo ve **cuánto cobrar** si el pedido es en efectivo)
   · ❌ Datos de otros repartidores
   · ❌ Configuración de ningún negocio

🚫 NO HACE
   · Elegir pedidos (se le asignan)
   · Cambiar precios ni estados que no sean de su entrega
   · Cobrar a quien paga por transferencia o tarjeta (ese pedido ya viene pagado)
```

---

## 10. TRANSPORTISTA DE FLETES (reservado · no v1)

Igual que el repartidor, más: aceptar solicitudes de flete, cotizar y declarar capacidad del vehículo.
**No existe en la v1**; queda definido para no rehacerlo (doc 22 §8.2).

---

## 11. CLIENTE

```
╔══════════════════════════════════════════════════════════════════╗
║ CLIENTE — una cuenta para TODA la plataforma                     ║
╚══════════════════════════════════════════════════════════════════╝

✅ HACE
   · Ver el catálogo de todos los negocios que llegan a su zona
   · Buscar por categoría, filtrar y usar el bot (con su cupo)
   · Comprar: carrito, dirección, pago (transferencia o efectivo si se lo ganó)
   · Cancelar mientras el pedido no esté en preparación
   · Ver el código de entrega y darlo al repartidor
   · Calificar al negocio y al repartidor (anónimo)
   · Guardar hasta 5 direcciones
   · Pedir sus datos o su baja (ARCO)

👁 VE
   · SUS pedidos, SUS datos, SUS direcciones
   · Precios, productos y calificación pública de cualquier negocio

🚫 NO VE
   · ❌ Pedidos de otros clientes
   · ❌ Nada del panel de un negocio
   · ❌ Nada de la plataforma
   · ❌ Su propia calificación interna

🚫 NO HACE
   · Cambiar precios, horarios ni stock
   · Ver la lista de clientes de un negocio
   · Comprar en un negocio que no llega a su zona
```

---

## 12. Tabla resumen (para imprimir)

| Puede… | Dueño | Encarg. | Cajero | Consulta | Admin | Operador | Soporte | Cobranza | Repart. | Cliente |
|---|---|---|---|---|---|---|---|---|---|---|
| Ver pedidos del negocio | ✅ | ✅ | ✅ | ❌ | 🔑 | ❌ | 🔑 | ❌ | 🔸 | 🔸 propios |
| Aceptar / preparar pedidos | ✅ | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Cancelar / devolver | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | 🔸 antes de preparar |
| Venta de mostrador | ✅ | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Cambiar precios / catálogo | ✅ | ✅ | ❌ | ❌ | 🔑 | ❌ | ❌ | ❌ | ❌ | ❌ |
| Zonas, horario, campañas | ✅ | ✅ | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Verificar / restringir clientes | ✅ | ❌ | ❌ | ❌ | 🔑 | ❌ | ❌ | ❌ | ❌ | ❌ |
| Invitar personal / crear perfiles | ✅ | ❌ | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Ver dinero del negocio | ✅ 2 números | ❌ | ❌ | 👁 | 🔑 | ❌ | ❌ | 👁 | ❌ | ❌ |
| Suspender negocio | ❌ | ❌ | ❌ | ❌ | ✅ | ❌ | ❌ | 🔸 impago | ❌ | ❌ |
| Ver auditoría | 👁 suya | ❌ | ❌ | ❌ | ✅ todo | ❌ | ❌ | ❌ | ❌ | ❌ |
| Ver teléfono del cliente | ⚠️ | ⚠️ | ❌ | ❌ | 🔑 | ❌ | 🔑 | ❌ | ⚠️ | 🔸 suyo |
| Ver correo del cliente | ❌ | ❌ | ❌ | ❌ | 🔑 | ❌ | ❌ | ❌ | ❌ | 🔸 suyo |
| Ver correo de un empleado | ❌ | ❌ | ❌ | ❌ | 🔑 | ❌ | ❌ | ❌ | ❌ | ❌ |
| Administrar repartidores | ❌ | ❌ | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Ver estado de nodos | ❌ | ❌ | ❌ | ❌ | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ |
| Generar código de acceso | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |

🔸 = limitado a lo suyo · ⚠️ = caduca al cerrar el pedido / entregar · 🔑 = requiere código del dueño u orden de autoridad · 👁 = solo lectura

---

## 13. Lo que este documento agrega al modelo (diferencias con el proyecto de la tortillería)

| Tema | Tortillería | **Ruta Luvianos** | Por qué |
|---|---|---|---|
| Báscula / kilos | El encargado recalibra la báscula | **No existe**; en su lugar el encargado edita zonas y horario | Nuestro negocio es catálogo + envío |
| Reparto | "repartidor (futuro)" | **Repartidor activo desde la v1** (lo hace el dueño) | Necesitamos código de entrega desde el día 1 |
| Dinero del negocio | El dueño ve reportes | El dueño ve **solo dos números** (pagó el cliente / le cayó a él) | Decisión 126 |
| Rechazar pedido | No definido | **Motivo obligatorio** con 8 opciones | Decisión 127 |
| Perfil "solo consulta" | No existe | **Sí** (contador o familiar) | Un pueblo sí lo pide |
| Nodos | No aplica | Operador y admin ven **nodos** (PC y VPS) | Arquitectura de nodos (doc 37) |
| Fletes | No aplica | **Transportista** reservado para fase 2 | Doc 22 |
| Auditoría del dueño | Ve solo accesos | Ve **accesos y cambios de su negocio** (solo lectura) | Trazabilidad de su propio dinero |

## 13 bis. Cómo se personaliza un perfil sin afectar a los demás (confirmado)

Los perfiles de este documento son **plantillas**. Cada negocio puede ajustarlas **a su manera** sin tocar
la plantilla que usan los demás:

| Nivel | Se puede | No se puede |
|---|---|---|
| Plantilla del sistema (Dueño, Encargado, Cajero…) | **Duplicar** | Editarla: es de solo lectura |
| Copia del negocio ("Cajero El Elegante") | Editar a gusto del dueño | Afectar a otro negocio |
| Persona concreta | Agregar y **quitar** acciones, con motivo y fecha opcional | Cambiar la plantilla de todos |

Ejemplo: Juan (cajero) recibe `precio.editar` y se le quita `pedido.cobrar` → **María y Luis siguen
igual**, y la plantilla "Cajero" no se toca.

## 14. ⏳ Anotado para después

| # | Tema | Nota |
|---|---|---|
| 1 | ¿El dueño ve el **correo** de un empleado que él dio de alta? | Propuesto: **no**; se comunica por teléfono |
| 2 | ¿Soporte puede **escribir** algo con el código del dueño? | Propuesto: **no**, solo lectura |
| 3 | ¿Cuántos perfiles de plataforma puede haber? | Propuesto: sin límite, pero **todos con 2 pasos** |
| 4 | ¿Cajero y "reponedor" son plantillas del sistema o copias del negocio? | Propuesto: **copias del negocio** (doc 44 §5) |
| 5 | ¿El repartidor ve el **total** del pedido? | Propuesto: **no**, solo productos y peso |

**Estado: 🟡 ABIERTO** — espera tu revisión de las fichas (§1 a §11) y de la tabla resumen (§12).
