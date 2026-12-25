-- ============================================================================
-- V5 — fotos del producto (docs/84 §3, §5.2, R6, R7; docs/90 F1 a F25; docs/05 §6)
--
-- QUÉ HAY AQUÍ
--   * `imagen_producto`: una fila por foto con las RUTAS RELATIVAS de sus tres tamaños WebP (200, 600 y 1,200 px) y lo que pesa
--     cada uno. El original no se guarda (docs/90 decisión 5). Las rutas las arma el servidor con identificadores: un CHECK
--     obliga a que sean exactamente <negocio>/<foto>_<tamaño>.webp, así que ningún nombre de archivo ni `..` puede entrar.
--   * El orden y la principal los hace valer LA BASE: orden único por producto (diferible, para poder reordenar en una
--     transacción), a lo sumo una principal por producto (índice único parcial) y, al confirmar, un producto con fotos tiene
--     exactamente una principal y sus órdenes son 1..n sin huecos (disparador diferido). Tope absoluto de 5 fotos por producto.
--   * `publico_activo()`: la marca de «lectura pública» de la transacción (como admin_activo). Las políticas `lectura_publica`
--     de producto, artículo y foto solo dejan ver lo publicado cuando esa marca está puesta: en una transacción de negocio no
--     existe, así que lo público NO se mezcla con el aislamiento por negocio.
--
-- AISLAMIENTO (RLS)
--   `imagen_producto` lleva `negocio_id` y RLS ACTIVADA Y FORZADA con la política por negocio activo (la misma de `articulo`).
-- ============================================================================

CREATE FUNCTION catalogo.publico_activo() RETURNS boolean
    LANGUAGE sql STABLE
    AS $$ SELECT coalesce(current_setting('app.publico', true), '') = 'true' $$;

REVOKE ALL ON FUNCTION catalogo.publico_activo() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION catalogo.publico_activo() TO catalogo_aplicacion;

CREATE TABLE catalogo.imagen_producto (
    id              uuid        NOT NULL,
    negocio_id      uuid        NOT NULL,
    producto_id     uuid        NOT NULL,
    orden           integer     NOT NULL,
    principal       boolean     NOT NULL DEFAULT false,
    ruta_200        text        NOT NULL,
    ruta_600        text        NOT NULL,
    ruta_1200       text        NOT NULL,
    bytes_200       integer     NOT NULL,
    bytes_600       integer     NOT NULL,
    bytes_1200      integer     NOT NULL,
    version         bigint      NOT NULL DEFAULT 0,
    creado_en       timestamptz NOT NULL,
    actualizado_en  timestamptz NOT NULL,

    CONSTRAINT pk_imagen_producto PRIMARY KEY (id),
    CONSTRAINT fk_imagen_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id),
    CONSTRAINT fk_imagen_producto FOREIGN KEY (producto_id, negocio_id) REFERENCES catalogo.producto (id, negocio_id),
    CONSTRAINT chk_imagen_orden CHECK (orden BETWEEN 1 AND 5),
    CONSTRAINT chk_imagen_bytes CHECK (bytes_200 > 0 AND bytes_600 > 0 AND bytes_1200 > 0),
    CONSTRAINT chk_imagen_rutas CHECK (
        ruta_200 = negocio_id::text || '/' || id::text || '_200.webp'
        AND ruta_600 = negocio_id::text || '/' || id::text || '_600.webp'
        AND ruta_1200 = negocio_id::text || '/' || id::text || '_1200.webp'),
    -- Orden único por producto. DIFERIBLE: reordenar cambia varias filas en una transacción y solo importa el resultado final.
    CONSTRAINT uq_imagen_producto_orden UNIQUE (producto_id, orden) DEFERRABLE INITIALLY IMMEDIATE
);

-- A lo sumo UNA principal por producto.
CREATE UNIQUE INDEX uq_imagen_principal ON catalogo.imagen_producto (producto_id) WHERE principal;
CREATE INDEX idx_imagen_negocio ON catalogo.imagen_producto (negocio_id);

-- Lo que no cambia nunca en una foto: quién es, de quién es y sus archivos. Solo cambian orden, principal y versión.
CREATE FUNCTION catalogo.imagen_producto_reglas() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND (NEW.id <> OLD.id OR NEW.negocio_id <> OLD.negocio_id OR NEW.producto_id <> OLD.producto_id
            OR NEW.ruta_200 <> OLD.ruta_200 OR NEW.ruta_600 <> OLD.ruta_600 OR NEW.ruta_1200 <> OLD.ruta_1200
            OR NEW.bytes_200 <> OLD.bytes_200 OR NEW.bytes_600 <> OLD.bytes_600 OR NEW.bytes_1200 <> OLD.bytes_1200
            OR NEW.creado_en <> OLD.creado_en) THEN
        RAISE EXCEPTION 'Una foto no cambia de identificador, de negocio, de producto, de archivos ni de fecha de creacion' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_imagen_producto_reglas
    BEFORE INSERT OR UPDATE ON catalogo.imagen_producto
    FOR EACH ROW EXECUTE FUNCTION catalogo.imagen_producto_reglas();

-- Al CONFIRMAR: un producto con fotos tiene exactamente una principal y sus órdenes son 1..n sin huecos (con el orden único,
-- máximo = cantidad lo garantiza).
CREATE FUNCTION catalogo.imagen_producto_consistencia() RETURNS trigger
    LANGUAGE plpgsql AS $$
DECLARE
    dueno uuid;
    total integer;
    principales integer;
    maximo integer;
BEGIN
    IF TG_OP = 'DELETE' THEN
        dueno := OLD.producto_id;
    ELSE
        dueno := NEW.producto_id;
    END IF;
    SELECT count(*), count(*) FILTER (WHERE principal), coalesce(max(orden), 0)
        INTO total, principales, maximo
        FROM catalogo.imagen_producto WHERE producto_id = dueno;
    IF total > 0 AND principales <> 1 THEN
        RAISE EXCEPTION 'Un producto con fotos tiene exactamente una principal' USING ERRCODE = 'check_violation';
    END IF;
    IF total > 0 AND maximo <> total THEN
        RAISE EXCEPTION 'Las fotos de un producto van numeradas de 1 a n sin huecos' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_imagen_producto_consistencia
    AFTER INSERT OR UPDATE OR DELETE ON catalogo.imagen_producto
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION catalogo.imagen_producto_consistencia();

-- RLS ACTIVADA Y FORZADA y sus políticas.
ALTER TABLE catalogo.imagen_producto ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.imagen_producto FORCE  ROW LEVEL SECURITY;

CREATE POLICY aislamiento_por_negocio ON catalogo.imagen_producto
    FOR ALL
    USING (negocio_id = catalogo.negocio_activo())
    WITH CHECK (negocio_id = catalogo.negocio_activo());

-- Lectura pública (solo con la marca `app.publico`): un producto ACTIVO de un negocio ACTIVO, sus artículos y sus fotos.
CREATE POLICY lectura_publica ON catalogo.producto
    FOR SELECT
    USING (catalogo.publico_activo() AND estado = 'ACTIVO'
           AND EXISTS (SELECT 1 FROM catalogo.negocio n WHERE n.id = producto.negocio_id AND n.estado = 'ACTIVO'));

CREATE POLICY lectura_publica ON catalogo.articulo
    FOR SELECT
    USING (catalogo.publico_activo()
           AND EXISTS (SELECT 1 FROM catalogo.producto p WHERE p.id = articulo.producto_id));

CREATE POLICY lectura_publica ON catalogo.imagen_producto
    FOR SELECT
    USING (catalogo.publico_activo()
           AND EXISTS (SELECT 1 FROM catalogo.producto p WHERE p.id = imagen_producto.producto_id));

-- Privilegios mínimos: una foto se borra de verdad (sus archivos también); solo orden, principal y versión cambian.
GRANT SELECT, INSERT, DELETE ON catalogo.imagen_producto TO catalogo_aplicacion;
GRANT UPDATE (orden, principal, version, actualizado_en) ON catalogo.imagen_producto TO catalogo_aplicacion;
