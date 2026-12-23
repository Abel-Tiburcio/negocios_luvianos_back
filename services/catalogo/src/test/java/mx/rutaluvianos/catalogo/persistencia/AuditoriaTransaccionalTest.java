package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Atómica");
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
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Reparable");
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
        UUID ajeno = EscenarioDeApi.crearNegocioActivo(BASE, "Ajeno roto");
        String token = TokensDePrueba.acceso(PAR, "dueno:%s".formatted(UUID.randomUUID()));
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA.formatted());
        mvc.perform(post("/v1/negocios/%s/productos".formatted(ajeno)).header("Authorization", "Bearer %s".formatted(token))
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"x\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(ajeno))).isZero();
    }

    @Test
    void p30_si_falla_la_auditoria_del_ajuste_de_stock_el_stock_la_version_y_el_estado_no_cambian() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Stock atómico");
        String token = TokensDePrueba.acceso(PAR, "dueno:%s".formatted(negocio));
        MvcResult creado = mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio)).header("Authorization", "Bearer %s".formatted(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Con stock\",\"articulos\":[{\"sku\":\"A-1\",\"nombre\":\"Kilo\",\"precio\":5,\"stock\":4,\"unidadVenta\":\"kilo\"}]}")).andReturn();
        assertThat(creado.getResponse().getStatus()).isEqualTo(201);
        String articulo = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.articulo WHERE negocio_id = '%s'".formatted(negocio)).getFirst();
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA.formatted());

        MvcResult r = mvc.perform(put("/v1/negocios/%s/articulos/%s/stock".formatted(negocio, articulo)).header("Authorization", "Bearer %s".formatted(token))
                .contentType(MediaType.APPLICATION_JSON).content("{\"stock\":9,\"motivo\":\"Conteo\",\"version\":0}")).andReturn();

        assertThat(r.getResponse().getStatus()).isEqualTo(500);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT stock || '/' || version FROM catalogo.articulo WHERE id = '%s'".formatted(articulo))).containsExactly("4/0");
        repararLaAuditoria();
        MvcResult bien = mvc.perform(put("/v1/negocios/%s/articulos/%s/stock".formatted(negocio, articulo)).header("Authorization", "Bearer %s".formatted(token))
                .contentType(MediaType.APPLICATION_JSON).content("{\"stock\":9,\"motivo\":\"Conteo\",\"version\":0}")).andReturn();
        assertThat(bien.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void p30_si_falla_la_auditoria_de_los_limites_del_plan_el_plan_no_cambia() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivoConPlan(BASE, "Plan atómico", 5, 5);
        String admin = TokensDePrueba.firmar(PAR, c -> c.claim("amr", java.util.List.of("pwd", "mfa", "app")), UUID.randomUUID(), "admin");
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA.formatted());

        MvcResult r = mvc.perform(put("/v1/admin/negocios/%s/limites-de-plan".formatted(negocio)).header("Authorization", "Bearer %s".formatted(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"maxProductos\":99,\"maxUnidades\":99,\"maxFotos\":1,\"maxZonas\":1,\"version\":0}")).andReturn();

        assertThat(r.getResponse().getStatus()).isEqualTo(500);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT max_productos FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(negocio))).containsExactly("5");
    }

    @Test
    void p30_si_falla_la_auditoria_de_publicar_el_producto_sigue_en_borrador() throws Exception {
        UUID negocio = EscenarioDeApi.crearNegocioActivo(BASE, "Publicar atómico");
        String token = TokensDePrueba.acceso(PAR, "dueno:%s".formatted(negocio));
        String categoria = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Abarrotes'").getFirst();
        MvcResult creado = mvc.perform(post("/v1/negocios/%s/productos".formatted(negocio)).header("Authorization", "Bearer %s".formatted(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nombre":"Listo","categoriaId":"%s","pesoKg":1,"altoCm":1,"anchoCm":1,"largoCm":1,
                         "articulos":[{"sku":"L-1","nombre":"Uno","precio":5,"stock":2,"unidadVenta":"pieza"}]}
                        """.formatted(categoria))).andReturn();
        assertThat(creado.getResponse().getStatus()).isEqualTo(201);
        String producto = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.producto WHERE negocio_id = '%s'".formatted(negocio)).getFirst();
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA.formatted());

        MvcResult r = mvc.perform(post("/v1/negocios/%s/productos/%s/publicar".formatted(negocio, producto)).header("Authorization", "Bearer %s".formatted(token))).andReturn();

        assertThat(r.getResponse().getStatus()).isEqualTo(500);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(producto))).containsExactly("BORRADOR");
    }
}
