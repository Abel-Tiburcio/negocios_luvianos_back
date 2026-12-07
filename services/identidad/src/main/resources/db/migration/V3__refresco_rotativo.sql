-- ============================================================================
-- V3 — refresco con rotación y detección de reuso (entrega 7b-2, docs/71 §2.4)
--
-- Cada fila de `sesion` es un token de refresco. Al refrescar, el que se usó se
-- marca con `reemplazada_por` (y se revoca) y se inserta uno nuevo que hereda la
-- familia. Si vuelve a llegar un refresco ya reemplazado, es reuso y se revoca
-- la familia completa.
--
--   familia          cadena de refrescos nacida del mismo login
--   reemplazada_por  a qué refresco sustituyó este; NULL = todavía no se usó
--
-- Las filas que ya existían no se pueden quedar con familia NULL (la columna es
-- NOT NULL y Hibernate valida el esquema al arrancar): cada una es el origen de
-- su propia familia, así que `familia = id`.
-- ============================================================================

ALTER TABLE identidad.sesion ADD COLUMN familia uuid;
ALTER TABLE identidad.sesion ADD COLUMN reemplazada_por uuid;

-- Relleno de las filas anteriores a la rotación: la propia fila es su familia.
UPDATE identidad.sesion SET familia = id WHERE familia IS NULL;

ALTER TABLE identidad.sesion ALTER COLUMN familia SET NOT NULL;

-- Revocar la cadena de golpe es una sola consulta por familia (docs/71 §2.4).
CREATE INDEX idx_sesion_familia ON identidad.sesion (familia);
