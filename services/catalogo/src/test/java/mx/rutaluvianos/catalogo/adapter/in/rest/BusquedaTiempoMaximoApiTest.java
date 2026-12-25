package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.SiembraDeVolumen;

/**
 * B20 y revisión H1/H5: una búsqueda que se pasa de su tope de tiempo se CANCELA a tiempo (menos del doble del tope más un margen) y
 * responde el 503 de texto fijo; y el tope, el ajuste de JIT y la marca pública son locales a la transacción: la MISMA conexión
 * (pool de una) vuelve a su estado normal tras buscar, tras el corte por tiempo y tras un 400.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BusquedaTiempoMaximoApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final String OCHO = "zzzzzzzzz+yyyyyyyyy+xxxxxxxxx+wwwwwwwww+vvvvvvvvv+uuuuuuuuu+ttttttttt+sssssssss";

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        registro.add("rutaluvianos.jwt.jwks-url", () -> "http://127.0.0.1:1/jwks.json");
        registro.add("rutaluvianos.limite-de-tasa.busqueda-por-ip.maximo", () -> "1000000");
        registro.add("rutaluvianos.busqueda.tiempo-maximo", () -> "PT0.3S");
        registro.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
        registro.add("spring.datasource.hikari.minimum-idle", () -> "1");
    }

    @BeforeAll
    static void sembrar() {
        SiembraDeVolumen.sembrar(BASE, 10_000);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    DataSource fuente;

    private static String valor(Statement s, String sql) throws java.sql.SQLException {
        try (ResultSet r = s.executeQuery(sql)) {
            r.next();
            return r.getString(1);
        }
    }

    /** La conexión del pool (la única) está como la dejó la base: sin tope de tiempo, con JIT y sin la marca pública. */
    private void conexionComoNueva(String cuando) throws Exception {
        try (Connection c = fuente.getConnection(); Statement s = c.createStatement()) {
            assertThat(valor(s, "SHOW statement_timeout")).as("statement_timeout %s", cuando).isEqualTo("0");
            assertThat(valor(s, "SHOW jit")).as("jit %s", cuando).isEqualTo("on");
            assertThat(valor(s, "SELECT coalesce(current_setting('app.publico', true), '')")).as("marca %s", cuando).isEmpty();
        }
    }

    @Test
    void b20_una_lectura_que_pasa_del_tope_se_cancela_a_tiempo_con_503_y_la_conexion_queda_limpia() throws Exception {
        conexionComoNueva("al empezar");
        long t0 = System.nanoTime();
        MvcResult r = mvc.perform(get("/v1/catalogo/productos?q=%s".formatted(OCHO))).andReturn();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        String cuerpo = r.getResponse().getContentAsString(StandardCharsets.UTF_8);
        System.out.printf("MEDIDA corte por tiempo: tope 300 ms, respondió en %d ms%n", ms);
        assertThat(r.getResponse().getStatus()).as(cuerpo).isEqualTo(503);
        assertThat(cuerpo).contains("SERVICIO_NO_DISPONIBLE").doesNotContainIgnoringCase("timeout").doesNotContainIgnoringCase("statement")
                .doesNotContain("catalogo.");
        assertThat(ms).as("se cancela en menos del doble del tope (más un margen del arnés)").isLessThan(900);
        conexionComoNueva("tras el corte por tiempo");
        assertThat(mvc.perform(get("/v1/catalogo/productos?q=%s".formatted("a".repeat(81)))).andReturn().getResponse().getStatus()).isEqualTo(400);
        conexionComoNueva("tras un 400");
    }

    @Test
    void h5_tras_una_busqueda_buena_la_misma_conexion_vuelve_a_su_estado_normal() throws Exception {
        long t0 = System.nanoTime();
        MvcResult r = mvc.perform(get("/v1/catalogo/productos?categoria=%s".formatted(java.util.UUID.randomUUID()))).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat((System.nanoTime() - t0) / 1_000_000).isLessThan(2_000);
        conexionComoNueva("tras una búsqueda buena");
    }
}
