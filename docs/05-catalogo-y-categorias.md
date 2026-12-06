# 05 — Catálogo, categorías y atributos

Tu requisito central: **cada categoría debe pedir los datos que le corresponden**, sin meter
todo en una sola tabla ni crear una tabla por categoría.

## 1. Tres capas de datos

```
Producto (el "qué es")
 ├─ Campos comunes (obligatorios para TODOS)
 │    nombre, categoría, descripción, imágenes, peso, dimensiones, estado, negocio_id
 └─ Artículos (el "cuál"): 1..N, cada uno con SKU, presentación y STOCK PROPIO
      Refresco 2 L (sabor fresa) · Refresco 600 ml (sabor cola)
 └─ Atributos de categoría (definidos por la plantilla de la categoría)
      Juguete: marca, edad recomendada, material, piezas
      Comida:  ingredientes, porciones, calorías, alérgenos, tiempo de preparación
      Refresco: sabor, contenido (ml), envase, azúcares, temperatura de servicio
```

**Campos comunes** = lo que el sistema necesita para vender y enviar (nunca se negocian).
**Atributos de categoría** = lo que el cliente necesita para decidir la compra.

## 2. Modelo recomendado (plantilla + valores)

```
categoria (id, padre_id, nombre, slug, activa, orden)
atributo  (id, categoria_id, codigo, etiqueta, tipo, unidad, obligatorio,
           opciones[], min, max, regex, orden, visible_en_filtro)

producto  (id, negocio_id, categoria_id, nombre, descripcion, peso_kg,
           alto_cm, ancho_cm, largo_cm, estado, imagenes[])
articulo  (id, producto_id, sku, nombre_articulo, precio_lista, precio_descuento,
           stock, stock_reservado, unidad_venta, estado)

producto_atributo  (producto_id, atributo_id, valor_texto, valor_numero, valor_bool, valor_opcion)
articulo_atributo  (articulo_id, atributo_id, valor_texto, valor_numero, valor_bool, valor_opcion)
```

Tipos soportados (suficientes y sin sobre-ingeniería):

| Tipo | Uso | Ejemplo |
|---|---|---|
| `TEXTO` | texto corto | marca, material |
| `TEXTO_LARGO` | descripciones | ingredientes |
| `NUMERO` | número con unidad | contenido ml, porciones |
| `DECIMAL` | con decimales | peso kg, azúcares g |
| `BOOLEANO` | sí/no | contiene alérgenos |
| `OPCION_UNICA` | lista cerrada | envase (lata, botella) |
| `OPCION_MULTIPLE` | varias | alérgenos |
| `RANGO` | número en rango | edad recomendada 3–6 |

### ¿Por qué no las otras opciones?

| Alternativa | Problema |
|---|---|
| Una tabla por categoría (`producto_juguete`, `producto_comida`, …) | Cada categoría nueva = migración de base, código nuevo, reportes distintos. Inviable con 20+ categorías. |
| Solo columnas fijas (`marca`, `sabor`, `calorias`…) | La tabla crece con decenas de columnas nulas; no refleja la realidad. |
| JSON libre sin validar | Datos inconsistentes: un precio como texto, un peso en libras, filtros que no funcionan. |

**Elegido:** atributos definidos en base de datos + valores validados por tipo. Máxima
flexibilidad, cero migraciones al agregar categorías, y los filtros se generan solos.

> Nota de implementación: en PostgreSQL esto se puede guardar como tabla relacional
> (`producto_atributo`) o como columna `JSONB` validada por un esquema por categoría. La
> recomendación para MVP es la tabla relacional por facilidad de filtros e índices; si el
> rendimiento lo pide, se migra a JSONB con índice GIN. Ver doc 12.

## 3. Ejemplos concretos de plantillas

### Juguete (`juguetes`)
| Atributo | Tipo | Obligatorio | Filtro |
|---|---|---|---|
| marca | TEXTO | Sí | Sí |
| edad_recomendada | RANGO | Sí | Sí |
| material | OPCION_UNICA (plástico, madera, tela, metal, otro) | Sí | Sí |
| piezas | NUMERO | No | No |
| requiere_baterias | BOOLEANO | No | Sí |
| certificado_seguridad | BOOLEANO (NOM de juguetes) | No | No |

### Alimentos preparados (`alimentos-preparados`)
| Atributo | Tipo | Obligatorio | Filtro |
|---|---|---|---|
| porciones | NUMERO | Sí | No |
| ingredientes | TEXTO_LARGO | Sí | No |
| alergenos | OPCION_MULTIPLE (gluten, lactosa, nuez, mariscos, huevo, soya) | Sí | Sí |
| calorias_aprox | NUMERO (kcal) | No | No |
| tiempo_preparacion_min | NUMERO | Sí | Sí |
| temperatura_servicio | OPCION_UNICA (caliente, frío, ambiente) | No | Sí |

### Bebidas / refrescos (`bebidas`)
| Atributo | Tipo | Obligatorio | Filtro |
|---|---|---|---|
| sabor | TEXTO | Sí | Sí |
| contenido_ml | NUMERO | Sí | Sí |
| envase | OPCION_UNICA (lata, botella PET, vidrio, tetrapak) | Sí | Sí |
| azucares_g | DECIMAL | No | Sí |
| retornable | BOOLEANO | No | Sí |

### Categoría que **no** se abre en MVP: medicina
Razón: la venta de medicamentos está sujeta a regulación sanitaria (COFEPRIS) y a
condiciones que una plataforma de marketplace no cumple por defecto. Verificar con abogado
antes de siquiera modelarla. Propuesta: dejar la categoría `salud` limitada a productos sin
carácter de medicamento (vendas, termómetros, gel) y **no** permitir medicamentos.

## 4. Reglas del catálogo (se validan en servidor, no en el navegador)

1. Un producto pertenece a **una** categoría (hoja del árbol) y a **un** negocio.
2. Los atributos obligatorios de la categoría deben venir completos para publicar.
3. `peso` y `dimensiones` son obligatorios: sin ellos no se puede calcular el envío ni
   validar si es enviable.
4. Regla de enviabilidad (configurable por plan): peso ≤ límite de la zona, suma de
   dimensiones ≤ límite, no estar en la lista de prohibidos.
5. Solo productos `ACTIVO` con stock > 0 aparecen en búsqueda pública.
6. El precio mostrado es siempre `precio_vigente` (lista o promoción) calculado al momento
   de la consulta y **congelado** al crear el pedido.
7. Un producto no se borra: se desactiva (por historial de pedidos).
8. El administrador puede marcar atributos como `visible_en_filtro`; esos generan los
   filtros de la interfaz automáticamente.

## 4 bis. Qué categorías se abren (decisión del dueño)

Regla: **todo lo legal se puede vender**; lo que necesita permiso, no se abre hasta que el
negocio lo acredite.

| Estado | Categorías |
|---|---|
| **Abiertas desde el día 1** | Abarrotes · Bebidas sin alcohol · Comida preparada · Panadería y tortillería · Frutas y verduras · Carnes y lácteos · Botanas y dulces · Ferretería · Insumos agrícolas · Papelería · Hogar y limpieza · Cuidado personal · Mascotas (alimento y accesorios) · Ropa y calzado · Juguetes · Electrónica y accesorios · Refacciones |
| **Cerradas hasta tener permiso** | Medicamentos (COFEPRIS) · Alcohol · Tabaco · Suplementos con promesas de salud |
| **Prohibidas siempre** | Pirotecnia · Armas y municiones · Animales vivos · Dinero y metales preciosos · Documentos oficiales · Productos falsificados · Cualquier artículo ilegal |

El administrador puede activar una categoría cerrada para un negocio concreto cuando cargue su
permiso (licencia de alcohol, aviso de funcionamiento, etc.) y la evidencia quede en su
expediente. Sin eso, el sistema rechaza el producto en el alta.

### Árbol inicial sugerido (2 niveles)

```
Alimentos
 ├─ Abarrotes
 ├─ Frutas y verduras
 ├─ Carnes y lácteos
 ├─ Panadería y tortillería
 └─ Botanas y dulces
Bebidas (sin alcohol)
Comida preparada
Hogar
 ├─ Limpieza
 ├─ Ferretería
 └─ Cocina y menaje
Agro
 ├─ Insumos agrícolas
 └─ Herramientas
Cuidado personal
Mascotas
Ropa y calzado
Juguetes
Electrónica y accesorios
Refacciones
Papelería
```

## 4 ter. Regla producto ↔ artículo

| Concepto | Qué es | Ejemplo |
|---|---|---|
| **Producto** | Lo que el cliente busca y ve en el catálogo | "Refresco de cola" |
| **Artículo** | La presentación concreta que se vende y tiene stock | "Refresco 2 L", "Refresco 600 ml" |
| **Atributos del producto** | Describen el producto (marca, material, porciones) | Marca "Coca-Cola" |
| **Atributos del artículo** | Describen la presentación (sabor, tamaño, envase) | Sabor "cola", 2,000 ml |

Reglas:
1. El **precio y el stock viven en el artículo**, no en el producto.
2. Se puede vender un producto con **un solo artículo** (lo normal al inicio).
3. Un producto **no se borra**: se desactiva (queda el historial de pedidos).
4. La búsqueda muestra el producto y, al abrirlo, sus artículos disponibles.

## 5. Búsqueda y filtros (cómo lo usa el bot)

- Índice de texto sobre `nombre`, `descripción`, `marca` y valores de atributos de tipo texto.
- Filtros = categoría + atributos `visible_en_filtro` + rango de precio + zona + calificación.
- El bot no inventa productos: traduce la frase del usuario a **filtros** y ejecuta la misma
  búsqueda que la interfaz. Si no entiende, pregunta (y eso consume cupo).

**Comportamiento decidido:** el usuario escribe "busca medicinas"; el bot responde normal y
**aplica los filtros correctos en el buscador** para que aparezcan los productos de esa
categoría. El bot es un traductor de lenguaje a filtros, no un vendedor que escribe párrafos.
(Recordatorio: la categoría de medicamentos está fuera del MVP por regulación; ver doc 11.)

Ejemplo de traducción:
> "algo para el dolor de cabeza" → categoría `salud` + atributo `sintoma` contiene "dolor de
> cabeza" → si no hay resultados válidos (porque no se venden medicamentos) → responde con
> alternativas permitidas y sugiere hablar con una persona.

## 6. Imágenes (alineado con el doc 23 §4 bis)

- Mínimo 1, máximo 5 por producto.
- **Entrada:** máximo **5 MB**; formatos jpg, png, webp y heic (iPhone).
- **El back recompone siempre** (no confía en el front): lado mayor **1,600 px**, **WebP calidad 80**
  y **3 tamaños** (200, 600 y 1,200 px).
- **Se elimina el EXIF** (trae GPS: revelaría la casa del vendedor).
- Se prohíben imágenes con texto promocional o marcas de agua ajenas.
- La imagen principal define la miniatura del carrito y del pedido.
- Cuota por plan: 200 MB (gratis) a 2 GB (Pro).

---

## 🗣️ Comentarios del dueño

> «si, solo lo legal»

## 🤖 Respuesta del agente (Hermes)

Aplicado: todo lo legal se abre (17 categorías iniciales); medicamentos, alcohol, tabaco y suplementos con promesas de salud quedan cerrados hasta que el negocio acredite permiso; prohibidas siempre las ilegales.

## 📌 Pendientes para cerrar este documento

- [ ] Definir si alcohol/tabaco se abrirán algún día y con qué requisito.

---

## ✅ Cierre del documento (04-12-2026)

- Sin comentarios abiertos del dueño.
- **Corregido respecto a versiones anteriores:** el modelo ahora distingue **producto** y
  **artículo** (antes decía "variantes"), y las imágenes siguen la regla del doc 23 (5 MB de
  entrada, 1,600 px, WebP, EXIF borrado), no la de 2 MB que estaba aquí.
- **Pendiente resuelto:** alcohol y tabaco **no se abren en el MVP**; podrán habilitarse por
  negocio solo cuando cargue su licencia y quede en su expediente. Medicamentos, nunca por ahora.

**Estado: ✅ CERRADO** (visto bueno final pendiente).
