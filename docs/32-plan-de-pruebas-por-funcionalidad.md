# 32 — Plan de pruebas por funcionalidad

Respuesta a tu comentario: *"cada prueba debe hacerse con todo lo esperado… qué puede pasar, qué
nos puede faltar… necesito un documento con las pruebas por cada cosa"*.

Aquí está el método y el catálogo. **Cada funcionalidad se prueba con la misma matriz de 9
situaciones**, para que ninguna se quede sin revisar.

## 1. La matriz que se aplica a TODO

| # | Situación | La pregunta que responde |
|---|---|---|
| **C1** | Camino feliz | ¿Funciona cuando todo está bien? |
| **C2** | Datos inválidos o incompletos | ¿Qué pasa si falta un campo, viene mal o vacío? |
| **C3** | Datos extremos | ¿Nombres de 200 caracteres, emojis, acentos, 0, negativos, montos enormes? |
| **C4** | Duplicado / repetido | ¿Doble clic? ¿Se envía dos veces? ¿Se cobra dos veces? |
| **C5** | Sin permisos | ¿Puede hacerlo quien no debe? (otro negocio, otro rol, sin sesión) |
| **C6** | Límite alcanzado | ¿Qué pasa al llegar al tope del plan, del cupo o del stock? |
| **C7** | Red o servicio externo caído | ¿Se pierde el dato? ¿Se reintenta? ¿Se avisa claro? |
| **C8** | Concurrencia | ¿Dos usuarios a la vez sobre el mismo dato? |
| **C9** | Volumen | ¿100 registros? ¿1,000? ¿Se cae o se degrada? |

Cada caso se anota con: **qué se espera**, **qué NO debe pasar**, y **cómo se valida** (manual o
automática).

## 2. Usuarios (alta, login, OTP)

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| U-C1 | Alta con datos correctos | Usuario creado, correo de verificación enviado | — |
| U-C2 | Falta correo / teléfono inválido | 400 `VALIDACION` con todos los campos | Crear usuario a medias |
| U-C3 | Nombre con acentos, ñ, emojis, 200 caracteres | Se acepta y se muestra bien | Romper la pantalla o la base |
| U-C4 | Correo ya registrado | 409 con mensaje "ya existe, ¿recuperar contraseña?" | Duplicar la cuenta |
| U-C5 | Doble clic en "registrar" | Se crea **un** usuario | Dos cuentas |
| U-C6 | OTP incorrecto 3 veces | Bloqueo temporal y aviso | Permitir intentos infinitos |
| U-C7 | OTP expirado (más de 10 min) | 410 con opción de reenviar | Aceptar código viejo |
| U-C8 | Sin internet al registrarse | Mensaje claro; no queda a medias | Usuario fantasma sin verificar |
| U-C9 | 1,000 registros seguidos | El sistema responde; rate limit por IP | Caída o bloqueo total |
| U-C10 | Sin sesión intenta ver "mis pedidos" | 401 → login | Mostrar datos de otro |

## 3. Negocios (alta y activación)

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| N-C1 | Alta completa con ubicación en el mapa | Negocio en `EN_REVISION` | Publicarse solo |
| N-C2 | Falta ubicación o RFC | 400 con campos marcados | Crear negocio inservible |
| N-C3 | Dirección fuera de Luvianos | Se rechaza con motivo y opción de lista de espera | Aceptar cobertura inexistente |
| N-C4 | Mismo dueño crea 2 negocios en la misma localidad | Permitido (decisión) | Mezclar catálogos |
| N-C5 | Un negocio intenta ver pedidos de otro | 404 (no 403) | Filtrar datos del otro |
| N-C6 | Admin suspende negocio | Catálogo deja de ser visible y no entran pedidos nuevos | Perder historial |
| N-C7 | Negocio sin RFC | Se acepta con contrato (fase 0) | Facturar el producto a su nombre |

## 4. Productos y catálogo

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| P-C1 | Alta con foto, peso y medidas | Publicado y visible en búsqueda | — |
| P-C2 | Falta peso o medidas | Rechazo con mensaje "sin peso no se puede enviar" | Publicar y romper el cotizador |
| P-C3 | Producto de 14 kg en moto | Rechazo con el límite y opción de flete | Aceptar y no poder entregarlo |
| P-C4 | Categoría "medicamentos" | Rechazo (categoría cerrada) | Permitir productos regulados |
| P-C5 | Precio 0 o negativo | 400 | Publicar gratis por error |
| P-C6 | Foto de 8 MB | Rechazo o compresión automática | Llenar el disco |
| P-C7 | Foto con GPS en EXIF | Se borra el EXIF | Exponer la casa del vendedor |
| P-C8 | Editar precio mientras hay pedidos | Los pedidos existentes conservan su snapshot | Cambiar el total de un pedido pagado |
| P-C9 | Producto en plan gratis (límite 10) | Al intentar el 11: 422 `LIMITE_PLAN` | Permitir 11 |
| P-C10 | Reimportar mismo archivo por API | Sin duplicados (idempotente por SKU) | Duplicar catálogo |

## 5. Búsqueda, filtros y bot

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| B-C1 | "refresco" | Productos con ese texto | Resultados vacíos |
| B-C2 | "refreco" (error de dedo) | Encuentra igual (tolerancia) | Fallar por una letra |
| B-C3 | Filtro por categoría + precio + colonia | Resultados correctos | Mostrar productos de otra zona |
| B-C4 | "busca medicinas" | Bot responde y aplica filtros de la categoría permitida; si no existe, sugiere alternativas | Inventar productos |
| B-C5 | Cliente agota los 10 mensajes del bot | Se corta con aviso y se ofrecen los filtros | Seguir respondiendo gratis |
| B-C6 | Producto agotado | No aparece como disponible | Mostrarlo como comprable |
| B-C7 | 20,000 productos | Búsqueda < 1 s (p95) | Timeout |

## 6. Cotización de envío

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| E-C1 | Dirección en la cabecera (0–3 km) | Banda A: $35 | Cobrar banda equivocada |
| E-C2 | 14 km | Banda C: $60 + km extra | Cobrar como cabecera |
| E-C3 | Peso 8 kg | Recargo por peso aplicado | Ignorar el peso |
| E-C4 | 19:00 (fuera de horario) | +50% y **no** consume envío incluido | Consumir cupo |
| E-C5 | Cotización de hace 20 min | 410 `COTIZACION_VENCIDA` | Cobrar precio viejo |
| E-C6 | Colonia no cubierta | 422 `ZONA_NO_CUBIERTA` + lista de espera | Permitir el pedido |
| E-C7 | Cambio de dirección después de cotizar | Se recotiza y se cobra diferencia | Cobrar de menos |

## 7. Pedidos (carrito, creación, estados)

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| O-C1 | Pedido normal de un negocio | Pedido `CREADO` con folio único | — |
| O-C2 | Carrito con 2 negocios | **Dos pedidos** con folios distintos | Un pedido mezclado |
| O-C3 | Doble clic en "pagar" | Un solo pedido y un solo cobro | Duplicar pedido o cobro |
| O-C4 | Sin pago | No pasa a `PREPARANDO` | Preparar sin cobrar |
| O-C5 | Saltar de `CREADO` a `ENTREGADO` | 409 `CONFLICTO_ESTADO` | Permitir el salto |
| O-C6 | Cancelar antes de preparar | `CANCELADO` + reembolso | Dejar el dinero retenido |
| O-C7 | Producto se agota mientras paga | 409 `SIN_STOCK` con alternativas | Vender sin stock |
| O-C8 | Programado para el día 2 del mes siguiente | Descuenta cupo de ese mes y avisa antes de pagar | Cobrar sin avisar |
| O-C9 | Cliente sin internet al confirmar | Nada se cobra; al volver, el carrito sigue | Pedido fantasma |

## 8. Pagos

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| G-C1 | Tarjeta aprobada | Pedido `PAGADO`, comisión calculada sobre producto | Cobrar comisión sobre el envío |
| G-C2 | Tarjeta rechazada | 402 `PAGO_RECHAZADO`, pedido sigue pendiente | Marcar pagado |
| G-C3 | Pasarela no responde | 502 `SERVICIO_EXTERNO`; se consulta estado antes de reintentar | Cobro doble |
| G-C4 | Efectivo con cliente nuevo | 403 `EFECTIVO_NO_PERMITIDO` | Dar efectivo a desconocidos |
| G-C5 | Efectivo con cliente confiable | Se cobra al entregar y se registra en el corte | Perder el registro |
| G-C6 | Cliente con efectivo no paga | Pedido `FALLIDO`, incidente, baja de calificación y retiro del beneficio | Dejar pasar sin consecuencia |
| G-C7 | Reembolso | Mismo medio, comprobante | Reembolsar dos veces |
| G-C8 | Corte mensual | Ventas − comisión = neto transferido, con CFDI | Números que no cuadran |

## 9. Entrega (OTP, evidencia, fallos)

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| F-C1 | OTP correcto | `ENTREGADO` con foto y coordenadas | — |
| F-C2 | OTP incorrecto 4 veces | Bloqueo y aviso a soporte | Permitir intentos ilimitados |
| F-C3 | Intentar entregar sin OTP | 409; no se puede cerrar | Cerrar sin código |
| F-C4 | Cliente ausente | `FALLIDO` con motivo tipificado y evidencia | Marcar entregado |
| F-C5 | Repartidor sin señal | La app guarda la ruta y sincroniza al volver | Perder la entrega |
| F-C6 | Repartidor intenta ver pedido ajeno | 404 | Filtrar dirección de otro |

## 10. Devoluciones

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| D-C1 | Cliente devuelve (lo lleva él) | Caso con folio, negocio revisa ≤48 h | Reembolso automático |
| D-C2 | Cliente pide que lo recojan | Se cotiza el viaje y **lo paga el cliente** | Cobrarlo al negocio |
| D-C3 | Producto llegó en mal estado | Traslado lo absorbe el negocio | Cobrarle al cliente |
| D-C4 | Fuera de plazo (5 días hábiles) | Se rechaza con motivo legal | Aceptar siempre |
| D-C5 | Perecedero abierto | No aplica retracto | Aceptar devolución de comida usada |

## 11. Campañas y cupones

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| C-C1 | Campaña activa | Precio con descuento visible | Aplicar fuera de fecha |
| C-C2 | Dos campañas sobre el mismo producto | Gana la de mayor prioridad | Sumar ambos descuentos |
| C-C3 | Cupón usado al máximo | 409 con "cupón agotado" | Reusar |
| C-C4 | Cupón de otro negocio | 403 | Aplicar cruzado |
| C-C5 | Paquete de temporada comprado | Se refleja en la suscripción y el banner | Cobrar dos veces |

## 12. Suscripción, comisión y liquidación

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| S-C1 | Plan gratis vence el mes de cortesía | Envío se cotiza desde el mes 2 | Seguir regalando envíos |
| S-C2 | Sube de plan a mitad de mes | Prorrateo configurado | Cobrar doble |
| S-C3 | No paga | `POR_VENCER` → `SUSPENDIDA` según plazo | Cortar sin avisar |
| S-C4 | Comisión de pedido cancelado | No se cobra | Cobrar sobre cancelados |
| S-C5 | Liquidación | Neto correcto y comprobante | Diferencia sin explicar |

## 13. API pública y sincronización con tu plataforma

| ID | Escenario | Qué se espera | Qué NO debe pasar |
|---|---|---|---|
| A-C1 | API key inválida | 401 | Acceso con clave de otro |
| A-C2 | Reintento de `POST /productos` | Sin duplicado (idempotencia) | Dos productos |
| A-C3 | Venta en P1 | P2 descuenta stock y registra | Descontar dos veces |
| A-C4 | Venta en P2 | P1 recibe aviso firmado | Aviso sin firma aceptado |
| A-C5 | Otro sistema caído | Reintentos y cola; no se pierde el evento | Perder la venta |
| A-C6 | Producto de P1 que no cumple el contrato | Rechazo con motivo por fila | Aceptar datos sucios |

## 14. Casos transversales (aplican a todas)

| ID | Escenario | Qué se espera |
|---|---|---|
| T-C1 | Internet caído a media operación | Nada a medias: o se completa o no se cobra |
| T-C2 | Doble clic en cualquier botón | Una sola operación |
| T-C3 | 1,000 registros en un listado | Paginación, sin caída |
| T-C4 | Móvil lento (3G) | La app carga en < 5 s; imágenes progresivas |
| T-C5 | Cambio de horario de verano / zona horaria | Fechas correctas en America/Mexico_City |
| T-C6 | Caracteres especiales y emojis en nombres | Se guardan y muestran bien |
| T-C7 | Usuario con dos perfiles (comprador y dueño) | Cambia de perfil sin mezclar datos |
| T-C8 | Sesión expirada a media compra | Se pide login y se retoma donde iba |

## 15. Cómo se registra el resultado

Plantilla por caso (en `docs/pruebas/` o en el issue del repo):

```
ID:            U-C4
Funcionalidad: Alta de usuario
Escenario:     Correo ya registrado
Esperado:      409 con mensaje de recuperación
Obtenido:      ...
Resultado:     OK / FALLA / BLOQUEADO
Evidencia:     captura o log (traceId)
Fecha / quién: 2026-12-10 / Abel
```

**Definición de "prueba OK":** se ejecutó, dio lo esperado, y existe evidencia (captura, log o
test automatizado). "Se ve bien" no es una prueba.

## 16. Qué se automatiza y qué se prueba a mano

| Se automatiza (CI) | Se prueba a mano |
|---|---|
| Contrato entre servicios | Flujo completo en un celular real |
| Aislamiento entre negocios | Entrega física con OTP |
| Máquina de estados | Cobro en efectivo y corte |
| Idempotencia de pagos | Alta de negocio real con sus fotos |
| Cotizador por bandas | Notificaciones en Gmail/Outlook/Hotmail |
| Errores y códigos (`ProblemDetail`) | Usabilidad del bot |

## 17. Orden de ejecución sugerido

1. Usuarios y login (sin eso no se prueba nada más).
2. Negocios y productos (sin catálogo no hay pedido).
3. Búsqueda y bot.
4. Cotización.
5. Pedido y pago.
6. Entrega con OTP.
7. Devoluciones.
8. Campañas.
9. Suscripción y liquidación.
10. API y sincronización.
11. Transversales (red, volumen, concurrencia).

---

## 🗣️ Comentarios del dueño

> «cada prueba con todo lo esperado… qué puede pasar, qué nos puede faltar… un documento con las pruebas por cada cosa»

## 🤖 Respuesta del agente (Hermes)

Este documento responde: matriz C1–C9 aplicada a 13 funcionalidades, casos transversales, plantilla de resultado y qué se automatiza.

## 📌 Pendientes para cerrar este documento

- [ ] Validar la matriz y agregar casos propios de Luvianos.
