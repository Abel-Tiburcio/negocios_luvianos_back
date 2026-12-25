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
 * RV23 (docs/94): la guardia de arranque cubre cada pieza de la V7 (tabla de reservas, RLS, políticas del modo servicio,
 * disparadores, índices, restricciones, privilegios por columna, tipos y la función {@code servicio_activo()}). A una base
 * migrada se le estropea UNA cosa como superusuario y el servicio no arranca; la base sin tocar sí arranca.
 */
class GuardiaDeAislamientoReservasTest {

    private static void arrancar(String base) {
        DriverManagerDataSource fuente = new DriverManagerDataSource(PostgresDePrueba.url(base),
                PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA);
        new GuardiaDeAislamiento(new JdbcTemplate(fuente)).afterSingletonsInstantiated();
    }

    private static Arguments caso(String nombre, String fragmento, String... sentencias) {
        return Arguments.of(nombre, fragmento, sentencias);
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
                """.formatted(funcion, de.replace("'", "''"), funcion, de.replace("'", "''"), a.replace("'", "''"));
    }

    private static String funcionVacia() {
        return "CREATE FUNCTION catalogo.nada_extra() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RETURN NEW; END; $$";
    }

    static Stream<Arguments> desviaciones() {
        return Stream.of(
                // --- RLS de la tabla de reservas
                caso("R1 reserva_stock sin RLS", "reserva_stock", "ALTER TABLE catalogo.reserva_stock DISABLE ROW LEVEL SECURITY"),
                caso("R2 reserva_stock sin FORCE", "reserva_stock", "ALTER TABLE catalogo.reserva_stock NO FORCE ROW LEVEL SECURITY"),
                caso("R3 sin la politica de lectura", "politica reserva_stock.lectura_servicio",
                        "DROP POLICY lectura_servicio ON catalogo.reserva_stock"),
                caso("R4 sin la politica de insertar", "politica reserva_stock.escritura_servicio_insertar",
                        "DROP POLICY escritura_servicio_insertar ON catalogo.reserva_stock"),
                caso("R5 sin la politica de actualizar", "politica reserva_stock.escritura_servicio_actualizar",
                        "DROP POLICY escritura_servicio_actualizar ON catalogo.reserva_stock"),
                caso("R6 lectura abierta a todos", "reserva_stock.lectura_servicio",
                        "ALTER POLICY lectura_servicio ON catalogo.reserva_stock USING (true)"),
                caso("R7 insertar abierto a todos", "reserva_stock.escritura_servicio_insertar",
                        "ALTER POLICY escritura_servicio_insertar ON catalogo.reserva_stock WITH CHECK (true)"),
                caso("R8 actualizar con otra expresion", "reserva_stock.escritura_servicio_actualizar",
                        "ALTER POLICY escritura_servicio_actualizar ON catalogo.reserva_stock USING (catalogo.servicio_activo() OR catalogo.admin_activo())"),
                caso("R9 una politica de mas", "reserva_stock.extra",
                        "CREATE POLICY extra ON catalogo.reserva_stock FOR SELECT USING (true)"),
                caso("R10 lectura por el negocio activo en vez de servicio", "reserva_stock.lectura_servicio",
                        "ALTER POLICY lectura_servicio ON catalogo.reserva_stock USING (negocio_id = catalogo.negocio_activo())"),
                // --- Las políticas del modo servicio de las tablas que ya existían
                caso("S1 negocio sin lectura_servicio", "politica negocio.lectura_servicio", "DROP POLICY lectura_servicio ON catalogo.negocio"),
                caso("S2 producto sin lectura_servicio", "politica producto.lectura_servicio", "DROP POLICY lectura_servicio ON catalogo.producto"),
                caso("S3 producto sin escritura_servicio", "politica producto.escritura_servicio_actualizar",
                        "DROP POLICY escritura_servicio_actualizar ON catalogo.producto"),
                caso("S4 articulo sin lectura_servicio", "politica articulo.lectura_servicio", "DROP POLICY lectura_servicio ON catalogo.articulo"),
                caso("S5 articulo sin escritura_servicio", "politica articulo.escritura_servicio_actualizar",
                        "DROP POLICY escritura_servicio_actualizar ON catalogo.articulo"),
                caso("S6 negocio con lectura abierta", "negocio.lectura_servicio",
                        "ALTER POLICY lectura_servicio ON catalogo.negocio USING (true)"),
                caso("S7 articulo con escritura abierta", "articulo.escritura_servicio_actualizar",
                        "ALTER POLICY escritura_servicio_actualizar ON catalogo.articulo USING (true) WITH CHECK (true)"),
                caso("S8 producto con lectura abierta", "producto.lectura_servicio",
                        "ALTER POLICY lectura_servicio ON catalogo.producto USING (true)"),
                // --- Disparadores
                caso("D1 sin el disparador de reglas de la reserva", "disparador reserva_stock.trg_reserva_stock_reglas",
                        "DROP TRIGGER trg_reserva_stock_reglas ON catalogo.reserva_stock"),
                caso("D2 disparador de reglas deshabilitado", "disparador reserva_stock.trg_reserva_stock_reglas",
                        "ALTER TABLE catalogo.reserva_stock DISABLE TRIGGER trg_reserva_stock_reglas"),
                caso("D3 disparador de reglas solo al insertar", "disparador reserva_stock.trg_reserva_stock_reglas",
                        "DROP TRIGGER trg_reserva_stock_reglas ON catalogo.reserva_stock",
                        "CREATE TRIGGER trg_reserva_stock_reglas BEFORE INSERT ON catalogo.reserva_stock FOR EACH ROW EXECUTE FUNCTION catalogo.reserva_stock_reglas()"),
                caso("D4 sin el disparador de lo reservado del articulo", "disparador articulo.trg_articulo_reservas",
                        "DROP TRIGGER trg_articulo_reservas ON catalogo.articulo"),
                caso("D5 disparador de lo reservado deshabilitado", "disparador articulo.trg_articulo_reservas",
                        "ALTER TABLE catalogo.articulo DISABLE TRIGGER trg_articulo_reservas"),
                caso("D6 disparador de lo reservado con condicion", "disparador articulo.trg_articulo_reservas",
                        "DROP TRIGGER trg_articulo_reservas ON catalogo.articulo",
                        "CREATE TRIGGER trg_articulo_reservas BEFORE UPDATE ON catalogo.articulo FOR EACH ROW WHEN (false) EXECUTE FUNCTION catalogo.articulo_reservas()"),
                caso("D7 un disparador de mas en la reserva", "disparador de mas reserva_stock.trg_extra", funcionVacia(),
                        "CREATE TRIGGER trg_extra BEFORE UPDATE ON catalogo.reserva_stock FOR EACH ROW EXECUTE FUNCTION catalogo.nada_extra()"),
                caso("D8 las transiciones de la reserva ya no se vigilan", "cuerpo de la funcion reserva_stock_reglas()",
                        cambiarCuerpo("reserva_stock_reglas", "IF NOT (OLD.estado = 'ACTIVA' AND NEW.estado IN ('CONSUMIDA', 'LIBERADA')) THEN",
                                "IF false THEN")),
                caso("D9 lo reservado ya no exige la marca de servicio", "cuerpo de la funcion articulo_reservas()",
                        cambiarCuerpo("articulo_reservas", "AND NOT catalogo.servicio_activo()", "AND false")),
                caso("D10 una columna inmutable de la reserva se deja editar", "cuerpo de la funcion reserva_stock_reglas()",
                        cambiarCuerpo("reserva_stock_reglas", "OR NEW.cantidad <> OLD.cantidad", "")),
                // Ronda 1 de la revisión: tres piezas que arrancaban igual.
                caso("G10 el disparador de lo reservado solo vigila otra columna", "disparador articulo.trg_articulo_reservas",
                        "DROP TRIGGER trg_articulo_reservas ON catalogo.articulo",
                        "CREATE TRIGGER trg_articulo_reservas BEFORE UPDATE OF precio_lista ON catalogo.articulo FOR EACH ROW EXECUTE FUNCTION catalogo.articulo_reservas()"),
                caso("G03 la llave del negocio diferida al confirmar", "restriccion diferible de mas fk_reserva_negocio",
                        "ALTER TABLE catalogo.reserva_stock DROP CONSTRAINT fk_reserva_negocio, ADD CONSTRAINT fk_reserva_negocio FOREIGN KEY (negocio_id) REFERENCES catalogo.negocio (id) DEFERRABLE INITIALLY DEFERRED"),
                caso("G27 una regla que traga los UPDATE de la reserva", "regla de mas reserva_stock.",
                        "CREATE RULE regla_trago AS ON UPDATE TO catalogo.reserva_stock DO INSTEAD NOTHING"),
                // --- Índices
                caso("I1 sin el unico por pedido y articulo", "indice unico uq_reserva_pedido_articulo",
                        "DROP INDEX catalogo.uq_reserva_pedido_articulo"),
                caso("I2 el unico por pedido sin articulo", "indice unico uq_reserva_pedido_articulo",
                        "DROP INDEX catalogo.uq_reserva_pedido_articulo",
                        "CREATE UNIQUE INDEX uq_reserva_pedido_articulo ON catalogo.reserva_stock (pedido_id)"),
                caso("I3 sin el indice de vencimiento", "indice de busqueda idx_reserva_vencimiento",
                        "DROP INDEX catalogo.idx_reserva_vencimiento"),
                caso("I4 indice de vencimiento sin la condicion parcial", "indice de busqueda idx_reserva_vencimiento",
                        "DROP INDEX catalogo.idx_reserva_vencimiento",
                        "CREATE INDEX idx_reserva_vencimiento ON catalogo.reserva_stock (expira_en, id)"),
                caso("I5 sin el indice del grupo", "indice de busqueda idx_reserva_grupo", "DROP INDEX catalogo.idx_reserva_grupo"),
                caso("I6 sin el indice de activas del articulo", "indice de busqueda idx_reserva_articulo_activa",
                        "DROP INDEX catalogo.idx_reserva_articulo_activa"),
                // --- Restricciones
                caso("C1 sin CHECK de cantidad", "restriccion completa chk_reserva_cantidad",
                        "ALTER TABLE catalogo.reserva_stock DROP CONSTRAINT chk_reserva_cantidad"),
                caso("C2 cantidad que admite cero", "restriccion completa chk_reserva_cantidad",
                        "ALTER TABLE catalogo.reserva_stock DROP CONSTRAINT chk_reserva_cantidad, ADD CONSTRAINT chk_reserva_cantidad CHECK (cantidad >= 0)"),
                caso("C3 estados de mas", "restriccion completa chk_reserva_estado",
                        "ALTER TABLE catalogo.reserva_stock DROP CONSTRAINT chk_reserva_estado, ADD CONSTRAINT chk_reserva_estado CHECK (estado IN ('ACTIVA', 'CONSUMIDA', 'LIBERADA', 'X'))"),
                caso("C4 vigencia hacia atras", "restriccion completa chk_reserva_vigencia",
                        "ALTER TABLE catalogo.reserva_stock DROP CONSTRAINT chk_reserva_vigencia, ADD CONSTRAINT chk_reserva_vigencia CHECK (true)"),
                caso("C5 sin la llave compuesta del articulo", "restriccion fk_reserva_articulo",
                        "ALTER TABLE catalogo.reserva_stock DROP CONSTRAINT fk_reserva_articulo"),
                caso("C6 llave del articulo solo por id", "restriccion fk_reserva_articulo",
                        "ALTER TABLE catalogo.reserva_stock DROP CONSTRAINT fk_reserva_articulo, ADD CONSTRAINT fk_reserva_articulo FOREIGN KEY (articulo_id) REFERENCES catalogo.articulo (id)"),
                caso("C7 sin llave primaria", "restriccion pk_reserva_stock",
                        "ALTER TABLE catalogo.reserva_stock DROP CONSTRAINT pk_reserva_stock"),
                caso("C8 sin CHECK del servicio", "restriccion completa chk_reserva_servicio",
                        "ALTER TABLE catalogo.reserva_stock DROP CONSTRAINT chk_reserva_servicio"),
                // --- Función de la marca
                caso("F1 servicio_activo siempre verdadero", "funcion servicio_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.servicio_activo() RETURNS boolean LANGUAGE sql STABLE AS $$ SELECT true $$"),
                caso("F2 servicio_activo con otra marca", "funcion servicio_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.servicio_activo() RETURNS boolean LANGUAGE sql STABLE AS $$ SELECT coalesce(current_setting('app.admin', true), '') = 'true' $$"),
                caso("F3 servicio_activo volatil", "funcion servicio_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.servicio_activo() RETURNS boolean LANGUAGE sql VOLATILE AS $$ SELECT coalesce(current_setting('app.servicio', true), '') = 'true' $$"),
                caso("F4 servicio_activo ejecutable por todos", "funcion servicio_activo()",
                        "GRANT EXECUTE ON FUNCTION catalogo.servicio_activo() TO PUBLIC"),
                caso("F5 servicio_activo no ejecutable por la aplicacion", "funcion servicio_activo()",
                        "REVOKE EXECUTE ON FUNCTION catalogo.servicio_activo() FROM catalogo_aplicacion"),
                caso("F6 servicio_activo con privilegios de dueno", "funcion servicio_activo()",
                        "ALTER FUNCTION catalogo.servicio_activo() SECURITY DEFINER"),
                // --- Privilegios
                caso("P1 la aplicacion puede borrar reservas", "reserva_stock", "GRANT DELETE ON catalogo.reserva_stock TO catalogo_aplicacion"),
                caso("P2 la aplicacion puede vaciar la tabla", "reserva_stock", "GRANT TRUNCATE ON catalogo.reserva_stock TO catalogo_aplicacion"),
                caso("P3 la aplicacion puede cambiar la cantidad", "columnas actualizables de reserva_stock",
                        "GRANT UPDATE (cantidad) ON catalogo.reserva_stock TO catalogo_aplicacion"),
                caso("P4 la aplicacion puede cambiar todo", "columnas actualizables de reserva_stock",
                        "GRANT UPDATE ON catalogo.reserva_stock TO catalogo_aplicacion"),
                caso("P5 la aplicacion no puede cambiar el estado", "columnas actualizables de reserva_stock",
                        "REVOKE UPDATE (estado) ON catalogo.reserva_stock FROM catalogo_aplicacion"),
                caso("P6 la aplicacion no puede agregar reservas", "reserva_stock:INSERT",
                        "REVOKE INSERT ON catalogo.reserva_stock FROM catalogo_aplicacion"),
                caso("P7 la aplicacion no puede leer reservas", "reserva_stock:SELECT",
                        "REVOKE SELECT ON catalogo.reserva_stock FROM catalogo_aplicacion"),
                caso("P8 la aplicacion puede borrar articulos", "articulo", "GRANT DELETE ON catalogo.articulo TO catalogo_aplicacion"),
                // --- Columnas
                caso("T1 cantidad que pasa a bigint", "columna reserva_stock.cantidad integer not null",
                        "ALTER TABLE catalogo.reserva_stock ALTER COLUMN cantidad TYPE bigint"),
                caso("T2 una columna de mas en la reserva", "columna de mas reserva_stock.nota",
                        "ALTER TABLE catalogo.reserva_stock ADD COLUMN nota text"),
                caso("T3 el estado con valor por defecto", "columna reserva_stock.estado text not null",
                        "ALTER TABLE catalogo.reserva_stock ALTER COLUMN estado SET DEFAULT 'ACTIVA'"),
                caso("T4 sin la columna del grupo", "columna reserva_stock.reserva_id uuid not null",
                        "ALTER TABLE catalogo.reserva_stock DROP COLUMN reserva_id CASCADE"));
    }

    @Test
    void la_base_recien_migrada_con_la_v7_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        assertThatCode(() -> arrancar(base)).doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("desviaciones")
    void rv23_una_desviacion_en_lo_que_protege_a_las_reservas_impide_arrancar(String nombre, String fragmento, String[] sentencias) {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, sentencias);
        assertThatThrownBy(() -> arrancar(base)).as(nombre).isInstanceOf(IllegalStateException.class).hasMessageContaining(fragmento);
    }
}
