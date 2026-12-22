-- ============================================================================
-- V6 — cierre de TODAS las sesiones abiertas al pasar el JWT de HS256 a RS256
--      (cambio J, decisiones 241 y 255, docs/83 J13)
--
-- QUÉ HACE: marca como revocados todos los refrescos que siguen abiertos.
--
-- POR QUÉ ASÍ Y NO OTRA COSA:
--   * Los ACCESOS viejos (JWT HS256) ya no hacen falta tocarlos: el decodificador solo acepta
--     RS256 con el `kid` conocido, así que dejan de valer en el instante del despliegue.
--   * Los REFRESCOS viejos son opacos y viven en esta tabla. Sin esta migración, quien tuviera un
--     refresco de antes podría pedir un acceso RS256 nuevo y seguir «dentro»: la sesión no se
--     habría cerrado, solo cambiado de forma. La decisión 255 pide cerrarlas todas.
--   * Es una sola sentencia, corre una única vez (Flyway), no necesita nueva columna ni «época»
--     que cada consulta tendría que comparar, y no se puede olvidar ni saltar.
--   * Las sesiones ya revocadas conservan su fecha original (`revocada_en IS NULL` en el WHERE).
--
-- AUDITORÍA (solo si se cerró alguna sesión; una base nueva no deja fila): cambiar la clave de firma es una operación sensible (docs/83 §1), así que queda UNA
-- fila en `auditoria` (origen `sistema`, sin persona) con cuántas sesiones se cerraron. No lleva
-- tokens, hashes ni claves; solo el algoritmo y el conteo.
-- ============================================================================

SET search_path TO identidad, public;

WITH cerradas AS (
    UPDATE sesion
       SET revocada_en = now()
     WHERE revocada_en IS NULL
    RETURNING id
)
INSERT INTO auditoria (id, usuario_id, accion, entidad, entidad_id, resultado, origen,
                       datos_antes, datos_despues, creado_en)
SELECT gen_random_uuid(), NULL, 'JWT_CLAVE_DE_FIRMA_CAMBIADA', 'clave_de_firma', NULL, 'ok', 'sistema',
       jsonb_build_object('algoritmo', 'HS256'),
       jsonb_build_object('algoritmo', 'RS256', 'sesiones_cerradas', (SELECT count(*) FROM cerradas)),
       now()
 WHERE (SELECT count(*) FROM cerradas) > 0;
