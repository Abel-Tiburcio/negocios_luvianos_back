package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * «Sin rastro no hay operación» (decisión 254/261) con una base real: si escribir la auditoría falla, el producto
 * NO queda guardado; y un fallo así sale como 500 genérico, sin datos de la fila en el cuerpo ni en el registro.
 * El fallo se provoca con un disparador real de PostgreSQL que rechaza el INSERT en {@code catalogo.auditoria}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class AuditoriaTransaccionalTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();
    private static final String ROMPER_AUDITORIA = """
            CREATE FUNCTION catalogo.romper_auditoria() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN RAISE EXCEPTION 'auditoria rota a proposito: %%', NEW.user_agent; END $$;
            CREATE TRIGGER trg_romper_auditoria BEFORE INSERT ON catalogo.auditoria
                FOR EACH ROW EXECUTE FUNCTION catalogo.romper_auditoria();
            """;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @AfterEach
    void repararLaAuditoria() {
        EscenarioDeApi.ejecutar(BASE, "DROP TRIGGER IF EXISTS trg_romper_auditoria ON catalogo.auditoria",
                "DROP FUNCTION IF EXISTS catalogo.romper_auditoria()");
    }

    @Autowired
    MockMvc mvc;

    private MvcResult crear(String token, UUID negocio, String nombre, String agente) throws Exception {
        return mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio))
                .header("Authorization", "Bearer %s".formatted(token)).header("User-Agent", agente)
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"%s\"}".formatted(nombre))).andReturn();
    }

    @Test
    void si_falla_la_auditoria_la_operacion_se_cancela_y_nada_se_filtra(CapturedOutput salida) throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocio(BASE, "Atómica");
        String token = TokensDePrueba.acceso(PAR, "dueno:%s".formatted(negocio));
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA.formatted());

        MvcResult resultado = crear(token, negocio, "No debe quedar", "UA-secreto-9f3a");

        assertThat(resultado.getResponse().getStatus()).isEqualTo(500);
        String cuerpo = resultado.getResponse().getContentAsString();
        assertThat(cuerpo).contains("ERROR_INTERNO").doesNotContain("UA-secreto-9f3a").doesNotContain("auditoria rota")
                .doesNotContain("catalogo.").doesNotContain("SQL");
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio)))
                .as("el producto se deshizo junto con la auditoría").isZero();
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s'".formatted(negocio))).isZero();
        // Nada sensible en el registro: ni el token, ni el User-Agent que iba en la fila, ni el mensaje del driver.
        assertThat(salida.getAll()).doesNotContain(token).doesNotContain("UA-secreto-9f3a").doesNotContain("auditoria rota")
                .doesNotContain("Bearer ");
    }

    @Test
    void reparada_la_auditoria_la_misma_operacion_si_se_completa_con_producto_y_rastro() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocio(BASE, "Reparable");
        String token = TokensDePrueba.acceso(PAR, "dueno:%s".formatted(negocio));
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA.formatted());
        assertThat(crear(token, negocio, "Primero", "UA").getResponse().getStatus()).isEqualTo(500);
        repararLaAuditoria();
        assertThat(crear(token, negocio, "Segundo", "UA").getResponse().getStatus()).isEqualTo(201);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT nombre FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio)))
                .containsExactly("Segundo");
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s' AND resultado = 'ok'"
                .formatted(negocio))).isEqualTo(1);
    }

    @Test
    void si_falla_la_auditoria_de_un_rechazo_el_rechazo_original_sigue_siendo_lo_que_se_responde() throws Exception {
        UUID ajeno = EscenarioDeApi.crearNegocio(BASE, "Ajeno roto");
        String token = TokensDePrueba.acceso(PAR, "dueno:%s".formatted(UUID.randomUUID()));
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA.formatted());
        mvc.perform(post("/v1/negocios/%s/productos".formatted(ajeno)).header("Authorization", "Bearer %s".formatted(token))
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"x\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(ajeno))).isZero();
    }
}
