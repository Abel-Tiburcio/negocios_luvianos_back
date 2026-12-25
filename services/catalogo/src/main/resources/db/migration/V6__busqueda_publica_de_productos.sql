-- ============================================================================
-- V6 — búsqueda pública de productos (docs/84 §5.1, R11, R12, K7; docs/93 B1 a B25; docs/05 §5)
--
-- QUÉ HAY AQUÍ
--   * `normalizar_busqueda(texto)`: el plegado de mayúsculas y acentos con el que se compara el texto de la búsqueda. Es una función
--     PROPIA, de PostgreSQL puro (translate + lower + regexp_replace): NO usa la extensión `unaccent` (ni `pg_trgm`), que piden
--     CREATE EXTENSION y en producción eso lo hace un superusuario (docs/93 §3, decisión 1). No depende del idioma de la base
--     (lower solo se aplica DESPUÉS de pasar a ASCII las letras con acento, así que una base en locale C se comporta igual) y es
--     IMMUTABLE: por eso también sirve en un índice. Las letras con acento se pasan a su letra base (la ñ también: quien no tiene
--     la tecla encuentra «piñata» escribiendo «pinata»); los acentos sueltos (texto en NFD) se quitan.
--   * Lectura pública (solo con la marca `app.publico` de la transacción, como la ficha del paso 5) de lo que la búsqueda necesita
--     además de producto, artículo y foto: `valor_atributo` (filtrar y buscar por atributo) y `sucursal` (filtrar por zona). Solo lo
--     publicado: valores de un producto (o artículo) público y la sucursal ACTIVA de un negocio ACTIVO. `categoria` y
--     `atributo_categoria` ya son de lectura abierta desde la V2 (no necesitan política nueva). Sin la marca, o en una transacción
--     de otro negocio, la política no abre nada: el aislamiento por negocio no se mezcla con lo público.
--   * Índices para que cada filtro de la búsqueda trabaje por índice (docs/93 B25). Parciales sobre lo que la búsqueda pública
--     lee: producto ACTIVO y artículo con unidades disponibles (stock > stock_reservado, la misma cuenta de la ficha pública).
--     El texto libre se compara con strpos() (sin comodines: `%` y `_` son texto) sobre las filas que dejan los índices parciales;
--     un índice de subcadenas necesita pg_trgm, que se descartó por lo de arriba (límite documentado en el README).
-- ============================================================================

CREATE FUNCTION catalogo.normalizar_busqueda(texto text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
    AS $$ SELECT regexp_replace(lower(translate(texto, 'ÁÀÂÄÃÅáàâäãåÉÈÊËéèêëÍÌÎÏíìîïÓÒÔÖÕóòôöõÚÙÛÜúùûüÑñÇçÝýÿ', 'AAAAAAaaaaaaEEEEeeeeIIIIiiiiOOOOOoooooUUUUuuuuNnCcYyy')), '[\u0300-\u036f]', '', 'g') $$;

REVOKE ALL ON FUNCTION catalogo.normalizar_busqueda(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION catalogo.normalizar_busqueda(text) TO catalogo_aplicacion;

-- ----------------------------------------------------------------------------
-- Lectura pública (solo con la marca de la transacción pública): valores de atributo y sucursal.
-- ----------------------------------------------------------------------------
CREATE POLICY lectura_publica ON catalogo.valor_atributo
    FOR SELECT
    USING (catalogo.publico_activo()
           AND (EXISTS (SELECT 1 FROM catalogo.producto p WHERE p.id = valor_atributo.producto_id)
                OR EXISTS (SELECT 1 FROM catalogo.articulo a WHERE a.id = valor_atributo.articulo_id)));

CREATE POLICY lectura_publica ON catalogo.sucursal
    FOR SELECT
    USING (catalogo.publico_activo() AND activa
           AND EXISTS (SELECT 1 FROM catalogo.negocio n WHERE n.id = sucursal.negocio_id AND n.estado = 'ACTIVO'));

-- ----------------------------------------------------------------------------
-- Índices de la búsqueda (docs/93 B25). Ninguno es único: no cambian lo que la base permite, solo cómo se lee.
-- ----------------------------------------------------------------------------
-- Productos publicados, del más reciente al más viejo (el orden por defecto, el conteo y el desempate por id).
CREATE INDEX idx_producto_publico_reciente ON catalogo.producto (creado_en DESC, id DESC) WHERE estado = 'ACTIVO';
-- Por categoría (la categoría y sus subcategorías).
CREATE INDEX idx_producto_publico_categoria ON catalogo.producto (categoria_id, creado_en DESC, id DESC) WHERE estado = 'ACTIVO';
-- Por negocio (el filtro de zona llega por la sucursal del negocio).
CREATE INDEX idx_producto_publico_negocio ON catalogo.producto (negocio_id) WHERE estado = 'ACTIVO';
-- Artículos con unidades disponibles de un producto (precio_desde y «disponible») y por rango de precio.
CREATE INDEX idx_articulo_disponible ON catalogo.articulo (producto_id) INCLUDE (precio_lista) WHERE stock > stock_reservado;
CREATE INDEX idx_articulo_disponible_precio ON catalogo.articulo (precio_lista, producto_id) WHERE stock > stock_reservado;
-- La sucursal activa de una zona.
CREATE INDEX idx_sucursal_zona ON catalogo.sucursal (zona_id, negocio_id) WHERE activa;
-- Filtro por atributo: igualdad del valor ya plegado (mayúsculas y acentos).
CREATE INDEX idx_valor_atributo_filtro ON catalogo.valor_atributo (atributo_id, catalogo.normalizar_busqueda(valor));
