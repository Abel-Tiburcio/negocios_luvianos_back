# 48 — Pantalla de precios: todo configurable, nada en el código

> Pedido del dueño (05-12-2026): *"aquí lo que quiero es que lo pueda configurar yo los precios, es decir,
> tener precios pero que se pueda configurar con una pantalla."*
>
> **Regla base:** ningún precio vive en el código. Todos viven en la tabla `configuracion` (versionada) y se
> editan desde **una pantalla** del panel de administración.

---

## 1. Qué se configura desde la pantalla (lista completa)

| Grupo | Qué se configura | Ejemplo |
|---|---|---|
| **Planes** | Precio de lista de cada plan, comisión %, límites (productos, unidades, imágenes, envíos incluidos, mensajes de bot) | Básico $125 + 4 % · 40 productos · 500 unidades |
| **Prepago** | Descuento por 6 y 12 meses, y el % de lista que se sube para financiarlo | −10 % / −20 % · lista +25 % |
| **Bandas de envío** | Radio de cada banda (A–D), tarifa base y $/km extra | A: 0–3 km $35 · B: 3–8 km $45 + $4/km |
| **Recargos** | Fuera de horario, peso extra, tipo de vehículo | +50 % fuera de horario · +$5 por kg arriba de 5 |
| **Descuentos** | Dirección completa (foto + entre calles + referencia), "aprovecha el viaje" | $50 → $35 · viaje compartido $30 → $20 |
| **Fletes** | Base y $/km por vehículo, comisión del transportista | Auto $120 + $9/km · comisión 12–15 % |
| **Eventos y campañas** | Precio de evento por artículo (lo carga el negocio), paquete de temporada | Navidad: +8 % en pavo |
| **Umbrales de confianza** | Montos que desbloquean efectivo ($1,500 / $5,000 / $15,000) y topes | Efectivo hasta $300 en nivel 1 |
| **Límites de seguridad** | Intentos de login, minutos de bloqueo, captcha, vigencia del código de acceso | 5 intentos → 15 min |
| **Costos internos** | Gasolina $/litro, rendimiento km/l, tarifa de tu hora | $25/l · 35 km/l · $100/h |
| **Bot** | Cupo por plan, cupo diario del cliente, umbral de alerta (% del plan) | 200 msgs · 10/día · alerta al 5 % |

## 2. Cómo se ve la pantalla

```
ADMIN → Precios                                        [ Guardar cambios ]
───────────────────────────────────────────────────────────────────────────
BANDAS DE ENVÍO                                        (vigente hoy)
  Banda A   radio [ 3 ] km   base [ $35 ]   extra [ $0 ] /km
  Banda B   radio [ 8 ] km   base [ $45 ]   extra [ $4 ] /km
  Banda C   radio [ 15 ] km  base [ $60 ]   extra [ $5 ] /km
  Banda D   radio [ 25 ] km  base [ $80 ]   extra [ $6 ] /km

RECARGOS
  Fuera de horario   [ 50 ] %
  Peso extra         [ $5 ] por kg arriba de [ 5 ] kg

PLANES
  Básico   lista [ $125 ]  comisión [ 4 ] %   productos [ 40 ]  unidades [ 500 ]
  Negocio  lista [ $375 ]  comisión [ 2 ] %   productos [ 100 ] unidades [ 1500 ]

APLICAR DESDE   ( ) Al guardar   (•) El [ 01/01/2027 ]
MOTIVO          [ ______________________________ ]  ← obligatorio

IMPACTO ESTIMADO
  Un envío de 10 km pasará de $83.10 a $90.00  (+8.3 %)
  Un negocio Básico con $4,800 de ventas: pagará $292 → $310
───────────────────────────────────────────────────────────────────────────
```

## 3. Reglas de la pantalla (para que configurar no rompa nada)

| # | Regla |
|---|---|
| 1 | **Nada se guarda sin motivo**: queda quién, cuándo y por qué |
| 2 | **Vigencia**: el cambio aplica "al guardar" o en una fecha; nunca hacia atrás |
| 3 | **Historial completo**: cada cambio crea una **versión** y se puede ver el valor anterior y volver a él |
| 4 | **Impacto antes de guardar**: la pantalla muestra cuánto cambia un ejemplo real |
| 5 | **Los pedidos ya creados no cambian**: el precio del pedido está **congelado** al crearse |
| 6 | **Validaciones duras**: nada negativo · comisión máxima 30 % · base ≥ costo declarado · si el margen queda negativo, **avisa y pide confirmación con motivo** |
| 7 | **Solo el admin** edita precios de plataforma; el negocio solo edita **sus** precios de producto y de evento |
| 8 | **Todo cambio de precio se anuncia a los negocios** con 30 días (doc 07 §21) |
| 9 | Si se cambia un precio con negocios activos, aparece: *"esta configuración afecta a 12 negocios"* |

## 4. Lo que NO se configura desde la pantalla

| No | Por qué |
|---|---|
| Las **fórmulas** (base + km × precio + recargos) | Son lógica, van en el código |
| Las **reglas de negocio** (no sobreventa, reserva 15 min) | Son garantías, no precios |
| El **esquema de la base de datos** | Va en migraciones |
| Los **planes existentes** (cuántos hay: Gratis/Básico/Negocio/Pro) | Se agrega uno nuevo con código + migración |

## 5. Tabla `configuracion` (versión con historial)

```
configuracion (
  id, clave, valor jsonb, tipo, alcance (GLOBAL|PLAN|NEGOCIO|ZONA), alcance_id,
  vigente_desde, vigente_hasta, version, es_actual,
  creado_por, motivo, creado_en
)
```

Cada fila es una **versión**. La vigente es la que tiene `es_actual = true`. Cambiar un precio = cerrar la
versión anterior (`vigente_hasta`) y crear una nueva. Así se puede reconstruir **cualquier** precio de
cualquier fecha.

## 6. Quién puede tocar qué

| Precio | Admin | Dueño del negocio | Empleado |
|---|---|---|---|
| Planes, comisiones, bandas, recargos, fletes | ✅ | ❌ | ❌ |
| Precios de producto del negocio | 👁 | ✅ (según su plan) | ⚠️ solo si tiene `precio.editar` |
| Precio de evento por artículo | 👁 | ✅ | ❌ (salvo acción extra) |
| Descuentos (dirección completa, viaje compartido) | ✅ | ❌ | ❌ |

## 7. Lo que hay que confirmar

| # | Pregunta | Mi propuesta |
|---|---|---|
| 1 | ¿Los cambios de precio aplican **al guardar** o **desde una fecha**? | Al guardar, con opción de fecha |
| 2 | ¿Quién puede ver el historial de precios? | Admin todo; el dueño solo los que le afectan |
| 3 | ¿Se puede **volver** a un precio anterior con un clic? | Sí, creando una versión nueva con el valor viejo |
| 4 | ¿El dueño puede cambiar **su** comisión negociada? | No: solo el admin, y queda en su contrato |

**Estado: 🟡 ABIERTO** — espera confirmación de la §7.
