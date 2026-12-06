# 29 — Configuración del sistema, permisos y campañas

Tres cosas que faltaban por escrito: **dónde se configura cada cosa**, **cómo se aplican los
permisos** y **cómo se modelan las campañas y fechas especiales** (el calendario está en el
doc 19; aquí está la parte que se guarda y se cobra).

## 1. Configuración: cuatro niveles

| Nivel | Qué se configura | Ejemplo | Quién lo cambia |
|---|---|---|---|
| **Global** | Reglas de toda la plataforma | Comisión por plan, hora límite de pedidos, recargo fuera de horario, límite de peso en moto | Solo el admin |
| **Municipio / zona** | Lo que cambia por lugar | Tarifa por banda, colonias activas, ventanas de entrega, días sin reparto | Solo el admin |
| **Plan** | Límites comerciales | Productos, stock total, envíos incluidos, mensajes de bot, boost de visibilidad | Solo el admin |
| **Negocio** | Lo propio de cada negocio | Horario, zonas donde entrega, imágenes, política de efectivo, pausa temporal | El negocio (dentro de lo permitido) |

### Tabla `configuracion` (una sola, con alcance)

```sql
CREATE TABLE configuracion (
  id           uuid PRIMARY KEY,
  clave        text NOT NULL,              -- ej. 'envio.recargo_fuera_horario'
  valor        jsonb NOT NULL,             -- {"porcentaje": 50}
  tipo         text NOT NULL,              -- TEXTO | NUMERO | BOOLEANO | JSON | FECHA
  alcance      text NOT NULL,              -- GLOBAL | MUNICIPIO | PLAN | NEGOCIO
  alcance_id   uuid,                       -- municipio_id, plan_id o negocio_id
  descripcion  text NOT NULL,
  editable_por text NOT NULL,              -- ADMIN | NEGOCIO
  vigente_desde timestamptz NOT NULL DEFAULT now(),
  vigente_hasta timestamptz,
  actualizado_por text NOT NULL,
  actualizado_en timestamptz NOT NULL DEFAULT now()
);
```

Reglas:

1. **Se lee por prioridad**: negocio → plan → municipio → global (lo más específico gana).
2. **Nada de valores escritos en el código** para precios, límites, horarios o recargos.
3. Todo cambio queda **auditado** (`configuracion` guarda quién y cuándo; y `auditoria` el detalle).
4. Se cachea 1 minuto (doc 23 §5 ter) y se invalida al guardar.
5. **La app valida rangos**: no se puede poner una tarifa negativa ni un peso máximo de 0.

### Catálogo mínimo de configuración (lo que hay que poder cambiar sin programar)

| Clave | Alcance | Ejemplo |
|---|---|---|
| `pedido.hora_limite_programado` | GLOBAL/MUNICIPIO | `18:00` |
| `envio.recargo_fuera_horario` | GLOBAL | `{"porcentaje": 50}` |
| `envio.peso_maximo_moto` | GLOBAL | `10` (kg) |
| `envio.recargo_kg_extra` | GLOBAL | `5` (MXN por kg arriba de 5) |
| `envio.tarifa_banda` | MUNICIPIO | `[{"banda":"A","hasta_km":3,"base":35}]` |
| `pago.efectivo_tope_nuevo` | PLAN | `0` |
| `pago.efectivo_tope_confiable` | PLAN | `300` |
| `pago.efectivo_pedidos_mes` | PLAN | `4` |
| `plan.envios_incluidos` | PLAN | `5` |
| `plan.stock_total` | PLAN | `10` |
| `plan.boost_visibilidad` | PLAN | `0.5` |
| `bot.mensajes_cliente_dia` | GLOBAL | `10` |
| `bot.mensajes_negocio_mes` | PLAN | `200` |
| `catalogo.max_imagenes` | GLOBAL | `5` |
| `catalogo.cuota_imagenes_mb` | PLAN | `200` |
| `cobertura.cobro_anticipado` | GLOBAL | `true` |

## 2. Permisos y roles: cómo se aplican de verdad

El rol no basta ("dueño" no dice qué puede); se usan **roles + permisos (scopes)**.

```
usuario → rol(es) → permisos → recurso/acción
```

| Rol | Permisos (resumen) |
|---|---|
| `BUYER` | `catalogo:leer`, `pedido:crear`, `pedido:ver_propio`, `calificacion:crear` |
| `OWNER` | lo de BUYER + `negocio:editar_propio`, `producto:*` (su negocio), `pedido:gestionar_propio`, `liquidacion:ver_propia` |
| `STAFF` | `pedido:gestionar_propio`, `stock:editar` (sin precios) |
| `COURIER` | `entrega:ver_asignada`, `entrega:actualizar`, `otp:validar`, `evidencia:subir` |
| `SUPPORT` | `pedido:ver_todos`, `disputa:resolver` (sin mover dinero) |
| `ADMIN` | `*` sobre configuración, zonas, planes, reportes |
| `SYSADMIN` | infraestructura, sin acceso a datos de negocio |

### Dónde se valida (en tres capas)

| Capa | Qué valida |
|---|---|
| **Gateway** | Que exista token válido y que el rol pueda entrar a esa ruta |
| **Servicio** | Que el permiso específico exista (`@PreAuthorize("hasAuthority('producto:editar')")`) |
| **Base de datos** | Que la fila sea de su negocio (RLS + `negocio_id`) |

Regla: **nunca** confiar solo en el gateway ni solo en la interfaz. El permiso se valida donde
está el dato.

### Roles definidos por el propio negocio (decisión del dueño)

Además de los roles del sistema, el **dueño de un negocio puede crear sus propios roles** dentro de
su negocio (ej. "cajero", "bodeguero", "repartidor interno") y asignarles permisos de su catálogo y
sus pedidos.

**Techo de permisos (no negociable):** un rol creado por un negocio **nunca** puede incluir:

- `dinero:*` (reembolsos, liquidaciones, tarifas)
- `configuracion:plataforma`
- `negocio:crear` ni `negocio:eliminar`
- `usuario:admin`
- `reporte:plataforma`

El admin define qué permisos de la lista permitida puede repartir cada plan.

### Permisos que se prueban siempre (prueba obligatoria de aislamiento)
- Un negocio no puede leer ni editar productos de otro.
- Un repartidor no ve pedidos que no le asignaron.
- Soporte no puede reembolsar.
- Un comprador no ve la dirección de otro comprador.

## 3. Campañas y fechas especiales (lo que faltaba del doc 19)

El calendario define **cuándo**; estas tablas definen **qué** se vende y **qué se cobra**.

### `evento` — el calendario cargado como datos

```sql
CREATE TABLE evento (
  id           uuid PRIMARY KEY,
  clave        text NOT NULL UNIQUE,     -- NAVIDAD, DIA_MADRE, BUEN_FIN
  nombre       text NOT NULL,
  tipo_fecha   text NOT NULL,            -- FIJA | MOVIBLE | POR_DECRETO
  mes          int,                      -- para FIJA
  dia          int,                      -- para FIJA
  regla        text,                     -- para MOVIBLE: 'PASCUA-47d', '3er_domingo_junio'
  fecha_manual date,                     -- para POR_DECRETO (Buen Fin)
  categorias_sugeridas text[],
  activo       boolean NOT NULL DEFAULT true
);
```

El sistema **calcula** las fechas movibles por año (Carnaval, Semana Santa, Día del Padre, Día de
la Familia) y guarda `fecha_manual` para las que dependen de decreto (Buen Fin).

### `campana` — la promoción concreta

```sql
CREATE TABLE campana (
  id            uuid PRIMARY KEY,
  evento_id     uuid REFERENCES evento(id),
  nombre        text NOT NULL,
  tipo          text NOT NULL,      -- BANNER | DESCUENTO | ENVIO_GRATIS | PREVENTA
  alcance       text NOT NULL,      -- GLOBAL | MUNICIPIO | NEGOCIO
  alcance_id    uuid,
  inicia_en     timestamptz NOT NULL,
  termina_en    timestamptz NOT NULL,
  descuento_pct numeric(5,2),
  monto_maximo  numeric(12,2),
  prioridad     int NOT NULL DEFAULT 0,
  estado        text NOT NULL,      -- BORRADOR | ACTIVA | PAUSADA | TERMINADA
  creada_por    text NOT NULL
);
```

### `campana_producto` y `cupon`

```sql
CREATE TABLE campana_producto (
  campana_id uuid REFERENCES campana(id),
  producto_id uuid NOT NULL,
  PRIMARY KEY (campana_id, producto_id)
);

CREATE TABLE cupon (
  id           uuid PRIMARY KEY,
  campana_id   uuid REFERENCES campana(id),
  codigo       text NOT NULL UNIQUE,
  tipo         text NOT NULL,        -- PORCENTAJE | MONTO | ENVIO_GRATIS
  valor        numeric(12,2) NOT NULL,
  usos_maximos int,
  usos_actuales int NOT NULL DEFAULT 0,
  por_usuario  int NOT NULL DEFAULT 1,
  inicia_en    timestamptz,
  termina_en   timestamptz
);
```

### `paquete_temporada` — lo que se le vende al negocio

```sql
CREATE TABLE paquete_temporada (
  id           uuid PRIMARY KEY,
  evento_id    uuid REFERENCES evento(id),
  nombre       text NOT NULL,        -- "Paquete Navidad 2026"
  precio       numeric(12,2) NOT NULL,
  incluye      jsonb NOT NULL,       -- banner, prioridad, 2 productos destacados
  cupo         int,
  vendidos     int NOT NULL DEFAULT 0,
  activo       boolean NOT NULL DEFAULT true
);
```

### Reglas de campañas

1. **Vigencia por fecha y hora**, con zona horaria del municipio. Fuera de vigencia no aplica sola.
2. **Prioridad** cuando dos campañas aplican al mismo producto (la mayor gana; empate → la más específica).
3. Un descuento **nunca** deja el precio en negativo ni debajo del mínimo configurado.
4. La campaña **no cambia la comisión**: la comisión se calcula sobre el precio efectivamente cobrado.
5. Campaña de `ENVIO_GRATIS`: el costo lo absorbe quien la creó (plataforma o negocio) y se registra como subsidio — **no** consume envíos incluidos del plan.
6. Toda campaña se **audita** y se puede pausar en un clic.
7. Reporte por campaña: ventas, unidades, margen, uso de cupones, y comparación con la semana anterior.

### Cómo se vende (lo que pediste)

| Mecanismo | Qué paga el negocio | Cómo se registra |
|---|---|---|
| **Paquete de temporada** | Precio único por evento | `paquete_temporada` + `suscripcion` (cargo) |
| **Prioridad en campaña** | Incluida en planes altos o pago extra | `campana` + `plan` |
| **Preventa** | Pago por publicar antes | `paquete_temporada` (tipo preventa) |
| **Cupón de la plataforma** | Nada (lo paga la plataforma para atraer) | `cupon` + registro de subsidio |
| **Cupón del negocio** | Lo paga el negocio | `cupon` con alcance NEGOCIO |

## 4. Requisitos

| ID | Requisito | Criterio |
|---|---|---|
| RF-T01 | Configuración por niveles | Cambiar una tarifa desde el panel surte efecto en < 1 min sin desplegar |
| RF-T02 | Validación de rangos | Un valor inválido se rechaza con mensaje claro |
| RF-T03 | Auditoría de configuración | Todo cambio guarda quién, cuándo y valor anterior |
| RF-T04 | Permisos por scope | Un `STAFF` no puede cambiar precios (403) |
| RF-T05 | Pruebas de aislamiento | Un negocio no ve datos de otro (obligatoria en CI) |
| RF-T06 | Calendario de eventos | El admin ve los eventos del año con fechas calculadas |
| RF-T07 | Campañas con vigencia | Se activan y desactivan solas en la fecha |
| RF-T08 | Prioridad de campañas | Dos campañas sobre el mismo producto: gana la de mayor prioridad |
| RF-T09 | Paquete de temporada | Se vende, se cobra y se refleja en el estado de la suscripción |
| RF-T10 | Reporte por campaña | Ventas y margen por evento, comparables |

---

## 🗣️ Comentarios del dueño

> «falta como van a quedar los permisos, roles, configuraciones… y campañas»

## 🤖 Respuesta del agente (Hermes)

Este documento nace de ese comentario: configuración en 4 niveles, permisos por scope y modelo completo de campañas/paquetes de temporada.

## 📌 Pendientes para cerrar este documento

- [ ] Definir el catálogo final de claves de configuración.
