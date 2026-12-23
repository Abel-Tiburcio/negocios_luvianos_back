package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import mx.rutaluvianos.catalogo.bootstrap.GuardiaDeAislamiento;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * docs/86 K15: el guardia de arranque conoce las tablas globales nuevas (categoria, atributo_categoria): las deja pasar
 * como están en la V2 y NO arranca si alguien les da un privilegio de más o les cambia la política de escritura o de
 * lectura. Una base nueva por prueba; lo que se rompe se rompe como superusuario.
 */
class GuardiaDeAislamientoCategoriasTest {

    private static void arrancaria(String base) {
        DriverManagerDataSource fuente = new DriverManagerDataSource(PostgresDePrueba.url(base),
                PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA);
        new GuardiaDeAislamiento(new JdbcTemplate(fuente)).afterSingletonsInstantiated();
    }

    private static void debeBloquear(String base, String fragmentoDelMensaje) {
        assertThatThrownBy(() -> arrancaria(base)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(fragmentoDelMensaje);
    }

    @Test
    void la_base_recien_migrada_con_las_tablas_globales_pasa() {
        assertThatCode(() -> arrancaria(PostgresDePrueba.baseMigrada())).doesNotThrowAnyException();
    }

    @Test
    void un_delete_sobre_las_categorias_impide_arrancar() {
        for (String tabla : new String[] {"categoria", "atributo_categoria"}) {
            String base = PostgresDePrueba.baseMigrada();
            EscenarioDeApi.ejecutar(base, "GRANT DELETE ON catalogo.%s TO catalogo_aplicacion".formatted(tabla));
            debeBloquear(base, "%s:DELETE".formatted(tabla));
        }
    }

    @Test
    void truncate_references_o_trigger_sobre_las_categorias_impiden_arrancar() {
        for (String privilegio : new String[] {"TRUNCATE", "REFERENCES", "TRIGGER"}) {
            String base = PostgresDePrueba.baseMigrada();
            EscenarioDeApi.ejecutar(base, "GRANT %s ON catalogo.categoria TO catalogo_aplicacion".formatted(privilegio));
            debeBloquear(base, "categoria:%s".formatted(privilegio));
        }
    }

    @Test
    void una_politica_de_escritura_abierta_sin_admin_activo_impide_arrancar() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "DROP POLICY escritura_admin_insertar ON catalogo.categoria",
                "CREATE POLICY escritura_admin_insertar ON catalogo.categoria FOR INSERT WITH CHECK (true)");
        debeBloquear(base, "categoria.escritura_admin_insertar");
    }

    @Test
    void una_politica_de_actualizar_con_or_o_sin_admin_activo_impide_arrancar() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "DROP POLICY escritura_admin_actualizar ON catalogo.atributo_categoria",
                """
                CREATE POLICY escritura_admin_actualizar ON catalogo.atributo_categoria FOR UPDATE
                USING (catalogo.admin_activo() OR true) WITH CHECK (catalogo.admin_activo())
                """);
        debeBloquear(base, "atributo_categoria.escritura_admin_actualizar");
    }

    @Test
    void una_politica_extra_que_abre_todo_impide_arrancar() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE POLICY abre_todo ON catalogo.categoria FOR ALL USING (true) WITH CHECK (true)");
        debeBloquear(base, "categoria.abre_todo");
    }

    @Test
    void una_politica_de_lectura_que_no_es_exactamente_true_impide_arrancar() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "DROP POLICY lectura_global ON catalogo.categoria",
                "CREATE POLICY lectura_global ON catalogo.categoria FOR SELECT USING (estado_apertura = 'ABIERTA')");
        debeBloquear(base, "categoria.lectura_global");
    }

    @Test
    void una_politica_con_el_nombre_correcto_pero_para_otro_comando_impide_arrancar() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "DROP POLICY escritura_admin_insertar ON catalogo.categoria",
                """
                CREATE POLICY escritura_admin_insertar ON catalogo.categoria FOR ALL USING (catalogo.admin_activo())
                WITH CHECK (catalogo.admin_activo())
                """);
        debeBloquear(base, "categoria.escritura_admin_insertar");
    }

    @Test
    void sin_rls_forzada_en_una_tabla_global_no_arranca() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "ALTER TABLE catalogo.categoria NO FORCE ROW LEVEL SECURITY");
        debeBloquear(base, "categoria");
    }

    @Test
    void una_tabla_nueva_global_que_no_esta_declarada_con_privilegios_impide_arrancar() {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, "CREATE TABLE catalogo.categoria_extra (id uuid PRIMARY KEY)",
                "ALTER TABLE catalogo.categoria_extra ENABLE ROW LEVEL SECURITY",
                "ALTER TABLE catalogo.categoria_extra FORCE ROW LEVEL SECURITY",
                "GRANT SELECT, INSERT ON catalogo.categoria_extra TO catalogo_aplicacion");
        debeBloquear(base, "categoria_extra");
    }
}
