# 15 — API pública para negocios (integración por REST)

## 1. Por qué existe

El dueño de la plataforma también tiene un negocio. Ese negocio **no** se maneja desde el
panel: se integra por **API REST** como cualquier otro inquilino, con su propia API key y su
propia suscripción. Esto obliga a dos cosas buenas:

1. La plataforma nace con una API de verdad (no un panel con parches).
2. Cualquier negocio con sistema propio (punto de venta, ERP, Excel con macros) puede
   integrarse igual que el negocio del dueño.

**Decisión de modelo:** todos los vendedores son **inquilinos** (`negocio_id`); lo único que
cambia es el **modo de integración**: `UI` (panel web) o `API` (REST).

## 2. Autenticación con API key

Reglas (no negociables):

| Regla | Detalle |
|---|---|
| Una key por negocio | Se pueden emitir varias (ej. "producción", "pruebas") pero cada una pertenece a un `negocio_id` |
| Formato | `pk_live_<prefijo>` / `pk_test_<prefijo>` + secreto; el prefijo permite identificarla sin exponerla |
| Almacenamiento | Se guarda **solo el hash** (SHA-256 con sal o bcrypt) + prefijo visible; la key completa se muestra **una sola vez** al crearla |
| Envío | Encabezado `Authorization: Bearer <key>`. **Nunca** en la URL ni en el cuerpo |
| Alcances (scopes) | `catalogo:read`, `catalogo:write`, `stock:write`, `pedidos:read`, `pedidos:write`, `reportes:read` |
| Rate limit | Por key y por negocio (ej. 60 req/min, configurable por plan) |
| Rotación | Caducidad opcional, revocación inmediata, registro de `ultimo_uso` y de IP |
| Auditoría | Todo cambio por API queda en `auditoria` con la key usada |
| TLS | Obligatorio; se rechaza HTTP plano |

La key **es** la identidad del negocio: si se filtra, se revoca y se emite otra. No hay
sesión de usuario en la API (los endpoints de cuenta/facturación siguen siendo por panel).

## 3. Superficie de la API (v1)

Base: `https://api.<dominio>/v1`

### Catálogo
| Método | Ruta | Para qué |
|---|---|---|
| `GET` | `/categorias` | Árbol de categorías y sus atributos (para validar antes de enviar) |
| `GET` | `/productos` | Listar con filtros, paginación por cursor |
| `POST` | `/productos` | Crear producto (valida atributos de la categoría y "se puede enviar") |
| `PATCH` | `/productos/{id}` | Actualizar precio, descripción, estado |
| `PUT` | `/productos/{id}/stock` | Fijar stock absoluto (idempotente) |
| `POST` | `/productos/{id}/stock/ajustes` | Ajuste relativo (+/-) con motivo |
| `DELETE` | `/productos/{id}` | Desactivar (no borra historial) |
| `POST` | `/productos/{id}/imagenes` | Subir imágenes (multipart o URL firmada) |

### Pedidos
| Método | Ruta | Para qué |
|---|---|---|
| `GET` | `/pedidos` | Pedidos del negocio, filtrables por estado y fecha |
| `GET` | `/pedidos/{folio}` | Detalle con líneas, dirección y estado |
| `POST` | `/pedidos/{folio}/aceptar` | El negocio acepta y pasa a `PREPARANDO` |
| `POST` | `/pedidos/{folio}/rechazar` | Rechazo con motivo tipificado |
| `POST` | `/pedidos/{folio}/listo` | Marca listo para recolección/reparto |
| `POST` | `/pedidos/{folio}/cancelar` | Cancelación sujeta a reglas |

### Zonas y reportes
| Método | Ruta | Para qué |
|---|---|---|
| `GET` | `/zonas` | Zonas habilitadas para el negocio y su tarifa |
| `GET` | `/reportes/ventas` | Ventas por periodo |
| `GET` | `/reportes/entregas` | Entregas, fallidas y costo |
| `GET` | `/suscripcion` | Plan, límites usados y fecha de renovación |

## 4. Webhooks (para no depender de consultar)

El negocio registra una URL y recibe eventos firmados con HMAC-SHA256
(`X-Signature` + `X-Timestamp`; se rechaza si el timestamp tiene más de 5 minutos):

`pedido.creado`, `pedido.pagado`, `pedido.cancelado`, `envio.en_ruta`, `envio.entregado`,
`envio.fallido`, `calificacion.recibida`, `suscripcion.por_vencer`, `cupo.agotado`.

Reglas: reintentos con retroceso exponencial (hasta 24 h), `event_id` para deduplicar,
respuesta 2xx para confirmar, y registro de entregas fallidas visible en el panel.

## 5. Contrato y validación

- Respuestas JSON con `application/json`; errores con código estable
  (`VALIDACION`, `NO_AUTORIZADO`, `LIMITE_PLAN`, `CONFLICTO_ESTADO`, `NO_ENCONTRADO`).
- **Idempotencia**: `Idempotency-Key` en POST de creación (productos, pedidos) para que un
  reintento no duplique.
- Validación de atributos por categoría devuelve **todos** los errores juntos, no uno por uno.
- Límites del plan se devuelven como error explícito `LIMITE_PLAN` con el detalle
  (productos usados/límite, stock total, envíos del mes).
- Versionado en la ruta (`/v1`); los cambios incompatibles van a `/v2` con aviso previo.
- Documentación OpenAPI 3.1 generada del código (no escrita a mano) + entorno `sandbox`
  con datos falsos y keys `pk_test_`.

## 6. Seguridad específica de la API

1. Sin API key → `401`; con key de otro negocio → `403` (nunca `404` que revele existencia).
2. La key no da acceso a datos personales de clientes más allá de lo necesario para preparar
   el pedido (nombre, teléfono, dirección de ese pedido).
3. Límite de tasa por key + bloqueo temporal por abuso.
4. IP allowlist opcional por key (útil para el negocio del dueño).
5. Registro de `ultimo_uso`: keys sin uso 90 días → sugerencia de revocación.
6. Nunca se aceptan montos ni precios enviados por el cliente de la API para el total: el
   servidor recalcula siempre.
7. Pruebas de aislamiento: una key de un negocio **no puede** leer ni escribir otro.

## 7. Requisitos mínimos para el MVP de la API

| ID | Requisito | Criterio |
|---|---|---|
| RF-API01 | Emitir/revocar API key por negocio | La key se muestra una sola vez; el hash queda guardado |
| RF-API02 | Catálogo por API | Crear producto válido y verlo en el catálogo público en < 5 s |
| RF-API03 | Stock idempotente | Dos `PUT` iguales dejan el mismo stock, no el doble |
| RF-API04 | Pedidos por API | Leer pedido y cambiarlo de estado respetando la máquina de estados |
| RF-API05 | Webhooks firmados | Un receptor de prueba recibe el evento y valida la firma |
| RF-API06 | Límites del plan | Al pasar el límite, error `LIMITE_PLAN` con detalle; nunca corrupción de datos |
| RF-API07 | Aislamiento | Prueba automatizada: key A no ve datos de B |
| RF-API08 | Documentación | OpenAPI publicado y entorno sandbox funcionando |

## 8. Sincronización de catálogo y stock

La importación masiva de productos y el descuento de stock en el sistema de origen tienen su
propio documento: **`16-sincronizacion-catalogo-stock.md`**. Resumen: clave de sincronización
= `SKU`; importación con ensayo en seco e idempotencia; reserva de stock con TTL; eventos
`pedido.pagado` / `producto.agotado` para que el sistema externo descuente; reconciliación diaria.

## 9. Lo que la API **no** hace (por ahora)

- No gestiona suscripciones ni pagos (eso es panel + pasarela).
- No expone datos personales de otros clientes.
- No permite cambiar zonas ni tarifas (eso es del administrador).
- No permite saltarse la validación de categoría, peso ni producto prohibido.

---

## 🗣️ Comentarios del dueño

> «como ya tengo mi plataforma sería usarla pero por API REST… generar una api key por dueño»

## 🤖 Respuesta del agente (Hermes)

Aplicado: API key por negocio con hash, scopes, rate limit, webhooks firmados, idempotencia y sandbox.

## 📌 Pendientes para cerrar este documento

- [ ] Definir si tu sistema consumirá pedidos en tiempo real (webhooks) o solo catálogo/stock.
