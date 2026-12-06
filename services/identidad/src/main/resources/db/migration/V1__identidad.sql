-- ============================================================================
-- V1 — esquema inicial del servicio `identidad` (docs/56 §3)
--
-- Solo las cuatro tablas del núcleo de identidad: usuario, sesion,
-- codigo_acceso e intento_login. Roles, direcciones, consentimientos, KYC y
-- api_key llegan en V2 con su propia ficha (docs/56 §3.5).
--
-- La base es una red de seguridad, no la fuente de la verdad: las reglas de
-- negocio viven en el dominio y estos CHECK solo impiden filas incoherentes
-- (docs/56 §7).
-- ============================================================================

-- El correo se compara sin distinguir mayúsculas (ANA@ = ana@), como exige
-- docs/39. Se instala en `public` para que el tipo sea visible desde cualquier
-- esquema; el search_path de abajo incluye ambos.
CREATE EXTENSION IF NOT EXISTS citext WITH SCHEMA public;

CREATE SCHEMA IF NOT EXISTS identidad;

SET search_path TO identidad, public;

-- ----------------------------------------------------------------------------
-- usuario
-- ----------------------------------------------------------------------------
CREATE TABLE usuario (
    id                             uuid          NOT NULL,
    correo                         citext        NOT NULL,
    telefono                       text          NOT NULL,
    nombre                         text          NOT NULL,
    apellidos                      text          NOT NULL,   -- decision 107: obligatorio desde el registro (docs/39 §2)
    -- Nulo cuando la cuenta solo entra con código (docs/56 §3.1).
    contrasena_hash                text,
    correo_verificado_en           timestamptz,
    telefono_verificado_en         timestamptz,
    estado                         text          NOT NULL,
    nivel_confianza                smallint      NOT NULL DEFAULT 0,
    pedidos_entregados             integer       NOT NULL DEFAULT 0,
    monto_comprado_total           numeric(12,2) NOT NULL DEFAULT 0,
    calificacion_interna           numeric(3,2),
    fecha_nacimiento               date,
    acepta_marketing               boolean       NOT NULL DEFAULT false,
    creado_en                      timestamptz   NOT NULL,
    actualizado_en                 timestamptz   NOT NULL,
    contrasena_actualizada_en      timestamptz,
    correo_pendiente               citext,
    correo_pendiente_verificacion_en timestamptz,
    bloqueado_en                   timestamptz,
    bloqueo_motivo                 text,
    suspension_en                  timestamptz,
    suspension_motivo              text,
    baja_en                        timestamptz,
    baja_motivo                    text,

    CONSTRAINT pk_usuario PRIMARY KEY (id),

    CONSTRAINT chk_usuario_estado CHECK (
        estado IN ('PENDIENTE', 'ACTIVO', 'SUSPENDIDO', 'BLOQUEADO', 'BAJA')
    ),
    CONSTRAINT chk_usuario_nivel_confianza CHECK (
        nivel_confianza BETWEEN 0 AND 3
    ),
    CONSTRAINT chk_usuario_pedidos_entregados CHECK (
        pedidos_entregados >= 0
    ),
    CONSTRAINT chk_usuario_monto_comprado_total CHECK (
        monto_comprado_total >= 0
    ),
    CONSTRAINT chk_usuario_calificacion_interna CHECK (
        calificacion_interna IS NULL
        OR calificacion_interna BETWEEN 1.00 AND 5.00
    ),

    -- Un usuario ACTIVO ya demostró que el correo y el teléfono son suyos.
    CONSTRAINT chk_usuario_activo_verificado CHECK (
        estado <> 'ACTIVO'
        OR (correo_verificado_en IS NOT NULL AND telefono_verificado_en IS NOT NULL)
    ),

    -- Una baja siempre deja rastro de cuándo y por qué (no se borra la fila).
    CONSTRAINT chk_usuario_baja_coherente CHECK (
        estado <> 'BAJA'
        OR (baja_en IS NOT NULL AND baja_motivo IS NOT NULL AND btrim(baja_motivo) <> '')
    ),

    -- Suspendido ⇔ hay fecha y motivo. Ni una suspensión sin motivo ni una
    -- cuenta no suspendida con datos de suspensión colgando.
    -- decision 148: docs/39 §2 exige motivo al bloquear
    CONSTRAINT chk_usuario_bloqueo_motivo CHECK (
        estado <> 'BLOQUEADO' OR (bloqueo_motivo IS NOT NULL AND btrim(bloqueo_motivo) <> '')
    ),
    -- decision 148: docs/50 §3.3 — una cuenta de baja no puede tener cambio de correo en curso
    CONSTRAINT chk_usuario_baja_sin_correo_pendiente CHECK (
        estado <> 'BAJA' OR correo_pendiente IS NULL
    ),
    CONSTRAINT chk_usuario_suspension_coherente CHECK (
        (estado = 'SUSPENDIDO') =
        (suspension_en IS NOT NULL AND suspension_motivo IS NOT NULL
         AND btrim(suspension_motivo) <> '')
    )
);

-- El correo identifica la cuenta para entrar y no se repite (citext ignora
-- mayúsculas: ANA@correo.com y ana@correo.com son el mismo correo).
CREATE UNIQUE INDEX uq_usuario_correo ON usuario (correo);

-- Índice PARCIAL a propósito: una persona dada de baja libera su teléfono para
-- que otra pueda registrarse con él. Si fuera único global, el número quedaría
-- cautivo para siempre y, al anonimizar las bajas con el marcador reservado
-- 0000000000, la segunda baja chocaría con la primera (docs/39 §3 bis).
CREATE UNIQUE INDEX uq_usuario_telefono_activo
    ON usuario (telefono)
    WHERE estado <> 'BAJA';

-- Paneles de administración y tareas de limpieza filtran por estado
-- (cuántos pendientes, cuántos suspendidos…).
CREATE INDEX idx_usuario_estado ON usuario (estado);

-- ----------------------------------------------------------------------------
-- sesion — dónde está conectada la persona (docs/39 §4.1)
-- ----------------------------------------------------------------------------
CREATE TABLE sesion (
    id            uuid        NOT NULL,
    usuario_id    uuid        NOT NULL,
    token_hash    text        NOT NULL,
    dispositivo   text,
    ip            inet,
    creado_en     timestamptz NOT NULL,
    expira_en     timestamptz NOT NULL,
    revocada_en   timestamptz,

    CONSTRAINT pk_sesion PRIMARY KEY (id),
    CONSTRAINT fk_sesion_usuario FOREIGN KEY (usuario_id)
        REFERENCES usuario (id) ON DELETE CASCADE,
    -- Nunca se guarda el token en claro; el hash no puede repetirse.
    CONSTRAINT uq_sesion_token_hash UNIQUE (token_hash)
);

-- Índice PARCIAL: el caso normal es listar o revocar las sesiones vivas de una
-- persona. Las revocadas se acumulan para auditoría y no se consultan en cada
-- inicio de sesión, así que dejarlas fuera mantiene el índice pequeño.
CREATE INDEX idx_sesion_usuario
    ON sesion (usuario_id)
    WHERE revocada_en IS NULL;

-- ----------------------------------------------------------------------------
-- codigo_acceso — el código de 6 dígitos (docs/39 §4.2)
-- ----------------------------------------------------------------------------
CREATE TABLE codigo_acceso (
    id          uuid        NOT NULL,
    usuario_id  uuid        NOT NULL,
    tipo        text        NOT NULL,
    hash        text        NOT NULL,
    expira_en   timestamptz NOT NULL,
    usado_en    timestamptz,
    intentos    smallint    NOT NULL DEFAULT 0,
    creado_en   timestamptz NOT NULL,

    CONSTRAINT pk_codigo_acceso PRIMARY KEY (id),
    CONSTRAINT fk_codigo_acceso_usuario FOREIGN KEY (usuario_id)
        REFERENCES usuario (id) ON DELETE CASCADE,
    CONSTRAINT chk_codigo_acceso_tipo CHECK (
        tipo IN ('LOGIN', 'VERIFICAR_CORREO', 'VERIFICAR_TELEFONO',
                 'RECUPERAR', 'AUTORIZAR_ACCESO')
    ),
    CONSTRAINT chk_codigo_acceso_intentos CHECK (intentos >= 0)
);

-- Índice PARCIAL: al verificar se busca el último código sin usar de un tipo
-- concreto. Los ya usados no vuelven a consultarse; excluirlos evita que la
-- tabla de códigos usados infle el índice con el tiempo.
CREATE INDEX idx_codigo_vigente
    ON codigo_acceso (usuario_id, tipo, creado_en DESC)
    WHERE usado_en IS NULL;

-- ----------------------------------------------------------------------------
-- intento_login — freno a la fuerza bruta (docs/39 §4.1 bis)
-- ----------------------------------------------------------------------------
CREATE TABLE intento_login (
    id         uuid        NOT NULL,
    correo     citext      NOT NULL,
    ip         inet,
    exito      boolean     NOT NULL,
    creado_en  timestamptz NOT NULL,

    CONSTRAINT pk_intento_login PRIMARY KEY (id)
);

-- Se cuenta por correo + IP dentro de ventanas de 15 min y 1 h (docs/55 §3).
-- El orden descendente permite leer los intentos más recientes sin ordenar.
-- Esta tabla no es auditoría: una tarea programada la limpia a las 24 h
-- (pendiente de implementar; aquí solo se deja el índice, docs/56 §3.4).
CREATE INDEX idx_intento_login_correo
    ON intento_login (correo, creado_en DESC);
