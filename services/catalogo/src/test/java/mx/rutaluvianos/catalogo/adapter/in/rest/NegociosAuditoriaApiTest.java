package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * N24: «sin rastro no hay operación» con una base real. Si escribir la auditoría falla, cada cambio del negocio se
 * deshace entero (el negocio, su estado, la categoría autorizada) y la respuesta es un 500 genérico. Reparada la
 * auditoría, la misma operación sí se completa. La base de esta clase es solo suya, así que romper la auditoría no
 * afecta a otras pruebas.
 */
@SpringBootTest
@AutoConfigureMockMvc
class NegociosAuditoriaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final Par PAR = TokensDePrueba.nuevoPar();
    private static final String ROMPER_AUDITORIA = """
            CREATE FUNCTION catalogo.romper_auditoria() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN RAISE EXCEPTION 'auditoria rota a proposito'; END $$;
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

    @Autowired
    ObjectMapper json;

    private static String persona(UUID usuario) {
        return "Bearer %s".formatted(TokensDePrueba.acceso(PAR, usuario));
    }

    private static String admin() {
        return "Bearer %s".formatted(TokensDePrueba.firmar(PAR, c -> c.claim("amr", List.of("pwd", "mfa", "app")), UUID.randomUUID(), "admin"));
    }

    private MvcResult llamar(MockHttpServletRequestBuilder peticion, String autorizacion, String cuerpo) throws Exception {
        peticion.header("Authorization", autorizacion);
        if (cuerpo != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        }
        return mvc.perform(peticion).andReturn();
    }

    private static String abierta() {
        return EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Abarrotes'").getFirst();
    }

    private String completo() {
        return """
                {"nombreComercial":"Con auditoria","telefono":"2321234567","categoriaPrincipalId":"%s","direccion":"Calle 1",
                 "lat":19.4,"lng":-99.1,"horario":[{"dia":"LUNES","abre":"08:00","cierra":"20:00"}]}
                """.formatted(abierta());
    }

    private String crearConAuditoriaSana(UUID dueña) throws Exception {
        MvcResult r = llamar(post("/v1/negocios"), persona(dueña), completo());
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        return json.readTree(r.getResponse().getContentAsString()).get("id").asText();
    }

    private static String estado(String id) {
        return EscenarioDeApi.textos(BASE, "SELECT estado || '|' || nombre_comercial || '|' || version FROM catalogo.negocio WHERE id = '%s'".formatted(id)).getFirst();
    }

    private void verificarQueEs500Generico(MvcResult r) throws Exception {
        assertThat(r.getResponse().getStatus()).isEqualTo(500);
        JsonNode c = json.readTree(r.getResponse().getContentAsString());
        assertThat(c.get("codigo").asText()).isEqualTo("ERROR_INTERNO");
        assertThat(r.getResponse().getContentAsString()).doesNotContain("auditoria rota").doesNotContain("catalogo.");
    }

    @Test
    void n24_si_falla_la_auditoria_crear_no_deja_negocio() throws Exception {
        UUID dueña = UUID.randomUUID();
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA);
        verificarQueEs500Generico(llamar(post("/v1/negocios"), persona(dueña), completo()));
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.negocio WHERE usuario_dueno_id = '%s'".formatted(dueña))).isZero();
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.sucursal s JOIN catalogo.negocio n ON n.id = s.negocio_id WHERE n.nombre_comercial = 'Con auditoria' AND n.usuario_dueno_id = '%s'".formatted(dueña))).isZero();
    }

    @Test
    void n24_si_falla_la_auditoria_editar_pedir_revision_y_las_decisiones_del_admin_se_deshacen() throws Exception {
        UUID dueña = UUID.randomUUID();
        String id = crearConAuditoriaSana(dueña);
        String inicial = estado(id);
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA);

        verificarQueEs500Generico(llamar(put("/v1/negocios/%s".formatted(id)), persona(dueña), "{\"nombreComercial\":\"Cambiado\"}"));
        assertThat(estado(id)).isEqualTo(inicial);
        verificarQueEs500Generico(llamar(post("/v1/negocios/%s/solicitud".formatted(id)), persona(dueña), null));
        assertThat(estado(id)).isEqualTo(inicial);

        // Con la auditoria sana se pide la revision; luego se rompe y las decisiones del admin tampoco quedan.
        repararLaAuditoria();
        assertThat(llamar(post("/v1/negocios/%s/solicitud".formatted(id)), persona(dueña), null).getResponse().getStatus()).isEqualTo(200);
        String enRevision = estado(id);
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA);
        verificarQueEs500Generico(llamar(post("/v1/admin/negocios/%s/aprobar".formatted(id)), admin(), null));
        assertThat(estado(id)).isEqualTo(enRevision);
        verificarQueEs500Generico(llamar(post("/v1/admin/negocios/%s/rechazar".formatted(id)), admin(), "{\"motivo\":\"x\"}"));
        assertThat(estado(id)).isEqualTo(enRevision);
        String cerrada = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Alcohol'").getFirst();
        verificarQueEs500Generico(llamar(post("/v1/admin/negocios/%s/categorias-autorizadas".formatted(id)), admin(),
                "{\"categoriaId\":\"%s\",\"evidencia\":\"licencia\"}".formatted(cerrada)));
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.negocio_categoria_autorizada WHERE negocio_id = '%s'".formatted(id))).isZero();

        // Reparada la auditoría, la misma decisión sí se completa y deja su fila.
        repararLaAuditoria();
        assertThat(llamar(post("/v1/admin/negocios/%s/aprobar".formatted(id)), admin(), null).getResponse().getStatus()).isEqualTo(200);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE negocio_id = '%s' AND accion = 'APROBAR_NEGOCIO' AND resultado = 'ok'".formatted(id))).isEqualTo(1);
    }
}
