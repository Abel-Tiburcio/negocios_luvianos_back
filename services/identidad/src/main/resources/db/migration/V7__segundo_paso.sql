-- ============================================================================
-- V7 — segundo paso del admin y del personal de plataforma (cambio S, decisiones 64, 231 y 256,
--      docs/83 §3, docs/52 §1, §2 y §6)
--
-- QUÉ ES: además de la contraseña, quien tiene el rol admin, operador, soporte o cobranza escribe un
-- segundo código: el de una app autenticadora (TOTP) o el que se manda por correo.
--
-- TRES COSAS NUEVAS:
--   * `segundo_paso`            una fila por persona: qué método eligió, si ya lo activó, su secreto
--                               CIFRADO, el último paso de TOTP usado (para no reutilizar un código), los
--                               intentos fallidos y hasta cuándo está bloqueado.
--   * `codigo_recuperacion`     los 8 códigos de recuperación, SOLO su hash, de un solo uso.
--   * `sesion.segundo_paso_via` con qué se pasó el segundo paso al abrir la sesión: es lo que hace que
--                               el refresco siga emitiendo el acceso con la marca `amr`.
--
-- SIN negocio_id NI RLS (AGENTS.md regla 4): el segundo paso es solo del personal de PLATAFORMA, que no
-- pertenece a ningún negocio (docs/43 §1; `usuario_rol` ya prohíbe negocio_id para esos roles). No hay
-- datos de negocio que aislar; el aislamiento por negocio no aplica a esta tabla.
--
-- EL SECRETO NUNCA ESTÁ EN CLARO: `secreto_cifrado` guarda AES-256-GCM (formato `v1.<base64url>`). La
-- clave vive en una variable de entorno, no aquí ni en el repositorio. Los límites (5 intentos, 15 min
-- de bloqueo, 10 min del código por correo, 60 s entre reenvíos, 8 códigos de recuperación, ventana de
-- TOTP) son CONFIGURACIÓN del servicio, no columnas ni constantes de esta migración.
--
-- FKs: igual que `sesion` y `codigo_acceso` (V1), apuntan a `usuario` con ON DELETE CASCADE.
-- ============================================================================

SET search_path TO identidad, public;

CREATE TABLE segundo_paso (
    usuario_id          uuid        NOT NULL,
    -- APP = app autenticadora (TOTP); CORREO = código de 6 dígitos por correo.
    metodo              text        NOT NULL,
    -- PENDIENTE: eligió método pero todavía no escribió un código bueno. ACTIVO: ya lo demostró.
    estado              text        NOT NULL,
    -- AES-256-GCM `v1.<base64url(iv || cifrado || etiqueta)>`; NULL solo con el método CORREO.
    secreto_cifrado     text,
    -- Último paso de 30 s de TOTP aceptado (RFC 6238 §5.2): un código ya usado no se acepta otra vez.
    ultimo_paso         bigint      NOT NULL DEFAULT -1,
    intentos_fallidos   smallint    NOT NULL DEFAULT 0,
    bloqueado_hasta     timestamptz,
    creado_en           timestamptz NOT NULL,
    activado_en         timestamptz,
    actualizado_en      timestamptz NOT NULL,
    version             bigint      NOT NULL DEFAULT 0,

    CONSTRAINT pk_segundo_paso PRIMARY KEY (usuario_id),
    CONSTRAINT fk_segundo_paso_usuario FOREIGN KEY (usuario_id)
        REFERENCES usuario (id) ON DELETE CASCADE,

    CONSTRAINT chk_segundo_paso_metodo CHECK (metodo IN ('APP', 'CORREO')),
    CONSTRAINT chk_segundo_paso_estado CHECK (estado IN ('PENDIENTE', 'ACTIVO')),
    -- Solo la app lleva secreto, y la app siempre lo lleva.
    CONSTRAINT chk_segundo_paso_secreto CHECK ((metodo = 'APP') = (secreto_cifrado IS NOT NULL)),
    -- Activo ⇔ hay fecha de activación.
    CONSTRAINT chk_segundo_paso_activado CHECK ((estado = 'ACTIVO') = (activado_en IS NOT NULL)),
    CONSTRAINT chk_segundo_paso_intentos CHECK (intentos_fallidos >= 0)
);

CREATE TABLE codigo_recuperacion (
    id          uuid        NOT NULL,
    usuario_id  uuid        NOT NULL,
    -- Argon2id del código normalizado. El código en claro se entrega una sola vez y no se guarda.
    hash        text        NOT NULL,
    creado_en   timestamptz NOT NULL,
    usado_en    timestamptz,

    CONSTRAINT pk_codigo_recuperacion PRIMARY KEY (id),
    CONSTRAINT fk_codigo_recuperacion_usuario FOREIGN KEY (usuario_id)
        REFERENCES usuario (id) ON DELETE CASCADE
);

-- Índice PARCIAL (mismo criterio que `idx_codigo_vigente` de V1): al entrar solo importan los que
-- todavía no se han gastado.
CREATE INDEX idx_codigo_recuperacion_sin_gastar
    ON codigo_recuperacion (usuario_id)
    WHERE usado_en IS NULL;

-- El código por correo del segundo paso vive en `codigo_acceso` (una sola tabla de códigos de 6
-- dígitos, atados a quien los pidió): solo hay que admitir el tipo nuevo.
ALTER TABLE codigo_acceso DROP CONSTRAINT chk_codigo_acceso_tipo;
ALTER TABLE codigo_acceso ADD CONSTRAINT chk_codigo_acceso_tipo CHECK (
    tipo IN ('LOGIN', 'VERIFICAR_CORREO', 'VERIFICAR_TELEFONO',
             'RECUPERAR', 'AUTORIZAR_ACCESO', 'SEGUNDO_PASO')
);

-- Con qué se pasó el segundo paso al abrir la sesión (NULL = la sesión no lo pasó, que es lo normal
-- para los roles que no lo exigen). Las sesiones que ya existen quedan en NULL: y una sesión de un rol
-- que lo exige sin esta marca no recibe la marca `amr`, o sea que no entra a las rutas del admin.
ALTER TABLE sesion ADD COLUMN segundo_paso_via text;
ALTER TABLE sesion ADD CONSTRAINT chk_sesion_segundo_paso_via CHECK (
    segundo_paso_via IS NULL OR segundo_paso_via IN ('APP', 'CORREO', 'RECUPERACION')
);
