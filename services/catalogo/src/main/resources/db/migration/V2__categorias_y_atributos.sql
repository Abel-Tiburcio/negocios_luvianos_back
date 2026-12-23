-- ============================================================================
-- V2 — categorías y atributos (docs/84 §3 y §9 paso 2; docs/05 §3 y §4 bis; docs/86)
--
-- QUÉ HAY AQUÍ: el árbol de categorías (2 niveles), su estado de apertura (ABIERTA, CERRADA,
-- PROHIBIDA), los atributos que pide cada categoría y los datos de arranque de docs/05 §4 bis.
-- Aquí NO hay precios, dinero ni límites: nada de eso vive en estas tablas.
--
-- TABLAS GLOBALES (sin negocio_id): una categoría no es de ningún negocio. Se LEEN para todos, pero
-- solo las ESCRIBE el administrador. Como no hay negocio que las aísle, la protección de la escritura
-- es doble y ambas viven en la base:
--   1. PRIVILEGIOS: la aplicación puede SELECT, INSERT y UPDATE; nunca DELETE ni TRUNCATE.
--   2. RLS ACTIVADA Y FORZADA con una política de escritura que exige catalogo.admin_activo(): una
--      variable de sesión por TRANSACCIÓN (como app.negocio_id) que SOLO fija el puerto
--      TransaccionDeAdministracion, y solo para las rutas /v1/admin/** (que exigen el segundo paso).
--      Una consulta de la aplicación fuera de esas rutas no puede escribir estas tablas.
-- La lectura es abierta (USING true): quien decide qué ve el público es el caso de uso (solo las abiertas);
-- los pasos 3 y 4 necesitan leer las cerradas y prohibidas para decir «no permitida» y no «no existe».
-- ============================================================================

-- El administrador activo de la transacción. Sin variable (o con cualquier otro valor): falso.
CREATE FUNCTION catalogo.admin_activo() RETURNS boolean
    LANGUAGE sql STABLE
    AS $$ SELECT coalesce(current_setting('app.admin', true), '') = 'true' $$;

REVOKE ALL ON FUNCTION catalogo.admin_activo() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION catalogo.admin_activo() TO catalogo_aplicacion;

-- ----------------------------------------------------------------------------
-- categoria — árbol de 2 niveles. nombre_normalizado (sin acentos ni mayúsculas, con los espacios
-- colapsados) lo calcula el dominio y es lo que hace único el nombre bajo el mismo padre.
-- version: control optimista (dos administradores a la vez: el segundo recibe 409).
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.categoria (
    id                  uuid        NOT NULL,
    padre_id            uuid,
    nombre              text        NOT NULL,
    nombre_normalizado  text        NOT NULL,
    estado_apertura     text        NOT NULL DEFAULT 'CERRADA',
    version             bigint      NOT NULL DEFAULT 0,
    creado_en           timestamptz NOT NULL,
    actualizado_en      timestamptz NOT NULL,

    CONSTRAINT pk_categoria PRIMARY KEY (id),
    CONSTRAINT fk_categoria_padre FOREIGN KEY (padre_id) REFERENCES catalogo.categoria (id),
    CONSTRAINT chk_categoria_estado CHECK (estado_apertura IN ('ABIERTA', 'CERRADA', 'PROHIBIDA')),
    CONSTRAINT chk_categoria_nombre CHECK (
        char_length(btrim(nombre)) BETWEEN 1 AND 100 AND nombre !~ '[[:cntrl:]]'),
    CONSTRAINT chk_categoria_normalizado CHECK (length(btrim(nombre_normalizado)) > 0),
    CONSTRAINT chk_categoria_no_es_su_padre CHECK (padre_id IS NULL OR padre_id <> id)
);

-- Un nombre no se repite bajo el mismo padre (las raíces comparten el «padre» vacío).
CREATE UNIQUE INDEX uq_categoria_nombre ON catalogo.categoria
    (coalesce(padre_id, '00000000-0000-0000-0000-000000000000'::uuid), nombre_normalizado);
CREATE INDEX idx_categoria_padre ON catalogo.categoria (padre_id);

-- ----------------------------------------------------------------------------
-- atributo_categoria — lo que pide cada categoría (docs/84 §3). Los de un padre los heredan sus hijas
-- (se calcula al leer; aquí cada atributo es de UNA categoría).
-- ----------------------------------------------------------------------------
CREATE TABLE catalogo.atributo_categoria (
    id                  uuid        NOT NULL,
    categoria_id        uuid        NOT NULL,
    nombre              text        NOT NULL,
    nombre_normalizado  text        NOT NULL,
    nivel               text        NOT NULL,
    obligatorio         boolean     NOT NULL DEFAULT false,
    visible_en_filtro   boolean     NOT NULL DEFAULT false,
    version             bigint      NOT NULL DEFAULT 0,
    creado_en           timestamptz NOT NULL,
    actualizado_en      timestamptz NOT NULL,

    CONSTRAINT pk_atributo_categoria PRIMARY KEY (id),
    CONSTRAINT fk_atributo_categoria FOREIGN KEY (categoria_id) REFERENCES catalogo.categoria (id),
    CONSTRAINT chk_atributo_nivel CHECK (nivel IN ('PRODUCTO', 'ARTICULO')),
    CONSTRAINT chk_atributo_nombre CHECK (
        char_length(btrim(nombre)) BETWEEN 1 AND 100 AND nombre !~ '[[:cntrl:]]'),
    CONSTRAINT chk_atributo_normalizado CHECK (length(btrim(nombre_normalizado)) > 0)
);

CREATE UNIQUE INDEX uq_atributo_categoria_nombre ON catalogo.atributo_categoria (categoria_id, nombre_normalizado);

-- ----------------------------------------------------------------------------
-- Reglas que ningún CHECK puede expresar (miran otra fila). Corren con el usuario de la aplicación:
-- la lectura es abierta, así que ven las categorías.
--   * 2 niveles: el padre de una categoría nueva es de nivel 1, y no es PROHIBIDA.
--   * Una PROHIBIDA no cambia nunca (docs/84 C5); nadie pasa otra categoría a PROHIBIDA ni la muda de padre.
-- ----------------------------------------------------------------------------
CREATE FUNCTION catalogo.categoria_reglas() RETURNS trigger
    LANGUAGE plpgsql AS $$
DECLARE
    padre catalogo.categoria%ROWTYPE;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.padre_id IS NOT NULL THEN
            SELECT * INTO padre FROM catalogo.categoria WHERE id = NEW.padre_id;
            IF padre.padre_id IS NOT NULL THEN
                RAISE EXCEPTION 'El arbol de categorias tiene 2 niveles' USING ERRCODE = 'check_violation';
            END IF;
            IF padre.estado_apertura = 'PROHIBIDA' THEN
                RAISE EXCEPTION 'No se agregan categorias dentro de una prohibida' USING ERRCODE = 'check_violation';
            END IF;
        END IF;
        RETURN NEW;
    END IF;
    IF OLD.estado_apertura = 'PROHIBIDA' THEN
        RAISE EXCEPTION 'Una categoria prohibida no cambia' USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.estado_apertura = 'PROHIBIDA' THEN
        RAISE EXCEPTION 'Una categoria existente no pasa a prohibida' USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.id <> OLD.id OR NEW.padre_id IS DISTINCT FROM OLD.padre_id THEN
        RAISE EXCEPTION 'Una categoria no cambia de identificador ni de padre' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_categoria_reglas
    BEFORE INSERT OR UPDATE ON catalogo.categoria
    FOR EACH ROW EXECUTE FUNCTION catalogo.categoria_reglas();

CREATE FUNCTION catalogo.atributo_categoria_reglas() RETURNS trigger
    LANGUAGE plpgsql AS $$
DECLARE
    estado text;
BEGIN
    SELECT estado_apertura INTO estado FROM catalogo.categoria WHERE id = NEW.categoria_id;
    IF estado = 'PROHIBIDA' THEN
        RAISE EXCEPTION 'Una categoria prohibida no lleva atributos' USING ERRCODE = 'check_violation';
    END IF;
    IF TG_OP = 'UPDATE' AND (NEW.id <> OLD.id OR NEW.categoria_id <> OLD.categoria_id OR NEW.nivel <> OLD.nivel) THEN
        RAISE EXCEPTION 'Un atributo no cambia de identificador, categoria ni nivel' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_atributo_categoria_reglas
    BEFORE INSERT OR UPDATE ON catalogo.atributo_categoria
    FOR EACH ROW EXECUTE FUNCTION catalogo.atributo_categoria_reglas();

-- ----------------------------------------------------------------------------
-- RLS ACTIVADA Y FORZADA también aquí (ni el dueño se la salta). Lectura abierta; escritura solo con
-- admin_activo(). No hay política de DELETE: sin política no se borra, y la aplicación tampoco tiene el privilegio.
-- ----------------------------------------------------------------------------
ALTER TABLE catalogo.categoria ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.categoria FORCE  ROW LEVEL SECURITY;
ALTER TABLE catalogo.atributo_categoria ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.atributo_categoria FORCE  ROW LEVEL SECURITY;

CREATE POLICY lectura_global ON catalogo.categoria FOR SELECT USING (true);
CREATE POLICY escritura_admin_insertar ON catalogo.categoria FOR INSERT WITH CHECK (catalogo.admin_activo());
CREATE POLICY escritura_admin_actualizar ON catalogo.categoria FOR UPDATE
    USING (catalogo.admin_activo()) WITH CHECK (catalogo.admin_activo());

CREATE POLICY lectura_global ON catalogo.atributo_categoria FOR SELECT USING (true);
CREATE POLICY escritura_admin_insertar ON catalogo.atributo_categoria FOR INSERT WITH CHECK (catalogo.admin_activo());
CREATE POLICY escritura_admin_actualizar ON catalogo.atributo_categoria FOR UPDATE
    USING (catalogo.admin_activo()) WITH CHECK (catalogo.admin_activo());

GRANT SELECT, INSERT, UPDATE ON catalogo.categoria TO catalogo_aplicacion;
GRANT SELECT, INSERT, UPDATE ON catalogo.atributo_categoria TO catalogo_aplicacion;

-- ----------------------------------------------------------------------------
-- Datos de arranque (docs/05 §4 bis). La migración corre como el dueño de las tablas, que también
-- está sujeto a la RLS forzada: se declara administrador SOLO dentro de esta transacción.
-- Son idempotentes (ON CONFLICT DO NOTHING sobre el nombre único): repetirlos no duplica nada.
-- No tocan productos ni negocios.
-- nombre_normalizado va escrito a mano (sin acentos, en minúsculas); una prueba comprueba que
-- coincide con lo que calcula el dominio.
-- ----------------------------------------------------------------------------
SELECT set_config('app.admin', 'true', true);

-- Nivel 1: abiertas (árbol inicial sugerido), cerradas (con permiso) y prohibidas (siempre).
INSERT INTO catalogo.categoria (id, padre_id, nombre, nombre_normalizado, estado_apertura, creado_en, actualizado_en)
SELECT gen_random_uuid(), NULL, v.nombre, v.normalizado, v.estado, now(), now()
FROM (VALUES
    ('Alimentos',                'alimentos',                'ABIERTA'),
    ('Bebidas sin alcohol',      'bebidas sin alcohol',      'ABIERTA'),
    ('Comida preparada',         'comida preparada',         'ABIERTA'),
    ('Hogar',                    'hogar',                    'ABIERTA'),
    ('Agro',                     'agro',                     'ABIERTA'),
    ('Cuidado personal',         'cuidado personal',         'ABIERTA'),
    ('Mascotas',                 'mascotas',                 'ABIERTA'),
    ('Ropa y calzado',           'ropa y calzado',           'ABIERTA'),
    ('Juguetes',                 'juguetes',                 'ABIERTA'),
    ('Electrónica y accesorios', 'electronica y accesorios', 'ABIERTA'),
    ('Refacciones',              'refacciones',              'ABIERTA'),
    ('Papelería',                'papeleria',                'ABIERTA'),
    ('Medicamentos',             'medicamentos',             'CERRADA'),
    ('Alcohol',                  'alcohol',                  'CERRADA'),
    ('Tabaco',                   'tabaco',                   'CERRADA'),
    ('Suplementos',              'suplementos',              'CERRADA'),
    ('Pirotecnia',               'pirotecnia',               'PROHIBIDA'),
    ('Armas y municiones',       'armas y municiones',       'PROHIBIDA'),
    ('Animales vivos',           'animales vivos',           'PROHIBIDA'),
    ('Dinero y metales preciosos', 'dinero y metales preciosos', 'PROHIBIDA'),
    ('Documentos oficiales',     'documentos oficiales',     'PROHIBIDA'),
    ('Productos falsificados',   'productos falsificados',   'PROHIBIDA')
) AS v(nombre, normalizado, estado)
ON CONFLICT DO NOTHING;

-- Nivel 2: las hijas, todas abiertas, bajo su padre de nivel 1.
INSERT INTO catalogo.categoria (id, padre_id, nombre, nombre_normalizado, estado_apertura, creado_en, actualizado_en)
SELECT gen_random_uuid(), p.id, v.nombre, v.normalizado, 'ABIERTA', now(), now()
FROM (VALUES
    ('alimentos', 'Abarrotes',               'abarrotes'),
    ('alimentos', 'Frutas y verduras',       'frutas y verduras'),
    ('alimentos', 'Carnes y lácteos',        'carnes y lacteos'),
    ('alimentos', 'Panadería y tortillería', 'panaderia y tortilleria'),
    ('alimentos', 'Botanas y dulces',        'botanas y dulces'),
    ('hogar',     'Limpieza',                'limpieza'),
    ('hogar',     'Ferretería',              'ferreteria'),
    ('hogar',     'Cocina y menaje',         'cocina y menaje'),
    ('agro',      'Insumos agrícolas',       'insumos agricolas'),
    ('agro',      'Herramientas',            'herramientas')
) AS v(padre, nombre, normalizado)
JOIN catalogo.categoria p ON p.padre_id IS NULL AND p.nombre_normalizado = v.padre
ON CONFLICT DO NOTHING;

SELECT set_config('app.admin', '', true);
