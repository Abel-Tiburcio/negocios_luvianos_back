# 78 — Pantallas de la app `reparto` (quien entrega)

**Estado:** 🟡 borrador para revisión del dueño (22-12-2026) · **Base:** `dev` en `7254f7c` · **Va después de:** `docs/75` (acceso), `docs/76` (`cliente`) y `docs/77` (`negocios`)

> **Para qué sirve.** Describe cada pantalla que ve **el repartidor**, con la misma ficha que `docs/76` y `docs/77`:
> qué muestra, qué datos usa, qué llamada hace al back, qué mensajes ve y a dónde lleva. Solo documentos: no se
> programa nada hasta que lo apruebes.
>
> **Estado del back:** de todo lo que hace esta app, hoy solo existe el **acceso** (`identidad`). Alta de repartidor,
> viajes, recolección, entrega, cobro y corte **no existen** (`envios`, `pedidos` y `pagos` no se han construido).
> Lo que no existe va marcado ❌.

---

## 0. Glosario de esta parte

| Palabra | Qué es |
|---|---|
| **Repartidor** | Persona que lleva el pedido del negocio al cliente. Es **de la plataforma**, no de un negocio (`docs/46` §9). |
| **Viaje** | Un traslado. En el MVP **un pedido = un viaje**; agrupar varios pedidos en un viaje es de la fase 2 (`docs/08` §5). |
| **Código de recolección** | El que el negocio le da al repartidor al entregarle el pedido (`docs/13` Fase 3). |
| **Código de entrega (OTP)** | El de **5 dígitos** que le llega al cliente por correo y que el repartidor le pide al entregar (`docs/08` §6, decisión 214). |
| **Evidencia** | La foto, hora y ubicación que el repartidor sube como prueba de la entrega. |
| **Corte de caja** | El resumen del efectivo que el repartidor cobró y debe entregar (`docs/09` §10). |
| **Hoja de ruta** | La pantalla con origen, destino, ruta e instrucciones de un viaje (`docs/08` §7 bis). |

---

## 1. Recorrido del repartidor, en la app

```
 [Cuenta creada] ─► R1 Quiero repartir ─► R2 Estado de mi solicitud (el admin aprueba)
                                                │
                                                ▼
   R3 Mis viajes ─► R4 Detalle del viaje ─► R5 Hoja de ruta (ir al negocio)
        │                                        │
        │                                        ▼
        │                              R6 Recoger el pedido (código del negocio)
        │                                        ▼
        │                              R7 Entregar (código del cliente + foto)
        │                                        │                 └─► R8 No pude entregar
        │                                        ▼
        ├─► R9 Efectivo y corte de caja      R3 (siguiente viaje)
        ├─► R10 Mis ganancias
        └─► R11 Mi perfil y mi vehículo
```

| Pieza | Qué es | Dónde vive | Qué hace |
|---|---|---|---|
| **Persona** | El repartidor, en su celular | Su dispositivo | Recoge, entrega y cobra |
| **App `reparto`** | Pantallas de la PWA (Angular) | El navegador | Muestra todo y llama al back; guarda la ruta para usarla sin señal |
| **`identidad`** | Servicio del back, 🛠️ ya existe | Tu PC | Acceso y rol `repartidor` |
| **`envios`** | Servicio del back, ❌ no existe | Tu PC | Viajes, zonas, vehículo, evidencia |
| **`pedidos`, `pagos`** | Servicios del back, ❌ no existen | Tu PC | Estado del pedido, código de entrega, cobro y corte |

---

## 2. Reglas que ya están decididas y aplican a toda la app

| Regla | Fuente |
|---|---|
| El repartidor es **de la plataforma**; el negocio no lo administra ni lo ve | `docs/46` §9 |
| **Asignación manual por el admin** en el MVP; automática en la fase 2 | `docs/08` §5 |
| **Un pedido = un viaje** en el MVP | `docs/08` §5 |
| El pedido pasa a `LISTO` cuando el negocio avisa (decisión 217); **recién entonces** se le asigna repartidor (`LISTO → ASIGNADO`) | decisión 217 |
| `ASIGNADO → EN_RUTA` lo marca el repartidor; `EN_RUTA → ENTREGADO` el repartidor **con el código del cliente** | `docs/06` §5 |
| El código de entrega tiene **5 dígitos**, caduca a los **15 min**, se regenera **hasta 3 veces** y se bloquea al **4.º** intento fallido | `docs/08` §6, decisión 214 |
| Sin el código correcto el sistema **no deja** marcar `ENTREGADO`; soporte puede cerrar sin código solo con foto, motivo y auditoría | `docs/08` §6 |
| El repartidor ve la **dirección del cliente solo del pedido asignado**; todo eso **caduca** al marcar entregado | `docs/08` §7 bis, `docs/46` §9 |
| **No** ve cuánto pagó el cliente ni cuánto ganó el negocio, ni pedidos de otros, ni datos de otros repartidores | `docs/46` §9 |
| La ruta se **guarda antes de salir**, porque en Luvianos la cobertura es irregular | `docs/08` §7 bis |
| Cada fallo de entrega queda en `evento_envio` con **motivo de una lista**, no texto libre | `docs/08` §8 |
| Alta: nombre, correo, teléfono, INE, licencia, vehículo y CLABE; los verifica el admin. **Carta responsiva:** pendiente con el abogado | `docs/41` §2.4 |

---

## 3. Pantallas

### R1 — Quiero repartir

```
┌──────────────────────────────────────┐
│  Quiero repartir                     │
│  INE (número)         [____________] │
│  Licencia vigente     [____________] │
│  Vehículo  [Moto ▾]  Placas [______] │
│  Capacidad (kg)       [____________] │
│  CLABE para tu pago   [____________] │
│  Contacto de emergencia (opcional)   │
│  ☐ Acepto las condiciones            │
│         [ Enviar solicitud ]         │
└──────────────────────────────────────┘
```

| Campo | Regla |
|---|---|
| INE, licencia, vehículo, placas, capacidad | Obligatorios; los verifica el admin a mano en el MVP (`docs/41` §2.4) |
| CLABE | Obligatoria para que se le pague |
| Foto del vehículo | Recomendada, **no** obligatoria en el MVP |
| Carta responsiva | 🟡 Pendiente con el abogado; no se pide hasta que exista el texto |

**Llamada:** ❌ `POST /v1/repartidores` (no existe; `envios` no se ha construido).
**Errores propuestos:** «Revisa el número de tu licencia» · «La CLABE debe tener 18 dígitos» (textos propuestos).
**Lleva a:** R2. Se llega desde la tarjeta «Repartir» de **S1** (`docs/75` §4.7).

### R2 — Estado de mi solicitud

| Estado | Qué ve el repartidor |
|---|---|
| Pendiente | «Estamos revisando tus documentos» |
| Aprobado | «Ya puedes recibir viajes» → R3 |
| Rechazado | El **motivo** que escribió el admin y cómo corregirlo |

**Llamada:** ❌ `GET /v1/repartidores/yo/solicitud` (no existe).

### R3 — Mis viajes

| Bloque | Qué muestra |
|---|---|
| Disponible | Un interruptor «Estoy disponible / No disponible» para que el admin sepa a quién asignar 🟡 ver **R2** en §5 |
| Por recoger | Viajes asignados: negocio de origen, hora y ventana de entrega |
| En curso | El viaje que ya recogió |
| Hechos hoy | Cuántos y cuánto efectivo lleva |

**Llamada:** ❌ `GET /v1/repartidores/yo/viajes` (no existe).
**Regla:** solo ve **sus** viajes; no puede elegir pedidos (`docs/46` §9). Si `docs/08` §5 tiene razón, puede **aceptar o rechazar** un viaje (ver **R1** en §5).

### R4 — Detalle del viaje

| Dato | Se muestra desde |
|---|---|
| Negocio de origen, productos, peso, instrucciones (frágil, refrigerado, «no tocar el timbre») | La asignación |
| Dirección del cliente, referencia escrita y teléfono con botón de llamada | **Solo cuando el pedido está asignado** (`docs/08` §7 bis) |
| Cuánto cobrar, si es efectivo al recibir | Solo si el pedido se paga en efectivo (decisión 215) |
| **No** muestra | Lo que pagó el cliente ni lo que gana el negocio |

**Llamada:** ❌ `GET /v1/viajes/{id}` (no existe).
**Lleva a:** R5.

### R5 — Hoja de ruta

Pantalla de navegación con origen (nombre y pin del negocio), destino (pin y referencia del cliente), ruta sugerida con distancia y tiempo, e instrucciones.

| Detalle | Regla |
|---|---|
| Sin señal | La PWA **guarda la ruta antes de salir** (`docs/08` §7 bis) |
| Botón «Llegué» | Registra la hora y la ubicación del repartidor en ese momento |

**Llamada:** ❌ `POST /v1/viajes/{id}/llegada` (no existe).
**Lleva a:** R6 (en el negocio) o R7 (con el cliente).

### R6 — Recoger el pedido

```
┌──────────────────────────────────────┐
│  Recoger en Florería La Rosa         │
│  Pide el código al negocio           │
│  Código de recolección  [_ _ _ _ _]  │
│       [ Confirmar recolección ]      │
└──────────────────────────────────────┘
```

**Qué pasa:** el repartidor escribe el código que le da el negocio. Al confirmar, `ASIGNADO → EN_RUTA` y **se genera el código de entrega** que le llega al cliente por correo (`docs/08` §6).
**Llamada:** ❌ `POST /v1/viajes/{id}/recoleccion` (no existe).
**Errores propuestos:** «Ese código no es correcto» · «Llevas 3 intentos; pide ayuda a soporte» (textos propuestos; el límite exacto de la **recolección** no está en ningún documento, ver **R3** en §5).

### R7 — Entregar

```
┌──────────────────────────────────────┐
│  Entregar a Ana                      │
│  Pide el código al cliente           │
│  Código de entrega      [_ _ _ _ _]  │
│  Foto de la entrega     [ 📷 ]       │
│  Cobrado en efectivo    $ [_______]  │
│          [ Confirmar entrega ]       │
└──────────────────────────────────────┘
```

| Campo | Regla |
|---|---|
| Código de entrega | Obligatorio; sin él **no se puede** marcar `ENTREGADO` (`docs/08` §6) |
| Foto | Ver **R4** en §5: los documentos no coinciden sobre cuándo es obligatoria |
| Efectivo cobrado | Solo si el pedido es de efectivo al recibir; se registra monto, cambio y folio (`docs/09` §10) |

**Llamada:** ❌ `POST /v1/viajes/{id}/entrega` (no existe).
**Errores propuestos:** «Código incorrecto. Te quedan {n} intentos» · «Código vencido: pídele al cliente que genere otro» (textos propuestos; son los datos de `docs/08` §6).
**Lleva a:** R3. Al entregar, la dirección y el teléfono del cliente **dejan de verse**.

### R8 — No pude entregar

El repartidor elige un **motivo de la lista** (no texto libre) y sube evidencia: foto, hora y ubicación.

| Motivo (`docs/08` §8) | Qué hace el sistema | Quién paga |
|---|---|---|
| Cliente no está | Reintento en la misma ventana o la siguiente | Cliente o negocio según política |
| Dirección incorrecta | Se contacta al cliente; si no responde, `FALLIDO` | Cliente |
| Cliente rechaza sin motivo válido | Se devuelve al negocio | Cliente |
| Producto en mal estado | Se devuelve y se reembolsa | Negocio |
| No pude acceder (calle cerrada) | Se contacta; si falla, `FALLIDO` con evidencia | Plataforma |

**Llamada:** ❌ `POST /v1/viajes/{id}/fallo` (no existe).
**Lleva a:** R3.

### R9 — Efectivo y corte de caja

| Bloque | Qué muestra |
|---|---|
| Hoy | Cobrado en efectivo, comisión de la plataforma, monto a liquidar |
| Efectivo en mano | Lo que el repartidor lleva encima, con el **tope** de efectivo (`docs/09` §1: el repartidor «no lleva más de $X») |
| Diferencia | Faltante o sobrante, con motivo; **nunca se ajusta en silencio** (`docs/09` §10) |
| Comprobantes | El corte de cada día |

**Llamada:** ❌ `GET /v1/repartidores/yo/corte` (no existe; `pagos` no se ha construido).
**Nota:** este bloque **solo existe si hay efectivo**. Con la decisión 215 el efectivo al recibir es para quien se lo ganó (nivel «Confiable», tope $300); un cliente nuevo paga por transferencia, así que hay días con $0 en efectivo.

### R10 — Mis ganancias

| Bloque | Qué muestra |
|---|---|
| Viajes hechos | Cuántos en la semana y en el mes |
| Lo que ganó | Por viaje y total |
| Pagos recibidos | Cuándo se le depositó (a su CLABE) y el comprobante |

**Llamada:** ❌ `GET /v1/repartidores/yo/ganancias` (no existe).
**Pendiente:** cuánto gana el repartidor y cómo se le paga **no está fijado** en ningún documento: ver **R5** en §5. Esta pantalla queda como esqueleto hasta que lo decidas.

### R11 — Mi perfil y mi vehículo

| Bloque | Qué se edita |
|---|---|
| Mis datos | Los de `docs/75` S2 (nombre, correo, teléfono) |
| Vehículo | Tipo, placas, capacidad. **Cambiarlo vuelve a pedir revisión del admin** (propuesta mía, no está escrita) |
| CLABE | Cambiarla es una operación sensible y se **audita** (`AGENTS.md`) |
| Contacto de emergencia | Opcional |
| Sesiones | Las de `docs/75` S3 |

**Llamadas:** ✅ `GET /v1/usuarios/yo` y la sesión ya existen en `identidad`; ❌ vehículo y CLABE (`envios` y `pagos`).

---

## 4. Lo que no cuadra con otros documentos

| # | Qué dice cada documento | Efecto |
|---|---|---|
| **R-A** | `docs/46` §9 dice que el repartidor **«no cobra, el pedido ya está pagado»**, pero `docs/08` y `docs/09` §10 tienen **efectivo y corte de caja del repartidor** | La decisión 215 permite efectivo al recibir, así que el repartidor **sí cobra** a algunos clientes. Hay que corregir `docs/46` |
| **R-B** | `docs/08` §5 dice que el repartidor **acepta o rechaza** en la app; `docs/46` §9 dice que **no elige pedidos, se le asignan** | Son compatibles si «aceptar» es confirmar lo que ya se le asignó, pero hay que decirlo |
| **R-C** | `docs/46` §9: evidencia **solo si el pedido es de $500 o más**; `docs/08` §7 bis: «**OTP + foto**» siempre; `docs/13` Fase 3: evidencia **opcional** | Tres reglas distintas para la misma foto |

---

## 5. Preguntas para el dueño

| # | Pregunta | Opciones | Mi recomendación | Por qué |
|---|---|---|---|---|
| **R1** | ¿El repartidor puede **rechazar** un viaje que le asignaron? | a) No, solo confirmar · b) Sí, y el admin reasigna | **b) Sí** | `docs/08` §5 ya lo prevé; con pocos repartidores uno enfermo o sin moto no debería quedar atorado con el pedido |
| **R2** | ¿Hay un interruptor «disponible / no disponible»? | a) Sí · b) No, el admin sabe quién trabaja | **a) Sí** | La asignación es manual y el admin necesita saber a quién llamar sin preguntar uno por uno |
| **R3** | ¿Cuántos intentos tiene el repartidor para el **código de recolección**? | a) 3, como el de entrega · b) Sin límite | **a) 3** | El de entrega ya tiene ese límite; mantener la misma regla evita dos reglas distintas que recordar |
| **R4** | ¿Cuándo es obligatoria la **foto de entrega**? | a) Siempre · b) Solo pedidos de $500 o más · c) Opcional | **a) Siempre** | Es el comprobante más barato para una disputa y casi no cuesta tiempo; solo exigirla por monto deja sin prueba a los pedidos chicos, que son la mayoría en Luvianos |
| **R5** | ¿Cuánto gana el repartidor y cómo se le paga? | a) Una tarifa fija por viaje · b) Un porcentaje del envío · c) Lo decides después de las 20 entregas de prueba | **c) Después de las entregas de prueba** | `docs/08` §10 ya pide 20 entregas cronometradas antes de fijar tarifas; fijarla hoy sería inventar el número |
| **R6** | ¿Qué modelo de repartidor se usa al arrancar? | a) Propio (empleado) · b) Socio · c) Subcontratado · d) Reparto a cargo del negocio al inicio | **d)** al inicio | `docs/08` §9 lo recomienda por el riesgo laboral (reforma de plataformas digitales); no construir la operación propia hasta tener volumen. **Es una decisión legal; hay que revisarla con el abogado** |

---

## 6. Qué sigue

1. Contestas **R1 a R6**.
2. Registro las respuestas como decisiones **223 en adelante** en `docs/14`, y corrijo `docs/46` §9 (R-A, R-B y R-C).
3. Después: las pantallas de la app **`admin`**, con la misma ficha.
4. Más adelante, la auditoría de coherencia de los documentos y el plan maestro.
