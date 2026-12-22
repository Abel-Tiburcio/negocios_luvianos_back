-- ============================================================================
-- V8 — invitación de empleados y de personal de plataforma (cambio I, decisiones 218, 234, 250,
--      257 y 258; docs/83 §4, docs/41 §2.3, docs/52 §5, docs/43 acciones 10 y 13)
--
-- QUÉ ES: el dueño (o el admin) pone un correo y un rol; a esa persona le llega un enlace y, al
-- aceptarlo, recibe el rol (y, si no tenía cuenta, define su propia contraseña).
--
-- EL ENLACE NUNCA ESTÁ EN LA BASE: `token_hash` guarda solo el SHA-256 del valor aleatorio que viaja
-- en el correo. Con la base en la mano no se puede reconstruir ningún enlace.
--
-- UNA SOLA PENDIENTE: el índice parcial `uq_invitacion_pendiente` impide dos invitaciones PENDIENTE al
-- mismo correo, rol y negocio (I8: al reinvitar, la anterior pasa a ANULADA en la misma transacción).
-- `negocio_id` NULL (rol de plataforma) se compara como un uuid de ceros: en PostgreSQL dos NULL no
-- chocan entre sí y el índice no protegería a la plataforma (mismo hueco que cerró V4).
--
-- AISLAMIENTO POR NEGOCIO (AGENTS.md regla 4): `negocio_id` va en la fila y TODA lectura o cambio por
-- dueño filtra por él en el caso de uso (solo el dueño de ESE negocio invita y anula). Igual que en
-- `usuario_rol` (V4), el negocio vive en otro servicio: sin llave foránea y sin RLS, que este servicio
-- no usa en ninguna tabla.
--
-- ACEPTAR ES DE UN SOLO USO Y ATÓMICO: pasa de PENDIENTE a ACEPTADA con un UPDATE condicionado; de dos
-- aceptaciones simultáneas solo una cambia la fila (aceptada_en y usuario_id los fija ese mismo UPDATE).
-- `usuario_id` apunta a `usuario` con una llave DIFERIDA: el UPDATE que gasta el enlace va antes de
-- insertar la cuenta, y la llave se comprueba al confirmar la transacción.
-- ============================================================================

SET search_path TO identidad, public;

CREATE TABLE invitacion (
    id              uuid        NOT NULL,
    -- Correo ya normalizado (minúsculas, sin espacios), igual que `Correo` en el dominio.
    correo          text        NOT NULL,
    rol             text        NOT NULL,
    -- NULL = rol de plataforma (operador, soporte, cobranza).
    negocio_id      uuid,
    -- Quién invitó. Sin FK, como `usuario_rol.asignado_por`: el rastro tiene que sobrevivir a la persona.
    invitado_por    uuid        NOT NULL,
    -- SHA-256 en hexadecimal del valor del enlace. NUNCA el valor.
    token_hash      text        NOT NULL,
    creado_en       timestamptz NOT NULL,
    vence_en        timestamptz NOT NULL,
    estado          text        NOT NULL DEFAULT 'PENDIENTE',
    aceptada_en     timestamptz,
    -- La cuenta que la aceptó (la creada o la que ya existía).
    usuario_id      uuid,
    actualizado_en  timestamptz NOT NULL,

    CONSTRAINT pk_invitacion PRIMARY KEY (id),
    CONSTRAINT uq_invitacion_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_invitacion_usuario FOREIGN KEY (usuario_id)
        REFERENCES usuario (id) ON DELETE RESTRICT
        DEFERRABLE INITIALLY DEFERRED,

    CONSTRAINT chk_invitacion_estado CHECK (
        estado IN ('PENDIENTE', 'ACEPTADA', 'ANULADA', 'VENCIDA')
    ),

    -- Solo se invita a roles con ámbito de negocio o de plataforma, y nunca al admin (decisión 234) ni
    -- al dueño (el dueño no se crea por invitación). Repartidor, transportista y cliente no se invitan.
    CONSTRAINT chk_invitacion_rol CHECK (
        rol IN ('operador', 'cobranza', 'soporte', 'encargado', 'empleado')
    ),

    -- Misma regla 5 que `usuario_rol`: un rol de negocio exige negocio y el de plataforma no lo admite.
    CONSTRAINT chk_invitacion_ambito CHECK (
        (rol IN ('encargado', 'empleado') AND negocio_id IS NOT NULL)
        OR (rol IN ('operador', 'cobranza', 'soporte') AND negocio_id IS NULL)
    ),

    CONSTRAINT chk_invitacion_vigencia CHECK (vence_en > creado_en),

    -- ACEPTADA <=> hay fecha y persona; el resto no las tiene.
    CONSTRAINT chk_invitacion_aceptada CHECK (
        (estado = 'ACEPTADA' AND aceptada_en IS NOT NULL AND usuario_id IS NOT NULL)
        OR (estado <> 'ACEPTADA' AND aceptada_en IS NULL AND usuario_id IS NULL)
    )
);

-- I8: una sola PENDIENTE por correo + rol + negocio (los de plataforma comparten el uuid de ceros).
CREATE UNIQUE INDEX uq_invitacion_pendiente
    ON invitacion (correo, rol, COALESCE(negocio_id, '00000000-0000-0000-0000-000000000000'::uuid))
    WHERE estado = 'PENDIENTE';

-- Quién invitó a quién en un negocio (pantalla de equipo) y limpieza de las vencidas.
CREATE INDEX idx_invitacion_negocio ON invitacion (negocio_id, creado_en DESC);
CREATE INDEX idx_invitacion_pendiente_vence ON invitacion (vence_en) WHERE estado = 'PENDIENTE';
