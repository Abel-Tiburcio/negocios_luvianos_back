-- ============================================================================
-- V1 — esquema `catalogo`: negocio, producto, auditoría y aislamiento por RLS
--      (docs/84 §3 y §9 paso 1; decisiones 209 y 261; AGENTS.md regla 4)
--
-- QUÉ HAY AQUÍ: lo mínimo para demostrar el aislamiento entre negocios (criterio de la
-- Fase 1): `negocio`, `producto` y la tabla propia `auditoria` (mismo formato que
-- identidad.auditoria, decisión 261). Sucursal, categoría, artículo, fotos y reservas
-- llegan en sus pasos (docs/84 §9) con sus propias migraciones. Aquí NO hay precios ni
-- dinero: el precio vive en el artículo (paso 4) y será DECIMAL(12,2).
--
-- AISLAMIENTO (RLS): cada tabla con `negocio_id` queda con ROW LEVEL SECURITY
-- ACTIVADA y FORZADA (FORCE: ni el dueño de la tabla se la salta). La política compara
-- `negocio_id` con la variable de sesión `app.negocio_id`, que la aplicación fija POR
-- TRANSACCIÓN con set_config(..., true). Sin variable: 0 filas (falla cerrada).
-- La aplicación se conecta con un usuario miembro de `catalogo_aplicacion`: SIN
-- BYPASSRLS, SIN superusuario y SIN ser dueño de las tablas (el dueño es quien migra).
-- ============================================================================

-- ----------------------------------------------------------------------------
-- Rol de la aplicación (grupo sin login). El usuario con login y su contraseña NO se
-- crean aquí (no hay secretos en el repositorio): ver infra/scripts/preparar-catalogo.sh.
-- ----------------------------------------------------------------------------
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'catalogo_aplicacion') THEN
        CREATE ROLE catalogo_aplicacion NOLOGIN NOSUPERUSER NOBYPASSRLS NOCREATEDB NOCREATEROLE;
    END IF;
    -- Si ya existía mal configurado, la migración se niega: un rol que se salta la RLS
    -- dejaría todo el aislamiento en papel.
    IF EXISTS (SELECT 1 FROM pg_roles
               WHERE rolname = 'catalogo_aplicacion' AND (rolsuper OR rolbypassrls)) THEN
        RAISE EXCEPTION 'El rol catalogo_aplicacion no puede ser superusuario ni tener BYPASSRLS';
    END IF;
END
$$;

CREATE SCHEMA IF NOT EXISTS catalogo;
REVOKE ALL ON SCHEMA catalogo FROM PUBLIC;
GRANT USAGE ON SCHEMA catalogo TO catalogo_aplicacion;

-- ----------------------------------------------------------------------------
-- El negocio activo de la transacción. Devuelve NULL si no hay variable (o está vacía):
-- ninguna política da paso con NULL, así que sin contexto no se ve nada. Un valor que no
-- es UUID hace fallar la consulta (también cerrado). Se declara SQL y STABLE para que el
-- planificador la evalúe una vez por consulta y pueda usar los índices.
-- ----------------------------------------------------------------------------
CREATE FUNCTION catalogo.negocio_activo() RETURNS uuid
    LANGUAGE sql STABLE
    AS $$ SELECT nullif(current_setting('app.negocio_id', true), '')::uuid $$;

REVOKE ALL ON FUNCTION catalogo.negocio_activo() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION catalogo.negocio_activo() TO catalogo_aplicacion;

-- ----------------------------------------------------------------------------
-- negocio (el inquilino) — docs/84 §3 y docs/06 §3
-- Los nombres pueden repetirse (decisión 219): no hay UNIQUE sobre nombre_comercial.
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.negocio (
    id                      uuid        NOT NULL,
    usuario_dueno_id        uuid        NOT NULL,
    nombre_comercial        text        NOT NULL,
    descripcion             text,
    logo_url                text,
    telefono                text,
    categoria_principal_id  uuid,
    estado                  text        NOT NULL DEFAULT 'BORRADOR',
    motivo_rechazo          text,
    municipio_id            uuid,
    creado_en               timestamptz NOT NULL,

    CONSTRAINT pk_negocio PRIMARY KEY (id),
    CONSTRAINT chk_negocio_estado CHECK (estado IN ('BORRADOR', 'EN_REVISION', 'ACTIVO', 'SUSPENDIDO')),
    CONSTRAINT chk_negocio_nombre CHECK (length(btrim(nombre_comercial)) > 0)
);

CREATE INDEX idx_negocio_dueno ON catalogo.negocio (usuario_dueno_id);

-- ----------------------------------------------------------------------------
-- producto — docs/84 §3. El precio y el stock NO viven aquí (van en el artículo).
-- categoria_id queda sin llave foránea hasta que exista `categoria` (paso 2).
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.producto (
    id                      uuid          NOT NULL,
    negocio_id              uuid          NOT NULL,
    categoria_id            uuid,
    nombre                  text          NOT NULL,
    descripcion             text,
    peso_kg                 numeric(8, 3),
    alto_cm                 numeric(8, 2),
    ancho_cm                numeric(8, 2),
    largo_cm                numeric(8, 2),
    es_fragil               boolean       NOT NULL DEFAULT false,
    requiere_refrigeracion  boolean       NOT NULL DEFAULT false,
    estado                  text          NOT NULL DEFAULT 'BORRADOR',
    creado_en               timestamptz   NOT NULL,

    CONSTRAINT pk_producto PRIMARY KEY (id),
    CONSTRAINT fk_producto_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id),
    CONSTRAINT chk_producto_estado CHECK (estado IN ('BORRADOR', 'ACTIVO', 'PAUSADO', 'AGOTADO')),
    CONSTRAINT chk_producto_nombre CHECK (length(btrim(nombre)) > 0),
    CONSTRAINT chk_producto_medidas CHECK (
        (peso_kg IS NULL OR peso_kg > 0) AND (alto_cm IS NULL OR alto_cm > 0)
        AND (ancho_cm IS NULL OR ancho_cm > 0) AND (largo_cm IS NULL OR largo_cm > 0)),
    -- docs/84 R3 (docs/05 §4): fuera de BORRADOR el producto ya trae peso, medidas y categoría.
    CONSTRAINT chk_producto_publicable CHECK (
        estado = 'BORRADOR'
        OR (peso_kg IS NOT NULL AND alto_cm IS NOT NULL AND ancho_cm IS NOT NULL
            AND largo_cm IS NOT NULL AND categoria_id IS NOT NULL))
);

CREATE INDEX idx_producto_negocio ON catalogo.producto (negocio_id, creado_en DESC);

-- ----------------------------------------------------------------------------
-- auditoria — mismo formato que identidad.auditoria (decisión 261; V5 de identidad).
-- Inmutable por TRIGGERS (UPDATE, DELETE y TRUNCATE fallan siempre) y sin llaves foráneas
-- a propósito: debe sobrevivir a lo que audita. Retención de 2 años: política, no código.
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.auditoria (
    id              uuid        NOT NULL,
    usuario_id      uuid,
    accion          text        NOT NULL,
    entidad         text        NOT NULL,
    entidad_id      uuid,
    negocio_id      uuid,
    permiso_tipo    text,
    permiso_ref     text,
    resultado       text        NOT NULL,
    origen          text        NOT NULL,
    ip              inet,
    user_agent      text,
    datos_antes     jsonb,
    datos_despues   jsonb,
    creado_en       timestamptz NOT NULL,

    CONSTRAINT pk_auditoria PRIMARY KEY (id),
    CONSTRAINT chk_auditoria_resultado CHECK (resultado IN ('ok', 'negado')),
    CONSTRAINT chk_auditoria_origen CHECK (origen IN ('web', 'android', 'ios', 'sistema')),
    CONSTRAINT chk_auditoria_permiso CHECK (
        (permiso_tipo IS NULL AND permiso_ref IS NULL)
        OR (permiso_tipo IS NOT NULL AND permiso_ref IS NOT NULL)),
    CONSTRAINT chk_auditoria_accion CHECK (length(btrim(accion)) > 0),
    CONSTRAINT chk_auditoria_entidad CHECK (length(btrim(entidad)) > 0)
);

CREATE INDEX idx_auditoria_usuario ON catalogo.auditoria (usuario_id, creado_en DESC);
CREATE INDEX idx_auditoria_entidad ON catalogo.auditoria (entidad, entidad_id, creado_en DESC);
CREATE INDEX idx_auditoria_negocio ON catalogo.auditoria (negocio_id, creado_en DESC);
CREATE INDEX idx_auditoria_creado ON catalogo.auditoria (creado_en);

CREATE FUNCTION catalogo.auditoria_es_inmutable() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'La tabla catalogo.auditoria es inmutable: % no esta permitido', TG_OP
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER trg_auditoria_sin_update_delete
    BEFORE UPDATE OR DELETE ON catalogo.auditoria
    FOR EACH ROW EXECUTE FUNCTION catalogo.auditoria_es_inmutable();

CREATE TRIGGER trg_auditoria_sin_truncate
    BEFORE TRUNCATE ON catalogo.auditoria
    FOR EACH STATEMENT EXECUTE FUNCTION catalogo.auditoria_es_inmutable();

-- ----------------------------------------------------------------------------
-- RLS ACTIVADA Y FORZADA en TODA tabla con `negocio_id` (o que es el negocio).
-- ----------------------------------------------------------------------------
ALTER TABLE catalogo.negocio  ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.negocio  FORCE  ROW LEVEL SECURITY;
ALTER TABLE catalogo.producto ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.producto FORCE  ROW LEVEL SECURITY;
ALTER TABLE catalogo.auditoria ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.auditoria FORCE  ROW LEVEL SECURITY;

-- Una sola política por tabla, para todas las operaciones: USING decide qué filas se ven,
-- se actualizan o se borran; WITH CHECK impide ESCRIBIR una fila de otro negocio.
CREATE POLICY aislamiento_por_negocio ON catalogo.negocio
    FOR ALL
    USING (id = catalogo.negocio_activo())
    WITH CHECK (id = catalogo.negocio_activo());

CREATE POLICY aislamiento_por_negocio ON catalogo.producto
    FOR ALL
    USING (negocio_id = catalogo.negocio_activo())
    WITH CHECK (negocio_id = catalogo.negocio_activo());

-- La auditoría solo se AGREGA (también el rechazo de quien pidió un negocio ajeno, que se
-- anota sobre el negocio pedido). No hay política de lectura: leer la auditoría será de un
-- rol de administración con su propia política, no de la aplicación.
CREATE POLICY solo_agregar ON catalogo.auditoria
    FOR INSERT
    WITH CHECK (true);

-- ----------------------------------------------------------------------------
-- Privilegios mínimos de la aplicación: nada de DELETE (un producto no se borra, se
-- pausa), nada de UPDATE todavía (llega con su paso) y la auditoría solo se inserta.
-- ----------------------------------------------------------------------------
GRANT SELECT ON catalogo.negocio TO catalogo_aplicacion;
GRANT SELECT, INSERT ON catalogo.producto TO catalogo_aplicacion;
GRANT INSERT ON catalogo.auditoria TO catalogo_aplicacion;
