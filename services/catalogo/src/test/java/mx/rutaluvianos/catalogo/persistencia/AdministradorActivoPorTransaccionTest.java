package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracion;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * El adaptador real (Spring + Hikari con UNA sola conexión) fija el administrador activo SOLO en la transacción de
 * administración (revisión H-04): ni la transacción normal ni la de un negocio lo fijan, no queda pegado a la conexión
 * y las dos funciones de las políticas son {@code STABLE} (con {@code IMMUTABLE} el plan podría congelar su valor).
 */
@SpringBootTest
class AdministradorActivoPorTransaccionTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        registro.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
    }

    @Autowired
    Transaccion transaccion;

    @Autowired
    TransaccionDeAdministracion administracion;

    @Autowired
    JdbcTemplate jdbc;

    private String variable(String nombre) {
        return jdbc.queryForObject("SELECT coalesce(current_setting(?, true), '')", String.class, nombre);
    }

    private boolean adminActivo() {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT catalogo.admin_activo()", Boolean.class));
    }

    @Test
    void la_transaccion_normal_no_fija_el_administrador() {
        transaccion.ejecutar(() -> {
            assertThat(variable("app.admin")).isEmpty();
            assertThat(adminActivo()).isFalse();
            return null;
        });
    }

    @Test
    void la_transaccion_de_un_negocio_no_fija_el_administrador_y_solo_fija_su_negocio() {
        UUID negocio = UUID.randomUUID();
        transaccion.ejecutarEnNegocio(negocio, () -> {
            assertThat(variable("app.admin")).isEmpty();
            assertThat(adminActivo()).isFalse();
            assertThat(variable("app.negocio_id")).isEqualTo(negocio.toString());
            return null;
        });
    }

    @Test
    void la_transaccion_de_administracion_fija_admin_y_no_fija_ningun_negocio() {
        administracion.ejecutarComoAdmin(() -> {
            assertThat(variable("app.admin")).isEqualTo("true");
            assertThat(adminActivo()).isTrue();
            assertThat(variable("app.negocio_id")).isEmpty();
            return null;
        });
    }

    @Test
    void al_terminar_no_queda_admin_pegado_a_la_conexion_ni_con_exito_ni_con_error() {
        String conexion = jdbc.queryForObject("SELECT pg_backend_pid()::text", String.class);
        administracion.ejecutarComoAdmin(() -> "ok");
        assertThat(jdbc.queryForObject("SELECT pg_backend_pid()::text", String.class)).as("misma conexion").isEqualTo(conexion);
        assertThat(variable("app.admin")).isEmpty();
        assertThat(adminActivo()).isFalse();

        assertThatThrownBy(() -> administracion.ejecutarComoAdmin(() -> {
            throw new IllegalStateException("falla a mitad");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT pg_backend_pid()::text", String.class)).isEqualTo(conexion);
        assertThat(variable("app.admin")).isEmpty();
        assertThat(adminActivo()).isFalse();
    }

    @Test
    void el_administrador_no_se_fija_dentro_de_otra_transaccion() {
        assertThatThrownBy(() -> transaccion.ejecutar(() -> administracion.ejecutarComoAdmin(() -> "x")))
                .isInstanceOf(IllegalStateException.class);
        assertThat(variable("app.admin")).isEmpty();
    }

    @Test
    void sin_la_transaccion_de_administracion_la_aplicacion_no_escribe_categorias() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO catalogo.categoria (id, nombre, nombre_normalizado, estado_apertura, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), 'Colada', 'colada', 'ABIERTA', now(), now())
                """)).rootCause().hasMessageContaining("row-level security");
        // Un UPDATE sin administrador no falla: la política no le deja ver ninguna fila, y no cambia ninguna.
        assertThat(transaccion.ejecutar(() -> jdbc.update("UPDATE catalogo.categoria SET nombre = nombre"))).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM catalogo.categoria WHERE nombre = 'Colada'", Long.class)).isZero();
    }

    @Test
    void admin_activo_y_negocio_activo_son_estables_ni_volatiles_ni_inmutables() {
        assertThat(jdbc.queryForList("""
                SELECT p.proname || ':' || p.provolatile::text FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
                WHERE n.nspname = 'catalogo' AND p.proname IN ('admin_activo', 'negocio_activo') ORDER BY 1
                """, String.class)).containsExactly("admin_activo:s", "negocio_activo:s");
    }
}
