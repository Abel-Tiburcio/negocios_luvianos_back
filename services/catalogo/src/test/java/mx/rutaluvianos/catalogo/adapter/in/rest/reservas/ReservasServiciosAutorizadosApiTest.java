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

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.ClienteInterno;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * RV19 (docs/94, decisión 2): el servicio que llama es el {@code sub} del token y se anota en la reserva y en la auditoría. Con la
 * lista de servicios autorizados ampliada por configuración, cada uno queda registrado con su propio nombre, y uno que no está en la
 * lista sigue siendo 403.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReservasServiciosAutorizadosApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.servicios.reservas", () -> "pedidos, envios");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Test
    void rv19_cada_servicio_autorizado_queda_anotado_con_su_nombre_en_la_reserva_y_en_la_auditoria() throws Exception {
        ClienteInterno cliente = new ClienteInterno(mvc, json, PAR);
        UUID negocio = DATOS.negocioActivo("Servicios %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 10, 0);

        for (String servicio : new String[] {"pedidos", "envios"}) {
            UUID pedido = UUID.randomUUID();
            MvcResult r = cliente.reservar("Bearer %s".formatted(TokensDePrueba.servicio(PAR, servicio)), ClienteInterno.cuerpo(pedido, articulo, 1));
            assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(201);
            assertThat(EscenarioDeApi.textos(BASE, "SELECT servicio FROM catalogo.reserva_stock WHERE pedido_id = '%s'".formatted(pedido)))
                    .containsExactly(servicio);
            assertThat(EscenarioDeApi.textos(BASE, "SELECT datos_despues->>'servicio' FROM catalogo.auditoria WHERE entidad_id = '%s' AND accion = 'RESERVAR_STOCK'"
                    .formatted(cliente.idDe(r)))).containsExactly(servicio);
        }
        MvcResult otro = cliente.reservar("Bearer %s".formatted(TokensDePrueba.servicio(PAR, "ganancias")),
                ClienteInterno.cuerpo(UUID.randomUUID(), articulo, 1));
        assertThat(otro.getResponse().getStatus()).isEqualTo(403);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(articulo)))
                .containsExactly("10/2");
        // La lectura de artículos sigue con su propia lista: envios no está en ella.
        assertThat(cliente.articulo("Bearer %s".formatted(TokensDePrueba.servicio(PAR, "envios")), articulo.toString()).getResponse().getStatus())
                .isEqualTo(403);
    }
}
