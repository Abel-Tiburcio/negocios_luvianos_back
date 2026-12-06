-- ============================================================================
-- V2 — bloqueo optimista en usuario, sesion y codigo_acceso (decisión 158,
-- docs/56 §10.1)
--
-- Por qué existe: `conservarCierres` protege baja, bloqueo, revocación y "usado",
-- pero NO impide que una copia vieja del agregado revierta:
--   * contrasena_hash  → la contraseña anterior volvería a servir;
--   * pedidos_entregados / monto_comprado_total → rompería la invariante 5
--     ("el monto nunca disminuye");
--   * suspension_en    → se perdería el castigo del administrador.
-- Con una columna de versión, el UPDATE condicionado a la versión leída afecta
-- cero filas cuando alguien escribió en medio y el guardado falla en vez de
-- adivinar (Hibernate: OptimisticLockException).
--
-- `intento_login` no lleva versión: no es un agregado (es un contador de
-- intentos que se escribe con su propio camino) y no tiene escritura
-- concurrente que merezca protección.
--
-- La V1 ya está aplicada en las bases existentes: esta migración solo agrega la
-- columna. `DEFAULT 0` deja las filas viejas en la versión inicial y hace que
-- un INSERT que no la mencione siga funcionando.
-- ============================================================================

SET search_path TO identidad, public;

ALTER TABLE identidad.usuario       ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE identidad.sesion        ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE identidad.codigo_acceso ADD COLUMN version bigint NOT NULL DEFAULT 0;
