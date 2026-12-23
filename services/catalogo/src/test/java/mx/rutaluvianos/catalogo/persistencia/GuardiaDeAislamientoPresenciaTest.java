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
 * La guardia comprueba PRESENCIA, no solo exceso (revisión H-03): si a la base le falta lo que protege el aislamiento
 * de las categorías (o lo debilitan sin añadir nada), el servicio no arranca. Una prueba por cada desviación, contra
 * PostgreSQL real y migrado con V1 y V2; lo que se estropea se estropea como superusuario.
 */
class GuardiaDeAislamientoPresenciaTest {


    private static void arrancar(String base) {
        DriverManagerDataSource fuente = new DriverManagerDataSource(PostgresDePrueba.url(base),
                PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA);
        new GuardiaDeAislamiento(new JdbcTemplate(fuente)).afterSingletonsInstantiated();
    }

    private static Arguments caso(String nombre, String fragmentoDelMensaje, String... sentencias) {
        return Arguments.of(nombre, fragmentoDelMensaje, sentencias);
    }

    private static String politica(String nombre, String tabla, String comando, String expresiones) {
        return "CREATE POLICY %s ON catalogo.%s FOR %s %s".formatted(nombre, tabla, comando, expresiones);
    }

    static Stream<Arguments> desviaciones() {
        String insertarAdmin = "escritura_admin_insertar";
        return Stream.of(
                // --- políticas: que estén, exactas, permisivas y para todos
                caso("G1 sin lectura_global en categoria", "politica categoria.lectura_global",
                        "DROP POLICY lectura_global ON catalogo.categoria"),
                caso("G1b sin lectura_global en atributo", "politica atributo_categoria.lectura_global",
                        "DROP POLICY lectura_global ON catalogo.atributo_categoria"),
                caso("G2 sin escritura_admin_insertar en categoria", "politica categoria.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.categoria"),
                caso("G2b sin escritura_admin_insertar en atributo", "politica atributo_categoria.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.atributo_categoria"),
                caso("G3 sin escritura_admin_actualizar en atributo", "politica atributo_categoria.escritura_admin_actualizar",
                        "DROP POLICY escritura_admin_actualizar ON catalogo.atributo_categoria"),
                caso("G3b sin escritura_admin_actualizar en categoria", "politica categoria.escritura_admin_actualizar",
                        "DROP POLICY escritura_admin_actualizar ON catalogo.categoria"),
                caso("G3c sin aislamiento_por_negocio en producto", "politica producto.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.producto"),
                caso("G3d sin aislamiento_por_negocio en negocio", "politica negocio.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.negocio"),
                caso("G3e sin solo_agregar en auditoria", "politica auditoria.solo_agregar",
                        "DROP POLICY solo_agregar ON catalogo.auditoria"),
                caso("G18 politica extra FOR ALL USING true", "categoria.extra",
                        "CREATE POLICY extra ON catalogo.categoria FOR ALL USING (true)"),
                caso("G19 politica extra restrictiva", "categoria.extra",
                        "CREATE POLICY extra ON catalogo.categoria AS RESTRICTIVE FOR SELECT USING (false)"),
                caso("G20 politica de escritura solo para el rol de la aplicacion", "politica categoria.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.categoria",
                        "CREATE POLICY escritura_admin_insertar ON catalogo.categoria FOR INSERT TO catalogo_aplicacion WITH CHECK (catalogo.admin_activo())"),
                caso("G20b politica de lectura solo para otro rol", "politica categoria.lectura_global",
                        "DROP POLICY lectura_global ON catalogo.categoria",
                        "CREATE POLICY lectura_global ON catalogo.categoria FOR SELECT TO catalogo_aplicacion USING (true)"),
                caso("G20c politica de lectura restrictiva", "politica categoria.lectura_global",
                        "DROP POLICY lectura_global ON catalogo.categoria",
                        "CREATE POLICY lectura_global ON catalogo.categoria AS RESTRICTIVE FOR SELECT USING (true)"),
                caso("G27 lectura con comando ALL", "categoria.lectura_global",
                        "DROP POLICY lectura_global ON catalogo.categoria",
                        "CREATE POLICY lectura_global ON catalogo.categoria FOR ALL USING (true) WITH CHECK (catalogo.admin_activo())"),
                caso("G28 escritura con OR true", "categoria.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.categoria",
                        politica(insertarAdmin, "categoria", "INSERT", "WITH CHECK (catalogo.admin_activo() OR true)")),
                caso("G29 escritura con AND true", "categoria.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.categoria",
                        politica(insertarAdmin, "categoria", "INSERT", "WITH CHECK (catalogo.admin_activo() AND true)")),
                caso("G30 escritura con current_setting directo", "categoria.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.categoria",
                        politica(insertarAdmin, "categoria", "INSERT", "WITH CHECK (current_setting('app.admin', true) <> '')")),
                caso("N32a lectura que contiene true pero filtra", "categoria.lectura_global",
                        "DROP POLICY lectura_global ON catalogo.categoria",
                        politica("lectura_global", "categoria", "SELECT", "USING (true AND estado_apertura = 'ABIERTA')")),
                caso("N32b lectura NOT true", "categoria.lectura_global",
                        "DROP POLICY lectura_global ON catalogo.categoria",
                        politica("lectura_global", "categoria", "SELECT", "USING (NOT true)")),
                caso("N32c lectura true en el nombre de una columna", "atributo_categoria.lectura_global",
                        "DROP POLICY lectura_global ON catalogo.atributo_categoria",
                        politica("lectura_global", "atributo_categoria", "SELECT", "USING (obligatorio OR NOT obligatorio)")),
                // --- RLS y objetos
                caso("G21 categoria sin FORCE", "categoria",
                        "ALTER TABLE catalogo.categoria NO FORCE ROW LEVEL SECURITY"),
                caso("G22 atributo sin RLS", "atributo_categoria",
                        "ALTER TABLE catalogo.atributo_categoria DISABLE ROW LEVEL SECURITY"),
                caso("G23 sin la tabla atributo_categoria", "tabla atributo_categoria",
                        "DROP TABLE catalogo.atributo_categoria CASCADE"),
                caso("G24 sin la tabla categoria", "tabla categoria",
                        "DROP TABLE catalogo.categoria CASCADE"),
                caso("G25 vista sobre categoria", "vistas",
                        "CREATE VIEW catalogo.v AS SELECT * FROM catalogo.categoria"),
                caso("G26 sin las categorias prohibidas de arranque", "categorias prohibidas de arranque",
                        "DELETE FROM catalogo.atributo_categoria",
                        "DELETE FROM catalogo.categoria WHERE padre_id IS NOT NULL",
                        "DELETE FROM catalogo.categoria"),
                // --- privilegios efectivos de la aplicación
                caso("G4 sin INSERT en categoria", "categoria:INSERT",
                        "REVOKE INSERT ON catalogo.categoria FROM catalogo_aplicacion"),
                caso("G5 sin SELECT en categoria", "categoria:SELECT",
                        "REVOKE SELECT ON catalogo.categoria FROM catalogo_aplicacion"),
                caso("G5b sin UPDATE en atributo", "atributo_categoria:UPDATE",
                        "REVOKE UPDATE ON catalogo.atributo_categoria FROM catalogo_aplicacion"),
                caso("G5c sin INSERT en producto", "producto:INSERT",
                        "REVOKE INSERT ON catalogo.producto FROM catalogo_aplicacion"),
                caso("G5d sin INSERT en auditoria", "auditoria:INSERT",
                        "REVOKE INSERT ON catalogo.auditoria FROM catalogo_aplicacion"),
                caso("G6 DELETE sobre categoria", "categoria:DELETE",
                        "GRANT DELETE ON catalogo.categoria TO catalogo_aplicacion"),
                caso("G7 DELETE de negocio (V3 si da INSERT y UPDATE, nunca DELETE)", "negocio:DELETE",
                        "GRANT DELETE ON catalogo.negocio TO catalogo_aplicacion"),
                // --- disparadores: existentes, habilitados, de fila, antes de insertar o actualizar, con su cuerpo
                caso("G8 sin disparador de categoria", "disparador categoria.trg_categoria_reglas",
                        "DROP TRIGGER trg_categoria_reglas ON catalogo.categoria"),
                caso("G9 disparador de categoria deshabilitado", "disparador categoria.trg_categoria_reglas",
                        "ALTER TABLE catalogo.categoria DISABLE TRIGGER trg_categoria_reglas"),
                caso("G10 sin disparador de atributo", "disparador atributo_categoria.trg_atributo_categoria_reglas",
                        "DROP TRIGGER trg_atributo_categoria_reglas ON catalogo.atributo_categoria"),
                caso("G10b disparador de atributo deshabilitado", "disparador atributo_categoria.trg_atributo_categoria_reglas",
                        "ALTER TABLE catalogo.atributo_categoria DISABLE TRIGGER trg_atributo_categoria_reglas"),
                caso("G10c disparador solo para la replica (no corre aqui)", "disparador categoria.trg_categoria_reglas",
                        "ALTER TABLE catalogo.categoria ENABLE REPLICA TRIGGER trg_categoria_reglas"),
                caso("G10d disparador despues de insertar y no antes", "disparador categoria.trg_categoria_reglas",
                        "DROP TRIGGER trg_categoria_reglas ON catalogo.categoria",
                        "CREATE TRIGGER trg_categoria_reglas AFTER INSERT OR UPDATE ON catalogo.categoria FOR EACH ROW EXECUTE FUNCTION catalogo.categoria_reglas()"),
                caso("G10e disparador solo al insertar", "disparador categoria.trg_categoria_reglas",
                        "DROP TRIGGER trg_categoria_reglas ON catalogo.categoria",
                        "CREATE TRIGGER trg_categoria_reglas BEFORE INSERT ON catalogo.categoria FOR EACH ROW EXECUTE FUNCTION catalogo.categoria_reglas()"),
                caso("G10f disparador con condicion que nunca se cumple", "disparador categoria.trg_categoria_reglas",
                        "DROP TRIGGER trg_categoria_reglas ON catalogo.categoria",
                        "CREATE TRIGGER trg_categoria_reglas BEFORE INSERT OR UPDATE ON catalogo.categoria FOR EACH ROW WHEN (false) EXECUTE FUNCTION catalogo.categoria_reglas()"),
                caso("G10g funcion del disparador sin sus reglas", "disparador categoria.trg_categoria_reglas",
                        "CREATE OR REPLACE FUNCTION catalogo.categoria_reglas() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RETURN NEW; END;'"),
                caso("G10h funcion del disparador de atributo sin sus reglas", "disparador atributo_categoria.trg_atributo_categoria_reglas",
                        "CREATE OR REPLACE FUNCTION catalogo.atributo_categoria_reglas() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RETURN NEW; END;'"),
                // --- índices únicos de nombre
                caso("G11 sin indice unico de categoria", "indice unico uq_categoria_nombre",
                        "DROP INDEX catalogo.uq_categoria_nombre"),
                caso("G12 sin indice unico de atributo (N43)", "indice unico uq_atributo_categoria_nombre",
                        "DROP INDEX catalogo.uq_atributo_categoria_nombre"),
                caso("G11b indice de categoria que no es unico", "indice unico uq_categoria_nombre",
                        "DROP INDEX catalogo.uq_categoria_nombre",
                        "CREATE INDEX uq_categoria_nombre ON catalogo.categoria (coalesce(padre_id, '00000000-0000-0000-0000-000000000000'::uuid), nombre_normalizado)"),
                caso("G11c indice de categoria que no mira el padre", "indice unico uq_categoria_nombre",
                        "DROP INDEX catalogo.uq_categoria_nombre",
                        "CREATE UNIQUE INDEX uq_categoria_nombre ON catalogo.categoria (nombre_normalizado)"),
                caso("G12b indice de atributo parcial", "indice unico uq_atributo_categoria_nombre",
                        "DROP INDEX catalogo.uq_atributo_categoria_nombre",
                        "CREATE UNIQUE INDEX uq_atributo_categoria_nombre ON catalogo.atributo_categoria (categoria_id, nombre_normalizado) WHERE obligatorio"),
                // --- CHECK, llaves
                caso("G13 sin CHECK de nombre", "restriccion chk_categoria_nombre",
                        "ALTER TABLE catalogo.categoria DROP CONSTRAINT chk_categoria_nombre"),
                caso("G14 sin CHECK de estado", "restriccion chk_categoria_estado",
                        "ALTER TABLE catalogo.categoria DROP CONSTRAINT chk_categoria_estado"),
                caso("G14b CHECK de estado que acepta todo", "restriccion chk_categoria_estado",
                        "ALTER TABLE catalogo.categoria DROP CONSTRAINT chk_categoria_estado",
                        "ALTER TABLE catalogo.categoria ADD CONSTRAINT chk_categoria_estado CHECK (true)"),
                caso("G14c CHECK de estado sin validar", "restriccion chk_categoria_estado",
                        "ALTER TABLE catalogo.categoria DROP CONSTRAINT chk_categoria_estado",
                        "ALTER TABLE catalogo.categoria ADD CONSTRAINT chk_categoria_estado CHECK (estado_apertura IN ('ABIERTA', 'CERRADA', 'PROHIBIDA')) NOT VALID"),
                caso("N25 sin CHECK padre distinto de si mismo", "restriccion chk_categoria_no_es_su_padre",
                        "ALTER TABLE catalogo.categoria DROP CONSTRAINT chk_categoria_no_es_su_padre"),
                caso("G14d sin CHECK de nivel del atributo", "restriccion chk_atributo_nivel",
                        "ALTER TABLE catalogo.atributo_categoria DROP CONSTRAINT chk_atributo_nivel"),
                caso("G14e sin llave foranea del atributo", "restriccion fk_atributo_categoria",
                        "ALTER TABLE catalogo.atributo_categoria DROP CONSTRAINT fk_atributo_categoria"),
                caso("G14f sin llave foranea del padre", "restriccion fk_categoria_padre",
                        "ALTER TABLE catalogo.categoria DROP CONSTRAINT fk_categoria_padre"),
                // --- funciones de las políticas
                caso("G15 admin_activo() siempre true", "funcion admin_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.admin_activo() RETURNS boolean LANGUAGE sql STABLE AS 'select true'"),
                caso("G15b admin_activo() volatil (N24)", "funcion admin_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.admin_activo() RETURNS boolean LANGUAGE sql VOLATILE AS $$ SELECT coalesce(current_setting('app.admin', true), '') = 'true' $$"),
                caso("G15c admin_activo() inmutable (N24)", "funcion admin_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.admin_activo() RETURNS boolean LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce(current_setting('app.admin', true), '') = 'true' $$"),
                caso("G15d admin_activo() con privilegios de dueno", "funcion admin_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.admin_activo() RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER AS $$ SELECT coalesce(current_setting('app.admin', true), '') = 'true' $$"),
                caso("G15e admin_activo() acepta cualquier valor", "funcion admin_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.admin_activo() RETURNS boolean LANGUAGE sql STABLE AS $$ SELECT coalesce(current_setting('app.admin', true), '') <> '' $$"),
                caso("G16 admin_activo() ejecutable por PUBLIC", "funcion admin_activo()",
                        "GRANT EXECUTE ON FUNCTION catalogo.admin_activo() TO PUBLIC"),
                caso("G17 sin EXECUTE de admin_activo() para la app", "funcion admin_activo()",
                        "REVOKE EXECUTE ON FUNCTION catalogo.admin_activo() FROM catalogo_aplicacion"),
                caso("G17b negocio_activo() volatil (N23)", "funcion negocio_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.negocio_activo() RETURNS uuid LANGUAGE sql VOLATILE AS $$ SELECT nullif(current_setting('app.negocio_id', true), '')::uuid $$"),
                caso("G17c negocio_activo() cambiada", "funcion negocio_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.negocio_activo() RETURNS uuid LANGUAGE sql STABLE AS $$ SELECT NULL::uuid $$"),
                caso("G17d negocio_activo() ejecutable por PUBLIC", "funcion negocio_activo()",
                        "GRANT EXECUTE ON FUNCTION catalogo.negocio_activo() TO PUBLIC"),
                caso("G17e sin EXECUTE de negocio_activo() para la app", "funcion negocio_activo()",
                        "REVOKE EXECUTE ON FUNCTION catalogo.negocio_activo() FROM catalogo_aplicacion"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("desviaciones")
    void una_desviacion_de_lo_que_protege_a_las_categorias_impide_arrancar(String nombre, String fragmento, String[] sentencias) {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, sentencias);
        assertThatThrownBy(() -> arrancar(base)).as(nombre).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(fragmento);
    }

    @Test
    void la_base_sin_tocar_arranca() {
        assertThatCode(() -> arrancar(PostgresDePrueba.baseMigrada())).doesNotThrowAnyException();
    }

    @Test
    void las_categorias_nuevas_y_cerradas_no_estorban_la_comprobacion_de_la_semilla() {
        String base = PostgresDePrueba.baseMigrada();
        // Cerrar todas las abiertas (como el admin) no afecta: la semilla que importa es la de las prohibidas.
        EscenarioDeApi.ejecutar(base, "UPDATE catalogo.categoria SET estado_apertura = 'CERRADA' WHERE estado_apertura = 'ABIERTA'");
        assertThatCode(() -> arrancar(base)).doesNotThrowAnyException();
    }
}
