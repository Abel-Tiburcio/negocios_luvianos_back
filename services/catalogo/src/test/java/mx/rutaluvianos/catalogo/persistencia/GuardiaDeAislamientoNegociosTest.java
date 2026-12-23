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
 * N26: la guardia de arranque cubre las tablas y las políticas nuevas de la V3. A una base migrada se le estropea UNA cosa
 * como superusuario (falta una política, un disparador, un índice, un CHECK o un privilegio; o se abre una lectura a
 * todos) y el servicio no arranca. La base sin tocar sí arranca.
 */
class GuardiaDeAislamientoNegociosTest {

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
                // --- políticas que deben estar
                caso("N26a sin lectura_admin en negocio", "politica negocio.lectura_admin",
                        "DROP POLICY lectura_admin ON catalogo.negocio"),
                caso("N26b sin lectura_publica en negocio", "politica negocio.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.negocio"),
                caso("N26c sin lectura_del_dueno en negocio", "politica negocio.lectura_del_dueno",
                        "DROP POLICY lectura_del_dueno ON catalogo.negocio"),
                caso("N26d sin aislamiento en sucursal", "politica sucursal.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.sucursal"),
                caso("N26e sin lectura_admin en sucursal", "politica sucursal.lectura_admin",
                        "DROP POLICY lectura_admin ON catalogo.sucursal"),
                caso("N26f sin lectura_por_negocio en autorizadas", "politica negocio_categoria_autorizada.lectura_por_negocio",
                        "DROP POLICY lectura_por_negocio ON catalogo.negocio_categoria_autorizada"),
                caso("N26g sin lectura_admin en autorizadas", "politica negocio_categoria_autorizada.lectura_admin",
                        "DROP POLICY lectura_admin ON catalogo.negocio_categoria_autorizada"),
                caso("N26h sin escritura_admin_insertar en autorizadas",
                        "politica negocio_categoria_autorizada.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.negocio_categoria_autorizada"),
                caso("N26i una politica de mas en sucursal", "politica de mas sucursal.extra",
                        "CREATE POLICY extra ON catalogo.sucursal FOR SELECT USING (negocio_id = catalogo.negocio_activo())"),
                caso("N26j una politica de mas en negocio", "politica de mas negocio.extra",
                        "CREATE POLICY extra ON catalogo.negocio FOR SELECT USING (catalogo.negocio_activo() IS NOT NULL)"),
                // --- políticas abiertas a todos
                caso("N26k lectura_publica abierta a todos los estados", "negocio.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.negocio",
                        "CREATE POLICY lectura_publica ON catalogo.negocio FOR SELECT USING (true)"),
                caso("N26l lectura_publica que deja ver tambien SUSPENDIDO", "negocio.lectura_publica",
                        "DROP POLICY lectura_publica ON catalogo.negocio",
                        "CREATE POLICY lectura_publica ON catalogo.negocio FOR SELECT USING (estado IN ('ACTIVO', 'SUSPENDIDO'))"),
                caso("N26m lectura_admin abierta a todos", "negocio.lectura_admin",
                        "DROP POLICY lectura_admin ON catalogo.negocio",
                        "CREATE POLICY lectura_admin ON catalogo.negocio FOR SELECT USING (true)"),
                caso("N26n lectura_del_dueno abierta a todos", "negocio.lectura_del_dueno",
                        "DROP POLICY lectura_del_dueno ON catalogo.negocio",
                        "CREATE POLICY lectura_del_dueno ON catalogo.negocio FOR SELECT USING (true)"),
                caso("N26o lectura_del_dueno con OR", "negocio.lectura_del_dueno",
                        "DROP POLICY lectura_del_dueno ON catalogo.negocio",
                        "CREATE POLICY lectura_del_dueno ON catalogo.negocio FOR SELECT USING (usuario_dueno_id = catalogo.dueno_activo() OR true)"),
                caso("N26p lectura_admin de sucursal abierta", "sucursal.lectura_admin",
                        "DROP POLICY lectura_admin ON catalogo.sucursal",
                        "CREATE POLICY lectura_admin ON catalogo.sucursal FOR SELECT USING (true)"),
                caso("N26q escritura de autorizadas sin admin", "negocio_categoria_autorizada.escritura_admin_insertar",
                        "DROP POLICY escritura_admin_insertar ON catalogo.negocio_categoria_autorizada",
                        "CREATE POLICY escritura_admin_insertar ON catalogo.negocio_categoria_autorizada FOR INSERT WITH CHECK (negocio_id = catalogo.negocio_activo())"),
                caso("N26r aislamiento de sucursal con OR", "sucursal.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.sucursal",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.sucursal FOR ALL USING (negocio_id = catalogo.negocio_activo() OR true) WITH CHECK (negocio_id = catalogo.negocio_activo())"),
                // --- RLS apagada o sin forzar
                caso("N26s sucursal sin RLS forzada", "sin RLS activada y forzada",
                        "ALTER TABLE catalogo.sucursal NO FORCE ROW LEVEL SECURITY"),
                caso("N26t autorizadas sin RLS", "sin RLS activada y forzada",
                        "ALTER TABLE catalogo.negocio_categoria_autorizada DISABLE ROW LEVEL SECURITY"),
                // --- privilegios
                caso("N26u DELETE de sucursal", "sucursal:DELETE", "GRANT DELETE ON catalogo.sucursal TO catalogo_aplicacion"),
                caso("N26v UPDATE de autorizadas", "negocio_categoria_autorizada:UPDATE",
                        "GRANT UPDATE ON catalogo.negocio_categoria_autorizada TO catalogo_aplicacion"),
                caso("N26w DELETE de autorizadas", "negocio_categoria_autorizada:DELETE",
                        "GRANT DELETE ON catalogo.negocio_categoria_autorizada TO catalogo_aplicacion"),
                caso("N26x TRUNCATE de negocio", "negocio:TRUNCATE", "GRANT TRUNCATE ON catalogo.negocio TO catalogo_aplicacion"),
                caso("N26y sin INSERT de negocio", "negocio:INSERT", "REVOKE INSERT ON catalogo.negocio FROM catalogo_aplicacion"),
                caso("N26z sin UPDATE de negocio", "negocio:UPDATE", "REVOKE UPDATE ON catalogo.negocio FROM catalogo_aplicacion"),
                caso("N26aa sin INSERT de sucursal", "sucursal:INSERT", "REVOKE INSERT ON catalogo.sucursal FROM catalogo_aplicacion"),
                caso("N26ab sin SELECT de autorizadas", "negocio_categoria_autorizada:SELECT",
                        "REVOKE SELECT ON catalogo.negocio_categoria_autorizada FROM catalogo_aplicacion"),
                // --- disparadores
                caso("N26ac sin disparador de negocio", "disparador negocio.trg_negocio_reglas",
                        "DROP TRIGGER trg_negocio_reglas ON catalogo.negocio"),
                caso("N26ad disparador de negocio deshabilitado", "disparador negocio.trg_negocio_reglas",
                        "ALTER TABLE catalogo.negocio DISABLE TRIGGER trg_negocio_reglas"),
                caso("N26ae funcion del disparador sin reglas", "disparador negocio.trg_negocio_reglas",
                        "CREATE OR REPLACE FUNCTION catalogo.negocio_reglas() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RETURN NEW; END; $$"),
                caso("N26af sin disparador de autorizadas", "disparador negocio_categoria_autorizada.trg_negocio_categoria_autorizada_reglas",
                        "DROP TRIGGER trg_negocio_categoria_autorizada_reglas ON catalogo.negocio_categoria_autorizada"),
                caso("N26ag disparador de negocio solo al insertar", "disparador negocio.trg_negocio_reglas",
                        "DROP TRIGGER trg_negocio_reglas ON catalogo.negocio",
                        "CREATE TRIGGER trg_negocio_reglas BEFORE INSERT ON catalogo.negocio FOR EACH ROW EXECUTE FUNCTION catalogo.negocio_reglas()"),
                // --- índices y restricciones
                caso("N26ah sin indice de una sucursal por negocio", "indice unico uq_sucursal_negocio",
                        "DROP INDEX catalogo.uq_sucursal_negocio"),
                caso("N26ai sin indice de autorizacion unica", "indice unico uq_negocio_categoria_autorizada",
                        "DROP INDEX catalogo.uq_negocio_categoria_autorizada"),
                caso("N26aj indice de sucursal parcial", "indice unico uq_sucursal_negocio",
                        "DROP INDEX catalogo.uq_sucursal_negocio",
                        "CREATE UNIQUE INDEX uq_sucursal_negocio ON catalogo.sucursal (negocio_id) WHERE activa"),
                caso("N26ak sin CHECK de telefono", "restriccion chk_negocio_telefono",
                        "ALTER TABLE catalogo.negocio DROP CONSTRAINT chk_negocio_telefono"),
                caso("N26al sin CHECK de rango del pin", "restriccion chk_sucursal_pin_rango",
                        "ALTER TABLE catalogo.sucursal DROP CONSTRAINT chk_sucursal_pin_rango"),
                caso("N26am sin CHECK de evidencia", "restriccion chk_nca_evidencia",
                        "ALTER TABLE catalogo.negocio_categoria_autorizada DROP CONSTRAINT chk_nca_evidencia"),
                caso("N26an sin CHECK de estado del negocio", "restriccion chk_negocio_estado",
                        "ALTER TABLE catalogo.negocio DROP CONSTRAINT chk_negocio_estado"),
                caso("N26ao sin llave foranea de autorizadas", "restriccion fk_nca_categoria",
                        "ALTER TABLE catalogo.negocio_categoria_autorizada DROP CONSTRAINT fk_nca_categoria"),
                // --- la función que usa la política de la persona dueña
                caso("N26ap dueno_activo() cambiada", "funcion dueno_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.dueno_activo() RETURNS uuid LANGUAGE sql STABLE AS $$ SELECT NULL::uuid $$"),
                caso("N26aq dueno_activo() volatil", "funcion dueno_activo()",
                        "CREATE OR REPLACE FUNCTION catalogo.dueno_activo() RETURNS uuid LANGUAGE sql VOLATILE AS $$ SELECT nullif(current_setting('app.dueno_id', true), '')::uuid $$"),
                caso("N26ar dueno_activo() ejecutable por PUBLIC", "funcion dueno_activo()",
                        "GRANT EXECUTE ON FUNCTION catalogo.dueno_activo() TO PUBLIC"),
                caso("N26as sin EXECUTE de dueno_activo() para la app", "funcion dueno_activo()",
                        "REVOKE EXECUTE ON FUNCTION catalogo.dueno_activo() FROM catalogo_aplicacion"),
                // --- H-06: el CUERPO de las funciones de reglas, no solo cuantos RAISE llevan (G07, G08)
                caso("G07a negocio_reglas deja pasar EN_REVISION a SUSPENDIDO", "cuerpo de la funcion negocio_reglas()",
                        cambiarCuerpo("negocio_reglas", "NEW.estado IN (''ACTIVO'', ''BORRADOR'')",
                                "NEW.estado IN (''ACTIVO'', ''BORRADOR'', ''SUSPENDIDO'')")),
                caso("G07b negocio_reglas ya no exige admin", "cuerpo de la funcion negocio_reglas()",
                        cambiarCuerpo("negocio_reglas", "IF NOT catalogo.admin_activo() THEN", "IF false THEN")),
                caso("G07c negocio_reglas ya no exige datos completos", "cuerpo de la funcion negocio_reglas()",
                        cambiarCuerpo("negocio_reglas", "IF NOT completo THEN", "IF false THEN")),
                caso("G07d negocio_reglas ya no exige horario", "cuerpo de la funcion negocio_reglas()",
                        cambiarCuerpo("negocio_reglas", "AND s.horario IS NOT NULL", "")),
                caso("G08 autorizadas deja autorizar una ABIERTA", "cuerpo de la funcion negocio_categoria_autorizada_reglas()",
                        cambiarCuerpo("negocio_categoria_autorizada_reglas", "IS DISTINCT FROM ''CERRADA''", "IS NULL")),
                // --- H-06: las politicas que ESCRIBEN, completas (G18)
                caso("G18a aislamiento de negocio con WITH CHECK abierto", "negocio.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.negocio",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.negocio FOR ALL USING (id = catalogo.negocio_activo()) WITH CHECK (true)"),
                caso("G18b aislamiento de negocio con USING abierto", "negocio.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.negocio",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.negocio FOR ALL USING (true) WITH CHECK (id = catalogo.negocio_activo())"),
                caso("G18c aislamiento de negocio sin WITH CHECK propio", "negocio.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.negocio",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.negocio FOR ALL USING (id = catalogo.negocio_activo())"),
                caso("G18d aislamiento de sucursal con WITH CHECK abierto", "sucursal.aislamiento_por_negocio",
                        "DROP POLICY aislamiento_por_negocio ON catalogo.sucursal",
                        "CREATE POLICY aislamiento_por_negocio ON catalogo.sucursal FOR ALL USING (negocio_id = catalogo.negocio_activo()) WITH CHECK (true)"),
                caso("G18e lectura_por_negocio de autorizadas abierta", "negocio_categoria_autorizada.lectura_por_negocio",
                        "DROP POLICY lectura_por_negocio ON catalogo.negocio_categoria_autorizada",
                        "CREATE POLICY lectura_por_negocio ON catalogo.negocio_categoria_autorizada FOR SELECT USING (true)"),
                // --- H-06: los CHECK debilitados (G09 a G11); la guardia compara la definicion COMPLETA
                caso("G09a telefono de 5 digitos", "restriccion completa chk_negocio_telefono",
                        debilitar("negocio", "chk_negocio_telefono", "telefono IS NULL OR telefono ~ '^\\+?[0-9]{5,15}$'")),
                caso("G09b descripcion de 20000", "restriccion completa chk_negocio_descripcion",
                        debilitar("negocio", "chk_negocio_descripcion", "descripcion IS NULL OR char_length(descripcion) <= 20000")),
                caso("G09c nombre de 1200", "restriccion completa chk_negocio_nombre_texto",
                        debilitar("negocio", "chk_negocio_nombre_texto", "char_length(btrim(nombre_comercial)) <= 1200")),
                caso("G09d logo con http", "restriccion completa chk_negocio_logo",
                        debilitar("negocio", "chk_negocio_logo", "logo_url IS NULL OR logo_url ~ '^http://'")),
                caso("G10a motivo de rechazo sin tope", "restriccion completa chk_negocio_motivo_rechazo",
                        debilitar("negocio", "chk_negocio_motivo_rechazo", "motivo_rechazo IS NULL OR estado = 'BORRADOR'")),
                caso("G10b motivo de suspension sin tope", "restriccion completa chk_negocio_motivo_suspension",
                        debilitar("negocio", "chk_negocio_motivo_suspension", "true")),
                caso("G10c estado con un valor de mas", "restriccion completa chk_negocio_estado",
                        debilitar("negocio", "chk_negocio_estado", "estado IN ('BORRADOR', 'EN_REVISION', 'ACTIVO', 'SUSPENDIDO', 'OTRO')")),
                caso("G11a horario de 280 tramos", "restriccion completa chk_sucursal_horario",
                        debilitar("sucursal", "chk_sucursal_horario", "horario IS NULL OR jsonb_array_length(horario) <= 280")),
                caso("G11b direccion de 3000", "restriccion completa chk_sucursal_direccion",
                        debilitar("sucursal", "chk_sucursal_direccion", "direccion IS NULL OR char_length(direccion) <= 3000")),
                caso("G11c evidencia de 5000", "restriccion completa chk_nca_evidencia",
                        debilitar("negocio_categoria_autorizada", "chk_nca_evidencia", "char_length(evidencia_ref) <= 5000")));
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

    /** Cambia un CHECK por otro mas flojo con el mismo nombre. */
    private static String debilitar(String tabla, String nombre, String condicion) {
        return "ALTER TABLE catalogo.%s DROP CONSTRAINT %s, ADD CONSTRAINT %s CHECK (%s)".formatted(tabla, nombre, nombre, condicion);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("desviaciones")
    void n26_una_desviacion_en_las_tablas_o_politicas_nuevas_impide_arrancar(String nombre, String fragmento,
            String[] sentencias) {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, sentencias);
        assertThatThrownBy(() -> arrancar(base)).as(nombre).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(fragmento);
    }

    @Test
    void n26_la_base_migrada_con_la_v3_arranca() {
        assertThatCode(() -> arrancar(PostgresDePrueba.baseMigrada())).doesNotThrowAnyException();
    }

    @Test
    void n26_una_tabla_nueva_con_privilegios_que_la_guardia_no_conoce_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE TABLE catalogo.sorpresa (id uuid)", "GRANT SELECT ON catalogo.sorpresa TO catalogo_aplicacion");
        assertThatThrownBy(() -> arrancar(base)).isInstanceOf(IllegalStateException.class);
    }
}
