package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
 * Concurrencia real contra PostgreSQL (docs/94 RV4, RV6, RV7, RV13 y RV16): hilos que arrancan juntos con un cerrojo y llaman
 * a la API; el resultado se comprueba en la base, no en lo que dicen las respuestas.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReservasConcurrenciaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);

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

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private ClienteInterno cliente() {
        return new ClienteInterno(mvc, json, PAR);
    }

    private record Articulo(UUID negocio, UUID producto, UUID id) {
    }

    private static Articulo articulo(int stock) {
        UUID negocio = DATOS.negocioActivo("Concurrencia %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        return new Articulo(negocio, producto, DATOS.articulo(negocio, producto, "Pieza", "5.00", stock, 0));
    }

    private static String existencias(UUID articulo) {
        return EscenarioDeApi.textos(BASE, "SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(articulo)).getFirst();
    }

    private static long contar(String sql) {
        return EscenarioDeApi.contar(BASE, sql);
    }

    /** Lanza todas las llamadas a la vez (arrancan juntas) y espera a que terminen todas; un interbloqueo haría fallar por tiempo. */
    private static List<MvcResult> enParalelo(List<Callable<MvcResult>> llamadas) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(llamadas.size());
        try {
            CountDownLatch listos = new CountDownLatch(llamadas.size());
            CountDownLatch salida = new CountDownLatch(1);
            List<Future<MvcResult>> futuros = new ArrayList<>();
            for (Callable<MvcResult> llamada : llamadas) {
                futuros.add(hilos.submit(() -> {
                    listos.countDown();
                    salida.await();
                    return llamada.call();
                }));
            }
            assertThat(listos.await(30, TimeUnit.SECONDS)).isTrue();
            salida.countDown();
            List<MvcResult> resultados = new ArrayList<>();
            for (Future<MvcResult> futuro : futuros) {
                resultados.add(futuro.get(60, TimeUnit.SECONDS));
            }
            return resultados;
        } finally {
            hilos.shutdownNow();
        }
    }

    private static long con(List<MvcResult> resultados, int estado) {
        return resultados.stream().filter(r -> r.getResponse().getStatus() == estado).count();
    }

    // ------------------------------------------------------------------ RV4

    @Test
    void rv4_la_misma_llamada_diez_veces_a_la_vez_crea_una_sola_reserva_y_un_solo_descuento() throws Exception {
        Articulo a = articulo(5);
        UUID pedido = UUID.randomUUID();
        List<Callable<MvcResult>> llamadas = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            llamadas.add(() -> cliente().reservar(pedido, a.id(), 2));
        }

        List<MvcResult> resultados = enParalelo(llamadas);

        assertThat(con(resultados, 201)).as("una crea").isEqualTo(1);
        assertThat(con(resultados, 200)).as("las demás repiten").isEqualTo(9);
        assertThat(resultados.stream().map(r -> cliente().idDe(r)).distinct()).hasSize(1);
        assertThat(existencias(a.id())).isEqualTo("5/2");
        assertThat(contar("SELECT count(*) FROM catalogo.reserva_stock WHERE pedido_id = '%s'".formatted(pedido))).isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM catalogo.auditoria WHERE entidad = 'reserva_stock' AND accion = 'RESERVAR_STOCK' AND entidad_id = '%s'"
                .formatted(cliente().idDe(resultados.getFirst())))).isEqualTo(1);
    }

    // ------------------------------------------------------------------ RV6

    @Test
    void rv6_con_una_sola_unidad_y_20_pedidos_distintos_a_la_vez_gana_exactamente_uno() throws Exception {
        Articulo a = articulo(1);
        List<Callable<MvcResult>> llamadas = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            UUID pedido = UUID.randomUUID();
            llamadas.add(() -> cliente().reservar(pedido, a.id(), 1));
        }

        List<MvcResult> resultados = enParalelo(llamadas);

        assertThat(con(resultados, 201)).isEqualTo(1);
        assertThat(con(resultados, 409)).isEqualTo(19);
        assertThat(resultados.stream().filter(r -> r.getResponse().getStatus() == 409).map(r -> cliente().codigoDe(r)).distinct())
                .containsExactly("STOCK_INSUFICIENTE");
        assertThat(existencias(a.id())).isEqualTo("1/1");
        assertThat(contar("SELECT count(*) FROM catalogo.reserva_stock WHERE articulo_id = '%s'".formatted(a.id()))).isEqualTo(1);
    }

    // ------------------------------------------------------------------ RV7

    @Test
    void rv7_dos_pedidos_con_los_mismos_dos_articulos_en_orden_distinto_nunca_se_interbloquean_50_veces() throws Exception {
        for (int vuelta = 0; vuelta < 50; vuelta++) {
            boolean alcanzaParaAmbos = vuelta % 2 == 1;
            int stock = alcanzaParaAmbos ? 2 : 1;
            Articulo a = articulo(stock);
            UUID b = DATOS.articulo(a.negocio(), a.producto(), "Otra", "5.00", stock, 0);
            UUID uno = UUID.randomUUID();
            UUID dos = UUID.randomUUID();

            List<MvcResult> resultados = enParalelo(List.of(() -> cliente().reservar(uno, a.id(), 1, b, 1),
                    () -> cliente().reservar(dos, b, 1, a.id(), 1)));

            long ganaron = con(resultados, 201);
            assertThat(resultados).as("vuelta %d: sin 500 ni interbloqueo", vuelta)
                    .allSatisfy(r -> assertThat(r.getResponse().getStatus()).isIn(201, 409));
            assertThat(ganaron).as("vuelta %d", vuelta).isEqualTo(alcanzaParaAmbos ? 2 : 1);
            assertThat(existencias(a.id())).isEqualTo("%d/%d".formatted(stock, ganaron));
            assertThat(existencias(b)).isEqualTo("%d/%d".formatted(stock, ganaron));
        }
    }

    // ------------------------------------------------------------------ RV13 y RV16

    @Test
    void rv13_consumir_diez_veces_a_la_vez_descuenta_una_sola_vez_y_todas_devuelven_200() throws Exception {
        Articulo a = articulo(5);
        MvcResult creada = cliente().reservar(UUID.randomUUID(), a.id(), 2);
        assertThat(creada.getResponse().getStatus()).isEqualTo(201);
        String id = cliente().idDe(creada);
        List<Callable<MvcResult>> llamadas = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            llamadas.add(() -> cliente().consumir(cliente().pedidos(), id));
        }

        List<MvcResult> resultados = enParalelo(llamadas);

        assertThat(con(resultados, 200)).isEqualTo(10);
        assertThat(resultados.stream().map(r -> cliente().cuerpoDe(r).get("estado").asText()).distinct()).containsExactly("CONSUMIDA");
        assertThat(existencias(a.id())).isEqualTo("3/0");
        assertThat(contar("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CONSUMIR_RESERVA' AND entidad_id = '%s'".formatted(id)))
                .isEqualTo(1);
    }

    @Test
    void rv16_liberar_diez_veces_a_la_vez_libera_una_sola_vez_y_lo_reservado_no_baja_de_cero() throws Exception {
        Articulo a = articulo(5);
        MvcResult creada = cliente().reservar(UUID.randomUUID(), a.id(), 2);
        assertThat(creada.getResponse().getStatus()).isEqualTo(201);
        String id = cliente().idDe(creada);
        // Otra reserva viva del mismo artículo: si se liberara dos veces, su parte también bajaría.
        assertThat(cliente().reservar(UUID.randomUUID(), a.id(), 1).getResponse().getStatus()).isEqualTo(201);
        List<Callable<MvcResult>> llamadas = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            llamadas.add(() -> cliente().liberar(cliente().pedidos(), id));
        }

        List<MvcResult> resultados = enParalelo(llamadas);

        assertThat(con(resultados, 200)).isEqualTo(10);
        assertThat(resultados.stream().map(r -> cliente().cuerpoDe(r).get("estado").asText()).distinct()).containsExactly("LIBERADA");
        assertThat(existencias(a.id())).isEqualTo("5/1");
        assertThat(contar("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'LIBERAR_RESERVA' AND entidad_id = '%s'".formatted(id)))
                .isEqualTo(1);
    }
}
