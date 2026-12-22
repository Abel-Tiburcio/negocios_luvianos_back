-- ============================================================================
-- V5 — tabla única de auditoría: `auditoria` (cambio U, docs/83 §1, decisiones 253 y 254)
--
-- QUÉ ES: el rastro de las operaciones sensibles. UNA sola tabla que une los dos
-- diseños que los documentos tenían por separado:
--   * docs/39 §4.10 `auditoria_acceso`: quién entró, a qué, con qué permiso, si se negó.
--   * docs/06 §4    `auditoria`       : quién cambió qué, con el antes y el después.
-- Campos unidos: `objeto` (docs/39) y `entidad` (docs/06) son lo MISMO y aquí se
-- llama `entidad`. No hay ningún campo fuera de esos dos documentos.
--
-- INMUTABLE: nadie edita ni borra una fila (decisión 253, docs/39 §4.10). Se impide
-- con TRIGGERS, no solo con permisos: el usuario de la aplicación suele ser el DUEÑO
-- de la tabla y a un dueño los GRANT/REVOKE no lo frenan; un trigger sí.
--
-- RETENCIÓN: 2 años (decisión 253). Es una POLÍTICA, no código: aquí NO hay borrado.
-- Cuando toque depurar, se hará con una migración o un procedimiento aprobado aparte,
-- que tendrá que desactivar el trigger a propósito y a la vista de todos.
--
-- Sin llaves foráneas A PROPÓSITO (igual que `usuario_rol.negocio_id`): `usuario_id`
-- es NULL cuando falló un login, `negocio_id` vive en otro servicio, y la auditoría
-- debe sobrevivir aunque la cuenta pase a BAJA o se anonimice.
-- ============================================================================

SET search_path TO identidad, public;

CREATE TABLE auditoria (
    id              uuid        NOT NULL,
    -- Quién actuó. NULL si no hay persona identificada (login fallido, sistema).
    usuario_id      uuid,
    accion          text        NOT NULL,
    -- Sobre qué tipo de cosa (docs/39 `objeto`, docs/06 `entidad`) y cuál en concreto.
    entidad         text        NOT NULL,
    entidad_id      uuid,
    negocio_id      uuid,
    -- docs/39: `permiso_usado{tipo,ref}?` — en dos columnas, las dos o ninguna.
    permiso_tipo    text,
    permiso_ref     text,
    resultado       text        NOT NULL,
    origen          text        NOT NULL,
    ip              inet,
    user_agent      text,
    -- docs/06: el dato antes y después. JSONB, sin contraseñas, tokens ni códigos
    -- (el dominio los enmascara antes de llegar aquí; ver EventoDeAuditoria).
    datos_antes     jsonb,
    datos_despues   jsonb,
    creado_en       timestamptz NOT NULL,

    CONSTRAINT pk_auditoria PRIMARY KEY (id),

    CONSTRAINT chk_auditoria_resultado CHECK (resultado IN ('ok', 'negado')),
    CONSTRAINT chk_auditoria_origen CHECK (origen IN ('web', 'android', 'ios', 'sistema')),
    CONSTRAINT chk_auditoria_permiso CHECK (
        (permiso_tipo IS NULL AND permiso_ref IS NULL)
        OR (permiso_tipo IS NOT NULL AND permiso_ref IS NOT NULL)
    ),
    CONSTRAINT chk_auditoria_accion CHECK (length(btrim(accion)) > 0),
    CONSTRAINT chk_auditoria_entidad CHECK (length(btrim(entidad)) > 0)
);

-- «¿Qué hizo esta persona?», «¿qué le pasó a esta cosa?» y «¿qué hay más viejo que la
-- retención?» (la depuración futura). Tres consultas, tres índices; ninguno de más.
CREATE INDEX idx_auditoria_usuario ON auditoria (usuario_id, creado_en DESC);
CREATE INDEX idx_auditoria_entidad ON auditoria (entidad, entidad_id, creado_en DESC);
CREATE INDEX idx_auditoria_creado ON auditoria (creado_en);

-- ----------------------------------------------------------------------------
-- Inmutabilidad (decisión 253): UPDATE, DELETE y TRUNCATE fallan SIEMPRE.
-- ----------------------------------------------------------------------------

CREATE FUNCTION auditoria_es_inmutable() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'La tabla identidad.auditoria es inmutable: % no esta permitido', TG_OP
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER trg_auditoria_sin_update_delete
    BEFORE UPDATE OR DELETE ON auditoria
    FOR EACH ROW EXECUTE FUNCTION auditoria_es_inmutable();

-- TRUNCATE no dispara los triggers de fila: sin este, vaciar la tabla sería un atajo.
CREATE TRIGGER trg_auditoria_sin_truncate
    BEFORE TRUNCATE ON auditoria
    FOR EACH STATEMENT EXECUTE FUNCTION auditoria_es_inmutable();

-- Segunda red: aunque el trigger se quitara, quien no es dueño no tiene estos permisos.
REVOKE UPDATE, DELETE, TRUNCATE ON auditoria FROM PUBLIC;
