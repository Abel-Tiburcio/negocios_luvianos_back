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
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracionDeNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDelDueno;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * Las dos formas nuevas de fijar contexto (la persona dueña y «admin sobre UN negocio») viven solo dentro de su
 * transacción, no se anidan, no se quedan pegadas a la conexión del pool (UNA sola conexión) y no se mezclan con las
 * otras: la persona dueña no es admin ni tiene negocio activo, y el admin sobre un negocio no es persona dueña.
 */
@SpringBootTest
class ContextoDeNegocioPorTransaccionTest {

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
    TransaccionDeAdministracionDeNegocio administracionDeNegocio;

    @Autowired
    TransaccionDelDueno dueno;

    @Autowired
    JdbcTemplate jdbc;

    private String variable(String nombre) {
        return jdbc.queryForObject("SELECT coalesce(current_setting(?, true), '')", String.class, nombre);
    }

    @Test
    void la_transaccion_de_la_duena_solo_fija_a_la_duena() {
        UUID persona = UUID.randomUUID();
        dueno.ejecutarComoDueno(persona, () -> {
            assertThat(variable("app.dueno_id")).isEqualTo(persona.toString());
            assertThat(variable("app.admin")).isEmpty();
            assertThat(variable("app.negocio_id")).isEmpty();
            return null;
        });
    }

    @Test
    void la_transaccion_de_admin_sobre_un_negocio_fija_admin_y_ese_negocio_y_no_a_la_duena() {
        UUID negocio = UUID.randomUUID();
        administracionDeNegocio.ejecutarComoAdminEnNegocio(negocio, () -> {
            assertThat(variable("app.admin")).isEqualTo("true");
            assertThat(variable("app.negocio_id")).isEqualTo(negocio.toString());
            assertThat(variable("app.dueno_id")).isEmpty();
            return null;
        });
    }

    @Test
    void las_otras_transacciones_no_fijan_a_la_duena() {
        transaccion.ejecutar(() -> {
            assertThat(variable("app.dueno_id")).isEmpty();
            return null;
        });
        transaccion.ejecutarEnNegocio(UUID.randomUUID(), () -> {
            assertThat(variable("app.dueno_id")).isEmpty();
            return null;
        });
        administracion.ejecutarComoAdmin(() -> {
            assertThat(variable("app.dueno_id")).isEmpty();
            assertThat(variable("app.negocio_id")).isEmpty();
            return null;
        });
    }

    @Test
    void al_terminar_nada_queda_pegado_a_la_conexion_ni_con_exito_ni_con_error() {
        String conexion = jdbc.queryForObject("SELECT pg_backend_pid()::text", String.class);
        dueno.ejecutarComoDueno(UUID.randomUUID(), () -> "ok");
        administracionDeNegocio.ejecutarComoAdminEnNegocio(UUID.randomUUID(), () -> "ok");
        assertThatThrownBy(() -> dueno.ejecutarComoDueno(UUID.randomUUID(), () -> {
            throw new IllegalStateException("falla a mitad");
        })).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> administracionDeNegocio.ejecutarComoAdminEnNegocio(UUID.randomUUID(), () -> {
            throw new IllegalStateException("falla a mitad");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT pg_backend_pid()::text", String.class)).as("misma conexion").isEqualTo(conexion);
        assertThat(variable("app.dueno_id")).isEmpty();
        assertThat(variable("app.admin")).isEmpty();
        assertThat(variable("app.negocio_id")).isEmpty();
    }

    @Test
    void ninguna_de_las_dos_se_anida_dentro_de_otra_transaccion() {
        assertThatThrownBy(() -> transaccion.ejecutar(() -> dueno.ejecutarComoDueno(UUID.randomUUID(), () -> "x")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> transaccion.ejecutar(() -> administracionDeNegocio.ejecutarComoAdminEnNegocio(UUID.randomUUID(), () -> "x")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> dueno.ejecutarComoDueno(UUID.randomUUID(),
                () -> administracionDeNegocio.ejecutarComoAdminEnNegocio(UUID.randomUUID(), () -> "x")))
                .isInstanceOf(IllegalStateException.class);
        assertThat(variable("app.dueno_id")).isEmpty();
    }

    @Test
    void dueno_activo_es_estable_y_sin_la_transaccion_de_la_duena_no_hay_duena() {
        assertThat(jdbc.queryForObject("SELECT provolatile::text FROM pg_proc WHERE proname = 'dueno_activo'", String.class)).isEqualTo("s");
        assertThat(jdbc.queryForObject("SELECT catalogo.dueno_activo()::text", String.class)).isNull();
        UUID persona = UUID.randomUUID();
        assertThat(dueno.ejecutarComoDueno(persona, () -> jdbc.queryForObject("SELECT catalogo.dueno_activo()::text", String.class)))
                .isEqualTo(persona.toString());
    }
}
