# 91 — Contrato del front contra el back: qué llamadas existen hoy y cuáles faltan

**Estado:** 🟡 Escrito el 24-12-2026 para revisión del dueño · **Base:** el código de `services/identidad` (API 1.9.0) y `services/catalogo` (API 0.4.0) en `release`, comparado con las llamadas que piden `docs/76`, `77`, `78` y `79` · **Rama:** `docs/contrato-front` (flujo de `docs/89`).

> **Para qué sirve.** Antes de abrir el repositorio del front (`negocios_luvianos_front`, hoy vacío) hay que saber **qué pantallas ya se pueden construir de verdad** y cuáles dependen de un servicio que todavía no existe. Se comparó cada llamada que piden las pantallas con las rutas que hay en el código. No se inventó ninguna ruta: lo que no está en el código aparece como **falta**.

## 1. Resumen

| App | Estado frente al back real |
|---|---|
| Acceso y cuenta (todas las apps) | Las rutas de `docs/75` §4 existen en `identidad` 1.9.0 |
| `negocios` (quien vende) | Existen alta, solicitud, mis negocios, productos, artículos, stock, publicar, pausar y reactivar, equipo e invitaciones. Faltan **pedidos, cortes y suscripción** |
| `cliente` | Existen categorías y la ficha pública del negocio. Faltan **búsqueda, ficha de producto, carrito, envíos, pagos, pedidos, calificación y devolución** |
| `reparto` | Solo existe el acceso y `GET /v1/usuarios/yo`. Falta **todo lo de viajes, repartidores y ganancias** |
| `admin` | Existen revisar negocios, categorías y límites del plan. Faltan **auditoría, disputas, suscripciones, planes, accesos y asignar viaje** |

**Conclusión:** el front de **acceso, cuenta, alta del negocio, productos y administración de negocios** se puede construir ya, contra rutas reales. Todo lo que toca **comprar, entregar y cobrar** depende de servicios que no existen (`pedidos`, `envios`, `pagos`).

## 2. Lo que ya existe y el front puede usar

**Acceso y cuenta (`identidad`):** registro (`POST /v1/usuarios`), verificación de correo y teléfono, inicio de sesión (`POST /v1/sesiones`), refresco (`/v1/sesiones/refrescar`), cierre (`DELETE /v1/sesiones/actual`), segundo paso del personal de plataforma (`/v1/sesiones/segundo-paso/*`), `GET /v1/usuarios/yo`, roles (`/v1/roles`, `/v1/usuarios/yo/roles`, `/v1/negocios/{id}/roles`), invitaciones de empleados y de personal, cambio de contraseña (`PUT /v1/usuarios/yo/contrasena`), recuperación (`POST /v1/contrasena/restablecimiento`), cambio tras contraseña temporal (`POST /v1/sesiones/cambio-contrasena`) y la llave pública (`/.well-known/jwks.json`).

**Negocio y productos (`catalogo`):**

| Pantalla | Llamada que existe |
|---|---|
| N1 a N3 · alta del negocio | `POST /v1/negocios` · `PUT /v1/negocios/{id}` · `POST /v1/negocios/{id}/solicitud` |
| N4 · estado de mi solicitud | `GET /v1/negocios/{id}/solicitud` |
| N5 · mis negocios | `GET /v1/negocios` |
| N6 · mis productos | `GET /v1/negocios/{id}/productos` · `GET …/productos/{pid}` |
| N7 · alta y edición de producto y artículos | `POST …/productos` · `PUT …/productos/{pid}` · `POST …/productos/{pid}/articulos` · `PUT …/articulos/{aid}` · `PUT …/articulos/{aid}/stock` · `POST …/productos/{pid}/publicar` · `…/pausar` · `…/reactivar` |
| Categorías (formulario) | `GET /v1/catalogo/categorias` · `GET /v1/catalogo/categorias/{id}` |
| Ficha pública del negocio | `GET /v1/catalogo/negocios/{id}` |
| Admin · revisar negocios | `GET /v1/admin/negocios?estado=…` · `POST /v1/admin/negocios/{id}/aprobar` · `rechazar` · `suspender` · `reactivar` · `categorias-autorizadas` |
| Admin · categorías y atributos | `/v1/admin/categorias` (crear, editar, atributos) |
| Admin · límites del plan | `PUT /v1/admin/negocios/{id}/limites-de-plan` (hoy el admin los carga a mano) |

## 3. Lo que falta, y de qué depende

| Llamada que piden las pantallas | Pantalla | Depende de |
|---|---|---|
| `GET /v1/catalogo/productos` · `GET /v1/catalogo/productos/{id}` · `GET /v1/catalogo/busqueda` | cliente: inicio, búsqueda, ficha | `catalogo` pasos 5 y 6 (fotos y búsqueda pública) |
| `POST /v1/negocios/{id}/productos/{pid}/imagenes` y sus rutas | negocios N7 (fotos) | `catalogo` paso 5 (`docs/90`) |
| `POST /v1/carritos` | cliente: carrito | `pedidos` + reservas de stock (paso 7) |
| `GET /v1/envios/ventanas` · `POST /v1/envios/cotizaciones` | cliente: pedir envío | `envios` |
| `POST /v1/pagos` · `GET /v1/negocios/{id}/suscripcion` · `PUT /v1/admin/planes/{id}` · `GET /v1/admin/suscripciones` | cliente: pagar · negocios N11 · admin | `pagos` |
| `GET /v1/pedidos…` · `POST /v1/pedidos/{id}/aceptar` · `…/calificaciones` · `…/devoluciones` · `GET /v1/negocios/{id}/pedidos` · `GET /v1/negocios/{id}/cortes` | cliente y negocios N8 a N10 | `pedidos` (estados en `docs/81`) |
| `POST /v1/repartidores` · `GET /v1/repartidores/yo/*` · `GET/POST /v1/viajes/{id}…` · `POST /v1/admin/viajes/{pedidoId}/asignar` · `GET /v1/admin/repartidores` | app reparto · admin | `envios` |
| `GET /v1/admin/auditoria` · `GET /v1/admin/disputas` · `POST /v1/admin/accesos/canjear` | admin | auditoría de lectura (hoy solo se escribe), `pedidos`, acceso a datos sensibles (`docs/42`) |

## 4. Cosas del código que el front debe saber (hoy no están en las pantallas)

1. **Los errores de `catalogo` traen un código estable** (`LIMITE_DE_PLAN`, `PLAN_NO_CONFIGURADO`, `PRODUCTO_NO_PUBLICABLE`, `APERTURA_NO_PERMITIDA`, `NEGOCIO_NO_ACTIVO`, `VERSION_DESACTUALIZADA`, `NEGOCIO_PROPIO`…): el front debe mostrar el mensaje por código, no el texto.
2. **Versión obligatoria al editar y al ajustar stock** (`version` en el cuerpo): un 409 `VERSION_DESACTUALIZADA` significa «otra persona o pestaña lo cambió; recarga».
3. **403 idéntico** exista o no el negocio: el front no debe distinguir «no existe» de «no es tuyo».
4. **El costo del artículo se guarda pero no se devuelve**; la pantalla de edición no puede precargarlo (se decide en el paso 8, decisión 221).
5. **El JSON con claves repetidas da 400** en todo el servicio `catalogo`.
6. **SKU:** solo letras, números, espacio y `- _ . / #` (`docs/88` §3); el front debe validarlo antes de enviar.
7. **Tokens:** el acceso dura 15 minutos y se renueva con el de refresco; el personal de plataforma necesita además el segundo paso (`amr` con `mfa`) para cualquier ruta `/v1/admin/**`.

## 5. Qué sigue para empezar el front

1. Crear la estructura del repositorio `negocios_luvianos_front` (Angular + PWA, dos apps, decisión 232) con el cliente de `identidad`.
2. Construir primero **acceso y cuenta** (P1 a P6, S1 a S3 de `docs/75`) y **alta del negocio y productos** (N1 a N7 de `docs/77`), que ya tienen back real.
3. Las demás pantallas se construyen **contra un servidor simulado** que respete este documento, y se conectan cuando exista su servicio.
4. Antes de programar el front se aprueba este documento y se decide la 🟡 siguiente.

## 6. Decisión del dueño (aprobada el 24-12-2026, decisión 279 de `docs/14`)

- **Servidor simulado para las pantallas sin back:** recomiendo construirlas de una vez con respuestas simuladas, para poder enseñarte el recorrido completo (comprar, entregar, cobrar) antes de que existan `pedidos`, `envios` y `pagos`. La alternativa es esperar a cada servicio, que es más lento pero no obliga a rehacer nada si el contrato cambia.
