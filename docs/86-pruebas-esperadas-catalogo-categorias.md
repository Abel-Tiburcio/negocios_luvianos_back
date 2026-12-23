# 86 — Qué se espera de las pruebas: `catalogo` paso 2, categorías y atributos

**Estado:** ✅ Construido y revisado el 22-12-2026 (479 pruebas). Escrito el 22-12-2026 antes de programar (`AGENTS.md` 11.1) · **Base:** `docs/84` §9 paso 2, `docs/05` §3 y §4 bis · **No es nuevo requisito:** solo baja a casos lo que ya está decidido; lo que propongo va marcado 🟡 y sale en la lista final de dudas.

## 1. Qué entra

El árbol de categorías (2 niveles), su **estado de apertura** (`ABIERTA`, `CERRADA`, `PROHIBIDA`) y los **atributos** que pide cada categoría, con la lectura pública de las abiertas y la administración por el admin. El árbol inicial y las categorías cerradas y prohibidas salen de `docs/05` §4 bis y se cargan por **migración** (datos de arranque, no código). Fuera de este paso: autorizar una categoría cerrada a un negocio (paso 3) y elegir categoría en un producto (paso 4).

## 2. Casos

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| K1 | La base recién migrada | Se lee el árbol | Trae las categorías de `docs/05` §4 bis: las abiertas como `ABIERTA`, Medicamentos, Alcohol, Tabaco y Suplementos como `CERRADA`, y Pirotecnia, Armas y municiones, Animales vivos, Dinero y metales preciosos, Documentos oficiales y Productos falsificados como `PROHIBIDA` |
| K2 | Cualquier persona, sin sesión | `GET /v1/catalogo/categorias` | **Solo las abiertas**, con sus atributos; nunca aparecen cerradas ni prohibidas ni sus nombres |
| K3 | El árbol | Se pide | Máximo **2 niveles**; una categoría hija tiene padre de nivel 1 |
| K4 | Un admin con segundo paso | Crea una categoría | Queda auditada; el nombre no se repite bajo el mismo padre (409) |
| K5 | `[Abuso]` Un `dueno`, `encargado`, cliente o personal que no es admin | Llama a `GET/PUT /v1/admin/categorias` | **403** |
| K6 | `[Abuso]` Un admin **sin** segundo paso (token sin `mfa`) | Llama a una ruta de admin | **401/403**, nunca entra |
| K7 | Una categoría `PROHIBIDA` | El admin intenta pasarla a `ABIERTA` o `CERRADA` | **409**: las prohibidas nunca cambian (`docs/84` C5) |
| K8 | Una categoría `CERRADA` | El admin la abre | Se permite y queda auditado con el antes y el después |
| K9 | Una categoría `ABIERTA` | El admin la cierra | Se permite; los productos ya publicados quedan para revisión del paso 4 🟡 (aquí solo cambia el estado) |
| K10 | Una categoría con atributos | El admin agrega un atributo | Lleva `nivel` (`PRODUCTO`/`ARTICULO`), `obligatorio` y `visible_en_filtro`; nombre único por categoría |
| K11 | `[Abuso]` Un atributo con nombre vacío, de más de 100 caracteres, con NUL o caracteres de control | Se guarda | **400** y sin pila en el log |
| K12 | Una categoría hija | Se pide su lista de atributos | Trae los suyos **y** los de su padre |
| K13 | Una categoría con productos 🟡 (paso 4) | Se intenta borrar | No hay borrado: solo se cierra (`docs/05`); no existe la ruta `DELETE` |
| K14 | Las rutas públicas | Se lee la respuesta | Sin ids internos de admin, sin auditoría, sin campos de evidencia |
| K15 | La RLS | Las tablas `categoria` y `atributo_categoria` son **globales** (sin `negocio_id`) | Se leen para todos, pero solo las **escribe** el admin; el rol de la aplicación no puede escribirlas fuera de las rutas de admin ni borrarlas, y el guardia de arranque conoce las tablas nuevas |
| K16 | Dos admins | Cambian la misma categoría a la vez | El segundo recibe **409** (versión o estado ya cambiado), no pisa en silencio |
| K17 | Un cambio de categoría o atributo | Se hace | Una fila en `catalogo.auditoria` con acción, antes y después; si falla la auditoría, el cambio se cancela |
| K18 | La migración | Se corre desde cero y sobre la V1 con datos | Funciona, es idempotente en datos de arranque y no toca productos |

## 3. Decisiones 🟡 mías (a confirmar al final)

1. Las 6 prohibidas y las 4 cerradas se guardan como categorías con su estado, para que el rechazo diga «no permitida» en vez de «no existe».
2. El nombre de una categoría cerrada o prohibida **no se muestra** al público (K2).
3. Los atributos de la categoría padre se heredan a las hijas (K12).
4. Los nombres de categoría son únicos por padre, sin distinguir mayúsculas ni acentos.
