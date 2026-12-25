# 93 — Qué se espera de las pruebas: `catalogo` paso 6, búsqueda pública de productos

**Estado:** ✅ Construido y revisado el 25-12-2026 (1264 pruebas, 2 rondas de revisión) · Escrito antes de programar (`AGENTS.md` 11.1); las decisiones 🟡 de §3 las aprueba el dueño · **Base:** `docs/84` §5.1 (`GET /v1/catalogo/productos`), R11 y R12, K7 (decisión 266), `docs/05` §5 (búsqueda y filtros)

## 1. Qué entra y qué no

**Entra:** `GET /v1/catalogo/productos` (público, sin sesión): texto libre, categoría, atributos marcados `visible_en_filtro`, rango de precio, zona, orden y paginación. Devuelve tarjetas de producto (no la ficha completa: esa ya existe en el paso 5).

**No entra:** calificación (aún no existe, fase 6 de `docs/13`), distancia por GPS, el bot, recomendaciones, guardar búsquedas, sugerencias mientras se escribe.

## 2. Casos (cada uno debe fallar si la regla se rompe)

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| B1 | Producto `ACTIVO` con artículo de `stock > 0`, negocio `ACTIVO` | Se busca sin filtros | Sale, con nombre, `precio_desde`, negocio (id y nombre) y foto principal (rutas 200 y 600; **sin** `ruta_original`) |
| B2 | Producto `BORRADOR`, `PAUSADO` o `AGOTADO` | Se busca | **No sale**; tampoco en el conteo `total` |
| B3 | Negocio `EN_REVISION`, `BORRADOR` o `SUSPENDIDO` con productos `ACTIVO` | Se busca | Ninguno de sus productos sale ni cuenta |
| B4 | Artículo con `stock = 0` en un producto con otros artículos con stock | Se busca | El producto sale; `precio_desde` y `disponible` solo cuentan artículos con stock |
| B5 | Cualquier respuesta | Se lee entera | **No hay** `costo`, `stock`, `stock_reservado`, `sku`, teléfono, `usuario_dueno_id` ni `ruta_original` (R12) |
| B6 | `q=jabon` y un producto «Jabón de barra» | Se busca | Sale: el texto no distingue mayúsculas ni acentos |
| B7 | `q` coincide solo con el nombre de un **artículo**, con la **descripción** o con el valor de un atributo de texto | Se busca | Sale (docs/05 §5) |
| B8 | `q` con `%`, `_`, `\`, comillas, `; DROP TABLE`, NUL, emoji o 5,000 caracteres | Se busca | `%` y `_` se tratan como texto literal (no comodín); lo demás da 0 resultados o 400 por largo, **nunca** 500 ni error de SQL en el cuerpo; `q` de más de 80 caracteres da 400 |
| B9 | `categoria=<id>` | Se busca | Salen los de esa categoría **y sus subcategorías**; id inexistente o mal formado da 0 resultados / 400 sin distinguir |
| B10 | `atr=<atributoId>:<valor>` de un atributo `visible_en_filtro` | Se busca | Filtra; si el atributo **no** es `visible_en_filtro` da 400 (no se puede filtrar por lo que no se anuncia); más de 5 filtros `atr` da 400 |
| B11 | `precio_min` y `precio_max` | Se busca | Sale si **algún artículo con stock** cae en el rango (incluye los extremos); `min > max`, negativos, `NaN`, más de 2 decimales o más de 9 enteros dan 400 |
| B12 | `zona=<id>` | Se busca | Solo negocios cuya sucursal activa está en esa zona |
| B13 | `orden=precio_asc`, `precio_desc`, `reciente` o `relevancia` | Se busca | Se ordena como dice; `relevancia` exige `q` (sin `q` da 400); otro valor da 400; desempate por `id` para que dos páginas nunca repitan ni salten un producto |
| B14 | Más de `tamano` productos | Se pide cada página | `pagina` base 0, `tamano` 1 a 50 (por defecto 20); fuera de rango da 400; `pagina * tamano` mayor a 10,000 da 400; `total` coincide con la suma real |
| B15 | Un producto cambia de estado, de stock o de negocio mientras se pagina | Se pide la siguiente página | Respuesta coherente (una sola lectura por petición); sin 500 |
| B16 | Dos negocios con productos de igual nombre | Se busca ese nombre | Salen ambos, distinguibles por negocio (decisión 219) |
| B17 | Sin sesión, con token inválido y con token de otro rol | Se busca | El mismo resultado y el mismo 200; la búsqueda **no** cambia con el usuario (nadie ve borradores aquí) |
| B18 | Parámetros desconocidos, repetidos (`q=a&q=b`) o con claves duplicadas | Se busca | Los desconocidos se ignoran; un parámetro repetido da 400; sin eco del valor en el error |
| B19 | Más de 60 búsquedas por minuto desde una IP | Se sigue buscando | 429 con `Retry-After`; el límite no se salta con `X-Forwarded-For` falso (usa el resolvedor de IP existente) |
| B20 | La base falla a media consulta (trigger o permiso roto) | Se busca | 500 genérico/503 de texto fijo, sin SQL, nombres de tablas ni rutas |
| B21 | Una búsqueda cualquiera | Se miran logs y auditoría | **No** se registra el texto buscado ni la IP completa; las lecturas públicas no se auditan |
| B22 | El rol de la aplicación | Consulta con la marca de lectura pública y **sin** ella | Con marca: solo lo público. Sin marca (otro negocio o sin contexto): 0 filas de producto, artículo, imagen, valor de atributo y sucursal ajenos |
| B23 | La marca `app.publico` | Termina la petición de búsqueda | No queda en la conexión del pool (misma prueba de fuga que `ImagenesFugaPublicaApiTest`) |
| B24 | V6 (si hay migración: políticas `lectura_publica` de `valor_atributo` y `sucursal`, índices) | Arranca el servicio | La guardia de arranque la vigila con el mismo rigor que V4 y V5 (políticas, grants, índices, md5 de funciones) y falla si falta algo |
| B25 | 2,000 productos en la base de pruebas | Se busca con cada filtro | Cada consulta usa índice (prueba con `EXPLAIN` que no hay `Seq Scan` sobre `producto` ni `articulo` con filtro de estado) y responde sin tope de memoria |

## 3. Decisiones 🟡 (el dueño las aprueba o las cambia)

1. **Texto sin acentos:** la comparación ignora mayúsculas y acentos **sin** depender de una extensión de PostgreSQL que exija superusuario en producción; el desarrollador elige el mecanismo, lo documenta en el README y la guardia lo vigila.
2. **Filtros por atributo:** `atr=<atributoId>:<valor>`, hasta 5, con igualdad exacta (sin rangos de atributos en el MVP).
3. **Paginación por página** (`pagina`, `tamano`), no por cursor, con tope de 10,000 filas alcanzables: suficiente para Luvianos y fácil para el front.
4. **Sin calificación ni distancia** en este paso; se agregan cuando existan los datos (decisión para la fase de confianza).
5. **Una búsqueda cuesta lo mismo para todos:** sin personalización ni orden patrocinado.
