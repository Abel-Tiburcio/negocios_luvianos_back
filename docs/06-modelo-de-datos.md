# 06 — Modelo de datos

## 1. Decisión de fondo: **una base, muchos negocios** (multi-inquilino)

Dijiste: "darle una base de datos solo para su negocio (Docker con Oracle)". Analicemos:

| Opción | Costo | Operación | Aislamiento | Veredicto |
|---|---|---|---|---|
| Base de datos por negocio (Oracle/SQL Server) | Licencia + servidor por cliente | Respaldos, migraciones y monitoreo × N clientes | Total | ❌ Inviable con más de 10 negocios |
| Esquema por negocio en una base | Bajo | Migraciones × N esquemas | Alto | ⚠️ Solo si hay requisito legal de aislamiento físico |
| **Una base, `negocio_id` en cada fila + RLS** | Bajo | Una migración, un respaldo | Alto lógico | ✅ **Recomendado** |
| Un contenedor por negocio | Medio | Muy complejo | Total | ❌ |

En PostgreSQL, **Row Level Security (RLS)** hace que la base misma impida que un negocio lea
filas de otro, aunque el código tenga un error: se define una política `negocio_id = current_setting('app.negocio_id')`
y el motor la aplica. Es aislamiento real con costo de una sola base.

**Además:** PostgreSQL es gratuito (sin licencia por núcleo), tiene PostGIS para geocercas
y JSONB para atributos. SQL Server y Oracle se licencian por núcleo y su costo escala con el
tráfico. Ver doc 12 para la comparación completa.


## 2. Entidades principales

```
usuario ──< sesion
   │
   ├──< perfil_comprador ──< direccion
   ├──< negocio ──< sucursal ──< horario
   │        ├──< producto ──< articulo ──< articulo_atributo
   │        ├──< negocio_zona >── zona
   │        ├──< suscripcion ──< pago_suscripcion
   │        └──< calificacion
   ├──< cupo_bot (consumo por día/semana)
   └──< perfil_repartidor ──< asignacion_entrega

pedido ──< pedido_item ──< pedido_item_atributo
   ├──< pago
   ├──< envio ──< evento_envio
   ├──< evidencia_entrega
   ├──< disputa
   └──< calificacion

zona (geocerca, tarifa, límites)
plan (límites, precio) ──< suscripcion
cupon ──< cupon_uso
auditoria (quién hizo qué)
```

## 3. Tablas clave y campos mínimos

### `usuario`
`id`, `email`, `telefono`, `password_hash`, `email_verificado`, `telefono_verificado`,
`nivel_verificacion` (N0–N3), `activo`, `creado_en`, `eliminado_en`

### `negocio` (inquilino)
`id`, `usuario_dueno_id` (un dueño puede tener varios negocios), `municipio_id`, `asentamiento_id`,
`tipo_vendedor` (`TERCERO|PROPIO`), `modo_integracion` (`UI|API`),
`nombre_comercial`, `razon_social`, `rfc`, `regimen_fiscal`,
`categoria_principal_id`, `descripcion`, `logo_url`, `telefono`, `estado`
(`BORRADOR|EN_REVISION|ACTIVO|SUSPENDIDO`), `calificacion_promedio`, `total_calificaciones`, `boost_visibilidad` (0.0–1.0),
`puede_patrocinar` (booleano, calculado por reputación), `creado_en`

### `sucursal`
`id`, `negocio_id`, `nombre`, `direccion`, `lat`, `lng`, `punto_geografico`, `telefono`,
`zona_id`, `activa`

### `producto` (lo que se busca y se muestra)
`id`, `negocio_id`, `categoria_id`, `nombre`, `descripcion`,
`peso_kg`, `alto_cm`, `ancho_cm`, `largo_cm`, `es_fragil`, `requiere_refrigeracion`,
`imagen_principal_url`, `imagenes[]`, `estado` (`BORRADOR|ACTIVO|PAUSADO|AGOTADO`), `creado_en`

> **El peso y las medidas van en el producto** (son del bulto que se envía). El **precio y el
> stock van en el artículo**, porque cada presentación cuesta y se agota distinto.

### `articulo` (lo que se vende y se descuenta)
`id`, `producto_id`, `sku`, `nombre_articulo` (ej. "2 L", "sabor fresa"), `precio_lista`,
`precio_descuento`, `descuento_inicia`, `descuento_termina`, `moneda` (MXN), `stock`,
`stock_reservado`, `external_id`, `unidad_venta` (`PIEZA|KG|CAJA`),
`origen_stock` (`PLATAFORMA|EXTERNO`), `estado`

> Terminología confirmada por el dueño: **un producto tiene varios artículos**, no "variantes".

### `reserva_stock`
`id`, `articulo_id`, `pedido_id`, `cantidad`, `expira_en`, `estado`
(`ACTIVA|CONSUMIDA|LIBERADA`), `creado_en`

### `stock_sync`
`id`, `negocio_id`, `sku`, `stock_plataforma`, `stock_externo`, `diferencia`,
`ultima_sync`, `origen_ultimo_cambio`, `revisado`

### `pedido`
`id`, `folio`, `negocio_id`, `comprador_id`, `direccion_entrega_snapshot`, `zona_id`,
`estado`, `subtotal`, `descuento`, `costo_envio`, `impuestos`, `total`, `moneda`,
`ventana_entrega_desde/hasta`, `creado_en`, `pagado_en`, `entregado_en`, `cancelado_en`
y `idempotency_key` único.

> `direccion_entrega_snapshot`: se copia la dirección como texto al crear el pedido. Si el
> cliente después la edita, el pedido histórico no cambia. Es obligatorio para auditoría.

### `pedido_item`
`id`, `pedido_id`, `producto_id`, `articulo_id`, `nombre_snapshot`, `precio_unitario`,
`cantidad`, `descuento`, `total_linea`, `atributos_snapshot` (json)

### `pago`
`id`, `pedido_id`, `metodo` (`TARJETA|SPEI|EFECTIVO|OTRO`), `proveedor`,
`referencia_externa`, `monto`, `estado` (`PENDIENTE|AUTORIZADO|CAPTURADO|FALLIDO|REEMBOLSADO`),
`liberado_al_negocio_en`, `creado_en`

### `viaje` (agrupación de entregas)
`id`, `repartidor_id`, `zona_id`, `ventana_desde`, `ventana_hasta`, `estado`
(`PLANEADO|EN_CURSO|CERRADO`), `distancia_km`, `costo_real`, `creado_en`

> Un **viaje** puede llevar **varios pedidos** del mismo cliente o de la misma zona. Cada
> pedido conserva su folio, su OTP, su evidencia y su responsabilidad. Nunca se fusionan
> pedidos: se agrupa el traslado.

### `envio`
`id`, `pedido_id`, `viaje_id`, `zona_id`, `repartidor_id`,
`origen_nombre`, `origen_lat`, `origen_lng`, `destino_lat`, `destino_lng`,
`destino_referencia` (texto libre: "portón verde, frente a la iglesia"),
`destino_telefono`, `estado`
(`POR_ASIGNAR|ASIGNADO|ACEPTADO|EN_RUTA|ENTREGADO|FALLIDO`), `otp_hash`, `otp_expira_en`,
`otp_intentos`, `costo_cobrado`, `costo_real`, `distancia_km`, `creado_en`

### `evidencia_entrega`
`id`, `envio_id`, `tipo` (`OTP|FOTO|FIRMA`), `foto_url` (opcional), `lat`, `lng`,
`recibido_por` (texto), `creado_en`

> La **foto solo es obligatoria desde $500 y en fletes**; en pedidos menores la evidencia es el
> OTP validado (decisión 04-12-2026).

### `municipio` / `colonia` / `zona`

```
municipio (id, estado, nombre, clave_inegi, activo)
asentamiento (id, municipio_id, nombre, codigo_postal,
              tipo  -- COLONIA | PUEBLO | RANCHERIA | BARRIO | FRACCIONAMIENTO
              ambito -- URBANO | RURAL
              geometria, activa)
zona      (id, municipio_id, nombre, tarifa_base, tarifa_por_kg, peso_max_kg,
           volumen_max_cm, horario, capacidad_por_ventana, activa,
           modalidades[]  -- DOMICILIO | PUNTO_RECOGIDA | RETIRO_EN_NEGOCIO
           )
punto_entrega (id, municipio_id, colonia_id, nombre, direccion, lat, lng, horario,
               capacidad, activo)          -- lo crea SOLO el admin
zona_punto    (zona_id, punto_entrega_id, tarifa)
vehiculo      (id, tipo, peso_max_kg, volumen_max_cm3, activo)  -- configura el admin
zona_asentamiento (zona_id, asentamiento_id)   -- una zona agrupa varios asentamientos
```

`colonia.geometria` permite validar el pin incluso cuando la colonia es nueva o la calle no
está en el mapa. Los catálogos se cargan de SEPOMEX (CP/colonia/coordenadas) e INEGI
(municipios), no se capturan a mano.

### `plan`
`id`, `nombre`, `precio_mensual`, `productos_incluidos`, `stock_total_incluido`, `envios_incluidos`, `envios_por_zona` (json),
`peso_max_kg`, `peso_max_por_envio`, `boost_visibilidad`,
`mensajes_bot`, `zonas_incluidas`, `comision_porcentaje`, `activo`

### `liquidacion` (prueba del dinero de terceros)
`id`, `negocio_id`, `periodo` (mes), `ventas_brutas`, `comision`, `envios_cobrados`,
`monto_neto`, `estado` (`CALCULADA|PAGADA|CON_DISPUTA`), `referencia_transferencia`,
`cfdi_uuid`, `creado_en`

### `corte_caja` (efectivo)
`id`, `repartidor_id`, `fecha`, `cobrado`, `comision`, `a_liquidar`, `efectivo_entregado`,
`diferencia`, `cerrado_por`, `creado_en`

### `api_key` (integración por REST, ver `15-api-publica.md`)
`id`, `negocio_id`, `nombre` (ej. "producción"), `prefijo`, `hash_secreto`, `scopes[]`,
`ambiente` (`LIVE|TEST`), `rate_limit`, `ip_allowlist[]`, `creado_en`, `ultimo_uso_en`,
`revocada_en`

### `suscripcion`
`id`, `negocio_id`, `plan_id`, `estado` (`PRUEBA|ACTIVA|VENCIDA|SUSPENDIDA|CANCELADA`),
`inicia_en`, `termina_en`, `renovacion_automatica`, `productos_extra`, `envios_extra`

### `cupo_bot`
`id`, `usuario_id`, `periodo` (fecha o semana), `mensajes_usados`, `mensajes_limite`,
`avisado_en`

### `calificacion`
`id`, `pedido_id`, `autor_id`, `tipo` (`PRODUCTO|NEGOCIO|CLIENTE|REPARTIDOR`), `estrellas`,
`comentario`, `publicada_en`, `respuesta`, `moderada`

### `disputa`
`id`, `pedido_id`, `abierta_por`, `motivo`, `estado` (`ABIERTA|EN_REVISION|RESUELTA|CERRADA`),
`resolucion`, `monto_ajustado`, `resuelta_por`, `creado_en`

### `auditoria`
`id`, `usuario_id`, `accion`, `entidad`, `entidad_id`, `datos_antes`, `datos_despues`,
`ip`, `user_agent`, `creado_en`

### Tablas de configuración y campañas (detalle en `29-configuracion-permisos-campanas.md`)

```
configuracion (id, clave, valor jsonb, tipo, alcance, alcance_id, editable_por,
               vigente_desde, vigente_hasta, actualizado_por, actualizado_en)
evento        (id, clave, nombre, tipo_fecha, mes, dia, regla, fecha_manual, activo)
campana       (id, evento_id, nombre, tipo, alcance, alcance_id, inicia_en, termina_en,
               descuento_pct, monto_maximo, prioridad, estado)
campana_producto (campana_id, producto_id)
cupon         (id, campana_id, codigo, tipo, valor, usos_maximos, usos_actuales, por_usuario)
cupon_uso     (cupon_id, pedido_id, usuario_id, usado_en)
paquete_temporada (id, evento_id, nombre, precio, incluye jsonb, cupo, vendidos, activo)
```

## 4. Reglas de integridad (se implementan en base y en dominio)

1. `pedido_item` guarda **snapshot** de nombre y precio: un cambio de precio posterior no
   altera el histórico.
2. El stock se descuenta en una transacción al confirmar pago; si el pago falla, se libera.
3. `pedido` no puede pasar a `ENTREGADO` sin `evidencia_entrega` y OTP validado.
4. Un `pago` solo puede liberarse al negocio si el pedido está `ENTREGADO` (o por decisión
   auditada de soporte).
5. `usuario` no se borra físicamente si tiene pedidos: se anonimiza (nombre → "Cliente
   eliminado", email/teléfono → hash), conservando folios y montos.
6. `negocio_id` es obligatorio en toda tabla de negocio; RLS lo verifica.
7. Todo importe es `DECIMAL(12,2)`, nunca `float`.
8. Las fechas son `timestamptz` en UTC; se muestran en zona horaria del municipio.

## 5. Estados del pedido (máquina de estados)

```
CREADO ──► PAGADO ──► PREPARANDO ──► LISTO ──► ASIGNADO ──► EN_RUTA ──► ENTREGADO ──► CERRADO
   │           │            │             │           │
   └──────────►CANCELADO◄───┴─────────────┘           └──► FALLIDO ──► (LISTO con envío nuevo | DEVUELTO)  (decisión 247)
```

Transiciones permitidas y quién las dispara:

| De | A | Quién |
|---|---|---|
| CREADO | PAGADO | sistema (pago confirmado) |
| CREADO | CANCELADO | cliente / sistema (expiración 30 min sin pago) |
| PAGADO | PREPARANDO | negocio (acepta) |
| PAGADO | CANCELADO | negocio (rechaza) → reembolso |
| PREPARANDO | LISTO | negocio (avisa que terminó; decisión 217) |
| LISTO | ASIGNADO | admin/sistema |
| ASIGNADO | EN_RUTA | repartidor |
| EN_RUTA | ENTREGADO | repartidor + OTP |
| EN_RUTA | FALLIDO | repartidor (con motivo + evidencia) |
| ENTREGADO | CERRADO | sistema **solo a las 72 h** (decisión 244) |
| ENTREGADO | EN_DISPUTA | cliente o negocio (≤72 h tras entrega, decisión 245) |

## 6. Decisiones de datos que conviene cerrar ya

| # | Decisión | Recomendación |
|---|---|---|
| D1 | ¿Un pedido puede tener productos de varios negocios? | No en MVP: un pedido = un negocio (carrito se divide). Simplifica envío, pago y disputas. |
| D2 | ¿Se guarda historial de precios? | Sí, tabla `producto_precio_historial` (barata y muy útil para disputas). |
| D3 | ¿Atributos en tabla o JSONB? | Tabla en MVP; JSONB si el volumen lo exige. |
| D4 | ¿Base por negocio? | No. Una base con RLS. |

---

## 🗣️ Comentarios del dueño

> «como quedará la base que tendrá»

## 🤖 Respuesta del agente (Hermes)

La base completa está aquí (entidades, campos, reglas y máquina de estados) más las tablas nuevas del doc 29 (`configuracion`, `evento`, `campana`, `cupon`, `paquete_temporada`). Con microservicios, cada servicio tendrá su esquema y sin JOIN entre servicios (doc 27 §4).

## 📌 Pendientes para cerrar este documento

- [ ] Hacer el diagrama ER visual (falta la imagen).
- [ ] Confirmar si los reportes pueden leer con usuario de solo lectura.

---

## 🗣️ Comentario del dueño (ronda 2)

> «pues nos quedamos con **postgres sql**, los demás eran solo dudas, por eso estamos viendo con
> qué nos quedamos.»

## 🤖 Respuesta del agente

Confirmado y aplicado: **PostgreSQL** (decisión 47). Con eso quedan fijos:

| Punto | Definición |
|---|---|
| Motor | PostgreSQL 16 + **PostGIS** (zonas y distancias) |
| Multi-negocio | Una base, `negocio_id` + **RLS** (la base misma impide ver datos de otro negocio) |
| Microservicios | Un **esquema por servicio** (`identidad`, `catalogo`, `pedidos`, `pagos`, `envios`, `notificaciones`), **sin JOIN entre esquemas** |
| Atributos flexibles | Tabla `producto_atributo` / `articulo_atributo`; JSONB solo si el volumen lo exige |
| Dinero | `DECIMAL(12,2)`, nunca `float` |
| BORRADOR | Nada de SQL Server: se descarta por licencia por núcleo |

## ✅ Cierre del documento (04-12-2026)

- Corregido: el diagrama y las tablas ya no dicen "variante"; ahora es **producto → artículo**,
  con precio y stock en el artículo.
- Agregadas las tablas de configuración y campañas (doc 29).
- Evidencia de entrega: foto opcional desde $500 (el OTP es la prueba normal).
- **Reportes:** se confirma **usuario de solo lectura** (`reportes_ro`) con vistas, sin acceso a
  tablas de escritura. No rompe el aislamiento porque no ejecuta lógica de negocio.

**Pendiente único:** el diagrama ER visual (imagen). Se genera al crear el esquema real, para que
no quede desactualizado.

**Estado: ✅ CERRADO** (visto bueno final pendiente).
