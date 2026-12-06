# 31 — Manejo de errores y excepciones en Spring Boot

Respuesta a tu comentario: *"falta el manejo de excepciones en Spring Boot"*. Aquí está completo:
qué excepción existe, qué responde la API, qué ve el usuario y qué se registra.

## 1. Principio: tres vistas del mismo error

| Vista | Quién la ve | Contenido |
|---|---|---|
| **Usuario** | Cliente/negocio | Mensaje claro en español, qué hacer, sin tecnicismos |
| **API** | Frontend y otros servicios | Código estable + mensaje + campos con error + `traceId` |
| **Log** | Tú | Todo el detalle técnico + `traceId` + datos del contexto (sin secretos) |

**Regla:** nunca se muestra un *stack trace* al usuario, y nunca se pierde el detalle técnico.

## 2. Formato único de error (RFC 7807 `ProblemDetail`)

Spring Boot 3 soporta `ProblemDetail` de forma nativa. Todas las respuestas de error tienen la
misma forma:

```json
{
  "type": "https://rutaluvianos.com/errores/validacion",
  "title": "Datos inválidos",
  "status": 400,
  "detail": "Revisa los campos marcados.",
  "instance": "/api/v1/pedidos",
  "codigo": "VALIDACION",
  "traceId": "3f9c2a7e",
  "timestamp": "2026-12-04T10:15:00Z",
  "campos": [
    {"campo": "direccion.colonia", "mensaje": "La colonia no está cubierta"},
    {"campo": "items[0].cantidad", "mensaje": "Debe ser mayor que 0"}
  ]
}
```

Beneficio: el frontend maneja **un solo formato** y decide qué mostrar, sin `if` por endpoint.

## 3. Jerarquía de excepciones del dominio

```java
// Base
public abstract class ErrorDeNegocio extends RuntimeException {
    private final CodigoError codigo;   // VALIDACION, SIN_STOCK, LIMITE_PLAN, ...
    private final Map<String,String> datos;
}

// Familias
ValidacionException        → 400 VALIDACION
NoAutenticadoException     → 401 NO_AUTENTICADO
NoAutorizadoException      → 403 NO_AUTORIZADO
NoEncontradoException      → 404 NO_ENCONTRADO
ConflictoEstadoException   → 409 CONFLICTO_ESTADO   (transición inválida)
SinStockException          → 409 SIN_STOCK
LimitePlanException        → 422 LIMITE_PLAN
CotizacionVencidaException → 410 COTIZACION_VENCIDA
PagoRechazadoException     → 402 PAGO_RECHAZADO
ConflictoIdempotencia      → 409 IDEMPOTENCIA
ServicioExternoException   → 502 SERVICIO_EXTERNO
```

**Dónde viven:** las de negocio, en `domain/exception` (sin Spring). El mapeo a HTTP, en
`adapter/in/web/` (ahí sí hay Spring).

## 4. El manejador global

```java
@RestControllerAdvice
public class ManejadorGlobalErrores {

    @ExceptionHandler(ErrorDeNegocio.class)
    public ResponseEntity<ProblemDetail> negocio(ErrorDeNegocio ex, HttpServletRequest req) {
        ProblemDetail p = ProblemDetail.forStatus(ex.getCodigo().httpStatus());
        p.setTitle(ex.getCodigo().titulo());
        p.setDetail(ex.getMessage());
        p.setProperty("codigo", ex.getCodigo().name());
        p.setProperty("traceId", MDC.get("traceId"));
        p.setProperty("campos", ex.getCampos());
        return ResponseEntity.status(p.getStatus()).body(p);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)  // @Valid en DTO
    public ResponseEntity<ProblemDetail> validacion(MethodArgumentNotValidException ex) { ... }

    @ExceptionHandler(AccessDeniedException.class)            // Spring Security
    public ResponseEntity<ProblemDetail> prohibido(AccessDeniedException ex) { ... }

    @ExceptionHandler(Exception.class)                        // último recurso
    public ResponseEntity<ProblemDetail> inesperado(Exception ex) {
        log.error("error inesperado traceId={}", MDC.get("traceId"), ex);
        // 500 con mensaje genérico; el detalle solo en el log
    }
}
```

Reglas del manejador:

1. **Nunca** un `catch (Exception e) {}` vacío. Tragarse un error es peor que fallar.
2. El `Exception.class` es **red de seguridad**, no la estrategia: si aparece seguido, hay un bug.
3. Los errores de validación se devuelven **todos juntos**, no el primero (el usuario corrige una vez).
4. `ProblemDetail` no lleva datos personales ni internos (rutas, SQL, nombres de tabla).
5. Cada respuesta lleva `traceId`, y ese mismo id está en el log y en Sentry.

## 5. Catálogo de códigos (los que la API usa)

| Código | HTTP | Mensaje al usuario | Cuándo |
|---|---|---|---|
| `VALIDACION` | 400 | "Revisa los campos marcados." | Dato faltante o con formato inválido |
| `NO_AUTENTICADO` | 401 | "Tu sesión expiró, vuelve a entrar." | Token ausente/expirado |
| `NO_AUTORIZADO` | 403 | "No tienes permiso para esta acción." | Rol/permiso insuficiente |
| `NO_ENCONTRADO` | 404 | "No encontramos lo que buscas." | Id inexistente o de otro negocio |
| `CONFLICTO_ESTADO` | 409 | "El pedido ya cambió de estado." | Transición no permitida |
| `SIN_STOCK` | 409 | "Ya no hay existencias de X." | Stock insuficiente al confirmar |
| `IDEMPOTENCIA` | 409 | "Esta operación ya se procesó." | Reintento con misma clave |
| `LIMITE_PLAN` | 422 | "Tu plan llegó a su límite (10 productos)." | Límite de plan alcanzado |
| `COTIZACION_VENCIDA` | 410 | "El precio del envío cambió, vuelve a cotizar." | Cotización con más de 15 min |
| `ZONA_NO_CUBIERTA` | 422 | "Todavía no llegamos a tu colonia." | Dirección fuera de cobertura |
| `PESO_EXCEDIDO` | 422 | "El producto pesa 14 kg; en moto el límite es 10." | Validación de envío |
| `PAGO_RECHAZADO` | 402 | "El pago no se pudo procesar." | Pasarela rechaza |
| `EFECTIVO_NO_PERMITIDO` | 403 | "El pago en efectivo aún no está disponible para tu cuenta." | Reputación insuficiente |
| `SERVICIO_EXTERNO` | 502 | "No pudimos con el servicio de pagos; intenta de nuevo." | Pasarela/mapas/correo caídos |
| `ERROR_INTERNO` | 500 | "Algo salió mal. Ya lo estamos revisando." | Bug |

## 6. Errores que no son errores (los que hay que diseñar aparte)

| Caso | Cómo se maneja |
|---|---|
| **Reintento del mismo pago** | `Idempotency-Key`: se devuelve el resultado anterior, no se cobra dos veces |
| **Dos usuarios comprando el último artículo** | Uno confirma; el otro recibe `SIN_STOCK` con alternativas |
| **Timeout de la pasarela** | No se marca pagado; se consulta el estado real antes de reintentar |
| **Webhook repetido** | Se deduplica por `event_id` |
| **Servicio de correo caído** | El pedido sigue; la notificación se reintenta en cola |
| **Cliente sin internet a media compra** | El carrito se guarda local (PWA) y se retoma |

## 7. Registro y observabilidad

- Cada petición genera un `traceId` (filtro al entrar) y se propaga a los servicios llamados.
- Log en JSON: `traceId`, `servicio`, `usuarioId` (nunca el email), `codigo`, `duracion`.
- **Errores 5xx van a Sentry** con el `traceId`; los 4xx no generan alerta (son del usuario).
- Métrica `errores_por_codigo{digo}` para ver qué falla más.
- Nunca se registran: contraseñas, tokens, OTP, datos de tarjeta, INE.

## 8. Errores en el frontend (Angular)

- Un **interceptor** captura las respuestas de error y:
  - 401 → intenta refresh; si falla, va al login.
  - 403 → muestra "no tienes permiso" sin romper la pantalla.
  - 422 con `campos` → los pinta en el formulario.
  - 5xx o red caída → mensaje genérico + botón "reintentar".
- Nunca se muestra el `detail` técnico crudo al usuario; se usa el mensaje por `codigo`.
- El `traceId` se muestra solo en un detalle expandible ("si necesitas soporte, da este número").

## 9. Pruebas obligatorias de este tema

| Prueba | Esperado |
|---|---|
| Enviar DTO sin campos requeridos | 400 `VALIDACION` con **todos** los campos |
| Acceder sin token / con token vencido | 401 `NO_AUTENTICADO` |
| Acceder a recurso de otro negocio | 404 `NO_ENCONTRADO` (no 403: no revelar que existe) |
| Cambiar pedido de `CREADO` a `ENTREGADO` | 409 `CONFLICTO_ESTADO` |
| Pagar dos veces con la misma clave | Un solo cobro, misma respuesta |
| Pasarela caída | 502 `SERVICIO_EXTERNO`, pedido no marcado como pagado |
| Excepción no controlada | 500 `ERROR_INTERNO` con `traceId`, sin stack trace en la respuesta |

Documentación: Spring `ProblemDetail`
https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html ·
RFC 7807 https://datatracker.ietf.org/doc/html/rfc7807 ·
`@RestControllerAdvice`
https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-advice.html

---

## 🗣️ Comentarios del dueño

> «falta el manejo de excepciones en Spring Boot»

## 🤖 Respuesta del agente (Hermes)

Este documento responde: `ProblemDetail`, jerarquía de excepciones, catálogo de códigos con HTTP, errores que no son errores (idempotencia, stock, reintentos) y pruebas obligatorias.

## 📌 Pendientes para cerrar este documento

- [ ] Revisar el catálogo de códigos y agregar los que falten.
