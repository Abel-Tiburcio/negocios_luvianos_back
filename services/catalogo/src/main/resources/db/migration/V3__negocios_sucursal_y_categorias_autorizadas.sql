-- ============================================================================
-- V3 — el negocio completo: alta, solicitud, aprobación, suspensión y categorías autorizadas
--      (docs/84 §3, §4.1, §5.2, §5.3; docs/87 N1 a N28; decisiones 219, 262 y 263)
--
-- QUÉ HAY AQUÍ
--   * `negocio` se completa: versión (control optimista, dos admins a la vez), motivo de suspensión y
--     fecha de cambio; reglas del texto en la base; y un DISPARADOR que hace valer la máquina de estados
--     (BORRADOR -> EN_REVISION -> ACTIVO <-> SUSPENDIDO) aunque alguien llegue a la base sin pasar por el dominio.
--   * `sucursal`: el local (domicilio con pin y horario). `zona_id` queda suelto: `envios` aún no existe.
--   * `negocio_categoria_autorizada`: las categorías CERRADAS que el admin activó para un negocio, con su evidencia.
--   Aquí NO hay precios, dinero ni límites de plan. Nada se borra: no hay DELETE para la aplicación.
--
-- AISLAMIENTO (RLS) — lo que cambia respecto a V1/V2, y por qué
--   La política por id (`aislamiento_por_negocio`) sigue siendo la ÚNICA que deja ESCRIBIR. Se agregan lecturas
--   propias, cada una con su variable de sesión (fijada por transacción, nunca por la petición):
--     negocio.lectura_admin      : admin_activo()                    -> la lista de solicitudes del admin
--     negocio.lectura_publica    : estado = 'ACTIVO'                 -> la ficha pública (solo los aprobados)
--     negocio.lectura_del_dueno  : usuario_dueno_id = dueno_activo() -> «mis negocios» sin negocio activo
--   `dueno_activo()` es la opción más segura que encontré para «los negocios de esta persona»: la política no
--   abre la tabla ni depende de que la consulta recuerde filtrar; la variable la fija solo el adaptador, con el
--   `sub` del token ya validado, y vale solo dentro de la transacción.
--   Un admin que aprueba fija DOS variables: admin_activo() (para leer) y el negocio activo (para escribir ESE
--   negocio y nada más): ninguna política da escritura masiva al admin.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- La persona dueña activa de la transacción (solo «mis negocios»). NULL si no hay variable: sin contexto,
-- ninguna fila.
-- ----------------------------------------------------------------------------
CREATE FUNCTION catalogo.dueno_activo() RETURNS uuid
    LANGUAGE sql STABLE
    AS $$ SELECT nullif(current_setting('app.dueno_id', true), '')::uuid $$;

REVOKE ALL ON FUNCTION catalogo.dueno_activo() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION catalogo.dueno_activo() TO catalogo_aplicacion;

-- ----------------------------------------------------------------------------
-- negocio: columnas nuevas y reglas del texto
-- ----------------------------------------------------------------------------
ALTER TABLE catalogo.negocio
    ADD COLUMN motivo_suspension text,
    ADD COLUMN version           bigint      NOT NULL DEFAULT 0,
    ADD COLUMN actualizado_en    timestamptz NOT NULL DEFAULT now();

ALTER TABLE catalogo.negocio
    ADD CONSTRAINT chk_negocio_nombre_texto CHECK (
        char_length(btrim(nombre_comercial)) <= 120 AND nombre_comercial !~ '[[:cntrl:]]'),
    ADD CONSTRAINT chk_negocio_descripcion CHECK (
        descripcion IS NULL OR (char_length(descripcion) <= 2000 AND descripcion !~ '[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]')),
    ADD CONSTRAINT chk_negocio_telefono CHECK (telefono IS NULL OR telefono ~ '^\+?[0-9]{10,15}$'),
    ADD CONSTRAINT chk_negocio_logo CHECK (logo_url IS NULL OR (logo_url ~ '^https://[^[:space:][:cntrl:]]+$' AND char_length(logo_url) <= 500)),
    -- El motivo de un rechazo solo existe mientras el negocio está de vuelta en BORRADOR (el dueño lo lee y corrige).
    ADD CONSTRAINT chk_negocio_motivo_rechazo CHECK (
        motivo_rechazo IS NULL OR (estado = 'BORRADOR' AND btrim(motivo_rechazo) <> '' AND char_length(motivo_rechazo) <= 500)),
    -- Un SUSPENDIDO siempre dice por qué (N15); cualquier otro estado no arrastra un motivo viejo.
    ADD CONSTRAINT chk_negocio_motivo_suspension CHECK (
        (estado = 'SUSPENDIDO' AND motivo_suspension IS NOT NULL AND btrim(motivo_suspension) <> ''
            AND char_length(motivo_suspension) <= 500)
        OR (estado <> 'SUSPENDIDO' AND motivo_suspension IS NULL));

CREATE INDEX idx_negocio_estado ON catalogo.negocio (estado, creado_en DESC);

-- ----------------------------------------------------------------------------
-- sucursal — el local: domicilio con pin y horario (docs/84 §3). Una por negocio en este paso; `zona_id` suelto.
-- Se puede guardar a medias (docs/41 §5): sin domicilio las tres columnas del domicilio van nulas JUNTAS.
-- lat/lng van en NUMERIC (nunca en coma flotante). horario: lista de tramos {dia, abre, cierra}.
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.sucursal (
    id              uuid          NOT NULL,
    negocio_id      uuid          NOT NULL,
    direccion       text,
    lat             numeric(9, 6),
    lng             numeric(9, 6),
    zona_id         uuid,
    horario         jsonb,
    activa          boolean       NOT NULL DEFAULT true,
    creado_en       timestamptz   NOT NULL,
    actualizado_en  timestamptz   NOT NULL,

    CONSTRAINT pk_sucursal PRIMARY KEY (id),
    CONSTRAINT fk_sucursal_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id),
    CONSTRAINT chk_sucursal_domicilio_completo CHECK (
        (direccion IS NULL AND lat IS NULL AND lng IS NULL)
        OR (direccion IS NOT NULL AND lat IS NOT NULL AND lng IS NOT NULL)),
    CONSTRAINT chk_sucursal_pin_rango CHECK (
        (lat IS NULL OR lat BETWEEN -90 AND 90) AND (lng IS NULL OR lng BETWEEN -180 AND 180)),
    CONSTRAINT chk_sucursal_direccion CHECK (
        direccion IS NULL OR (btrim(direccion) <> '' AND char_length(direccion) <= 300 AND direccion !~ '[[:cntrl:]]')),
    CONSTRAINT chk_sucursal_horario CHECK (
        horario IS NULL OR (jsonb_typeof(horario) = 'array' AND jsonb_array_length(horario) BETWEEN 1 AND 28))
);

-- Una sola sucursal por negocio mientras el producto no pida más (una migración futura lo cambia).
CREATE UNIQUE INDEX uq_sucursal_negocio ON catalogo.sucursal (negocio_id);

-- ----------------------------------------------------------------------------
-- negocio_categoria_autorizada — las CERRADAS que el admin activó para un negocio (docs/84 §3, C4, C5).
-- Inmutable: la aplicación solo SELECT e INSERT. Una prohibida o una abierta nunca entra aquí.
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.negocio_categoria_autorizada (
    id              uuid        NOT NULL,
    negocio_id      uuid        NOT NULL,
    categoria_id    uuid        NOT NULL,
    evidencia_ref   text        NOT NULL,
    autorizado_por  uuid        NOT NULL,
    autorizado_en   timestamptz NOT NULL,

    CONSTRAINT pk_negocio_categoria_autorizada PRIMARY KEY (id),
    CONSTRAINT fk_nca_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id),
    CONSTRAINT fk_nca_categoria FOREIGN KEY (categoria_id) REFERENCES catalogo.categoria (id),
    CONSTRAINT chk_nca_evidencia CHECK (
        btrim(evidencia_ref) <> '' AND char_length(evidencia_ref) <= 500 AND evidencia_ref !~ '[[:cntrl:]]')
);

CREATE UNIQUE INDEX uq_negocio_categoria_autorizada ON catalogo.negocio_categoria_autorizada (negocio_id, categoria_id);

-- ----------------------------------------------------------------------------
-- Reglas que ningún CHECK puede expresar (miran otra fila o la variable de sesión). Corren con el usuario de la
-- aplicación; la lectura de categoría y de sucursal está permitida en esas transacciones.
-- ----------------------------------------------------------------------------
CREATE FUNCTION catalogo.negocio_reglas() RETURNS trigger
    LANGUAGE plpgsql AS $$
DECLARE
    completo boolean;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.estado <> 'BORRADOR' THEN
            RAISE EXCEPTION 'Un negocio nuevo nace en BORRADOR' USING ERRCODE = 'check_violation';
        END IF;
        RETURN NEW;
    END IF;
    IF NEW.id <> OLD.id OR NEW.usuario_dueno_id <> OLD.usuario_dueno_id OR NEW.creado_en <> OLD.creado_en THEN
        RAISE EXCEPTION 'Un negocio no cambia de identificador, de duena ni de fecha de creacion' USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.estado = OLD.estado THEN
        RETURN NEW;
    END IF;
    IF NOT ((OLD.estado = 'BORRADOR' AND NEW.estado = 'EN_REVISION')
         OR (OLD.estado = 'EN_REVISION' AND NEW.estado IN ('ACTIVO', 'BORRADOR'))
         OR (OLD.estado = 'ACTIVO' AND NEW.estado IN ('SUSPENDIDO', 'EN_REVISION'))
         OR (OLD.estado = 'SUSPENDIDO' AND NEW.estado = 'ACTIVO')) THEN
        RAISE EXCEPTION 'Transicion de estado de negocio no permitida' USING ERRCODE = 'check_violation';
    END IF;
    -- Solo dos pasos los da la persona dueña (pedir revisión, y que un cambio de domicilio o categorías lo devuelva a
    -- revisión); aprobar, rechazar, suspender y reactivar son del administrador, y la base lo exige.
    IF NOT ((OLD.estado = 'BORRADOR' AND NEW.estado = 'EN_REVISION')
         OR (OLD.estado = 'ACTIVO' AND NEW.estado = 'EN_REVISION')) THEN
        IF NOT catalogo.admin_activo() THEN
            RAISE EXCEPTION 'Ese cambio de estado solo lo hace el administrador' USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    IF NEW.estado IN ('EN_REVISION', 'ACTIVO') THEN
        SELECT (NEW.telefono IS NOT NULL AND NEW.categoria_principal_id IS NOT NULL
                AND EXISTS (SELECT 1 FROM catalogo.sucursal s
                            WHERE s.negocio_id = NEW.id AND s.activa AND s.direccion IS NOT NULL AND s.horario IS NOT NULL))
          INTO completo;
        IF NOT completo THEN
            RAISE EXCEPTION 'El negocio no tiene los datos completos' USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_negocio_reglas
    BEFORE INSERT OR UPDATE ON catalogo.negocio
    FOR EACH ROW EXECUTE FUNCTION catalogo.negocio_reglas();

CREATE FUNCTION catalogo.negocio_categoria_autorizada_reglas() RETURNS trigger
    LANGUAGE plpgsql AS $$
DECLARE
    apertura text;
BEGIN
    SELECT estado_apertura INTO apertura FROM catalogo.categoria WHERE id = NEW.categoria_id;
    IF apertura IS DISTINCT FROM 'CERRADA' THEN
        RAISE EXCEPTION 'Solo se autoriza una categoria CERRADA' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_negocio_categoria_autorizada_reglas
    BEFORE INSERT ON catalogo.negocio_categoria_autorizada
    FOR EACH ROW EXECUTE FUNCTION catalogo.negocio_categoria_autorizada_reglas();

-- ----------------------------------------------------------------------------
-- RLS ACTIVADA Y FORZADA en las dos tablas nuevas y las políticas.
-- ----------------------------------------------------------------------------
ALTER TABLE catalogo.sucursal ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.sucursal FORCE  ROW LEVEL SECURITY;
ALTER TABLE catalogo.negocio_categoria_autorizada ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.negocio_categoria_autorizada FORCE  ROW LEVEL SECURITY;

-- negocio: además de `aislamiento_por_negocio` (V1, la única que escribe), tres lecturas propias.
CREATE POLICY lectura_admin ON catalogo.negocio FOR SELECT USING (catalogo.admin_activo());
CREATE POLICY lectura_publica ON catalogo.negocio FOR SELECT USING (estado = 'ACTIVO');
CREATE POLICY lectura_del_dueno ON catalogo.negocio FOR SELECT USING (usuario_dueno_id = catalogo.dueno_activo());

-- sucursal: por negocio activo (lee y escribe la persona dueña) y lectura del admin para revisar el local.
CREATE POLICY aislamiento_por_negocio ON catalogo.sucursal
    FOR ALL
    USING (negocio_id = catalogo.negocio_activo())
    WITH CHECK (negocio_id = catalogo.negocio_activo());
CREATE POLICY lectura_admin ON catalogo.sucursal FOR SELECT USING (catalogo.admin_activo());

-- categorías autorizadas: se leen por negocio activo (para validar lo que elige la persona dueña) o como admin;
-- solo se INSERTAN como admin y sobre el negocio activo. No hay política de UPDATE ni de DELETE.
CREATE POLICY lectura_por_negocio ON catalogo.negocio_categoria_autorizada
    FOR SELECT USING (negocio_id = catalogo.negocio_activo());
CREATE POLICY lectura_admin ON catalogo.negocio_categoria_autorizada FOR SELECT USING (catalogo.admin_activo());
CREATE POLICY escritura_admin_insertar ON catalogo.negocio_categoria_autorizada
    FOR INSERT WITH CHECK (catalogo.admin_activo() AND negocio_id = catalogo.negocio_activo());

-- ----------------------------------------------------------------------------
-- Privilegios mínimos: nada de DELETE ni TRUNCATE en ninguna (un negocio no se borra, se suspende).
-- ----------------------------------------------------------------------------
GRANT INSERT, UPDATE ON catalogo.negocio TO catalogo_aplicacion;
GRANT SELECT, INSERT, UPDATE ON catalogo.sucursal TO catalogo_aplicacion;
GRANT SELECT, INSERT ON catalogo.negocio_categoria_autorizada TO catalogo_aplicacion;
