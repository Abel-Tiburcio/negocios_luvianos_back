# 37 — Cómo están conectados los nodos (y cómo sabes quién se cayó)

> **Aclaración importante (04-12-2026):** en el diagrama, las cajas de la izquierda —**Cliente**,
> **Negocio** y **Tú (admin)**— **no son servidores**: son **personas** usando un celular o una
> computadora. Los únicos servidores son el **plano de control** y los **nodos** (§0 bis).

## 0. Quién es quién (personas vs máquinas)

| Caja del diagrama | Qué es realmente | Dónde está | Qué hace |
|---|---|---|---|
| **Cliente** | Una **persona** con el navegador o la PWA | Su celular / su casa | Busca, compra, califica |
| **Negocio** | Una **persona** (dueño o empleado) con el panel | Su local o su casa | Sube productos, ve pedidos |
| **Tú (admin)** | **Tú**, con el panel de administración | Donde estés | Nodos, dinero, soporte, campañas |
| **Cloudflare** | Servicio en la nube | Internet | Recibe el tráfico y lo manda por el túnel (TLS, WAF) |
| **Plano de control** | **Un servidor pequeño** (una VPS) | Nube | Login, buscador, índice del catálogo, panel de admin, métricas |
| **Nodo** | **Un servidor**: tu PC o una VPS | Casa o nube | Guarda los negocios **con su propia base** |

## 0 bis. Dónde vive la información de cada quien

| Información | Dónde vive | Por qué ahí |
|---|---|---|
| **Cuenta del cliente** (correo, teléfono, direcciones, nivel de confianza) | **Plano de control** | El cliente es **global**: compra en cualquier nodo, así que su identidad no puede estar en uno solo |
| **Productos y stock de un negocio** | **Nodo de ese negocio** | Es su verdad; nadie más la escribe |
| **Pedido de un cliente a un negocio** | **Nodo de ese negocio** (el pedido completo) + **copia de la cabecera** (folio, total, estado, fecha) en el plano de control | Para que "Mis pedidos" del cliente funcione **aunque ese nodo esté caído** |
| **Cuenta del negocio** (usuario, plan, suscripción) | **Plano de control** | Hay que saber a quién cobrarle y en qué nodo vive |
| **Métricas y estado de los nodos** | **Plano de control** | Aquí se decide qué se oculta y qué se muestra |
| **Imágenes** | Nodo del negocio + **miniatura y tarjeta replicadas** al almacenamiento central | Que el catálogo no se vea roto si el nodo se cae |
| **Respaldo de cada negocio** | Almacenamiento externo (B2/R2) | Para restaurar sin depender de la máquina |

## 0 ter. Cuántas máquinas necesitas en cada etapa (esto responde "¿el plano va en una VPS?")

**Sí: el plano de control es UNA VPS pequeña.** Pero no la necesitas desde el día 1:

| Etapa | Plano de control | Nodos | Costo mensual |
|---|---|---|---|
| **0. Sin clientes (ahora)** | **En tu PC, junto al nodo** | PC | **$0** (solo luz) |
| **1. Primer cliente que paga** | **Se muda a una VPS-1** (~$96–$180) para que la tienda esté siempre alcanzable | PC | ~$100–$180 |
| **2. Primer plan Pro** | Igual (VPS-1) | PC + **VPS-2** para ese negocio | ~$280–$360 |
| **3. Varios Pro** | Igual o una VPS un poco mayor | PC + 1–2 VPS | crece con el ingreso |

Por eso al inicio puedes tener **todo en tu PC**: no hay clientes que se quejen si se cae. Cuando
llegue el primer cliente de pago, lo que se muda a la nube es **el plano de control** (el buscador,
el login y el panel), **no** los negocios: esos se quedan en el nodo donde estén.

## 1. La idea en una frase

Hay **dos clases de máquina**: un **plano de control** pequeño en la nube (que siempre está arriba y es
lo único que ve el cliente) y los **nodos** (tu PC y las VPS) donde vive cada negocio con su propia
base. **Todas las conexiones salen del nodo hacia afuera**: nadie abre puertos, nadie se conecta "hacia
adentro" de tu casa.

## 2. Tabla de conexiones (quién habla con quién, por dónde y con qué)

| # | Origen → Destino | Protocolo | Autenticación | Cada cuánto | Si falla |
|---|---|---|---|---|---|
| 1 | Cliente → Cloudflare → **Plano de control** | HTTPS (443) | Sesión del usuario (JWT) | Cada clic | Se muestra error de red; el catálogo no carga |
| 2 | Negocio → Cloudflare → **Plano de control** (panel) | HTTPS | Sesión + permisos por negocio | Cada clic | No puede administrar su tienda |
| 3 | Admin (tú) → Cloudflare → **Plano de control** | HTTPS | Sesión + **2 pasos** | Cada clic | Sin panel de administración |
| 4 | **Nodo → Cloudflare** (túnel de salida) | HTTPS/WSS saliente | Token del túnel | Permanente | El nodo queda inalcanzable → se marca caído |
| 5 | **Plano de control → Nodo** (revalidar precio/stock) | HTTPS por el túnel | **mTLS** o token de nodo + HMAC | Cada confirmación de pedido | Se aborta la compra con aviso ("no pudimos confirmar, intenta de nuevo") |
| 6 | **Nodo → Plano de control** (eventos de catálogo/stock) | HTTPS + HMAC | Firma del nodo | Al cambiar algo (o cada 60 s si hay cola) | El índice queda atrasado; el nodo reintenta con **outbox** |
| 7 | **Nodo → Plano de control** (latido + métricas) | HTTPS | Token de nodo | **Cada 30 s** | A los **2 min** se marca `SIN_CONEXION` y se ocultan sus productos |
| 8 | **Nodo → Almacenamiento externo** (respaldos, imágenes) | HTTPS (S3) | Clave de escritura | Diario / al subir imagen | Se reintenta; alerta si pasan 24 h sin respaldo |
| 9 | Nodo → **GitHub** (versión/imagen a desplegar) | HTTPS | Token de despliegue | Al publicar | Se queda con la versión anterior (sin romperse) |
| 10 | Plano de control → **Correo transaccional** | HTTPS API | Clave del proveedor | Al evento | Se encola y se reintenta |

**Lo que nunca pasa:** un cliente no se conecta directo a tu PC, y tu PC no recibe conexiones entrantes.
Si alguien escanea tu módem, no encuentra nada.

## 3. Cómo se da de alta un nodo nuevo (paso a paso)

```
1. Tú creas el nodo en el panel:  "nodo casa" / "vps-1" / "vps-2"
2. El panel genera un TOKEN de registro de un solo uso (válido 1 hora)
3. En la máquina:  instalar el agente y pegando el token
4. El agente abre el TÚNEL de salida y se registra con su node_id
5. El panel lo marca ACTIVO y guarda: nombre, IP interna del túnel, versión, capacidad
6. Primer latido con métricas (disco, RAM, CPU, versión) → aparece en el panel
7. Se le asignan negocios (o se mudan desde otro nodo)
```

## 4. Cómo sabe el sistema a qué nodo mandar cada pedido

Tabla `nodo_negocio` en el plano de control:

```
nodo_negocio (negocio_id, nodo_id, desde, hasta, motivo)
```

- **Un negocio está en un solo nodo a la vez.** Si se muda, se cierra el registro anterior con fecha
  `hasta` y se abre el nuevo: queda el historial de la mudanza.
- El gateway lee esa tabla y manda la operación al nodo correcto.
- Si el negocio intenta operar desde otro nodo, se rechaza (evita datos duplicados).

## 5. Métricas: saber **quién** se cayó y **cuándo**

Cada latido guarda una fila. Con eso el panel arma el historial:

```
nodo_latido (nodo_id, momento, cpu_pct, ram_pct, disco_pct, latencia_ms,
             version, uptime_s, pedidos_pendientes)
nodo_caida  (nodo_id, inicio, fin, duracion_s, causa_probable)
```

### Lo que ves en el panel (por nodo)

| Métrica | Para qué te sirve |
|---|---|
| **Semáforo** (verde/amarillo/rojo) | Saber de un golpe si está bien |
| **Último latido** ("visto hace 12 s") | Distinguir caído de lento |
| **Uptime 24 h / 7 d / 30 d** | Saber si la PC es confiable o si te está fallando |
| **Historial de caídas** (inicio, fin, duración, causa) | Reclamarle a la luz, al internet o al VPS con datos |
| **CPU / RAM / disco** | Decidir cuándo abrir otro nodo **antes** de que se sature |
| **Latencia p95** | Si un nodo tarda, el cliente lo siente al pagar |
| **Versión desplegada** | Confirmar que la actualización llegó a ese nodo |
| **Negocios asignados** | Saber qué se cae si ese nodo se cae |
| **Último respaldo** | Si dice "hace 3 días", hay un problema |

### Alertas automáticas

| Regla | Aviso |
|---|---|
| **2 min sin latido** | Telegram + correo: "NODO CASA caído; 4 negocios ocultos" |
| Disco > 80 % | Telegram: "nodo X al 83 % de disco" |
| RAM > 85 % sostenido 10 min | Telegram |
| Latencia p95 > 2 s | Telegram (posible saturación) |
| Respaldo fallido o > 24 h sin respaldo | Telegram + correo |
| Nodo vuelve | Telegram: "NODO CASA recuperado; 4 negocios visibles otra vez" |

**Regla de oro de las alertas:** cada aviso dice **qué se cayó, cuántos negocios afecta y desde cuándo**.
Nada de "error en el sistema".

## 6. Estados de un nodo (y qué pasa con sus productos)

```
ACTIVO ──(30 s sin latido)──► DEGRADADO ──(2 min sin latido)──► SIN_CONEXION
   ▲                                                                    │
   └──────────────(latido + resincronización)───────────────────────────┘
```

| Estado | Productos en el buscador | Qué ve el cliente |
|---|---|---|
| `ACTIVO` | ✅ Visibles | Normal |
| `DEGRADADO` | ✅ Visibles (con aviso interno al admin) | Normal; el admin ve la alerta |
| `SIN_CONEXION` | ❌ **Ocultos** | No aparecen; si tenía la ficha abierta: *"esta tienda no está disponible en este momento"* |
| Recuperado | ✅ Vuelven solos al resincronizar | Normal |

Esto es lo que pediste: **si está apagado, no se muestra**; solo aparecen los que están disponibles.

## 7. Respaldos y restauración

| Qué | Dónde | Frecuencia | Prueba |
|---|---|---|---|
| Base del nodo | `pg_dump` → almacenamiento externo, cifrado | Diario (madrugada) | Restaurar una vez al mes en un entorno de prueba |
| Imágenes | Copia en almacenamiento externo | Al subir + reconciliación diaria | Verificar 10 al azar |
| Configuración y secretos | Cifrado, fuera del repositorio | Al cambiar | — |
| Plano de control | Instantánea diaria del VPS | Diario | Restaurar en 1 h |

Si se muere el disco de tu PC: se instala Linux de nuevo, se restaura el respaldo y **el negocio sigue
donde estaba** (la mudanza de nodo es el mismo procedimiento).

## 8. El punto débil: si se cae el **plano de control**

Es la pieza de la que dependen todos. Honestamente:

| Si se cae… | Efecto | Mitigación |
|---|---|---|
| El plano de control | **El buscador no funciona** (nadie encuentra productos) y no se pueden crear pedidos nuevos | Es pequeño y va en la VPS más confiable; instantánea diaria; reinicio automático; alerta externa (UptimeRobot) |
| Un nodo | Solo se afectan **sus** negocios | Es lo que ya describe este documento |
| Cloudflare | Todo inaccesible | Es improbable; aun así los datos están en los nodos y respaldados |

`[DECISIÓN FUTURA]`: cuando haya ingresos, el plano de control se puede duplicar (dos VPS pequeñas con
la misma imagen y la base replicada) para que no haya un solo punto de falla. Hoy no se justifica el
costo; se anota en la lista de "revisar después".

## 9. Checklist de lo que hay que construir

- [ ] Agente de nodo: registro con token, túnel, latido cada 30 s.
- [ ] Tabla `nodo` y `nodo_negocio` (con historial de mudanzas).
- [ ] Tabla `nodo_latido` y `nodo_caida`.
- [ ] Emisor de eventos con outbox y firma HMAC.
- [ ] Endpoint de revalidación en cada nodo (precio y stock).
- [ ] Regla de ocultamiento a los 2 minutos + resincronización al volver.
- [ ] Panel de nodos con semáforo, uptime, caídas, disco y versión.
- [ ] Alertas a Telegram y correo.
- [ ] Replicación de miniaturas al almacenamiento central.
- [ ] Procedimiento de mudanza de negocio entre nodos (exportar/importar).

## 🗣️ Comentario del dueño

> «Lo que quiero es que si esos nodos están apagados no se muestren, solo los que estén disponibles hasta
> que se recupere, pero tener algunas métricas para saber si se cayó la PC o una VPS. Y necesito saber
> cómo sería el flujo, cómo estarían todas conectadas.»

## 🤖 Respuesta

- **Ocultar nodos apagados:** hecho (§6): a los 2 minutos sin latido, sus productos salen del buscador y
  vuelven solos al reconectar.
- **Métricas:** §5 con semáforo, último latido, uptime, historial de caídas, disco/RAM/CPU, versión y
  último respaldo; más alertas a Telegram y correo que dicen **qué se cayó y a cuántos negocios afecta**.
- **Flujo y conexiones:** §2 (tabla de las 10 conexiones) y el diagrama
  `docs/diagramas/conectividad-nodos.html`.

**Estado: ✅ CERRADO** (visto bueno final pendiente).
