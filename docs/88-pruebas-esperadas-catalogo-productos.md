# 88 — Qué se espera de las pruebas: `catalogo` paso 4, productos y artículos con límites del plan

**Estado:** ✅ Escrito el 22-12-2026 antes de programar (`AGENTS.md` 11.1) · **Base:** `docs/84` §3, §4.2, §5.2, R3 a R5, R8, R15, R16, C9 a C11, C15, C25, C28 · `docs/05` §4 y §4 ter · `docs/36` §4 (decisión 236: los límites son configurables) · **No es nuevo requisito:** baja a casos lo ya decidido; lo que propongo va con 🟡.

## 1. Qué entra

Las tablas `producto` (se completan las columnas de `docs/84` §3), `articulo`, `valor_atributo` y `limite_de_plan_negocio`; crear, editar, publicar, pausar y reactivar productos; crear y editar artículos; ajustar el stock con motivo; y fijar los límites del plan de un negocio (el admin, mientras `pagos` no exista, K5). Fuera: fotos (paso 5), búsqueda pública (paso 6), reservas (paso 7), **mostrar** el costo y la ganancia (paso 8: aquí el costo se **guarda y nunca se devuelve**).

## 2. Casos

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| P1 | Un negocio `ACTIVO` con plan configurado | Su dueño o encargado crea un producto con 1 o más artículos | 201; el producto nace `BORRADOR`; los precios son `DECIMAL(12,2)` |
| P2 | `[Abuso]` Un negocio `BORRADOR`, `EN_REVISION` o `SUSPENDIDO` | Crea un producto | **409** `NEGOCIO_NO_ACTIVO` 🟡 (solo un negocio aprobado vende) |
| P3 | `[Abuso]` Un `empleado` o alguien sin rol, o con rol de otro negocio | Crea o edita | **403** idéntico exista o no el negocio (R13, R14, C23) |
| P4 | Un producto con precio 0, negativo, con más de 2 decimales, texto, NaN, 1e999 o más de 12 dígitos | Se guarda | **400** (R4, C10) |
| P5 | Un artículo con costo negativo | Se guarda | **400**; costo 0 y costo nulo se permiten (R4) |
| P6 | Un producto sin peso, sin medidas, sin categoría o con categoría no abierta para el negocio | Se **publica** (`BORRADOR → ACTIVO`) | **400** que dice qué falta (R3, C9); como `BORRADOR` sí se puede guardar incompleto |
| P7 | La categoría tiene atributos obligatorios (hoy ninguno sembrado) | Se publica sin ellos | **400** nombrando el atributo (R3) |
| P8 | `[Abuso]` Una categoría `CERRADA` no autorizada, `PROHIBIDA` o inexistente | Se elige | **403** `CATEGORIA_NO_PERMITIDA` idéntico (docs/05 §4 bis) |
| P9 | Un producto sin ningún artículo con precio y stock | Se publica | **400** |
| P10 | El plan permite 10 productos y ya hay 10 | Crea el 11.º | **409** `LIMITE_DE_PLAN` con el límite en el mensaje (R5, C11); los `PAUSADO` cuentan |
| P11 | El plan permite 50 unidades y hay 48 | Ajusta el stock a 5 más | **409** `LIMITE_DE_PLAN` (R5) |
| P12 | Un negocio sin fila de límites | Crea un producto | **409** `PLAN_NO_CONFIGURADO` 🟡 (no se inventa un plan) |
| P13 | Un límite nulo | — | Significa «sin límite» 🟡 (plan Ultra); un límite 0 impide crear |
| P14 | Un admin con segundo paso | `PUT /v1/admin/negocios/{id}/limites-de-plan` | Se guarda y se audita con antes y después; sin segundo paso o no admin: 401/403; valores negativos o decimales: **400**; el dueño **no** puede cambiar su propio límite |
| P15 | Un artículo con 5 unidades | El stock se ajusta a −1 | **400**; el stock nunca es negativo (R8) |
| P16 | Un ajuste de stock | Se hace | Exige **motivo**; queda en auditoría con antes y después; `stock_reservado` no se toca ni se puede bajar de lo reservado |
| P17 | Dos ajustes a la vez sobre el mismo artículo | Corren juntos | Uno gana; el otro **409** (versión); no se pierde ninguna actualización |
| P18 | Un producto cuyos artículos quedan todos en stock 0 | Lo calcula el sistema | `AGOTADO` automático; si vuelve stock, vuelve a `ACTIVO`; el negocio **no** lo marca (docs/84 §4.2) |
| P19 | Un producto | Se «borra» | No hay `DELETE`: pasa a `PAUSADO` y conserva todo (C28, docs/05 §4 regla 7) |
| P20 | Un cambio de precio | Se hace | Auditoría con el antes y el después (R15, C25) |
| P21 | `[Abuso]` Mass assignment | El cuerpo trae `estado`, `negocio_id`, `stock_reservado`, `costo` de otro, `id`, `creado_en` | Se ignoran; el estado cambia solo por las rutas de publicar/pausar |
| P22 | El `costo` | Se pide cualquier producto o lista, en cualquier ruta de este paso | **No viene** en ninguna respuesta (R12; se muestra en el paso 8); tampoco en logs ni auditoría en claro 🟡 (se audita enmascarado como `[OCULTO]`) |
| P23 | Dos negocios con productos | Cada dueño lista los suyos | Solo los suyos; la RLS sigue forzada (C24); un `negocio_id` ajeno en la ruta da el mismo 403 |
| P24 | `[Abuso]` Nombre, descripción, SKU o unidad de venta con NUL, control, invisibles, mezcla de alfabetos o larguísimos | Se guarda | **400**, sin pila en el log |
| P25 | El SKU | Se repite dentro del mismo negocio | **409**; en otro negocio sí se permite |
| P26 | La guardia de arranque | Falta una política, trigger, índice, CHECK o privilegio de las tablas nuevas | **El servicio no arranca**; `articulo` y `valor_atributo` también llevan `negocio_id` y RLS forzada |
| P27 | La migración V4 | Se corre sobre V1+V2+V3 con datos | Funciona; los productos de la V1 (si hay) siguen y quedan `BORRADOR` |
| P28 | Rechazos repetidos | 1000 intentos de un usuario | Auditoría con tope y 429 por tasa |
| P29 | Un cambio de estado de producto no permitido | p. ej. `AGOTADO → BORRADOR` por el dueño | **409** |
| P30 | Auditoría | Falla | El cambio se cancela (R15) |

## 3. Decisiones 🟡 mías (a confirmar al final)

1. **Solo un negocio `ACTIVO` crea productos** (P2).
2. **Sin fila de límites, no se crea nada** (P12); el admin fija los límites al aprobar o después. Nulo = sin límite (P13). Los valores del plan (docs/36 §4) **no van en el código**: los carga el admin.
3. Los productos `PAUSADO` y `AGOTADO` cuentan para el límite de productos.
4. El costo se guarda desde este paso pero se muestra en el paso 8, junto con el permiso `ver_costo`.
5. El SKU es único por negocio.
6. El peso y las medidas se piden para **publicar**, no para guardar un borrador.
7. 🟡 **El SKU** (decisión del paso 4, tras la revisión): se guarda en NFC y solo admite letras, números, marcas, espacio y `- _ . / #` (largo 1 a 128 sin controles); ancho completo, ligaduras, emoji y símbolos son `400`. La unicidad por negocio se decide sobre una clave `sku_clave` = NFKC + minúsculas con `Locale.ROOT`: «café» NFC y NFD, `A-1` y `a-1`, `İ` e `i̇` son el mismo SKU. Limitación conocida: no es un plegado completo de mayúsculas; `ß` y `SS` NO se pliegan igual (son SKU distintos) y `ΑΣ` y `Ασ` (sigma final) tampoco.
8. 🟡 **Las unidades del plan** son la suma de `stock` de los artículos del negocio (las reservadas siguen contando: siguen siendo del negocio hasta que se venden). Los documentos no dicen otra cosa; es una duda a confirmar cuando exista `reserva_stock`.
9. 🟡 El estado `AGOTADO` también lo mueve un disparador de la base (con `version` +1 del producto) si el stock cambia por SQL directo; por la API lo relee el dominio y la auditoría anota el estado de antes y de después.
