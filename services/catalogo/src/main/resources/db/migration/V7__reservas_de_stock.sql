-- ============================================================================
-- V7 — reservas de stock (docs/84 §5.4, R8 a R10; docs/94 RV1 a RV27; decisiones 263 y 276)
--
-- QUÉ HAY AQUÍ
--   * `servicio_activo()`: la marca de «lo hace un servicio» de la transacción (como admin_activo). Solo la fija
--     TransaccionSpring.ejecutarComoServicio, después de validar un token de servicio. Las llamadas internas de `pedidos` no
--     traen negocio (el pedido trae artículos y de ellos sale el negocio), así que la base necesita su propio modo de acceso.
--   * `reserva_stock`: un renglón por (pedido, artículo). Todos los renglones de UNA llamada comparten `reserva_id`: es lo que
--     `pedidos` guarda y manda para consumir o liberar (todo o nada). `negocio_id` va para la RLS y la llave foránea compuesta
--     obliga a que sea el negocio del artículo. La unicidad (pedido_id, articulo_id) hace que repetir la llamada sea idempotente.
--   * RLS ACTIVADA Y FORZADA: la tabla solo se ve y se escribe con la marca de servicio (ni la persona dueña ni el admin la tocan).
--     Para reservar, consumir y liberar el servicio también necesita LEER negocio, producto y artículo sin negocio activo y
--     ESCRIBIR producto y artículo (lo reservado, el stock y el estado AGOTADO): cada política nueva exige `servicio_activo()`.
--   * Las reservas NO se borran ni se reescriben: la aplicación solo puede cambiar `estado` y `actualizado_en` (privilegio por
--     columna), y un disparador deja pasar únicamente ACTIVA -> CONSUMIDA o LIBERADA (RV24).
--   * `stock_reservado` solo lo mueve el servicio: la aplicación recibe UPDATE de esa columna, pero un disparador del artículo
--     rechaza el cambio si la transacción no trae la marca de servicio (una edición del dueño nunca lo toca).
--   * Índices: la caducidad (reservas ACTIVA por vencer), el grupo de una llamada y las ACTIVA de un artículo.
-- ============================================================================

CREATE FUNCTION catalogo.servicio_activo() RETURNS boolean
    LANGUAGE sql STABLE
    AS $$ SELECT coalesce(current_setting('app.servicio', true), '') = 'true' $$;

REVOKE ALL ON FUNCTION catalogo.servicio_activo() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION catalogo.servicio_activo() TO catalogo_aplicacion;

-- ----------------------------------------------------------------------------
-- reserva_stock — docs/84 §3
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.reserva_stock (
    id              uuid        NOT NULL,
    reserva_id      uuid        NOT NULL,
    articulo_id     uuid        NOT NULL,
    negocio_id      uuid        NOT NULL,
    pedido_id       uuid        NOT NULL,
    cantidad        integer     NOT NULL,
    expira_en       timestamptz NOT NULL,
    estado          text        NOT NULL,
    servicio        text        NOT NULL,
    creado_en       timestamptz NOT NULL,
    actualizado_en  timestamptz NOT NULL,

    CONSTRAINT pk_reserva_stock PRIMARY KEY (id),
    CONSTRAINT fk_reserva_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id),
    CONSTRAINT fk_reserva_articulo FOREIGN KEY (articulo_id, negocio_id) REFERENCES catalogo.articulo (id, negocio_id),
    CONSTRAINT chk_reserva_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_reserva_estado CHECK (estado IN ('ACTIVA', 'CONSUMIDA', 'LIBERADA')),
    CONSTRAINT chk_reserva_vigencia CHECK (expira_en > creado_en),
    CONSTRAINT chk_reserva_servicio CHECK (
        btrim(servicio) <> '' AND char_length(servicio) <= 64 AND servicio !~ '[[:cntrl:]]')
);

-- Un artículo se reserva una sola vez por pedido: repetir la llamada no duplica nada (R10) y un cuerpo distinto se descubre.
CREATE UNIQUE INDEX uq_reserva_pedido_articulo ON catalogo.reserva_stock (pedido_id, articulo_id);
-- La caducidad recorre solo lo vigente por vencer, del más viejo al más nuevo.
CREATE INDEX idx_reserva_vencimiento ON catalogo.reserva_stock (expira_en, id) WHERE estado = 'ACTIVA';
-- Consumir y liberar buscan todos los renglones de una llamada.
CREATE INDEX idx_reserva_grupo ON catalogo.reserva_stock (reserva_id, id);
-- Lo que un artículo tiene apartado ahora.
CREATE INDEX idx_reserva_articulo_activa ON catalogo.reserva_stock (articulo_id) WHERE estado = 'ACTIVA';

-- ----------------------------------------------------------------------------
-- Disparadores. Los cuerpos los vigila la guardia de arranque (cuenta y huella md5): si se editan, se recalculan allí.
-- ----------------------------------------------------------------------------
CREATE FUNCTION catalogo.reserva_stock_reglas() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.estado <> 'ACTIVA' THEN
            RAISE EXCEPTION 'Una reserva nueva nace ACTIVA' USING ERRCODE = 'check_violation';
        END IF;
        RETURN NEW;
    END IF;
    IF NEW.id <> OLD.id OR NEW.reserva_id <> OLD.reserva_id OR NEW.articulo_id <> OLD.articulo_id
            OR NEW.negocio_id <> OLD.negocio_id OR NEW.pedido_id <> OLD.pedido_id OR NEW.cantidad <> OLD.cantidad
            OR NEW.expira_en <> OLD.expira_en OR NEW.servicio <> OLD.servicio OR NEW.creado_en <> OLD.creado_en THEN
        RAISE EXCEPTION 'Una reserva solo cambia de estado' USING ERRCODE = 'check_violation';
    END IF;
    IF NOT (OLD.estado = 'ACTIVA' AND NEW.estado IN ('CONSUMIDA', 'LIBERADA')) THEN
        RAISE EXCEPTION 'Transicion de estado de reserva no permitida' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_reserva_stock_reglas
    BEFORE INSERT OR UPDATE ON catalogo.reserva_stock
    FOR EACH ROW EXECUTE FUNCTION catalogo.reserva_stock_reglas();

-- Lo reservado de un artículo solo lo mueve el servicio de reservas (la edición del dueño nunca lo cambia).
CREATE FUNCTION catalogo.articulo_reservas() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.stock_reservado <> OLD.stock_reservado AND NOT catalogo.servicio_activo() THEN
        RAISE EXCEPTION 'Lo reservado solo lo mueve el servicio de reservas' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_articulo_reservas
    BEFORE UPDATE ON catalogo.articulo
    FOR EACH ROW EXECUTE FUNCTION catalogo.articulo_reservas();

-- ----------------------------------------------------------------------------
-- RLS ACTIVADA Y FORZADA y políticas del modo servicio.
-- ----------------------------------------------------------------------------
ALTER TABLE catalogo.reserva_stock ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.reserva_stock FORCE  ROW LEVEL SECURITY;

CREATE POLICY lectura_servicio ON catalogo.reserva_stock
    FOR SELECT USING (catalogo.servicio_activo());
CREATE POLICY escritura_servicio_insertar ON catalogo.reserva_stock
    FOR INSERT WITH CHECK (catalogo.servicio_activo());
CREATE POLICY escritura_servicio_actualizar ON catalogo.reserva_stock
    FOR UPDATE USING (catalogo.servicio_activo()) WITH CHECK (catalogo.servicio_activo());

-- El servicio lee el negocio, el producto y el artículo (de cualquier negocio: no sabe cuál es hasta leer el artículo) y escribe
-- el producto y el artículo (AGOTADO, lo reservado y el stock). Las columnas que puede cambiar las limitan los privilegios.
CREATE POLICY lectura_servicio ON catalogo.negocio
    FOR SELECT USING (catalogo.servicio_activo());
CREATE POLICY lectura_servicio ON catalogo.producto
    FOR SELECT USING (catalogo.servicio_activo());
CREATE POLICY escritura_servicio_actualizar ON catalogo.producto
    FOR UPDATE USING (catalogo.servicio_activo()) WITH CHECK (catalogo.servicio_activo());
CREATE POLICY lectura_servicio ON catalogo.articulo
    FOR SELECT USING (catalogo.servicio_activo());
CREATE POLICY escritura_servicio_actualizar ON catalogo.articulo
    FOR UPDATE USING (catalogo.servicio_activo()) WITH CHECK (catalogo.servicio_activo());

-- ----------------------------------------------------------------------------
-- Privilegios mínimos: la reserva se lee, se agrega y solo cambia de estado; nunca DELETE ni TRUNCATE.
-- ----------------------------------------------------------------------------
GRANT SELECT, INSERT ON catalogo.reserva_stock TO catalogo_aplicacion;
GRANT UPDATE (estado, actualizado_en) ON catalogo.reserva_stock TO catalogo_aplicacion;
GRANT UPDATE (stock_reservado) ON catalogo.articulo TO catalogo_aplicacion;
