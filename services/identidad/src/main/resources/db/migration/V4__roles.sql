-- ============================================================================
-- V4 — roles y permisos: `usuario_rol` (entrega 7a, docs/69 §4)
--
-- QUÉ ES: qué es una persona en un ámbito. No es «el perfil» (eso es `usuario`) ni
-- «la plantilla» (eso es 7b): es la fila que dice «Ana es encargada del negocio X
-- desde el 1 de marzo». Una persona tiene varios roles en ámbitos distintos
-- (docs/43 §1): admin de la plataforma, dueño de su negocio y repartidor a la vez.
--
-- NUMERACIÓN: V1 anuncia los roles «en V2», pero V2 se usó para el bloqueo
-- optimista y V3 para el refresco rotativo. Los roles son V4. El comentario de V1
-- NO se toca: cambiar un archivo ya aplicado cambia su checksum y Flyway se niega
-- a arrancar («Migration checksum mismatch»).
--
-- `negocio_id` va SIN llave foránea A PROPÓSITO: el negocio vive en otro servicio
-- (todavía no existe). Es una referencia suelta; cuando exista `negocios`, nadie
-- tiene que migrar nada (docs/69 §1 y §10).
-- ============================================================================

SET search_path TO identidad, public;

CREATE TABLE usuario_rol (
    id              uuid        NOT NULL,
    usuario_id      uuid        NOT NULL,
    -- NULL = ámbito que no es de negocio (plataforma o global: reparto y compra).
    negocio_id      uuid,
    rol             text        NOT NULL,
    estado          text        NOT NULL DEFAULT 'ACTIVO',
    desde           timestamptz NOT NULL,
    hasta           timestamptz,
    -- Quién lo dio, para auditar. Sin FK: quien asigna puede ser un admin de otro
    -- ámbito y el identificador solo tiene que quedar escrito.
    asignado_por    uuid,
    creado_en       timestamptz NOT NULL,
    actualizado_en  timestamptz NOT NULL,
    version         bigint      NOT NULL DEFAULT 0,

    CONSTRAINT pk_usuario_rol PRIMARY KEY (id),

    -- No se borra a una persona que todavía tiene roles vivos: primero se le revocan.
    -- El borrado de la cuenta es lógico (`usuario.estado = 'BAJA'`), así que RESTRICT
    -- nunca estorba en la operación normal (docs/69 §4).
    CONSTRAINT fk_usuario_rol_usuario FOREIGN KEY (usuario_id)
        REFERENCES usuario (id) ON DELETE RESTRICT,

    -- Catálogo CERRADO (docs/43 §1 y §6). Un rol que no está aquí no existe, y en
    -- código tampoco compila: el enum `Rol` tiene estos diez y ninguno más.
    CONSTRAINT chk_usuario_rol_catalogo CHECK (
        rol IN ('admin', 'operador', 'cobranza', 'soporte', 'dueno',
                'encargado', 'empleado', 'repartidor', 'transportista', 'cliente')
    ),

    CONSTRAINT chk_usuario_rol_estado CHECK (
        estado IN ('ACTIVO', 'SUSPENDIDO', 'REVOCADO')
    ),

    -- Regla 5 del §6: un rol de negocio exige negocio; el resto exige NO tenerlo.
    -- Sin esto se puede dejar «dueño de nada» o «admin del negocio de alguien».
    CONSTRAINT chk_usuario_rol_ambito CHECK (
        (rol IN ('dueno', 'encargado', 'empleado') AND negocio_id IS NOT NULL)
        OR (rol IN ('admin', 'operador', 'cobranza', 'soporte',
                    'repartidor', 'transportista', 'cliente') AND negocio_id IS NULL)
    ),

    -- `hasta` nulo = indefinido; si existe, tiene que ser POSTERIOR a `desde`.
    -- Un fin anterior al principio es un dato imposible, no una vigencia corta.
    CONSTRAINT chk_usuario_rol_rango CHECK (hasta IS NULL OR hasta > desde)
);

-- Regla 6 del §6: nadie tiene el mismo rol dos veces en el mismo ámbito.
-- Índice PARCIAL: solo mira las ACTIVO, así que revocar y volver a asignar el mismo
-- rol más adelante funciona (el histórico de revocadas no estorba).
CREATE UNIQUE INDEX uq_usuario_rol_vigente
    ON usuario_rol (usuario_id, negocio_id, rol)
    WHERE estado = 'ACTIVO';

-- El índice de arriba NO protege los roles sin negocio: en PostgreSQL dos NULL no
-- chocan entre sí, así que dos `admin` ACTIVO del mismo usuario pasarían. Este
-- segundo índice parcial cierra ese hueco (misma regla 6, ámbito sin negocio).
CREATE UNIQUE INDEX uq_usuario_rol_vigente_sin_negocio
    ON usuario_rol (usuario_id, rol)
    WHERE estado = 'ACTIVO' AND negocio_id IS NULL;

-- Saber quién puede qué en un negocio (docs/39 §4.3 y docs/69 §7).
CREATE INDEX idx_usuario_rol_negocio ON usuario_rol (negocio_id);

-- Cargar los roles de una persona en cada petición (docs/69 §1: es la consulta del
-- filtro de token). El orden por fecha deja el índice útil para «los vigentes».
CREATE INDEX idx_usuario_rol_usuario ON usuario_rol (usuario_id, desde DESC);
