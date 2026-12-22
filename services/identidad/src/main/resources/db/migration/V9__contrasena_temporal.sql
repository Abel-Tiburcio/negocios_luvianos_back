-- ============================================================================
-- V9 — contraseña temporal (cambio P, decisión 270; docs/85 §4; cierra el caso A7 de docs/83)
--
-- QUÉ ES: la contraseña que deja el comando `crear-admin` es temporal: solo sirve para entrar a
-- cambiarla (POST /v1/sesiones devuelve un acceso intermedio de propósito `cambio-contrasena`) y
-- caduca a los 7 días (configurable). Cualquier cambio de contraseña (cambiar, restablecer o el
-- cambio forzoso) apaga la marca.
--
-- DOS COLUMNAS, UNA REGLA: la marca y su caducidad. Una temporal sin caducidad no puede existir
-- (CHECK): sería una contraseña que «nunca vence», justo lo que se quiere evitar.
--
-- COMPATIBLE: las cuentas que ya existen quedan con la marca en false y su caducidad en NULL; nada
-- de lo que hoy funciona cambia.
-- ============================================================================

SET search_path TO identidad, public;

ALTER TABLE usuario
    ADD COLUMN contrasena_temporal          boolean     NOT NULL DEFAULT false,
    ADD COLUMN contrasena_temporal_vence_en timestamptz NULL;

ALTER TABLE usuario
    ADD CONSTRAINT ck_usuario_temporal_con_caducidad
    CHECK (NOT contrasena_temporal OR contrasena_temporal_vence_en IS NOT NULL);

COMMENT ON COLUMN usuario.contrasena_temporal IS
    'true si la contraseña la dejó el sistema (crear-admin): solo sirve para cambiarse';
COMMENT ON COLUMN usuario.contrasena_temporal_vence_en IS
    'hasta cuándo sirve la contraseña temporal; NULL si la contraseña no es temporal';
