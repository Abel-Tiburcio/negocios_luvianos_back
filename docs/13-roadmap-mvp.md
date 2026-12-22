# 13 — Roadmap del MVP

Cada fase termina en algo **usable y verificable**. No hay fase que termine en "código escrito":
termina en una pantalla, un flujo o una medición.

## 0. Regla de trabajo: **entender antes de seguir**

Decisión del dueño (04-12-2026): *"vamos a tardar más, porque primero quiero validar que todo esté
bien; cada cosa que hagamos irla revisando para no quedarme atrás, que cada que se vaya desarrollando
lo vaya entendiendo"*.

Por eso **cada fase tiene tres cierres**, no uno:

| Cierre | Qué significa |
|---|---|
| 1. Funciona | Se ve funcionando, con datos reales de prueba (no capturas) |
| 2. Se entiende | El dueño puede explicar qué hace y por qué, con sus palabras |
| 3. Se aprueba | Queda anotado en `99-registro-de-revisiones.md` y se sigue |

**Nadie avanza a la siguiente fase sin los tres.** Y el trabajo se parte en **objetivos pequeños**
con su propio commit: nada de bloques grandes sin revisar.

## Fase 0 — Decisiones y documentación (en curso)

- Documentos 00 a 35 revisados contigo, uno por uno.
- Respuestas a `14-decisiones-pendientes.md`.
- Nombre, municipio piloto, modelo de reparto y precios de arranque.

**Criterio:** puedes explicar el modelo de negocio y los límites de cada plan sin leer los documentos.

## Fase 0.5 — **Diseño de la base de datos** (2 semanas) ← se empieza por aquí

Pedido explícito del dueño: *"me gustaría iniciar con la base de datos, revisar cómo quedaría el
diseño antes de iniciar, y cada tabla con la explicación correcta"*.

**Entregables (sin código todavía):**

1. **Diagrama entidad-relación** completo, legible (imagen + versión de texto).
2. **Ficha por tabla**: para cada una, en español claro:
   - qué guarda y **por qué existe**,
   - cada columna con su tipo y su significado,
   - llaves, relaciones y qué pasa si se borra el padre,
   - reglas de integridad (único, no nulo, rango),
   - índices y por qué ese índice,
   - ejemplo con datos reales del pueblo (un refresco, un cliente, una entrega).
3. **Mapa de qué esquema pertenece a qué microservicio** y qué datos **no** se comparten.
4. **Reglas de aislamiento entre negocios** (RLS) explicadas con un ejemplo de "negocio A no puede
   ver el pedido del negocio B".
5. **Diccionario de datos** de los campos de dinero, fechas y estados.

**Criterio de terminado:** puedes leer cualquier tabla y decir qué guarda y para qué sirve **sin
preguntarme**. Hasta que eso no pase, no se escribe la primera migración.

## Fase 1 — Esqueleto técnico (2–3 semanas)

- Repositorio, ramas y CI (GitHub Actions) que compila y corre pruebas.
- **Docker Compose** en tu PC (decisión 238) con los primeros servicios: **gateway** e **identidad**; `catalogo` entra en la Fase 2, cuando su documento esté aprobado.
- Login y registro con correo + contraseña (el código por correo para entrar es posterior, decisión 207), JWT, migraciones con Flyway.
- Aislamiento por negocio con RLS probado con dos negocios de prueba.
- DEV y QA en tu PC con el túnel de Cloudflare (decisión 212); el VPS para PROD se decide antes de abrir al público (`docs/82` P1). QA se enciende solo al probar.

**Criterio:** dos usuarios de dos negocios distintos no pueden verse datos entre sí (prueba
automatizada que lo demuestre).

## Fase 2 — Catálogo y negocios (3–4 semanas)

- Alta de negocio con aprobación del admin (el negocio no aparece hasta aprobarse).
- Categorías con atributos editables desde el admin.
- Alta de **producto con sus artículos** (SKU y stock por artículo) y subida de imágenes con
  reducción automática.
- Catálogo público con búsqueda, filtros y ficha.
- Límites del plan visibles (productos usados/límite).

**Criterio:** un negocio real sube 5 productos sin ayuda en menos de 30 minutos.

## Fase 3 — Pedidos y entrega (4–6 semanas)

- Carrito, checkout, instantánea de dirección y precio.
- Zonas por **círculo** (con excepciones) y cálculo de envío con peso y vehículo.
- Máquina de estados completa y panel del negocio para aceptar/preparar.
- Asignación manual del repartidor, código de recolección y de entrega, foto de entrega obligatoria (decisión 226).
- Seguimiento del repartidor: estados + última ubicación cada 60 s.
- Avisos por correo en cada cambio de estado.
- "Aprovecha el viaje" (descuento por viaje compartido).

**Criterio:** una entrega real de principio a fin, con código, y el pedido cerrado correctamente.

## Fase 4 — Dinero (3–4 semanas)

- Pago contra entrega con confirmación y corte de caja.
- Transferencia con referencia y conciliación asistida.
- Suscripciones: alta, renovación, suspensión por falta de pago, **y prepago de 6 y 12 meses**
  (1 mes lista, −10% y −20%).
- Reporte de ingresos por negocio y por zona.
- Guardarraíl del bot: alerta si supera el 5% de la mensualidad del negocio.

**Criterio:** cobras la primera mensualidad y la primera entrega sin tocar la base de datos a mano.

## Fase 5 — Confianza (2–3 semanas)

- Calificación **anónima**: negocio público (cliente y repartidor); repartidor y cliente internos
  (solo admin).
- Disputas con evidencia y resolución.
- Antifraude por reglas.
- Aviso de privacidad, términos, registro de consentimientos y ARCO desde la cuenta.
- Bajas de cuenta (incluida la baja total por fallecimiento con acta).

**Criterio:** una disputa simulada se resuelve en menos de 48 h con evidencia.

## Fase 6 — Bot y pulido (2–3 semanas)

- Bot que traduce frases a filtros y devuelve **productos reales** (no inventa).
- Cupo de mensajes con aviso al agotarse y bloqueo por abuso (20 mensajes en 5 min → 1 h).
- Panel de métricas: pedidos, ticket, entregas fallidas, costo por entrega, costo del bot, ingreso
  por plan.

**Criterio:** el bot responde con productos que existen y el contador de cupo es exacto.

## Fase 7 — Piloto real (4 semanas)

- 10 a 20 negocios del municipio, elegidos a mano.
- 20 entregas medidas con cronómetro y costo real.
- Ajuste de precios con datos medidos.
- Revisión semanal de quejas.

**Criterio:** las decisiones de precio salen de costo medido, no de supuestos.

## Tiempo total realista

| Escenario | Duración |
|---|---|
| Dedicación completa (tú, tiempo completo) | **5–7 meses** hasta el piloto |
| Tiempo parcial (noches y fines de semana) | **9–14 meses** |

Y esto **asumiendo que no se rompe nada**: cada fase puede atorarse. Por eso la base de datos se
diseña antes de escribir código: los errores de diseño se pagan tres veces más caros después.

## Después del MVP (no ahora)

- Apps nativas, mapa en vivo con WebSocket, rutas optimizadas.
- Pasarela con split automático y facturación de pedidos.
- Cupones, puntos, campañas por zona, paquetes de temporada.
- Marketplace de repartidores, varias sucursales, multi-municipio.
- Varios proyectos en tu PC con entornos separados (doc 35 §8).

## Orden de riesgo

Si hay poco tiempo, este es el orden en que yo recortaría:

1. Nada de bot (se agrega después).
2. Nada de tarjeta (solo efectivo/transferencia).
3. Nada de calificaciones (solo reportes al admin).
4. Nada de reparto propio (el negocio entrega).

Lo que **no** se puede recortar: código de entrega, estados del pedido, aislamiento de datos y límites
de plan. Sin eso, el producto no existe.

---

## 🗣️ Comentarios del dueño (ronda 2)

**«Aquí vamos a tardar más, porque primero quiero validar que todo esté bien; cada cosa que hagamos
irla revisando para no quedarme atrás, que cada que se vaya desarrollando lo vaya entendiendo. Me
gustaría iniciar con la base de datos, revisar cómo quedaría el diseño antes de iniciar y cada tabla
con la explicación correcta.»**

## 🤖 Respuesta del agente

Aplicado en tres cambios:

1. **§0 Regla de trabajo:** cada fase cierra con *funciona + se entiende + se aprueba*. Sin los tres,
   no se avanza. Trabajo en objetivos pequeños con su commit.
2. **Fase 0.5 nueva: diseño de la base de datos antes de cualquier código** — diagrama, ficha por
   tabla en español, mapa de esquemas por microservicio, reglas de aislamiento y diccionario de datos.
   **Criterio: puedes leer cualquier tabla y explicar para qué sirve sin preguntarme.**
3. **Fases reajustadas** al orden de microservicios (gateway + identidad + catalogo), con prepago
   1/6/12, calificación anónima, seguimiento cada 60 s y "aprovecha el viaje". Duraciones realistas
   (5–7 meses a tiempo completo; 9–14 a tiempo parcial).

## ✅ Cierre del documento (04-12-2026)

**Estado: ✅ CERRADO** (visto bueno final pendiente).
