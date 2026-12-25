package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.ClienteInterno;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * El límite de tasa de las llamadas entre servicios (revisión del paso 7): {@code /interno/**} NO cuenta en el tope por IP (120 por
 * minuto, el de producción) y tiene el suyo por servicio ({@code sub}), que se aplica después de autenticar. Una ráfaga de basura de
 * la misma IP no deja a `pedidos` con 429.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReservasLimiteDeTasaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        // Los valores por defecto de producción (application.yml); las demás pruebas los suben.
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "120");
        registro.add("rutaluvianos.limite-de-tasa.por-servicio.maximo", () -> "600");
        registro.add("rutaluvianos.servicios.lectura-de-articulos", () -> "pedidos,otro");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private UUID articulo(int stock) {
        UUID negocio = DATOS.negocioActivo("Tasa %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        return DATOS.articulo(negocio, producto, "Pieza", "5.00", stock, 0);
    }

    @Test
    void doscientas_reservas_legitimas_del_mismo_origen_y_el_mismo_token_pasan_con_los_topes_por_defecto() {
        ClienteInterno cliente = new ClienteInterno(mvc, json, PAR);
        UUID articulo = articulo(1000);
        int creadas = 0;
        for (int i = 0; i < 200; i++) {
            if (cliente.reservar(UUID.randomUUID(), articulo, 1).getResponse().getStatus() == 201) {
                creadas++;
            }
        }
        assertThat(creadas).as("200 reservas seguidas (el tope por IP era 120)").isEqualTo(200);
    }

    @Test
    void una_rafaga_de_500_llamadas_con_token_invalido_no_impide_la_siguiente_con_token_valido() {
        ClienteInterno cliente = new ClienteInterno(mvc, json, PAR);
        UUID articulo = articulo(10);
        for (int i = 0; i < 500; i++) {
            MvcResult basura = cliente.reservar("Bearer basura", ClienteInterno.cuerpo(UUID.randomUUID(), articulo, 1));
            assertThat(basura.getResponse().getStatus()).as("llamada basura %d".formatted(i)).isEqualTo(401);
        }
        assertThat(cliente.reservar(UUID.randomUUID(), articulo, 1).getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void el_tope_por_servicio_se_aplica_con_429_retry_after_y_texto_fijo_y_no_toca_a_otro_servicio() throws Exception {
        ClienteInterno cliente = new ClienteInterno(mvc, json, PAR);
        String otro = "Bearer %s".formatted(TokensDePrueba.servicio(PAR, "otro"));
        String id = UUID.randomUUID().toString();
        int primerBloqueo = -1;
        MvcResult bloqueada = null;
        for (int i = 1; i <= 650 && primerBloqueo < 0; i++) {
            MvcResult r = cliente.articulo(otro, id);
            if (r.getResponse().getStatus() == 429) {
                primerBloqueo = i;
                bloqueada = r;
            } else {
                assertThat(r.getResponse().getStatus()).as("antes del tope: artículo inexistente").isEqualTo(404);
            }
        }
        assertThat(primerBloqueo).as("la llamada 601 es la primera con 429").isEqualTo(601);
        assertThat(bloqueada.getResponse().getHeader("Retry-After")).isNotBlank();
        assertThat(cliente.codigoDe(bloqueada)).isEqualTo("DEMASIADAS_PETICIONES");
        assertThat(bloqueada.getResponse().getContentAsString()).doesNotContain("otro").doesNotContain("600");
        // Otro servicio no comparte cupo.
        assertThat(cliente.articulo(cliente.pedidos(), id).getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void las_variantes_de_la_ruta_interna_no_se_libran_del_tope_por_ip() throws Exception {
        // Solo lo que la cadena interna toma («/interno/» tal cual) queda fuera del tope por IP; una variante cuenta y se corta en 429.
        int con429 = 0;
        for (int i = 0; i < 130; i++) {
            if (mvc.perform(MockMvcRequestBuilders.post("/Interno/reservas").header("Authorization", "Bearer basura")).andReturn()
                    .getResponse().getStatus() == 429) {
                con429++;
            }
        }
        assertThat(con429).isPositive();
    }
}
