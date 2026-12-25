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
 * F23: la guardia de arranque cubre cada pieza de la V5 (tabla de fotos, lectura pública, disparadores, índices únicos, CHECK,
 * privilegios por columna, tipos y funciones). A una base migrada se le estropea UNA cosa como superusuario y el servicio no
 * arranca; la base sin tocar sí arranca.
 */
class GuardiaDeAislamientoImagenesTest {

    private static void arrancar(String base) {
        DriverManagerDataSource fuente = new DriverManagerDataSource(PostgresDePrueba.url(base),
                PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA);
        new GuardiaDeAislamiento(new JdbcTemplate(fuente)).afterSingletonsInstantiated();
    }

    private static Arguments caso(String nombre, String fragmento, String... sentencias) {
        return Arguments.of(nombre, fragmento, sentencias);
    }

    private static String debilitar(String tabla, String nombre, String condicion) {
        return "ALTER TABLE catalogo.%s DROP CONSTRAINT %s, ADD CONSTRAINT %s CHECK (%s)".formatted(tabla, nombre, nombre, condicion);
    }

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

    static Stream<Arguments> desviaciones() {
        return Stream.of(
                // --- RLS y políticas
                caso("F23a imagen sin politica", "politica imagen_producto.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.imagen_producto"),
                caso("F23b imagen sin RLS forzada", "sin RLS activada y forzada",
                        "ALTER TABLE catalogo.imagen_producto NO FORCE ROW LEVEL SECURITY"),
                caso("F23c imagen sin RLS", "sin RLS activada y forzada",
                        "ALTER TABLE catalogo.imagen_producto DISABLE ROW LEVEL SECURITY"),
                caso("F23d imagen con USING abierto", "imagen_producto.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.imagen_producto",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.imagen_producto FOR ALL USING (true) WITH CHECK (negocio_id = catalogo.negocio_activo())"),
                caso("F23e imagen con WITH CHECK abierto", "imagen_producto.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.imagen_producto",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.imagen_producto FOR ALL USING (negocio_id = catalogo.negocio_activo()) WITH CHECK (true)"),
                caso("F23f imagen con OR", "imagen_producto.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.imagen_producto",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.imagen_producto FOR ALL USING (negocio_id = catalogo.negocio_activo() OR true) WITH CHECK (negocio_id = catalogo.negocio_activo())"),
                caso("F23g politica de mas en imagen", "imagen_producto.extra",
                        "CREATE POLICY extra ON catalogo.imagen_producto FOR SELECT USING (true)"),
                caso("F23h sin lectura publica de imagen", "politica imagen_producto.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.imagen_producto"),
                caso("F23i lectura publica de imagen siempre abierta", "imagen_producto.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.imagen_producto",
                        "CREATE POLICY lectura_publica ON catalogo.imagen_producto FOR SELECT USING (true)"),
                caso("F23j lectura publica de imagen sin la marca", "imagen_producto.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.imagen_producto",
                        "CREATE POLICY lectura_publica ON catalogo.imagen_producto FOR SELECT USING (EXISTS (SELECT 1 FROM catalogo.producto p WHERE p.id = imagen_producto.producto_id))"),
                caso("F23k sin lectura publica de producto", "politica producto.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.producto"),
                caso("F23l lectura publica de producto con borradores", "producto.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.producto",
                        "CREATE POLICY lectura_publica ON catalogo.producto FOR SELECT USING (catalogo.publico_activo())"),
                caso("F23m lectura publica de producto sin mirar el negocio", "producto.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.producto",
                        "CREATE POLICY lectura_publica ON catalogo.producto FOR SELECT USING (catalogo.publico_activo() AND estado = 'ACTIVO')"),
                caso("F23n sin lectura publica de articulo", "politica articulo.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.articulo"),
                caso("F23o lectura publica de articulo abierta", "articulo.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.articulo",
                        "CREATE POLICY lectura_publica ON catalogo.articulo FOR SELECT USING (catalogo.publico_activo())"),
                // --- funciones
                caso("F23p publico_activo con SECURITY DEFINER", "funcion publico_activo()",
                        "ALTER FUNCTION catalogo.publico_activo() SECURITY DEFINER"),
                caso("F23q publico_activo con search_path propio", "funcion publico_activo()",
                        "ALTER FUNCTION catalogo.publico_activo() SET search_path = public"),
                caso("F23r publico_activo siempre verdadera", "funcion publico_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.publico_activo() RETURNS boolean LANGUAGE sql STABLE AS $$ SELECT true $$"),
                // --- privilegios
                caso("F23s sin INSERT de imagen", "imagen_producto:INSERT", "REVOKE INSERT ON catalogo.imagen_producto FROM catalogo_aplicacion"),
                caso("F23t sin DELETE de imagen", "imagen_producto:DELETE", "REVOKE DELETE ON catalogo.imagen_producto FROM catalogo_aplicacion"),
                caso("F23u TRUNCATE de imagen", "imagen_producto:TRUNCATE", "GRANT TRUNCATE ON catalogo.imagen_producto TO catalogo_aplicacion"),
                caso("F23v UPDATE de toda la imagen", "columnas actualizables de imagen_producto",
                        "GRANT UPDATE ON catalogo.imagen_producto TO catalogo_aplicacion"),
                caso("F23w UPDATE de las rutas", "columnas actualizables de imagen_producto",
                        "GRANT UPDATE (ruta_200) ON catalogo.imagen_producto TO catalogo_aplicacion"),
                caso("F23x sin UPDATE del orden", "columnas actualizables de imagen_producto",
                        "REVOKE UPDATE (orden) ON catalogo.imagen_producto FROM catalogo_aplicacion"),
                caso("F23y sin UPDATE de la principal", "columnas actualizables de imagen_producto",
                        "REVOKE UPDATE (principal) ON catalogo.imagen_producto FROM catalogo_aplicacion"),
                // --- disparadores
                caso("F23z sin disparador de reglas", "disparador imagen_producto.trg_imagen_producto_reglas",
                        "DROP TRIGGER trg_imagen_producto_reglas ON catalogo.imagen_producto"),
                caso("F23aa disparador de reglas deshabilitado", "disparador imagen_producto.trg_imagen_producto_reglas",
                        "ALTER TABLE catalogo.imagen_producto DISABLE TRIGGER trg_imagen_producto_reglas"),
                caso("F23ab disparador de reglas solo al insertar", "disparador imagen_producto.trg_imagen_producto_reglas",
                        "DROP TRIGGER trg_imagen_producto_reglas ON catalogo.imagen_producto",
                        "CREATE TRIGGER trg_imagen_producto_reglas BEFORE INSERT ON catalogo.imagen_producto FOR EACH ROW EXECUTE FUNCTION catalogo.imagen_producto_reglas()"),
                caso("F23ac sin disparador de consistencia", "disparador imagen_producto.trg_imagen_producto_consistencia",
                        "DROP TRIGGER trg_imagen_producto_consistencia ON catalogo.imagen_producto"),
                caso("F23ad consistencia deshabilitada", "disparador imagen_producto.trg_imagen_producto_consistencia",
                        "ALTER TABLE catalogo.imagen_producto DISABLE TRIGGER trg_imagen_producto_consistencia"),
                caso("F23ae consistencia inmediata (no diferida)", "disparador imagen_producto.trg_imagen_producto_consistencia",
                        "DROP TRIGGER trg_imagen_producto_consistencia ON catalogo.imagen_producto",
                        "CREATE TRIGGER trg_imagen_producto_consistencia AFTER INSERT OR UPDATE OR DELETE ON catalogo.imagen_producto FOR EACH ROW EXECUTE FUNCTION catalogo.imagen_producto_consistencia()"),
                caso("F23af consistencia que no se ejecuta al borrar", "disparador imagen_producto.trg_imagen_producto_consistencia",
                        "DROP TRIGGER trg_imagen_producto_consistencia ON catalogo.imagen_producto",
                        "CREATE CONSTRAINT TRIGGER trg_imagen_producto_consistencia AFTER INSERT OR UPDATE ON catalogo.imagen_producto DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION catalogo.imagen_producto_consistencia()"),
                caso("F23ag disparador extra en imagen", "disparador de mas imagen_producto.trg_extra",
                        funcionVacia(), disparadorExtra("imagen_producto")),
                caso("F23ah reglas de imagen vaciadas", "cuerpo de la funcion imagen_producto_reglas()",
                        "CREATE OR REPLACE FUNCTION catalogo.imagen_producto_reglas() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'x'; RETURN NEW; END; $$"),
                caso("F23ai consistencia sin comprobar la principal", "cuerpo de la funcion imagen_producto_consistencia()",
                        "CREATE OR REPLACE FUNCTION catalogo.imagen_producto_consistencia() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'a'; RAISE EXCEPTION 'b'; RETURN NULL; END; $$"),
                caso("F23aj reglas de imagen con SECURITY DEFINER", "cuerpo de la funcion imagen_producto_reglas()",
                        "ALTER FUNCTION catalogo.imagen_producto_reglas() SECURITY DEFINER"),
                caso("F23ak consistencia con search_path propio", "cuerpo de la funcion imagen_producto_consistencia()",
                        "ALTER FUNCTION catalogo.imagen_producto_consistencia() SET search_path = public"),
                // --- índices únicos
                caso("F23al sin indice unico del orden", "restriccion uq_imagen_producto_orden",
                        "ALTER TABLE catalogo.imagen_producto DROP CONSTRAINT uq_imagen_producto_orden"),
                caso("F23am orden unico no diferible", "restriccion uq_imagen_producto_orden",
                        "ALTER TABLE catalogo.imagen_producto DROP CONSTRAINT uq_imagen_producto_orden, ADD CONSTRAINT uq_imagen_producto_orden UNIQUE (producto_id, orden)"),
                caso("F23an orden unico solo por negocio", "restriccion uq_imagen_producto_orden",
                        "ALTER TABLE catalogo.imagen_producto DROP CONSTRAINT uq_imagen_producto_orden, ADD CONSTRAINT uq_imagen_producto_orden UNIQUE (negocio_id, orden) DEFERRABLE"),
                caso("F23ao sin indice de la principal", "indice unico parcial uq_imagen_principal",
                        "DROP INDEX catalogo.uq_imagen_principal"),
                caso("F23ap principal unica sin condicion", "indice unico parcial uq_imagen_principal",
                        "DROP INDEX catalogo.uq_imagen_principal", "CREATE UNIQUE INDEX uq_imagen_principal ON catalogo.imagen_producto (producto_id)"),
                caso("F23aq principal unica por negocio", "indice unico parcial uq_imagen_principal",
                        "DROP INDEX catalogo.uq_imagen_principal", "CREATE UNIQUE INDEX uq_imagen_principal ON catalogo.imagen_producto (negocio_id) WHERE principal"),
                caso("F23ar principal unica de las que NO son principal", "indice unico parcial uq_imagen_principal",
                        "DROP INDEX catalogo.uq_imagen_principal", "CREATE UNIQUE INDEX uq_imagen_principal ON catalogo.imagen_producto (producto_id) WHERE NOT principal"),
                // --- CHECK y llaves
                caso("F23as sin CHECK del orden", "restriccion completa chk_imagen_orden",
                        "ALTER TABLE catalogo.imagen_producto DROP CONSTRAINT chk_imagen_orden"),
                caso("F23at orden hasta 50", "restriccion completa chk_imagen_orden",
                        debilitar("imagen_producto", "chk_imagen_orden", "orden BETWEEN 1 AND 50")),
                caso("F23au bytes que admiten cero", "restriccion completa chk_imagen_bytes",
                        debilitar("imagen_producto", "chk_imagen_bytes", "bytes_200 >= 0 AND bytes_600 >= 0 AND bytes_1200 >= 0")),
                caso("F23av rutas libres", "restriccion completa chk_imagen_rutas",
                        debilitar("imagen_producto", "chk_imagen_rutas", "true")),
                caso("F23aw sin llave compuesta al producto", "restriccion fk_imagen_producto",
                        "ALTER TABLE catalogo.imagen_producto DROP CONSTRAINT fk_imagen_producto"),
                caso("F23ax sin llave al negocio", "restriccion fk_imagen_negocio",
                        "ALTER TABLE catalogo.imagen_producto DROP CONSTRAINT fk_imagen_negocio"),
                caso("F23ay fotos borradas en cascada con el producto", "llave foranea con ON DELETE/UPDATE distinto de NO ACTION",
                        "ALTER TABLE catalogo.imagen_producto DROP CONSTRAINT fk_imagen_producto, ADD CONSTRAINT fk_imagen_producto FOREIGN KEY (producto_id, negocio_id) REFERENCES catalogo.producto (id, negocio_id) ON DELETE CASCADE"),
                // --- columnas
                caso("F23az columna de mas en imagen", "columna de mas imagen_producto.extra",
                        "ALTER TABLE catalogo.imagen_producto ADD COLUMN extra text"),
                caso("F23ba orden bigint", "columna imagen_producto.orden",
                        "ALTER TABLE catalogo.imagen_producto ALTER COLUMN orden TYPE bigint"),
                caso("F23bb principal que admite nulo", "columna imagen_producto.principal",
                        "ALTER TABLE catalogo.imagen_producto ALTER COLUMN principal DROP NOT NULL"),
                caso("F23bc principal por defecto verdadera", "columna imagen_producto.principal",
                        "ALTER TABLE catalogo.imagen_producto ALTER COLUMN principal SET DEFAULT true"),
                caso("F23bd ruta opcional", "columna imagen_producto.ruta_200",
                        "ALTER TABLE catalogo.imagen_producto ALTER COLUMN ruta_200 DROP NOT NULL"),
                caso("F23be bytes en bigint", "columna imagen_producto.bytes_600",
                        "ALTER TABLE catalogo.imagen_producto ALTER COLUMN bytes_600 TYPE bigint"),
                caso("F23bf version sin default", "columna imagen_producto.version",
                        "ALTER TABLE catalogo.imagen_producto ALTER COLUMN version DROP DEFAULT"),
                caso("F23bg producto con columna de mas por la V5", "columna de mas producto.extra",
                        "ALTER TABLE catalogo.producto ADD COLUMN extra text"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("desviaciones")
    void f23_una_desviacion_en_la_tabla_de_fotos_impide_arrancar(String nombre, String fragmento, String[] sentencias) {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, sentencias);
        assertThatThrownBy(() -> arrancar(base)).as(nombre).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(fragmento);
    }

    @Test
    void f23_la_base_migrada_con_la_v5_arranca() {
        assertThatCode(() -> arrancar(PostgresDePrueba.baseMigrada())).doesNotThrowAnyException();
    }
}
