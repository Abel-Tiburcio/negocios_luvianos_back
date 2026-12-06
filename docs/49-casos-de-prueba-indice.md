# 49 — Casos de prueba: un documento por funcionalidad (índice)

> Decisión del dueño (05-12-2026): **un documento por funcionalidad**, no un solo documento gigante.

## Por qué así

| Un solo documento | **Uno por funcionalidad** ✅ |
|---|---|
| Crece a miles de líneas y nadie lo lee | Cada archivo se lee en 5 minutos |
| Cambiar una prueba obliga a tocar el archivo de todos | Se edita solo el de esa función |
| Difícil saber qué está probado y qué no | Se ve por archivo y por estado |
| Se rompe el merge entre agentes | Cada agente toca su archivo |

## Estructura

```
docs/
├── 49-casos-de-prueba-indice.md        ← este archivo (índice y estado)
└── casos/
    ├── 01-identidad-usuario.md         ← ✅ escrito
    ├── 02-negocio.md                   ← pendiente
    ├── 03-catalogo-productos.md        ← pendiente
    ├── 04-pedidos.md                   ← pendiente
    ├── 05-envios-y-zonas.md            ← pendiente
    ├── 06-pagos-y-cortes.md            ← pendiente
    ├── 07-calificaciones.md            ← pendiente
    ├── 08-bot.md                       ← pendiente
    ├── 09-plataforma-nodos.md          ← pendiente
    └── 10-permisos-y-auditoria.md      ← pendiente
```

## Formato de cada caso

Cada caso se escribe así (nada de prosa):

```
### CP-IDENT-004 — El código de acceso caduca a los 10 minutos
Tipo:      dominio + integración
Prioridad: Alta
Precondición: existe una cuenta ACTIVA con teléfono verificado
Dado:      que el usuario pidió un código de login
Cuando:    pasan 10 minutos y usa el código
Entonces:  el sistema responde 401 y NO inicia sesión
Valida:    V5 (doc 40 §3.3)
```

## Estado de los documentos de casos

| Doc | Funcionalidad | Casos escritos | Estado |
|---|---|---|---|
| `casos/01-identidad-usuario.md` | Registro, login, sesiones, roles, permisos | 16 | ✅ escrito |
| `casos/02-negocio.md` | Alta de negocio, aprobación, planes | 0 | ⏳ |
| `casos/03-catalogo-productos.md` | Productos, artículos, stock, imágenes, precios | 0 | ⏳ |
| `casos/04-pedidos.md` | Carrito, pedido, estados, rechazo, devolución | 0 | ⏳ |
| `casos/05-envios-y-zonas.md` | Círculos, cotización, códigos, evidencia | 0 | ⏳ |
| `casos/06-pagos-y-cortes.md` | Prepago, efectivo, cortes, liquidación | 0 | ⏳ |
| `casos/07-calificaciones.md` | Anónimas, doble ciego, visibilidad | 0 | ⏳ |
| `casos/08-bot.md` | Filtros, cupo, abuso | 0 | ⏳ |
| `casos/09-plataforma-nodos.md` | Nodos, latido, ocultamiento, migración | 0 | ⏳ |
| `casos/10-permisos-y-auditoria.md` | Jerarquía, llave, auditoría | 0 | ⏳ |

## Regla de uso

1. **Antes de escribir código** de una funcionalidad, sus casos ya están escritos (doc 40 §12).
2. Las pruebas **obligatorias** (contrato y aislamiento) se marcan con `Obligatoria: sí`.
3. Un caso que falla y no se arregla **bloquea la entrega** de esa funcionalidad.
4. "Pasa todo" no es criterio: el criterio es **todos los casos obligatorios + los de prioridad Alta**.

**Estado: 🟡 ABIERTO** — faltan los 9 documentos de casos (se escriben al construir cada función).
