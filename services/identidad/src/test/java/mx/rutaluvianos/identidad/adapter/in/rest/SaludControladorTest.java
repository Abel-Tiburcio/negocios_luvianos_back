package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.AplicacionIdentidad;

/**
 * {@code GET /actuador/salud} contra un PostgreSQL 16 real (docs/59 §7).
 *
 * <p>No se finge la base: el contexto completo arranca con Flyway y {@code ddl-auto: validate},
 * y el endpoint ejecuta un {@code SELECT 1} de verdad. Si Docker no responde, la clase se salta y
 * el script la reporta como NO verificada (código 3), nunca como aprobada.</p>
 */
@SpringBootTest(classes = AplicacionIdentidad.class)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class SaludControladorTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
        // Mismo esquema que la migración (decisión 149) y validación, nunca creación.
        registro.add("spring.flyway.schemas", () -> "identidad");
        registro.add("spring.flyway.default-schema", () -> "identidad");
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registro.add("spring.jpa.open-in-view", () -> "false");
        registro.add("rutaluvianos.jwt.secreto", () -> SecretoDeJwtDePrueba.VALOR);
    }

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("con la base viva responde 200, estado ok y base ok")
    void laSaludRespondeOkConLaBaseViva() throws Exception {
        mvc.perform(get("/actuador/salud"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.estado").value("ok"))
                .andExpect(jsonPath("$.base").value("ok"))
                .andExpect(header().string(FiltroDeTraza.CABECERA,
                        matchesPattern("[0-9a-f]{8}")));
    }

    @Test
    @DisplayName("la salud no expone cadena de conexión ni credenciales")
    void laSaludNoExponeDatosSensibles() throws Exception {
        mvc.perform(get("/actuador/salud"))
                .andExpect(content().string(not(containsString("jdbc"))))
                .andExpect(content().string(not(containsString("rutaluvianos_dev"))))
                .andExpect(content().string(not(containsString("postgres"))));
    }
}
