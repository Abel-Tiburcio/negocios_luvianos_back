package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.AplicacionIdentidad;

/**
 * R5 y R6 con el servicio configurado detrás de Cloudflare ({@code IDENTIDAD_PROXY_CONFIABLE=true}): se cuenta
 * la IP de {@code CF-Connecting-IP}, no la del túnel, y {@code X-Forwarded-For} sigue sin leerse.
 */
@SpringBootTest(classes = AplicacionIdentidad.class, properties = {
        "rutaluvianos.limite-de-tasa.por-ip.maximo=3",
        "rutaluvianos.limite-de-tasa.por-ip.ventana=PT1M",
        "rutaluvianos.limite-de-tasa.proxy-confiable=true"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class LimiteDeTasaConProxyApiTest {

    private static final String TUNEL = "10.0.0.2";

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
        registro.add("spring.flyway.schemas", () -> "identidad");
        registro.add("spring.flyway.default-schema", () -> "identidad");
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registro.add("spring.jpa.open-in-view", () -> "false");
        registro.add("rutaluvianos.jwt.clave-privada", ClavesDeJwtDePrueba::pem);
    }

    @Autowired
    private MockMvc mvc;
    /** Cada petición usa un correo distinto: así el bloqueo por intentos de la cuenta no se mezcla con el límite de tasa. */
    private int contador;

    @Test
    @DisplayName("R6: tras Cloudflare se cuenta la IP de CF-Connecting-IP: una se pasa del tope y otra, por el mismo túnel, no se afecta")
    void r6_seCuentaLaIpDelVisitante() throws Exception {
        for (int i = 0; i < 3; i++) {
            entrar("198.51.100.1", null).andExpect(status().isUnauthorized());
        }
        entrar("198.51.100.1", null).andExpect(status().isTooManyRequests());

        entrar("198.51.100.2", null).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("R5 [abuso]: aun tras Cloudflare, cambiar X-Forwarded-For en cada petición no evita el tope")
    void r5_xForwardedForNuncaSeLee() throws Exception {
        for (int i = 0; i < 3; i++) {
            entrar("198.51.100.77", "1.1.1." + i).andExpect(status().isUnauthorized());
        }

        entrar("198.51.100.77", "2.2.2.2").andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("R6 [abuso]: una CF-Connecting-IP que no es una IP no sirve para evadir: cuenta la del túnel")
    void r6_cabeceraBasuraCuentaLaDelTunel() throws Exception {
        for (int i = 0; i < 3; i++) {
            entrar("basura-" + i, null).andExpect(status().isUnauthorized());
        }

        entrar("otra-basura", null).andExpect(status().isTooManyRequests());
    }

    private ResultActions entrar(String cfConnectingIp, String xForwardedFor) throws Exception {
        var constructor = post("/v1/sesiones").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"correo":"nadie%d@correo.com","contrasena":"no-es-esta","recordarme":false,"dispositivo":"Pruebas"}"""
                        .formatted(++contador))
                .header("CF-Connecting-IP", cfConnectingIp)
                .with(p -> {
                    p.setRemoteAddr(TUNEL);
                    return p;
                });
        if (xForwardedFor != null) {
            constructor = constructor.header("X-Forwarded-For", xForwardedFor);
        }
        return mvc.perform(constructor);
    }
}
