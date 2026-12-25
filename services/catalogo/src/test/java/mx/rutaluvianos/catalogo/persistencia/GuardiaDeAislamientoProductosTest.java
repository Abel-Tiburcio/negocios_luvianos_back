package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import mx.rutaluvianos.catalogo.bootstrap.GuardiaDeAislamiento;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * P26: la guardia de arranque cubre las tablas, políticas, disparadores, índices, CHECK y privilegios de la V4 (producto
 * completo, artículo, valor de atributo y límites del plan). A una base migrada se le estropea UNA cosa como superusuario y el
 * servicio no arranca. La base sin tocar sí arranca.
 */
class GuardiaDeAislamientoProductosTest {

    private static void arrancar(String base) {
        DriverManagerDataSource fuente = new DriverManagerDataSource(PostgresDePrueba.url(base),
                PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA);
        new GuardiaDeAislamiento(new JdbcTemplate(fuente)).afterSingletonsInstantiated();
    }

    private static Arguments caso(String nombre, String fragmento, String... sentencias) {
        return Arguments.of(nombre, fragmento, sentencias);
    }

    static Stream<Arguments> desviaciones() {
        return Stream.of(
                // --- RLS: toda tabla con negocio_id la lleva activada, forzada y con su política
                caso("P26a articulo sin politica", "politica articulo.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.articulo"),
                caso("P26b valor_atributo sin politica", "politica valor_atributo.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.valor_atributo"),
                caso("P26c limites sin lectura_por_negocio", "politica limite_de_plan_negocio.lectura_por_negocio",
                        "DROP POLICY lectura_por_negocio ON catalogo.limite_de_plan_negocio"),
                caso("P26d limites sin escritura_admin_insertar", "politica limite_de_plan_negocio.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.limite_de_plan_negocio"),
                caso("P26e limites sin escritura_admin_actualizar", "politica limite_de_plan_negocio.escritura_admin_actualizar",
                        "DROP POLICY escritura_admin_actualizar ON catalogo.limite_de_plan_negocio"),
                caso("P26f politica de mas en articulo", "articulo.extra",
                        "CREATE POLICY extra ON catalogo.articulo FOR SELECT USING (true)"),
                caso("P26g politica de mas en limites", "limite_de_plan_negocio.extra",
                        "CREATE POLICY extra ON catalogo.limite_de_plan_negocio FOR UPDATE USING (true)"),
                caso("P26h articulo sin RLS forzada", "sin RLS activada y forzada",
                        "ALTER TABLE catalogo.articulo NO FORCE ROW LEVEL SECURITY"),
                caso("P26i valor_atributo sin RLS", "sin RLS activada y forzada",
                        "ALTER TABLE catalogo.valor_atributo DISABLE ROW LEVEL SECURITY"),
                caso("P26j limites sin RLS forzada", "sin RLS activada y forzada",
                        "ALTER TABLE catalogo.limite_de_plan_negocio NO FORCE ROW LEVEL SECURITY"),
                // --- políticas abiertas o flojas
                caso("P26k articulo con USING abierto", "articulo.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.articulo",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.articulo FOR ALL USING (true) WITH CHECK (negocio_id = catalogo.negocio_activo())"),
                caso("P26l articulo con WITH CHECK abierto", "articulo.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.articulo",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.articulo FOR ALL USING (negocio_id = catalogo.negocio_activo()) WITH CHECK (true)"),
                caso("P26m valor_atributo con OR", "valor_atributo.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.valor_atributo",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.valor_atributo FOR ALL USING (negocio_id = catalogo.negocio_activo() OR true) WITH CHECK (negocio_id = catalogo.negocio_activo())"),
                caso("P26n limites legibles por cualquiera", "limite_de_plan_negocio.lectura_por_negocio",
                        "DROP POLICY lectura_por_negocio ON catalogo.limite_de_plan_negocio",
                        "CREATE POLICY lectura_por_negocio ON catalogo.limite_de_plan_negocio FOR SELECT USING (true)"),
                caso("P26o el duenio puede insertar sus limites", "limite_de_plan_negocio.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.limite_de_plan_negocio",
                        "CREATE POLICY escritura_admin_insertar ON catalogo.limite_de_plan_negocio FOR INSERT WITH CHECK (negocio_id = catalogo.negocio_activo())"),
                caso("P26p el duenio puede actualizar sus limites", "limite_de_plan_negocio.escritura_admin_actualizar",
                        "DROP POLICY escritura_admin_actualizar ON catalogo.limite_de_plan_negocio",
                        "CREATE POLICY escritura_admin_actualizar ON catalogo.limite_de_plan_negocio FOR UPDATE USING (negocio_id = catalogo.negocio_activo()) WITH CHECK (negocio_id = catalogo.negocio_activo())"),
                caso("P26q actualizar limites de cualquier negocio", "limite_de_plan_negocio.escritura_admin_actualizar",
                        "DROP POLICY escritura_admin_actualizar ON catalogo.limite_de_plan_negocio",
                        "CREATE POLICY escritura_admin_actualizar ON catalogo.limite_de_plan_negocio FOR UPDATE USING (catalogo.admin_activo()) WITH CHECK (catalogo.admin_activo())"),
                // --- privilegios
                caso("P26r DELETE de producto", "producto:DELETE", "GRANT DELETE ON catalogo.producto TO catalogo_aplicacion"),
                caso("P26s sin UPDATE de producto", "producto:UPDATE", "REVOKE UPDATE ON catalogo.producto FROM catalogo_aplicacion"),
                caso("P26t DELETE de articulo", "articulo:DELETE", "GRANT DELETE ON catalogo.articulo TO catalogo_aplicacion"),
                caso("P26u TRUNCATE de articulo", "articulo:TRUNCATE", "GRANT TRUNCATE ON catalogo.articulo TO catalogo_aplicacion"),
                caso("P26v sin INSERT de articulo", "articulo:INSERT", "REVOKE INSERT ON catalogo.articulo FROM catalogo_aplicacion"),
                caso("P26w DELETE de valor_atributo", "valor_atributo:DELETE", "GRANT DELETE ON catalogo.valor_atributo TO catalogo_aplicacion"),
                caso("P26x DELETE de limites", "limite_de_plan_negocio:DELETE", "GRANT DELETE ON catalogo.limite_de_plan_negocio TO catalogo_aplicacion"),
                caso("P26y sin SELECT de limites", "limite_de_plan_negocio:SELECT", "REVOKE SELECT ON catalogo.limite_de_plan_negocio FROM catalogo_aplicacion"),
                caso("P26z un privilegio por columna de articulo", "articulo:REFERENCES", "GRANT REFERENCES (costo) ON catalogo.articulo TO catalogo_aplicacion"),
                // --- disparadores
                caso("P26aa sin disparador de producto", "disparador producto.trg_producto_reglas",
                        "DROP TRIGGER trg_producto_reglas ON catalogo.producto"),
                caso("P26ab disparador de producto deshabilitado", "disparador producto.trg_producto_reglas",
                        "ALTER TABLE catalogo.producto DISABLE TRIGGER trg_producto_reglas"),
                caso("P26ac disparador de producto solo al insertar", "disparador producto.trg_producto_reglas",
                        "DROP TRIGGER trg_producto_reglas ON catalogo.producto",
                        "CREATE TRIGGER trg_producto_reglas BEFORE INSERT ON catalogo.producto FOR EACH ROW EXECUTE FUNCTION catalogo.producto_reglas()"),
                caso("P26ad sin disparador de articulo", "disparador articulo.trg_articulo_reglas",
                        "DROP TRIGGER trg_articulo_reglas ON catalogo.articulo"),
                caso("P26ae funcion de producto sin reglas", "disparador producto.trg_producto_reglas",
                        "CREATE OR REPLACE FUNCTION catalogo.producto_reglas() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RETURN NEW; END; $$"),
                // --- el CUERPO de las funciones de reglas (no solo cuántos RAISE llevan)
                caso("P26af producto admite volver a BORRADOR", "cuerpo de la funcion producto_reglas()",
                        cambiarCuerpo("producto_reglas", "NEW.estado IN (''PAUSADO'', ''AGOTADO'')", "NEW.estado IN (''PAUSADO'', ''AGOTADO'', ''BORRADOR'')")),
                caso("P26ag producto nace en cualquier estado", "cuerpo de la funcion producto_reglas()",
                        cambiarCuerpo("producto_reglas", "IF NEW.estado <> ''BORRADOR'' THEN", "IF false THEN")),
                caso("P26ah producto ya no vigila el negocio inmutable", "cuerpo de la funcion producto_reglas()",
                        cambiarCuerpo("producto_reglas", "NEW.negocio_id <> OLD.negocio_id", "false")),
                caso("P26ai AGOTADO marcable aunque haya stock", "cuerpo de la funcion producto_reglas()",
                        cambiarCuerpo("producto_reglas", "IF NEW.estado = ''AGOTADO'' AND EXISTS", "IF false AND EXISTS")),
                caso("P26aj ACTIVO sin stock", "cuerpo de la funcion producto_reglas()",
                        cambiarCuerpo("producto_reglas", "IF NEW.estado = ''ACTIVO'' AND NOT EXISTS", "IF false AND NOT EXISTS")),
                caso("P26ak articulo nuevo con reservado", "cuerpo de la funcion articulo_reglas()",
                        cambiarCuerpo("articulo_reglas", "IF NEW.stock_reservado <> 0 THEN", "IF false THEN")),
                caso("P26al articulo cambia de producto", "cuerpo de la funcion articulo_reglas()",
                        cambiarCuerpo("articulo_reglas", "OR NEW.producto_id <> OLD.producto_id", "")),
                // --- índices únicos
                caso("P26am sin indice del SKU", "indice unico uq_articulo_sku", "DROP INDEX catalogo.uq_articulo_sku"),
                caso("P26an SKU sensible a mayusculas", "indice unico uq_articulo_sku",
                        "DROP INDEX catalogo.uq_articulo_sku",
                        "CREATE UNIQUE INDEX uq_articulo_sku ON catalogo.articulo (negocio_id, sku)"),
                caso("P26ao SKU unico en todo el sistema", "indice unico uq_articulo_sku",
                        "DROP INDEX catalogo.uq_articulo_sku",
                        "CREATE UNIQUE INDEX uq_articulo_sku ON catalogo.articulo (lower(sku))"),
                caso("P26ap sin indice del valor del producto", "indice unico uq_valor_atributo_producto",
                        "DROP INDEX catalogo.uq_valor_atributo_producto"),
                caso("P26aq sin indice del valor del articulo", "indice unico uq_valor_atributo_articulo",
                        "DROP INDEX catalogo.uq_valor_atributo_articulo"),
                // --- CHECK y llaves foráneas: faltan o debilitados
                caso("P26ar sin CHECK de precio", "restriccion completa chk_articulo_precio",
                        "ALTER TABLE catalogo.articulo DROP CONSTRAINT chk_articulo_precio"),
                caso("P26as precio que admite cero", "restriccion completa chk_articulo_precio",
                        debilitar("articulo", "chk_articulo_precio", "precio_lista >= 0")),
                caso("P26at costo negativo permitido", "restriccion completa chk_articulo_costo",
                        debilitar("articulo", "chk_articulo_costo", "true")),
                caso("P26au stock negativo permitido", "restriccion completa chk_articulo_stock",
                        debilitar("articulo", "chk_articulo_stock", "stock_reservado >= 0 AND stock_reservado <= stock")),
                caso("P26av reservado mayor que el stock", "restriccion completa chk_articulo_stock",
                        debilitar("articulo", "chk_articulo_stock", "stock >= 0 AND stock_reservado >= 0")),
                caso("P26aw moneda libre", "restriccion completa chk_articulo_moneda",
                        debilitar("articulo", "chk_articulo_moneda", "moneda <> ''")),
                caso("P26ax sku de 6400", "restriccion completa chk_articulo_sku",
                        debilitar("articulo", "chk_articulo_sku", "btrim(sku) <> '' AND char_length(sku) <= 6400 AND sku !~ '[[:cntrl:]]'")),
                caso("P26ay unidad sin tope", "restriccion completa chk_articulo_unidad",
                        debilitar("articulo", "chk_articulo_unidad", "btrim(unidad_venta) <> ''")),
                caso("P26az valor de atributo sin tope", "restriccion completa chk_valor_atributo_valor",
                        debilitar("valor_atributo", "chk_valor_atributo_valor", "btrim(valor) <> ''")),
                caso("P26ba valor de producto y de articulo a la vez", "restriccion completa chk_valor_atributo_dueno",
                        debilitar("valor_atributo", "chk_valor_atributo_dueno", "true")),
                caso("P26bb limites negativos", "restriccion completa chk_limite_de_plan_valores",
                        debilitar("limite_de_plan_negocio", "chk_limite_de_plan_valores", "true")),
                caso("P26bc nombre de producto de 2000", "restriccion completa chk_producto_nombre_texto",
                        debilitar("producto", "chk_producto_nombre_texto", "char_length(btrim(nombre)) <= 2000 AND nombre !~ '[[:cntrl:]]'")),
                caso("P26bd sin llave compuesta del articulo", "restriccion fk_articulo_producto",
                        "ALTER TABLE catalogo.articulo DROP CONSTRAINT fk_articulo_producto"),
                caso("P26be sin llave compuesta del valor del articulo", "restriccion fk_valor_atributo_articulo",
                        "ALTER TABLE catalogo.valor_atributo DROP CONSTRAINT fk_valor_atributo_articulo"),
                caso("P26bf sin llave de categoria del producto", "restriccion fk_producto_categoria",
                        "ALTER TABLE catalogo.producto DROP CONSTRAINT fk_producto_categoria"),
                // --- H3: NaN no es un precio ni un costo (en PostgreSQL NaN > 0 es verdadero)
                caso("P26bg precio que admite NaN", "restriccion completa chk_articulo_precio",
                        debilitar("articulo", "chk_articulo_precio", "precio_lista > 0")),
                caso("P26bh costo que admite NaN", "restriccion completa chk_articulo_costo",
                        debilitar("articulo", "chk_articulo_costo", "costo IS NULL OR costo >= 0")),
                caso("P26bi sin CHECK de la clave del SKU", "restriccion completa chk_articulo_sku_clave",
                        "ALTER TABLE catalogo.articulo DROP CONSTRAINT chk_articulo_sku_clave"),
                // --- H4/V7: stock_reservado se actualiza por columna y solo con la marca de servicio (si falta el privilegio, el servicio no sirve)
                caso("P26bj sin UPDATE de stock_reservado por columna", "columnas actualizables de articulo",
                        "REVOKE UPDATE (stock_reservado) ON catalogo.articulo FROM catalogo_aplicacion"),
                caso("P26bk UPDATE de toda la tabla articulo", "columnas actualizables de articulo",
                        "GRANT UPDATE ON catalogo.articulo TO catalogo_aplicacion"),
                caso("P26bl sin UPDATE del stock", "columnas actualizables de articulo",
                        "REVOKE UPDATE (stock) ON catalogo.articulo FROM catalogo_aplicacion"),
                caso("P26bm UPDATE de la fecha de creacion del articulo", "columnas actualizables de articulo",
                        "GRANT UPDATE (creado_en) ON catalogo.articulo TO catalogo_aplicacion"),
                // --- H5: el disparador que mantiene AGOTADO
                caso("P26bn sin disparador de disponibilidad", "disparador articulo.trg_articulo_disponibilidad",
                        "DROP TRIGGER trg_articulo_disponibilidad ON catalogo.articulo"),
                caso("P26bo disparador de disponibilidad deshabilitado", "disparador articulo.trg_articulo_disponibilidad",
                        "ALTER TABLE catalogo.articulo DISABLE TRIGGER trg_articulo_disponibilidad"),
                caso("P26bp disparador de disponibilidad solo al insertar", "disparador articulo.trg_articulo_disponibilidad",
                        "DROP TRIGGER trg_articulo_disponibilidad ON catalogo.articulo",
                        "CREATE TRIGGER trg_articulo_disponibilidad AFTER INSERT ON catalogo.articulo FOR EACH ROW EXECUTE FUNCTION catalogo.articulo_disponibilidad()"),
                caso("P26bq la disponibilidad ya no devuelve a ACTIVO", "cuerpo de la funcion articulo_disponibilidad()",
                        cambiarCuerpo("articulo_disponibilidad", "SET estado = ''ACTIVO''", "SET estado = ''AGOTADO''")),
                // --- H8: la lista EXACTA de disparadores por tabla
                caso("P26br disparador extra BEFORE UPDATE en articulo", "disparador de mas articulo.trg_extra",
                        funcionVacia(), disparadorExtra("articulo")),
                caso("P26bs disparador extra en producto", "disparador de mas producto.trg_extra",
                        funcionVacia(), disparadorExtra("producto")),
                caso("P26bt disparador extra en valor_atributo", "disparador de mas valor_atributo.trg_extra",
                        funcionVacia(), disparadorExtra("valor_atributo")),
                caso("P26bu disparador extra en limites", "disparador de mas limite_de_plan_negocio.trg_extra",
                        funcionVacia(), disparadorExtra("limite_de_plan_negocio")),
                // --- H8: SECURITY DEFINER y SET en las funciones de reglas
                caso("P26bv producto_reglas con SECURITY DEFINER", "cuerpo de la funcion producto_reglas()",
                        "ALTER FUNCTION catalogo.producto_reglas() SECURITY DEFINER"),
                caso("P26bw articulo_reglas con search_path propio", "cuerpo de la funcion articulo_reglas()",
                        "ALTER FUNCTION catalogo.articulo_reglas() SET search_path = public"),
                caso("P26bx articulo_disponibilidad con SECURITY DEFINER", "cuerpo de la funcion articulo_disponibilidad()",
                        "ALTER FUNCTION catalogo.articulo_disponibilidad() SECURITY DEFINER"),
                caso("P26by negocio_activo con SECURITY DEFINER", "funcion negocio_activo()",
                        "ALTER FUNCTION catalogo.negocio_activo() SECURITY DEFINER"),
                caso("P26bz negocio_activo con search_path propio", "funcion negocio_activo()",
                        "ALTER FUNCTION catalogo.negocio_activo() SET search_path = public"),
                // --- H8: llaves foráneas con acción en cascada
                caso("P26ca articulo borrado en cascada con su negocio", "llave foranea con ON DELETE/UPDATE distinto de NO ACTION",
                        "ALTER TABLE catalogo.articulo DROP CONSTRAINT fk_articulo_negocio, ADD CONSTRAINT fk_articulo_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id) ON DELETE CASCADE"),
                caso("P26cb articulo borrado en cascada con su producto", "llave foranea con ON DELETE/UPDATE distinto de NO ACTION",
                        "ALTER TABLE catalogo.articulo DROP CONSTRAINT fk_articulo_producto, ADD CONSTRAINT fk_articulo_producto FOREIGN KEY (producto_id, negocio_id) REFERENCES catalogo.producto (id, negocio_id) ON DELETE CASCADE"),
                caso("P26cc valor de atributo con SET NULL", "llave foranea con ON DELETE/UPDATE distinto de NO ACTION",
                        "ALTER TABLE catalogo.valor_atributo DROP CONSTRAINT fk_valor_atributo_atributo, ADD CONSTRAINT fk_valor_atributo_atributo FOREIGN KEY (atributo_id) REFERENCES catalogo.atributo_categoria (id) ON DELETE SET NULL"),
                caso("P26cd limites con ON UPDATE CASCADE", "llave foranea con ON DELETE/UPDATE distinto de NO ACTION",
                        "ALTER TABLE catalogo.limite_de_plan_negocio DROP CONSTRAINT fk_limite_de_plan_negocio, ADD CONSTRAINT fk_limite_de_plan_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id) ON UPDATE CASCADE"),
                caso("P26ce producto con categoria en cascada", "llave foranea con ON DELETE/UPDATE distinto de NO ACTION",
                        "ALTER TABLE catalogo.producto DROP CONSTRAINT fk_producto_categoria, ADD CONSTRAINT fk_producto_categoria FOREIGN KEY (categoria_id) REFERENCES catalogo.categoria (id) ON DELETE CASCADE"),
                // --- H8: tipos, precisión, nulabilidad, defaults y columnas que no se esperan
                caso("P26cf precio sin precision", "columna articulo.precio_lista",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN precio_lista TYPE numeric"),
                caso("P26cg precio con 4 decimales", "columna articulo.precio_lista",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN precio_lista TYPE numeric(12, 4)"),
                caso("P26ch costo con 14 enteros", "columna articulo.costo",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN costo TYPE numeric(16, 2)"),
                caso("P26ci stock bigint", "columna articulo.stock",
                        "DROP TRIGGER trg_articulo_disponibilidad ON catalogo.articulo",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN stock TYPE bigint"),
                caso("P26cj stock_reservado bigint", "columna articulo.stock_reservado",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN stock_reservado TYPE bigint"),
                caso("P26ck stock sin default", "columna articulo.stock integer not null default 0",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN stock DROP DEFAULT"),
                caso("P26cl stock_reservado con default 5", "columna articulo.stock_reservado integer not null default 0",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN stock_reservado SET DEFAULT 5"),
                caso("P26cm moneda con otro default", "columna articulo.moneda",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN moneda SET DEFAULT 'USD'"),
                caso("P26cn precio que admite nulo", "columna articulo.precio_lista",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN precio_lista DROP NOT NULL"),
                caso("P26co costo obligatorio", "columna articulo.costo",
                        "ALTER TABLE catalogo.articulo ALTER COLUMN costo SET NOT NULL"),
                caso("P26cp columna de mas en articulo", "columna de mas articulo.extra",
                        "ALTER TABLE catalogo.articulo ADD COLUMN extra text"),
                caso("P26cq columna de mas en limites", "columna de mas limite_de_plan_negocio.extra",
                        "ALTER TABLE catalogo.limite_de_plan_negocio ADD COLUMN extra integer"),
                caso("P26cr columna de mas en valor_atributo", "columna de mas valor_atributo.extra",
                        "ALTER TABLE catalogo.valor_atributo ADD COLUMN extra text"),
                caso("P26cs columna de mas en producto", "columna de mas producto.extra",
                        "ALTER TABLE catalogo.producto ADD COLUMN extra text"),
                caso("P26ct limite en bigint", "columna limite_de_plan_negocio.max_productos",
                        "ALTER TABLE catalogo.limite_de_plan_negocio ALTER COLUMN max_productos TYPE bigint"),
                caso("P26cu limite obligatorio", "columna limite_de_plan_negocio.max_fotos",
                        "ALTER TABLE catalogo.limite_de_plan_negocio ALTER COLUMN max_fotos SET NOT NULL"),
                caso("P26cv limite con default 0", "columna limite_de_plan_negocio.max_zonas",
                        "ALTER TABLE catalogo.limite_de_plan_negocio ALTER COLUMN max_zonas SET DEFAULT 0"),
                caso("P26cw version del limite sin default", "columna limite_de_plan_negocio.version",
                        "ALTER TABLE catalogo.limite_de_plan_negocio ALTER COLUMN version DROP DEFAULT"),
                caso("P26cx peso con otra precision", "columna producto.peso_kg",
                        "ALTER TABLE catalogo.producto ALTER COLUMN peso_kg TYPE numeric(12, 3)"),
                caso("P26cy producto nace en otro estado", "columna producto.estado",
                        "ALTER TABLE catalogo.producto ALTER COLUMN estado SET DEFAULT 'ACTIVO'"),
                caso("P26cz valor de atributo como varchar corto", "columna valor_atributo.valor",
                        "ALTER TABLE catalogo.valor_atributo ALTER COLUMN valor TYPE varchar(10)"),
                caso("P26da valor de atributo sin dueno obligatorio", "columna valor_atributo.atributo_id",
                        "ALTER TABLE catalogo.valor_atributo ALTER COLUMN atributo_id DROP NOT NULL"));
    }

    /** Reemplaza un trozo del cuerpo de una funcion de reglas conservando su cabecera (cuenta igual de RAISE). */
    private static String cambiarCuerpo(String funcion, String de, String a) {
        return """
                DO $do$ DECLARE src text; BEGIN
                  SELECT p.prosrc INTO src FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
                    WHERE n.nspname = 'catalogo' AND p.proname = '%s';
                  IF position('%s' IN src) = 0 THEN RAISE EXCEPTION 'el trozo a cambiar no esta en el cuerpo'; END IF;
                  EXECUTE 'CREATE OR REPLACE FUNCTION catalogo.%s() RETURNS trigger LANGUAGE plpgsql AS $f$'
                    || replace(src, '%s', '%s') || '$f$';
                END $do$
                """.formatted(funcion, de, funcion, de, a);
    }

    private static String funcionVacia() {
        return "CREATE FUNCTION catalogo.nada_extra() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RETURN NEW; END; $$";
    }

    private static String disparadorExtra(String tabla) {
        return "CREATE TRIGGER trg_extra BEFORE UPDATE ON catalogo.%s FOR EACH ROW EXECUTE FUNCTION catalogo.nada_extra()".formatted(tabla);
    }

    /** Cambia un CHECK por otro mas flojo con el mismo nombre. */
    private static String debilitar(String tabla, String nombre, String condicion) {
        return "ALTER TABLE catalogo.%s DROP CONSTRAINT %s, ADD CONSTRAINT %s CHECK (%s)".formatted(tabla, nombre, nombre, condicion);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("desviaciones")
    void p26_una_desviacion_en_las_tablas_o_politicas_de_productos_impide_arrancar(String nombre, String fragmento,
            String[] sentencias) {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, sentencias);
        assertThatThrownBy(() -> arrancar(base)).as(nombre).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(fragmento);
    }

    @Test
    void p26_la_base_migrada_con_la_v4_arranca() {
        assertThatCode(() -> arrancar(PostgresDePrueba.baseMigrada())).doesNotThrowAnyException();
    }

    @Test
    void p26_una_tabla_nueva_con_negocio_id_y_sin_politica_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE TABLE catalogo.foto_sorpresa (id uuid, negocio_id uuid)",
                "GRANT SELECT ON catalogo.foto_sorpresa TO catalogo_aplicacion");
        assertThatThrownBy(() -> arrancar(base)).isInstanceOf(IllegalStateException.class);
    }
}
