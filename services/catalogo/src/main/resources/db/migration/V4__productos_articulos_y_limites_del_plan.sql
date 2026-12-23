-- ============================================================================
-- V4 — productos completos, artículos, valores de atributo y límites del plan
--      (docs/84 §3, §4.2, §5.2, R3 a R5, R8, R15, R16; docs/88 P1 a P30; docs/05 §4 y §4 ter; docs/36 §4)
--
-- QUÉ HAY AQUÍ
--   * `producto` se completa: versión (control optimista), fecha de cambio, llave foránea a la categoría, reglas del texto y un
--     DISPARADOR que hace valer la máquina de estados aunque alguien llegue a la base sin pasar por el dominio
--     (BORRADOR -> ACTIVO <-> PAUSADO, ACTIVO <-> AGOTADO, AGOTADO -> PAUSADO, PAUSADO -> AGOTADO). AGOTADO lo calcula el
--     sistema: la base exige que un producto ACTIVO tenga algún artículo con stock y que uno AGOTADO no tenga ninguno.
--   * `articulo`: lo que se vende. Aquí viven el precio y el stock (docs/05 §4 ter). Dinero en DECIMAL(12,2), nunca flotante;
--     el precio es mayor a 0; el costo es nulo o 0 o más y es PRIVADO (nunca sale en una respuesta de este paso).
--     El stock nunca es negativo y lo reservado nunca pasa de lo que hay. El SKU es único POR NEGOCIO.
--   * `valor_atributo`: el valor de cada atributo de la categoría, del producto o del artículo (uno solo de los dos).
--   * `limite_de_plan_negocio`: copia local de los límites del plan mientras `pagos` no exista (K5, decisión 265). Los valores
--     NO están aquí ni en el código: los carga el administrador (docs/36 §4, decisión 236). Un límite nulo es «sin límite».
--   Nada se borra: no hay DELETE para la aplicación (un producto no se borra, se pausa; docs/05 §4 regla 7).
--
-- AISLAMIENTO (RLS)
--   `articulo` y `valor_atributo` también llevan `negocio_id` y RLS ACTIVADA Y FORZADA con la política por negocio activo (la
--   misma de `producto`). La tabla de límites se LEE por negocio activo pero solo la ESCRIBE el administrador (y sobre el negocio
--   activo): la persona dueña no puede cambiar su propio límite ni por un error del código.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- producto: columnas nuevas, llave foránea y reglas del texto
-- ----------------------------------------------------------------------------
-- Los productos que vengan de la V1 (hoy solo el producto mínimo del paso 1, siempre BORRADOR) siguen y quedan BORRADOR: si algún
-- dato viejo trajera otro estado o una categoría que no existe, se normaliza ANTES de agregar las reglas nuevas (docs/88 P27).
-- La RLS está FORZADA (también rige para quien es dueña de la tabla): se suelta un instante dentro de esta misma transacción.
ALTER TABLE catalogo.producto NO FORCE ROW LEVEL SECURITY;
UPDATE catalogo.producto SET estado = 'BORRADOR' WHERE estado <> 'BORRADOR';
UPDATE catalogo.producto SET categoria_id = NULL
WHERE categoria_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM catalogo.categoria c WHERE c.id = producto.categoria_id);
ALTER TABLE catalogo.producto FORCE ROW LEVEL SECURITY;

ALTER TABLE catalogo.producto
    ADD COLUMN version        bigint      NOT NULL DEFAULT 0,
    ADD COLUMN actualizado_en timestamptz NOT NULL DEFAULT now();

ALTER TABLE catalogo.producto
    ADD CONSTRAINT uq_producto_id_negocio UNIQUE (id, negocio_id),
    ADD CONSTRAINT fk_producto_categoria FOREIGN KEY (categoria_id) REFERENCES catalogo.categoria (id),
    ADD CONSTRAINT chk_producto_nombre_texto CHECK (
        char_length(btrim(nombre)) <= 200 AND nombre !~ '[[:cntrl:]]'),
    ADD CONSTRAINT chk_producto_descripcion CHECK (
        descripcion IS NULL OR (char_length(descripcion) <= 2000 AND descripcion !~ '[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]'));

CREATE INDEX idx_producto_categoria ON catalogo.producto (categoria_id);

-- ----------------------------------------------------------------------------
-- articulo — lo que se vende (docs/84 §3). Precio y stock viven aquí.
-- La llave foránea compuesta obliga a que el artículo sea del MISMO negocio que su producto.
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.articulo (
    id               uuid          NOT NULL,
    negocio_id       uuid          NOT NULL,
    producto_id      uuid          NOT NULL,
    sku              text          NOT NULL,
    sku_clave        text          NOT NULL,
    nombre_articulo  text          NOT NULL,
    precio_lista     numeric(12, 2) NOT NULL,
    costo            numeric(12, 2),
    moneda           text          NOT NULL DEFAULT 'MXN',
    stock            integer       NOT NULL DEFAULT 0,
    stock_reservado  integer       NOT NULL DEFAULT 0,
    unidad_venta     text          NOT NULL,
    version          bigint        NOT NULL DEFAULT 0,
    creado_en        timestamptz   NOT NULL,
    actualizado_en   timestamptz   NOT NULL,

    CONSTRAINT pk_articulo PRIMARY KEY (id),
    CONSTRAINT uq_articulo_id_negocio UNIQUE (id, negocio_id),
    CONSTRAINT fk_articulo_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id),
    CONSTRAINT fk_articulo_producto FOREIGN KEY (producto_id, negocio_id) REFERENCES catalogo.producto (id, negocio_id),
    CONSTRAINT chk_articulo_precio CHECK (precio_lista > 0 AND precio_lista <> 'NaN'),
    CONSTRAINT chk_articulo_costo CHECK (costo IS NULL OR (costo >= 0 AND costo <> 'NaN')),
    CONSTRAINT chk_articulo_moneda CHECK (moneda = 'MXN'),
    CONSTRAINT chk_articulo_stock CHECK (stock >= 0 AND stock_reservado >= 0 AND stock_reservado <= stock),
    CONSTRAINT chk_articulo_sku CHECK (
        btrim(sku) <> '' AND char_length(sku) <= 64 AND sku !~ '[[:cntrl:]]'),
    CONSTRAINT chk_articulo_sku_clave CHECK (
        btrim(sku_clave) <> '' AND char_length(sku_clave) <= 128 AND sku_clave !~ '[[:cntrl:]]'),
    CONSTRAINT chk_articulo_nombre CHECK (
        btrim(nombre_articulo) <> '' AND char_length(nombre_articulo) <= 200 AND nombre_articulo !~ '[[:cntrl:]]'),
    CONSTRAINT chk_articulo_unidad CHECK (
        btrim(unidad_venta) <> '' AND char_length(unidad_venta) <= 30 AND unidad_venta !~ '[[:cntrl:]]')
);

-- El SKU es único por negocio y no distingue mayúsculas ni formas de escribir el mismo texto (A-1 y a-1; «café» NFC y NFD). La
-- clave la calcula el dominio (NFKC + minúsculas con Locale.ROOT) y la base solo la compara: así la aplicación y el índice usan
-- LA MISMA función de plegado y no dependen de la configuración regional de PostgreSQL.
CREATE UNIQUE INDEX uq_articulo_sku ON catalogo.articulo (negocio_id, sku_clave);
CREATE INDEX idx_articulo_producto ON catalogo.articulo (producto_id);

-- ----------------------------------------------------------------------------
-- valor_atributo — el valor de un atributo de la categoría: del producto O del artículo (uno solo).
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.valor_atributo (
    id              uuid        NOT NULL,
    negocio_id      uuid        NOT NULL,
    producto_id     uuid,
    articulo_id     uuid,
    atributo_id     uuid        NOT NULL,
    valor           text        NOT NULL,
    creado_en       timestamptz NOT NULL,
    actualizado_en  timestamptz NOT NULL,

    CONSTRAINT pk_valor_atributo PRIMARY KEY (id),
    CONSTRAINT fk_valor_atributo_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id),
    CONSTRAINT fk_valor_atributo_producto FOREIGN KEY (producto_id, negocio_id) REFERENCES catalogo.producto (id, negocio_id),
    CONSTRAINT fk_valor_atributo_articulo FOREIGN KEY (articulo_id, negocio_id) REFERENCES catalogo.articulo (id, negocio_id),
    CONSTRAINT fk_valor_atributo_atributo FOREIGN KEY (atributo_id) REFERENCES catalogo.atributo_categoria (id),
    CONSTRAINT chk_valor_atributo_dueno CHECK ((producto_id IS NULL) <> (articulo_id IS NULL)),
    CONSTRAINT chk_valor_atributo_valor CHECK (
        btrim(valor) <> '' AND char_length(valor) <= 200 AND valor !~ '[[:cntrl:]]')
);

-- Un atributo se fija una sola vez por producto y una sola vez por artículo (el NULL del otro lado no choca).
CREATE UNIQUE INDEX uq_valor_atributo_producto ON catalogo.valor_atributo (producto_id, atributo_id);
CREATE UNIQUE INDEX uq_valor_atributo_articulo ON catalogo.valor_atributo (articulo_id, atributo_id);

-- ----------------------------------------------------------------------------
-- limite_de_plan_negocio — los límites del plan de UN negocio (docs/84 §3, K5). Una fila por negocio. Un límite nulo es «sin
-- límite»; un 0 impide crear. Ningún valor está en el código ni aquí: los fija el administrador.
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.limite_de_plan_negocio (
    negocio_id      uuid        NOT NULL,
    max_productos   integer,
    max_unidades    integer,
    max_fotos       integer,
    max_zonas       integer,
    version         bigint      NOT NULL DEFAULT 0,
    creado_en       timestamptz NOT NULL,
    actualizado_en  timestamptz NOT NULL,

    CONSTRAINT pk_limite_de_plan_negocio PRIMARY KEY (negocio_id),
    CONSTRAINT fk_limite_de_plan_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id),
    CONSTRAINT chk_limite_de_plan_valores CHECK (
        (max_productos IS NULL OR max_productos >= 0) AND (max_unidades IS NULL OR max_unidades >= 0)
        AND (max_fotos IS NULL OR max_fotos >= 0) AND (max_zonas IS NULL OR max_zonas >= 0))
);

-- ----------------------------------------------------------------------------
-- Reglas que ningún CHECK puede expresar (miran el estado anterior o otras filas). Corren con el usuario de la aplicación.
-- ----------------------------------------------------------------------------
CREATE FUNCTION catalogo.producto_reglas() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.estado <> 'BORRADOR' THEN
            RAISE EXCEPTION 'Un producto nuevo nace en BORRADOR' USING ERRCODE = 'check_violation';
        END IF;
        RETURN NEW;
    END IF;
    IF NEW.id <> OLD.id OR NEW.negocio_id <> OLD.negocio_id OR NEW.creado_en <> OLD.creado_en THEN
        RAISE EXCEPTION 'Un producto no cambia de identificador, de negocio ni de fecha de creacion' USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.estado = OLD.estado THEN
        RETURN NEW;
    END IF;
    IF NOT ((OLD.estado = 'BORRADOR' AND NEW.estado = 'ACTIVO')
         OR (OLD.estado = 'ACTIVO' AND NEW.estado IN ('PAUSADO', 'AGOTADO'))
         OR (OLD.estado = 'PAUSADO' AND NEW.estado IN ('ACTIVO', 'AGOTADO'))
         OR (OLD.estado = 'AGOTADO' AND NEW.estado IN ('ACTIVO', 'PAUSADO'))) THEN
        RAISE EXCEPTION 'Transicion de estado de producto no permitida' USING ERRCODE = 'check_violation';
    END IF;
    -- AGOTADO lo calcula el sistema: ACTIVO solo con algun articulo con stock, AGOTADO solo sin ninguno.
    IF NEW.estado = 'ACTIVO' AND NOT EXISTS (SELECT 1 FROM catalogo.articulo a WHERE a.producto_id = NEW.id AND a.stock > 0) THEN
        RAISE EXCEPTION 'Un producto ACTIVO necesita algun articulo con stock' USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.estado = 'AGOTADO' AND EXISTS (SELECT 1 FROM catalogo.articulo a WHERE a.producto_id = NEW.id AND a.stock > 0) THEN
        RAISE EXCEPTION 'Un producto con stock no esta AGOTADO' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_producto_reglas
    BEFORE INSERT OR UPDATE ON catalogo.producto
    FOR EACH ROW EXECUTE FUNCTION catalogo.producto_reglas();

CREATE FUNCTION catalogo.articulo_reglas() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.stock_reservado <> 0 THEN
            RAISE EXCEPTION 'Un articulo nuevo no trae unidades reservadas' USING ERRCODE = 'check_violation';
        END IF;
        RETURN NEW;
    END IF;
    IF NEW.id <> OLD.id OR NEW.negocio_id <> OLD.negocio_id OR NEW.producto_id <> OLD.producto_id
            OR NEW.creado_en <> OLD.creado_en THEN
        RAISE EXCEPTION 'Un articulo no cambia de identificador, de negocio, de producto ni de fecha de creacion' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_articulo_reglas
    BEFORE INSERT OR UPDATE ON catalogo.articulo
    FOR EACH ROW EXECUTE FUNCTION catalogo.articulo_reglas();

-- AGOTADO lo calcula el sistema también en la base: si por SQL directo un artículo se queda sin stock, el producto publicado pasa
-- a AGOTADO; si vuelve a tener, regresa a ACTIVO. Así nunca queda un producto ACTIVO sin nada que vender aunque no pase por el dominio.
CREATE FUNCTION catalogo.articulo_disponibilidad() RETURNS trigger
    LANGUAGE plpgsql AS $$
DECLARE
    estado_actual text;
BEGIN
    -- Se toma el producto antes de decidir: dos cambios de stock a la vez por SQL directo no se pisan. Si el estado cambia, la
    -- version sube, para que quien leyo el producto antes se entere (control optimista).
    SELECT p.estado INTO estado_actual FROM catalogo.producto p WHERE p.id = NEW.producto_id FOR UPDATE;
    IF estado_actual = 'ACTIVO'
            AND NOT EXISTS (SELECT 1 FROM catalogo.articulo a WHERE a.producto_id = NEW.producto_id AND a.stock > 0) THEN
        UPDATE catalogo.producto SET estado = 'AGOTADO', version = version + 1, actualizado_en = now() WHERE id = NEW.producto_id;
    ELSIF estado_actual = 'AGOTADO'
            AND EXISTS (SELECT 1 FROM catalogo.articulo a WHERE a.producto_id = NEW.producto_id AND a.stock > 0) THEN
        UPDATE catalogo.producto SET estado = 'ACTIVO', version = version + 1, actualizado_en = now() WHERE id = NEW.producto_id;
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER trg_articulo_disponibilidad
    AFTER INSERT OR UPDATE OF stock ON catalogo.articulo
    FOR EACH ROW EXECUTE FUNCTION catalogo.articulo_disponibilidad();

-- ----------------------------------------------------------------------------
-- RLS ACTIVADA Y FORZADA en las tres tablas nuevas y sus políticas.
-- ----------------------------------------------------------------------------
ALTER TABLE catalogo.articulo ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.articulo FORCE  ROW LEVEL SECURITY;
ALTER TABLE catalogo.valor_atributo ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.valor_atributo FORCE  ROW LEVEL SECURITY;
ALTER TABLE catalogo.limite_de_plan_negocio ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.limite_de_plan_negocio FORCE  ROW LEVEL SECURITY;

CREATE POLICY aislamiento_por_negocio ON catalogo.articulo
    FOR ALL
    USING (negocio_id = catalogo.negocio_activo())
    WITH CHECK (negocio_id = catalogo.negocio_activo());

CREATE POLICY aislamiento_por_negocio ON catalogo.valor_atributo
    FOR ALL
    USING (negocio_id = catalogo.negocio_activo())
    WITH CHECK (negocio_id = catalogo.negocio_activo());

-- Los límites: se leen por negocio activo (para comprobarlos al crear); solo el administrador los escribe, y solo los del negocio
-- activo de su transacción.
CREATE POLICY lectura_por_negocio ON catalogo.limite_de_plan_negocio
    FOR SELECT USING (negocio_id = catalogo.negocio_activo());
CREATE POLICY escritura_admin_insertar ON catalogo.limite_de_plan_negocio
    FOR INSERT WITH CHECK (catalogo.admin_activo() AND negocio_id = catalogo.negocio_activo());
CREATE POLICY escritura_admin_actualizar ON catalogo.limite_de_plan_negocio
    FOR UPDATE
    USING (catalogo.admin_activo() AND negocio_id = catalogo.negocio_activo())
    WITH CHECK (catalogo.admin_activo() AND negocio_id = catalogo.negocio_activo());

-- ----------------------------------------------------------------------------
-- Privilegios mínimos: nada de DELETE ni TRUNCATE (un producto no se borra, se pausa).
-- ----------------------------------------------------------------------------
GRANT UPDATE ON catalogo.producto TO catalogo_aplicacion;
-- `stock_reservado` NO se puede actualizar con el usuario de la aplicación (solo lo moverá el futuro servicio de reservas, con su
-- propio rol): el privilegio de UPDATE se da columna por columna.
GRANT SELECT, INSERT ON catalogo.articulo TO catalogo_aplicacion;
GRANT UPDATE (sku, sku_clave, nombre_articulo, precio_lista, costo, moneda, stock, unidad_venta, version, actualizado_en)
    ON catalogo.articulo TO catalogo_aplicacion;
GRANT SELECT, INSERT, UPDATE ON catalogo.valor_atributo TO catalogo_aplicacion;
GRANT SELECT, INSERT, UPDATE ON catalogo.limite_de_plan_negocio TO catalogo_aplicacion;
