# 94 — Qué se espera de las pruebas: `catalogo` paso 7, reservas de stock

**Estado:** ✅ Construido y aprobado el 25-12-2026 (1433 pruebas; 2 rondas de revisión independiente) · 🟡 Escrito antes de programar (`AGENTS.md` 11.1); las decisiones 🟡 de §3 las aprueba el dueño · **Base:** `docs/84` §5.4 y §6 (R8 a R10, C15 a C18), decisiones 263 y 276, `docs/92` (RP2, RP6, PE23)

## 1. Qué entra y qué no

Entra: la tabla `reserva_stock` (V7, con RLS), las cuatro llamadas **internas** que usará `pedidos` (`reservar`, `consumir`, `liberar` y leer un artículo), la caducidad automática a los 15 minutos y la validación del **token de servicio** que las protege.

No entra: crear tokens de servicio (eso es `identidad`, se hace aparte, 🟡 decisión 1), el pedido mismo (`pedidos`), reintentos o colas entre servicios, ni mostrar reservas a ningún usuario del front. Las rutas `/interno/**` no se publican por el gateway.

Las llamadas internas **no usan** el usuario del comprador: las hace un servicio. Por eso no hay `negocio_id` en el token y la base necesita un modo propio de acceso para ellas (`servicio_activo()`, análogo a `admin_activo()`), que la guardia de arranque también verifica.

## 2. Casos

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| RV1 | Un artículo `ACTIVO` con stock 5, de un negocio `ACTIVO` | `pedidos` reserva 2 con su token de servicio | **201**; `stock_reservado` pasa a 2, `stock` sigue en 5; la respuesta trae el id de reserva, `expira_en` (ahora + 15 min) y estado `ACTIVA`; queda auditado con el `pedido_id` y quién llamó |
| RV2 | Un pedido con 3 artículos (de **un mismo** negocio) | Reserva los 3 en una sola llamada | Todo o nada: si uno no alcanza, **409** `STOCK_INSUFICIENTE` indicando cuál, y **ninguno** de los 3 queda reservado (R8) |
| RV3 | Un artículo con 5 unidades y 3 ya reservadas | Se reservan 3 más | **409** `STOCK_INSUFICIENTE`; lo disponible es `stock − stock_reservado`, no `stock` (R8, C15) |
| RV4 | La misma llamada con el mismo `pedido_id` y el mismo cuerpo, 10 veces a la vez | Se envían | **Una sola** reserva y un solo descuento; todas devuelven la misma reserva (R10, C17) |
| RV5 | El mismo `pedido_id` con un cuerpo distinto (otra cantidad u otro artículo) mientras la reserva existe | Se envía | **409** `RESERVA_EN_CONFLICTO`; no se cambia nada |
| RV6 | `[Abuso]` Un artículo con una sola unidad y 20 reservas simultáneas de pedidos distintos | Corren a la vez | **Exactamente una** gana (201) y 19 dan 409; `stock_reservado` termina en 1; nunca hay sobreventa (R8, C18); sin 500 ni deadlock |
| RV7 | `[Abuso]` Dos pedidos reservan a la vez los mismos 2 artículos en orden distinto | Corren juntas, repetido 50 veces | Sin deadlock ni 500: o ganan ambos (si alcanza) o gana uno y el otro da 409 |
| RV8 | Un artículo de un negocio `SUSPENDIDO`, `EN_REVISION` o `BORRADOR`, o de un producto que no está `ACTIVO`, o un artículo no `ACTIVO` | Se reserva | **409** `ARTICULO_NO_DISPONIBLE`; no se reserva nada; el motivo no revela datos internos |
| RV9 | `[Abuso]` Cantidad 0, negativa, decimal, mayor a 10,000, lista vacía, más de 50 renglones, el mismo artículo repetido, artículos de **dos negocios** distintos, ids que no existen o con formato inválido | Se reserva | **400** (o **404** para un id que no existe, igual que uno de otro negocio); sin 500; sin eco del valor; no se reserva nada |
| RV10 | Una reserva `ACTIVA` | Pasan 15 minutos | La caducidad la pasa a `LIBERADA` y las unidades vuelven a estar disponibles en el siguiente ciclo (R9, C16); queda auditado como caducada |
| RV11 | Una reserva ya vencida (pasó `expira_en`) que la caducidad aún no procesó | `pedidos` intenta consumirla | **409** `RESERVA_VENCIDA`; no se descuenta stock (la hora manda, no el reloj de la tarea) |
| RV12 | Una reserva `ACTIVA` vigente | Se consume | **200**; `stock` baja lo reservado, `stock_reservado` baja lo mismo, estado `CONSUMIDA`; si el stock queda en 0 en todos los artículos del producto, el producto pasa a `AGOTADO` (como hoy) y queda auditado |
| RV13 | La misma reserva | Se consume 10 veces a la vez | Se descuenta **una sola vez**; todas las llamadas devuelven 200 con el mismo resultado (R10) |
| RV14 | Una reserva `CONSUMIDA` | Se libera | **409** `RESERVA_CONSUMIDA`; el stock no se toca (un pedido pagado no se destruye) |
| RV15 | Una reserva `LIBERADA` (a mano o por caducidad) | Se consume | **409** `RESERVA_LIBERADA` (el pedido debe decidir qué hacer); el stock no se toca |
| RV16 | Una reserva `ACTIVA` | Se libera, 10 veces a la vez | Libera **una sola vez**; el resto 200 con el mismo resultado; `stock_reservado` nunca baja de 0 |
| RV17 | `[Abuso]` Una reserva que no existe, o el id con formato inválido | Se consume o se libera | **404**; sin 500 |
| RV18 | `[Abuso]` Un usuario normal (cliente, dueño, empleado, admin) con token válido, un token **de servicio vencido**, uno con firma o `kid` ajeno, uno con otra audiencia, uno sin token | Llama a cualquier `/interno/**` | **401** o **403**, siempre el mismo cuerpo, sin decir cuál fue la causa; no se toca ningún dato |
| RV19 | Un token de servicio válido pero de **otro servicio** que no es `pedidos` | Llama a reservar, consumir o liberar | **403**; (🟡 decisión 2: el servicio que llama va en el token y se anota en la auditoría) |
| RV20 | Un token de servicio válido | Pide un artículo con `GET /interno/articulos/{id}` | **200** con precio vigente, moneda, nombre, estado, `negocio_id`, unidad y stock disponible; **nunca** el costo (privado, decisión 221); un id inexistente da **404** |
| RV21 | `[Abuso]` Las rutas `/interno/**` | Se llaman por el camino público (`/v1/...`) o con mayúsculas, barra final, `;x=1`, `%2e` o doble barra | Nunca ejecutan la operación sin credencial de servicio; no aparecen en el índice público ni en la documentación pública |
| RV22 | El negocio del artículo pasa a `SUSPENDIDO` con una reserva `ACTIVA` | `pedidos` la consume o la libera | Se **permite** consumir y liberar (los pedidos en curso se terminan, `docs/84` §5); **no** se permite reservar de nuevo (RV8) |
| RV23 | `[Abuso]` El rol de la aplicación (sin BYPASSRLS) | Intenta leer o escribir `reserva_stock` sin el modo de servicio, o como dueño de otro negocio | La base lo impide (RLS forzado, sin filas ni escrituras); la guardia de arranque **se niega a arrancar** si falta la política, el trigger o el índice de `reserva_stock`, o si la función `servicio_activo()` cambió |
| RV24 | Una reserva en cualquier estado | Se intenta borrar o editar con el rol de la app (no por la API) | **Prohibido**: las reservas no se borran ni se reescriben, solo cambian de estado (como la auditoría); se prueba por SQL |
| RV25 | La reserva y la auditoría | Algo falla a la mitad (por ejemplo la auditoría) | Todo en una transacción: no queda una reserva sin su auditoría ni stock descontado a medias (R8) |
| RV26 | La búsqueda pública de `docs/93` | Un artículo con stock 5 y 5 reservados | **No** sale como disponible (`stock > stock_reservado`); al liberar la reserva vuelve a salir; la reserva no cambia el estado `ACTIVO` del producto (la duda del parpadeo de `docs/93` queda documentada) |
| RV27 | `[Abuso]` La caducidad con muchas reservas vencidas a la vez (por ejemplo 5,000) y otra instancia corriendo igual | Se ejecuta | Procesa por lotes, no se pisa con otra instancia (no libera dos veces ni deja `stock_reservado` negativo); una falla en una reserva no detiene las demás; no registra datos sensibles |

## 3. Decisiones 🟡 (recomendación mía; el dueño las confirma al final)

1. **Quién crea los tokens de servicio.** `catalogo` solo **valida** (RS256 por el JWKS de `identidad`, claim `tipo=servicio`, audiencia `catalogo`, `sub` = el servicio que llama). Crear los tokens es un cambio aparte de `identidad` (paso 7b); mientras no exista, las pruebas generan tokens con la llave de pruebas, igual que ya se hace con los de usuario. Recomiendo así para no mezclar dos servicios en un solo paso.
2. **Qué servicio puede hacer qué.** `reservar`, `consumir`, `liberar` y leer artículos: solo `pedidos`. Leer artículos también lo podrán hacer `envios` y `pagos` más adelante, cuando existan (se amplía la lista, no la regla).
3. **Cuánto dura la reserva.** `docs/84` dice 15 minutos y `docs/92` (RP6) habla de 30 minutos para el pedido. Recomiendo que la reserva dure **15 minutos por defecto**, que `pedidos` pueda pedir hasta **30** (`minutos` opcional, tope configurable) y que, si un pago se tarda más, `pedidos` vuelva a reservar (RV15) en lugar de que `catalogo` guarde unidades sin pago.
4. **La caducidad corre cada minuto** (configurable) y la hora de `expira_en` manda sobre el reloj de la tarea (RV11): el `stock_reservado` puede tardar hasta un minuto en bajar, pero nunca se consume una reserva vencida.
5. **Un pedido, un negocio.** Una reserva solo acepta artículos de un negocio (RV9), porque `pedidos` crea un pedido por negocio (`docs/92`). Si algún día se necesita un carrito multi-negocio, es otra decisión.
6. **Cantidades enteras.** El stock del artículo es entero (`integer`); la venta por peso (KG) no se resuelve aquí. Una cantidad decimal da 400 (RV9).

## 4. Qué se debe poder demostrar al terminar

Pruebas de API con base real (RLS, rol sin BYPASSRLS) para RV1 a RV27; pruebas de concurrencia reales (RV4, RV6, RV7, RV13, RV16); prueba SQL de que el rol de la app no puede borrar ni reescribir reservas (RV24); la guardia con casos de política, trigger e índice faltantes o cambiados (RV23); caducidad por lotes con reloj controlado (RV10, RV27). El revisor corre mutaciones propias sobre cada regla (sobre todo `stock > reservado`, el orden de bloqueo de filas, la idempotencia, la hora de vencimiento y el control de quién llama).
