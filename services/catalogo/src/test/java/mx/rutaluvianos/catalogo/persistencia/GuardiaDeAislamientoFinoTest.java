package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import mx.rutaluvianos.catalogo.bootstrap.GuardiaDeAislamiento;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * H-02: la guardia de arranque no se deja engañar por rodeos (membresías, políticas abiertas, privilegios de más,
 * vistas, tablas de otros esquemas). Una base nueva por prueba, y lo que se rompe se rompe como superusuario.
 */
class GuardiaDeAislamientoFinoTest {

    private static void arrancaria(String base) {
        DriverManagerDataSource fuente = new DriverManagerDataSource(PostgresDePrueba.url(base),
                PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA);
        new GuardiaDeAislamiento(new JdbcTemplate(fuente)).afterSingletonsInstantiated();
    }

    private static void debeBloquear(String base, String fragmentoDelMensaje) {
        assertThatThrownBy(() -> arrancaria(base)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(fragmentoDelMensaje);
    }

    private static String rol() {
        return "r_%s".formatted(UUID.randomUUID().toString().replace("-", "").substring(0, 12));
    }

    @Test
    void la_base_recien_migrada_pasa_con_la_politica_documentada_de_la_auditoria() {
        assertThatCode(() -> arrancaria(PostgresDePrueba.baseMigrada())).doesNotThrowAnyException();
    }

    @Test
    void sonda_5_04_miembro_del_dueno_de_las_tablas_hereda_la_propiedad_y_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "GRANT %s TO %s".formatted(PostgresDePrueba.MIGRADOR, PostgresDePrueba.APLICACION));
        try {
            debeBloquear(base, "dueno");
        } finally {
            // Las membresias son del cluster entero: si no se quitan, contaminan a las demas pruebas.
            EscenarioDeApi.ejecutar(base, "REVOKE %s FROM %s".formatted(PostgresDePrueba.MIGRADOR, PostgresDePrueba.APLICACION));
        }
    }

    @Test
    void sonda_5_04b_miembro_sin_herencia_del_dueno_tambien_bloquea_porque_con_set_role_actuaria_como_el() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "GRANT %s TO %s WITH INHERIT FALSE".formatted(PostgresDePrueba.MIGRADOR, PostgresDePrueba.APLICACION));
        try {
            debeBloquear(base, "dueno");
        } finally {
            EscenarioDeApi.ejecutar(base, "REVOKE %s FROM %s".formatted(PostgresDePrueba.MIGRADOR, PostgresDePrueba.APLICACION));
        }
    }

    @Test
    void miembro_de_un_rol_comun_que_es_dueno_de_una_tabla_bien_protegida_tambien_bloquea() {
        String base = PostgresDePrueba.baseMigrada();
        String duenio = rol();
        EscenarioDeApi.ejecutar(base, "CREATE ROLE %s NOLOGIN".formatted(duenio),
                "GRANT USAGE ON SCHEMA catalogo TO %s".formatted(duenio),
                "GRANT CREATE ON SCHEMA catalogo TO %s".formatted(duenio),
                "CREATE TABLE catalogo.ajena (negocio_id uuid NOT NULL)",
                "ALTER TABLE catalogo.ajena OWNER TO %s".formatted(duenio),
                "ALTER TABLE catalogo.ajena ENABLE ROW LEVEL SECURITY",
                "ALTER TABLE catalogo.ajena FORCE ROW LEVEL SECURITY",
                "CREATE POLICY aislamiento ON catalogo.ajena USING (negocio_id = catalogo.negocio_activo())",
                "GRANT %s TO %s".formatted(duenio, PostgresDePrueba.APLICACION));
        try {
            debeBloquear(base, "dueno");
        } finally {
            EscenarioDeApi.ejecutar(base, "REVOKE %s FROM %s".formatted(duenio, PostgresDePrueba.APLICACION));
        }
    }

    @Test
    void sonda_5_06_miembro_de_un_rol_con_bypassrls_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        String saltador = rol();
        EscenarioDeApi.ejecutar(base, "CREATE ROLE %s NOLOGIN BYPASSRLS".formatted(saltador),
                "GRANT %s TO %s".formatted(saltador, PostgresDePrueba.APLICACION));
        try {
            debeBloquear(base, "BYPASSRLS");
        } finally {
            EscenarioDeApi.ejecutar(base, "REVOKE %s FROM %s".formatted(saltador, PostgresDePrueba.APLICACION), "DROP ROLE %s".formatted(saltador));
        }
    }

    @Test
    void sonda_5_08_miembro_de_un_rol_superusuario_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        String super_ = rol();
        EscenarioDeApi.ejecutar(base, "CREATE ROLE %s NOLOGIN SUPERUSER".formatted(super_),
                "GRANT %s TO %s WITH INHERIT FALSE".formatted(super_, PostgresDePrueba.APLICACION));
        try {
            debeBloquear(base, "BYPASSRLS");
        } finally {
            EscenarioDeApi.ejecutar(base, "REVOKE %s FROM %s".formatted(super_, PostgresDePrueba.APLICACION), "DROP ROLE %s".formatted(super_));
        }
    }

    @Test
    void sonda_5_09_una_politica_permisiva_agregada_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE POLICY abierta ON catalogo.producto FOR SELECT USING (true)");
        debeBloquear(base, "Politicas");
    }

    @Test
    void una_politica_que_abre_con_or_no_arranca_aunque_mencione_negocio_activo() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE POLICY medio_abierta ON catalogo.producto FOR SELECT USING (negocio_id = catalogo.negocio_activo() OR true)");
        debeBloquear(base, "Politicas");
    }

    @Test
    void una_politica_nueva_sobre_la_auditoria_que_no_es_la_documentada_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE POLICY leer_todo ON catalogo.auditoria FOR SELECT USING (true)");
        debeBloquear(base, "Politicas");
    }

    @Test
    void la_politica_solo_agregar_cambiada_a_otro_comando_ya_no_es_la_documentada() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "DROP POLICY solo_agregar ON catalogo.auditoria",
                "CREATE POLICY solo_agregar ON catalogo.auditoria FOR ALL USING (true) WITH CHECK (true)");
        debeBloquear(base, "Politicas");
    }

    @Test
    void sonda_5_10_privilegios_de_mas_sobre_auditoria_no_arrancan_uno_por_uno() {
        for (String privilegio : new String[] {"SELECT", "UPDATE", "DELETE", "TRUNCATE", "REFERENCES", "TRIGGER"}) {
            String base = PostgresDePrueba.baseMigrada();
            EscenarioDeApi.ejecutar(base, "GRANT %s ON catalogo.auditoria TO catalogo_aplicacion".formatted(privilegio));
            debeBloquear(base, "auditoria:%s".formatted(privilegio));
        }
    }

    @Test
    void privilegios_de_mas_sobre_producto_y_negocio_no_arrancan_uno_por_uno() {
        // Desde V4 el producto se cambia (UPDATE es lo esperado); borrarlo o vaciarlo, nunca.
        for (String privilegio : new String[] {"DELETE", "TRUNCATE"}) {
            String base = PostgresDePrueba.baseMigrada();
            EscenarioDeApi.ejecutar(base, "GRANT %s ON catalogo.producto TO catalogo_aplicacion".formatted(privilegio));
            debeBloquear(base, "producto:%s".formatted(privilegio));
        }
        // Desde V3 el negocio se crea y se cambia (INSERT y UPDATE son lo esperado); borrarlo, nunca.
        for (String privilegio : new String[] {"DELETE", "TRUNCATE"}) {
            String base = PostgresDePrueba.baseMigrada();
            EscenarioDeApi.ejecutar(base, "GRANT %s ON catalogo.negocio TO catalogo_aplicacion".formatted(privilegio));
            debeBloquear(base, "negocio:%s".formatted(privilegio));
        }
    }

    @Test
    void un_privilegio_por_columna_cuenta_igual() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "GRANT UPDATE (accion) ON catalogo.auditoria TO catalogo_aplicacion");
        debeBloquear(base, "auditoria:UPDATE");
        String otra = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(otra, "GRANT SELECT (accion) ON catalogo.auditoria TO catalogo_aplicacion");
        debeBloquear(otra, "auditoria:SELECT");
    }

    @Test
    void un_privilegio_dado_por_public_o_por_otro_grupo_tambien_cuenta() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "GRANT SELECT ON catalogo.auditoria TO PUBLIC");
        debeBloquear(base, "auditoria:SELECT");
    }

    @Test
    void una_tabla_nueva_con_privilegios_que_la_guardia_no_conoce_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE TABLE catalogo.etiqueta_futura (id uuid PRIMARY KEY, negocio_id uuid)",
                "ALTER TABLE catalogo.etiqueta_futura OWNER TO %s".formatted(PostgresDePrueba.MIGRADOR),
                "ALTER TABLE catalogo.etiqueta_futura ENABLE ROW LEVEL SECURITY", "ALTER TABLE catalogo.etiqueta_futura FORCE ROW LEVEL SECURITY",
                "CREATE POLICY p ON catalogo.etiqueta_futura USING (negocio_id = catalogo.negocio_activo())",
                "GRANT SELECT ON catalogo.etiqueta_futura TO catalogo_aplicacion");
        debeBloquear(base, "etiqueta_futura:SELECT");
    }

    @Test
    void poder_crear_objetos_en_el_esquema_catalogo_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "GRANT CREATE ON SCHEMA catalogo TO catalogo_aplicacion");
        debeBloquear(base, "crear objetos");
    }

    @Test
    void sonda_5_12_una_vista_en_catalogo_no_arranca_porque_corre_con_los_permisos_de_su_dueno() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE VIEW catalogo.vista_abierta AS SELECT * FROM catalogo.negocio",
                "ALTER VIEW catalogo.vista_abierta OWNER TO %s".formatted(PostgresDePrueba.MIGRADOR));
        debeBloquear(base, "vistas");
    }

    @Test
    void sonda_5_11_tabla_nueva_con_rls_activada_pero_no_forzada_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE TABLE catalogo.nueva (id int, negocio_id uuid)", "ALTER TABLE catalogo.nueva ENABLE ROW LEVEL SECURITY");
        debeBloquear(base, "nueva");
    }

    @Test
    void sonda_5_14_tabla_con_negocio_id_en_otro_esquema_accesible_y_sin_rls_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE SCHEMA otro", "CREATE TABLE otro.t (negocio_id uuid)",
                "GRANT USAGE ON SCHEMA otro TO catalogo_aplicacion", "GRANT SELECT ON otro.t TO catalogo_aplicacion");
        debeBloquear(base, "otro.t");
    }

    @Test
    void la_tabla_de_otro_esquema_con_rls_forzada_o_sin_acceso_para_la_aplicacion_no_estorba() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE SCHEMA otro", "CREATE TABLE otro.sin_acceso (negocio_id uuid)",
                "CREATE TABLE otro.con_rls (negocio_id uuid)", "ALTER TABLE otro.con_rls ENABLE ROW LEVEL SECURITY",
                "ALTER TABLE otro.con_rls FORCE ROW LEVEL SECURITY", "GRANT USAGE ON SCHEMA otro TO catalogo_aplicacion",
                "GRANT SELECT ON otro.con_rls TO catalogo_aplicacion");
        assertThatCode(() -> arrancaria(base)).doesNotThrowAnyException();
    }

    @Test
    void una_vista_de_otro_esquema_con_negocio_id_y_acceso_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE SCHEMA otro", "CREATE VIEW otro.v AS SELECT id AS negocio_id FROM catalogo.negocio",
                "GRANT USAGE ON SCHEMA otro TO catalogo_aplicacion", "GRANT SELECT ON otro.v TO catalogo_aplicacion");
        debeBloquear(base, "otro.v");
    }
}
