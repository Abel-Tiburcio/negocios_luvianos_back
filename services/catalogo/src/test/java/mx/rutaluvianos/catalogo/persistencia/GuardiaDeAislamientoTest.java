package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import mx.rutaluvianos.catalogo.AplicacionCatalogo;
import mx.rutaluvianos.catalogo.bootstrap.GuardiaDeAislamiento;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/** El servicio no arranca si el usuario de base de datos se salta la RLS o si alguna tabla no la tiene forzada. */
class GuardiaDeAislamientoTest {

    private static String base;

    @BeforeAll
    static void migrar() {
        base = PostgresDePrueba.baseMigrada();
    }

    private static GuardiaDeAislamiento guardiaCon(String usuario, String contrasena) {
        DriverManagerDataSource fuente = new DriverManagerDataSource(PostgresDePrueba.url(base), usuario, contrasena);
        return new GuardiaDeAislamiento(new JdbcTemplate(fuente));
    }

    @Test
    void el_usuario_de_la_aplicacion_pasa() {
        assertThatCode(() -> guardiaCon(PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA).afterSingletonsInstantiated())
                .doesNotThrowAnyException();
    }

    @Test
    void un_superusuario_no_puede_arrancar_el_servicio() {
        assertThatThrownBy(() -> guardiaCon("test", "test").afterSingletonsInstantiated())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("BYPASSRLS");
    }

    @Test
    void un_usuario_con_bypassrls_no_puede_arrancar_el_servicio() throws SQLException {
        try (Connection c = PostgresDePrueba.superusuario("postgres"); Statement s = c.createStatement()) {
            s.execute("CREATE ROLE catalogo_prueba_bypass LOGIN BYPASSRLS PASSWORD 'cambiar_en_produccion'");
            try {
                assertThatThrownBy(() -> guardiaCon("catalogo_prueba_bypass", "cambiar_en_produccion").afterSingletonsInstantiated())
                        .isInstanceOf(IllegalStateException.class).hasMessageContaining("BYPASSRLS");
            } finally {
                s.execute("DROP ROLE catalogo_prueba_bypass");
            }
        }
    }

    @Test
    void el_dueno_de_las_tablas_no_puede_arrancar_el_servicio() {
        assertThatThrownBy(() -> guardiaCon(PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA).afterSingletonsInstantiated())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("dueno");
    }

    @Test
    void una_tabla_nueva_sin_rls_forzada_impide_arrancar() throws SQLException {
        try (Connection c = PostgresDePrueba.migrador(base); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE catalogo.tabla_sin_rls (id uuid PRIMARY KEY, negocio_id uuid NOT NULL)");
            try {
                assertThatThrownBy(() -> guardiaCon(PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA).afterSingletonsInstantiated())
                        .isInstanceOf(IllegalStateException.class).hasMessageContaining("tabla_sin_rls");
                s.execute("ALTER TABLE catalogo.tabla_sin_rls ENABLE ROW LEVEL SECURITY");
                assertThatThrownBy(() -> guardiaCon(PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA).afterSingletonsInstantiated())
                        .as("activada pero no forzada").isInstanceOf(IllegalStateException.class);
            } finally {
                s.execute("DROP TABLE catalogo.tabla_sin_rls");
            }
        }
    }

    private static ConfigurableApplicationContext arrancarCon(String usuarioDeLaAplicacion, String contrasena) {
        return new SpringApplicationBuilder(AplicacionCatalogo.class)
                .web(WebApplicationType.SERVLET)
                .run("--server.port=0", "--spring.datasource.url=%s".formatted(PostgresDePrueba.url(base)),
                        "--spring.datasource.username=%s".formatted(usuarioDeLaAplicacion),
                        "--spring.datasource.password=%s".formatted(contrasena),
                        "--spring.flyway.url=%s".formatted(PostgresDePrueba.url(base)),
                        "--spring.flyway.user=%s".formatted(PostgresDePrueba.MIGRADOR),
                        "--spring.flyway.password=%s".formatted(PostgresDePrueba.CONTRASENA));
    }

    @Test
    void el_servicio_arranca_de_verdad_con_el_usuario_correcto() {
        try (ConfigurableApplicationContext contexto = arrancarCon(PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA)) {
            assertThat(contexto.isRunning()).isTrue();
        }
    }

    @Test
    void el_servicio_no_arranca_si_se_conecta_como_superusuario_o_como_dueno() {
        assertThatThrownBy(() -> arrancarCon("test", "test").close()).isInstanceOf(IllegalStateException.class)
                .hasStackTraceContaining("BYPASSRLS");
        assertThatThrownBy(() -> arrancarCon(PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA).close())
                .hasStackTraceContaining("dueno");
    }
}
