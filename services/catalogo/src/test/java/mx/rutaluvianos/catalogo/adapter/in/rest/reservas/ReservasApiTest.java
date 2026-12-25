package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.soporte.ClienteInterno;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.RelojFijo;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * Reservar, consumir, liberar y leer un artículo por la API interna (docs/94 RV1 a RV3, RV5, RV8, RV9, RV11, RV12, RV14, RV15,
 * RV17 a RV20, RV22, RV25 y RV26), con PostgreSQL real y el rol de la aplicación sin BYPASSRLS. El reloj lo manda la prueba.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReservasApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);
    private static final RelojFijo RELOJ = new RelojFijo(Instant.now());

    @TestConfiguration
    static class ConfiguracionDeRelojDePrueba {
        @Bean
        @Primary
        Reloj relojDePrueba() {
            return RELOJ;
        }
    }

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

    private ClienteInterno cliente() {
        return new ClienteInterno(mvc, json, PAR);
    }

    // ------------------------------------------------------------------ ayudas

    private record Articulo(UUID negocio, UUID producto, UUID id) {
    }

    private static Articulo articulo(int stock, int reservado) {
        UUID negocio = DATOS.negocioActivo("Reservas %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        return new Articulo(negocio, producto, DATOS.articulo(negocio, producto, "Pieza", "12.50", stock, reservado));
    }

    private static UUID otroArticuloDelMismoProducto(Articulo a, int stock) {
        return DATOS.articulo(a.negocio(), a.producto(), "Otra pieza", "3.00", stock, 0);
    }

    /** {@code stock/stock_reservado} del artículo, como está de verdad en la base. */
    private static String existencias(UUID articulo) {
        return EscenarioDeApi.textos(BASE, "SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE id = '%s'"
                .formatted(articulo)).getFirst();
    }

    private static long filasDeReserva(UUID pedido) {
        return EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.reserva_stock WHERE pedido_id = '%s'".formatted(pedido));
    }

    private static long auditorias(String reservaId, String accion) {
        return EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE entidad = 'reserva_stock' AND entidad_id = '%s' AND accion = '%s'"
                .formatted(reservaId, accion));
    }

    private static String estadoEnBase(String reservaId) {
        return EscenarioDeApi.textos(BASE, "SELECT DISTINCT estado FROM catalogo.reserva_stock WHERE reserva_id = '%s'".formatted(reservaId)).getFirst();
    }

    private String reservaCreada(UUID pedido, Object... articuloYCantidad) throws Exception {
        MvcResult r = cliente().reservar(pedido, articuloYCantidad);
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(201);
        return cliente().idDe(r);
    }

    private static void estado(MvcResult r, int esperado) throws Exception {
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(esperado);
    }

    // ------------------------------------------------------------------ RV1

    @Test
    void rv1_reservar_aparta_sin_bajar_el_stock_devuelve_la_reserva_y_queda_auditado() throws Exception {
        Articulo a = articulo(5, 0);
        UUID pedido = UUID.randomUUID();
        Instant antes = RELOJ.ahora();

        MvcResult r = cliente().reservar(pedido, a.id(), 2);

        estado(r, 201);
        JsonNode cuerpo = cliente().cuerpoDe(r);
        assertThat(cuerpo.get("estado").asText()).isEqualTo("ACTIVA");
        assertThat(cuerpo.get("pedido_id").asText()).isEqualTo(pedido.toString());
        assertThat(cuerpo.get("negocio_id").asText()).isEqualTo(a.negocio().toString());
        assertThat(cuerpo.get("renglones").path(0).get("articulo_id").asText()).isEqualTo(a.id().toString());
        assertThat(cuerpo.get("renglones").path(0).get("cantidad").asInt()).isEqualTo(2);
        assertThat(Duration.between(antes.plus(Duration.ofMinutes(15)), Instant.parse(cuerpo.get("expira_en").asText())).abs())
                .as("expira en 15 minutos").isLessThan(Duration.ofMillis(5));
        assertThat(existencias(a.id())).isEqualTo("5/2");
        String id = cuerpo.get("id").asText();
        assertThat(auditorias(id, "RESERVAR_STOCK")).isEqualTo(1);
        String datos = EscenarioDeApi.textos(BASE, "SELECT datos_despues::text FROM catalogo.auditoria WHERE entidad_id = '%s' AND accion = 'RESERVAR_STOCK'"
                .formatted(id)).getFirst();
        assertThat(datos).contains("\"servicio\": \"pedidos\"").contains(pedido.toString()).contains(a.id().toString());
    }

    // ------------------------------------------------------------------ RV2, RV3

    @Test
    void rv2_si_un_renglon_no_alcanza_no_se_aparta_ninguno_y_dice_cual() throws Exception {
        Articulo a = articulo(5, 0);
        UUID segundo = otroArticuloDelMismoProducto(a, 5);
        UUID tercero = otroArticuloDelMismoProducto(a, 1);
        UUID pedido = UUID.randomUUID();

        MvcResult r = cliente().reservar(pedido, a.id(), 1, segundo, 1, tercero, 2);

        estado(r, 409);
        assertThat(cliente().codigoDe(r)).isEqualTo("STOCK_INSUFICIENTE");
        assertThat(cliente().cuerpoDe(r).get("detail").asText()).contains(tercero.toString());
        assertThat(existencias(a.id())).isEqualTo("5/0");
        assertThat(existencias(segundo)).isEqualTo("5/0");
        assertThat(existencias(tercero)).isEqualTo("1/0");
        assertThat(filasDeReserva(pedido)).isZero();
    }

    @Test
    void rv3_lo_disponible_es_stock_menos_lo_reservado() throws Exception {
        Articulo a = articulo(5, 3);

        MvcResult de3 = cliente().reservar(UUID.randomUUID(), a.id(), 3);
        estado(de3, 409);
        assertThat(cliente().codigoDe(de3)).isEqualTo("STOCK_INSUFICIENTE");
        assertThat(existencias(a.id())).isEqualTo("5/3");

        estado(cliente().reservar(UUID.randomUUID(), a.id(), 2), 201);
        assertThat(existencias(a.id())).isEqualTo("5/5");
        estado(cliente().reservar(UUID.randomUUID(), a.id(), 1), 409);
    }

    // ------------------------------------------------------------------ RV5 (y la repetición de RV4)

    @Test
    void rv5_el_mismo_pedido_con_otro_cuerpo_es_409_y_no_cambia_nada_y_con_el_mismo_devuelve_la_misma_reserva() throws Exception {
        Articulo a = articulo(10, 0);
        UUID otro = otroArticuloDelMismoProducto(a, 10);
        UUID pedido = UUID.randomUUID();
        MvcResult original = cliente().reservar(pedido, a.id(), 2);
        estado(original, 201);
        JsonNode creada = cliente().cuerpoDe(original);
        String id = creada.get("id").asText();

        for (String cuerpo : List.of(ClienteInterno.cuerpo(pedido, a.id(), 3), ClienteInterno.cuerpo(pedido, otro, 2),
                ClienteInterno.cuerpo(pedido, a.id(), 2, otro, 1), ClienteInterno.cuerpo(pedido, 20, a.id(), 2))) {
            MvcResult r = cliente().reservar(cliente().pedidos(), cuerpo);
            estado(r, 409);
            assertThat(cliente().codigoDe(r)).as(cuerpo).isEqualTo("RESERVA_EN_CONFLICTO");
        }
        assertThat(existencias(a.id())).isEqualTo("10/2");
        assertThat(existencias(otro)).isEqualTo("10/0");
        assertThat(filasDeReserva(pedido)).isEqualTo(1);

        MvcResult repetida = cliente().reservar(pedido, a.id(), 2);
        estado(repetida, 200);
        assertThat(cliente().idDe(repetida)).isEqualTo(id);
        assertThat(cliente().cuerpoDe(repetida)).as("la repetición devuelve exactamente lo mismo que la creación").isEqualTo(creada);
        assertThat(existencias(a.id())).isEqualTo("10/2");
        assertThat(auditorias(id, "RESERVAR_STOCK")).as("la repetición no vuelve a auditar").isEqualTo(1);
    }

    // ------------------------------------------------------------------ RV8

    private static Stream<Arguments> noDisponibles() {
        return Stream.of(Arguments.of("negocio", "SUSPENDIDO"), Arguments.of("negocio", "EN_REVISION"),
                Arguments.of("negocio", "BORRADOR"), Arguments.of("producto", "BORRADOR"), Arguments.of("producto", "PAUSADO"),
                Arguments.of("producto", "AGOTADO"));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("noDisponibles")
    void rv8_un_articulo_de_un_negocio_o_producto_que_no_esta_activo_no_se_reserva(String quien, String estado) throws Exception {
        Articulo a = articulo(5, 0);
        if ("negocio".equals(quien)) {
            DATOS.ponerEstadoDeNegocio(a.negocio(), estado);
        } else {
            DATOS.ponerEstadoDeProducto(a.producto(), estado);
        }
        UUID pedido = UUID.randomUUID();

        MvcResult r = cliente().reservar(pedido, a.id(), 1);

        estado(r, 409);
        assertThat(cliente().codigoDe(r)).isEqualTo("ARTICULO_NO_DISPONIBLE");
        assertThat(r.getResponse().getContentAsString()).as("no revela el estado interno").doesNotContain(estado);
        assertThat(existencias(a.id())).isEqualTo("5/0");
        assertThat(filasDeReserva(pedido)).isZero();
    }

    // ------------------------------------------------------------------ RV9

    private static String renglon(Object articulo, String cantidad) {
        return "{\"articulo_id\":\"%s\",\"cantidad\":%s}".formatted(articulo, cantidad);
    }

    private static final UUID PEDIDO_DE_INVALIDOS = UUID.randomUUID();

    private static String cuerpoCrudo(String pedidoJson, String renglones, String extra) {
        return "{\"pedido_id\":%s,\"renglones\":%s%s}".formatted(pedidoJson, renglones, extra);
    }

    private static Stream<Arguments> cuerposInvalidos() {
        UUID a = articulo(5, 0).id();
        UUID mismoNegocioOtroProducto = a;
        List<Arguments> casos = new ArrayList<>();
        String pedido = "\"%s\"".formatted(PEDIDO_DE_INVALIDOS);
        for (String cantidad : List.of("0", "-1", "1.5", "2.0001", "10001", "null", "7777777", "1e400", "\"abc\"")) {
            casos.add(Arguments.of("cantidad " + cantidad, cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, cantidad)), ""), 400));
        }
        casos.add(Arguments.of("lista vacia", cuerpoCrudo(pedido, "[]", ""), 400));
        casos.add(Arguments.of("sin renglones", "{\"pedido_id\":%s}".formatted(pedido), 400));
        casos.add(Arguments.of("51 renglones", cuerpoCrudo(pedido, "[%s]".formatted(String.join(",",
                java.util.Collections.nCopies(51, renglon(UUID.randomUUID(), "1")))), ""), 400));
        casos.add(Arguments.of("repetido", cuerpoCrudo(pedido, "[%s,%s]".formatted(renglon(mismoNegocioOtroProducto, "1"),
                renglon(mismoNegocioOtroProducto, "2")), ""), 400));
        casos.add(Arguments.of("articulo inexistente", cuerpoCrudo(pedido, "[%s]".formatted(renglon(UUID.randomUUID(), "1")), ""), 404));
        casos.add(Arguments.of("articulo con formato invalido", cuerpoCrudo(pedido, "[{\"articulo_id\":\"no-es-uuid\",\"cantidad\":1}]", ""), 400));
        casos.add(Arguments.of("renglon nulo", cuerpoCrudo(pedido, "[null]", ""), 400));
        casos.add(Arguments.of("renglon sin articulo", cuerpoCrudo(pedido, "[{\"cantidad\":1}]", ""), 400));
        casos.add(Arguments.of("pedido invalido", cuerpoCrudo("\"123\"", "[%s]".formatted(renglon(a, "1")), ""), 400));
        casos.add(Arguments.of("sin pedido", "{\"renglones\":[%s]}".formatted(renglon(a, "1")), 400));
        casos.add(Arguments.of("minutos 0", cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1")), ",\"minutos\":0"), 400));
        casos.add(Arguments.of("minutos pasa del tope", cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1")), ",\"minutos\":31"), 400));
        casos.add(Arguments.of("minutos decimal", cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1")), ",\"minutos\":10.5"), 400));
        casos.add(Arguments.of("minutos texto", cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1")), ",\"minutos\":\"x\""), 400));
        // Lectura estricta: nada se corrige en silencio y nada se repite en la respuesta.
        casos.add(Arguments.of("cantidad como texto", cuerpoCrudo(pedido, "[{\"articulo_id\":\"%s\",\"cantidad\":\"1\"}]".formatted(a), ""), 400));
        casos.add(Arguments.of("cantidad 1.0", cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1.0")), ""), 400));
        casos.add(Arguments.of("cantidad 1e0", cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1e0")), ""), 400));
        casos.add(Arguments.of("minutos como texto", cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1")), ",\"minutos\":\"15\""), 400));
        casos.add(Arguments.of("minutos 1e1", cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1")), ",\"minutos\":1e1"), 400));
        casos.add(Arguments.of("campo desconocido (minuto mal escrito)", cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1")), ",\"minuto\":5,\"campo_raro_xyz\":1"), 400));
        casos.add(Arguments.of("campo desconocido en el renglon", cuerpoCrudo(pedido, "[{\"articulo_id\":\"%s\",\"cantidad\":1,\"campo_raro_xyz\":1}]".formatted(a), ""), 400));
        casos.add(Arguments.of("pedido como numero", "{\"pedido_id\":7,\"renglones\":[%s]}".formatted(renglon(a, "1")), 400));
        casos.add(Arguments.of("el cuerpo es una lista", "[1,2]", 400));
        String valido = cuerpoCrudo(pedido, "[%s]".formatted(renglon(a, "1")), "");
        casos.add(Arguments.of("datos despues del objeto: basura", valido + " basura_trailing_xyz", 400));
        casos.add(Arguments.of("datos despues del objeto: otro objeto", valido + "{}", 400));
        casos.add(Arguments.of("datos despues del objeto: dos reservas", valido + valido, 400));
        casos.add(Arguments.of("no es json", "esto no es json", 400));
        casos.add(Arguments.of("cuerpo vacio", "", 400));
        return casos.stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cuerposInvalidos")
    void rv9_las_solicitudes_invalidas_dan_400_o_404_sin_500_sin_eco_y_sin_reservar(String nombre, String cuerpo, int esperado)
            throws Exception {
        MvcResult r = cliente().reservar(cliente().pedidos(), cuerpo);

        estado(r, esperado);
        String texto = r.getResponse().getContentAsString();
        assertThat(texto).doesNotContain("7777777").doesNotContain("no-es-uuid").doesNotContain("esto no es json")
                .doesNotContain("campo_raro_xyz").doesNotContain("basura_trailing_xyz").doesNotContain("minuto\"");
        assertThat(filasDeReserva(PEDIDO_DE_INVALIDOS)).as("no se reservó nada").isZero();
    }

    @Test
    void rv9_articulos_de_dos_negocios_distintos_en_una_llamada_son_400_y_no_se_aparta_nada() throws Exception {
        Articulo a = articulo(5, 0);
        Articulo b = articulo(5, 0);
        UUID pedido = UUID.randomUUID();

        MvcResult r = cliente().reservar(pedido, a.id(), 1, b.id(), 1);

        estado(r, 400);
        assertThat(existencias(a.id())).isEqualTo("5/0");
        assertThat(existencias(b.id())).isEqualTo("5/0");
        assertThat(filasDeReserva(pedido)).isZero();
    }

    @Test
    void rv9_exactamente_50_renglones_y_10000_unidades_y_30_minutos_si_se_aceptan() throws Exception {
        Articulo a = articulo(10000, 0);
        UUID pedido = UUID.randomUUID();
        MvcResult tope = cliente().reservar(cliente().pedidos(), ClienteInterno.cuerpo(pedido, 30, a.id(), 10000));
        estado(tope, 201);
        Instant expira = Instant.parse(cliente().cuerpoDe(tope).get("expira_en").asText());
        assertThat(Duration.between(RELOJ.ahora(), expira).minus(Duration.ofMinutes(30)).abs()).isLessThan(Duration.ofMillis(100));
        assertThat(existencias(a.id())).isEqualTo("10000/10000");

        Articulo b = articulo(5, 0);
        List<Object> pares = new ArrayList<>();
        pares.add(b.id());
        pares.add(1);
        for (int i = 1; i < 50; i++) {
            pares.add(otroArticuloDelMismoProducto(b, 5));
            pares.add(1);
        }
        estado(cliente().reservar(UUID.randomUUID(), pares.toArray()), 201);
    }

    // ------------------------------------------------------------------ RV11, RV12, RV13 (secuencial)

    @Test
    void rv11_una_reserva_vencida_no_se_consume_aunque_la_caducidad_no_haya_corrido_y_la_hora_manda() throws Exception {
        Articulo a = articulo(5, 0);
        MvcResult creada = cliente().reservar(UUID.randomUUID(), a.id(), 2);
        estado(creada, 201);
        String id = cliente().idDe(creada);
        // Un milisegundo antes de vencer todavía se puede consumir.
        RELOJ.avanzar(Duration.ofMinutes(15).minusMillis(1));
        estado(cliente().consumir(cliente().pedidos(), id), 200);
        assertThat(existencias(a.id())).isEqualTo("3/0");

        Articulo b = articulo(5, 0);
        MvcResult otra = cliente().reservar(UUID.randomUUID(), b.id(), 1);
        estado(otra, 201);
        RELOJ.avanzar(Duration.ofMinutes(16));
        MvcResult vencida = cliente().consumir(cliente().pedidos(), cliente().idDe(otra));

        estado(vencida, 409);
        assertThat(cliente().codigoDe(vencida)).isEqualTo("RESERVA_VENCIDA");
        assertThat(cliente().cuerpoDe(vencida).get("detail").asText()).contains(cliente().cuerpoDe(otra).get("expira_en").asText());
        assertThat(existencias(b.id())).isEqualTo("5/1");
        assertThat(estadoEnBase(cliente().idDe(otra))).isEqualTo("ACTIVA");
    }

    @Test
    void rv11_justo_en_la_hora_de_expiracion_ya_esta_vencida() throws Exception {
        Articulo a = articulo(5, 0);
        MvcResult creada = cliente().reservar(UUID.randomUUID(), a.id(), 1);
        estado(creada, 201);
        Instant expira = Instant.parse(cliente().cuerpoDe(creada).get("expira_en").asText());
        RELOJ.avanzar(Duration.between(RELOJ.ahora(), expira));

        MvcResult r = cliente().consumir(cliente().pedidos(), cliente().idDe(creada));

        estado(r, 409);
        assertThat(cliente().codigoDe(r)).isEqualTo("RESERVA_VENCIDA");
        assertThat(existencias(a.id())).isEqualTo("5/1");
    }

    @Test
    void rv12_consumir_descuenta_stock_y_reservado_igual_marca_consumida_y_audita_y_repetir_no_descuenta_otra_vez() throws Exception {
        Articulo a = articulo(5, 0);
        UUID otro = otroArticuloDelMismoProducto(a, 4);
        String id = reservaCreada(UUID.randomUUID(), a.id(), 2, otro, 1);

        MvcResult r = cliente().consumir(cliente().pedidos(), id);

        estado(r, 200);
        assertThat(cliente().cuerpoDe(r).get("estado").asText()).isEqualTo("CONSUMIDA");
        assertThat(existencias(a.id())).isEqualTo("3/0");
        assertThat(existencias(otro)).isEqualTo("3/0");
        assertThat(estadoEnBase(id)).isEqualTo("CONSUMIDA");
        assertThat(auditorias(id, "CONSUMIR_RESERVA")).isEqualTo(1);

        MvcResult repetida = cliente().consumir(cliente().pedidos(), id);
        estado(repetida, 200);
        assertThat(cliente().cuerpoDe(repetida).get("estado").asText()).isEqualTo("CONSUMIDA");
        assertThat(existencias(a.id())).isEqualTo("3/0");
        assertThat(auditorias(id, "CONSUMIR_RESERVA")).isEqualTo(1);
    }

    @Test
    void rv12_si_el_stock_de_todos_los_articulos_del_producto_queda_en_cero_el_producto_pasa_a_agotado_como_hoy() throws Exception {
        Articulo a = articulo(2, 0);
        UUID otro = otroArticuloDelMismoProducto(a, 1);
        String id = reservaCreada(UUID.randomUUID(), a.id(), 2);
        estado(cliente().consumir(cliente().pedidos(), id), 200);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(a.producto())))
                .as("queda otro articulo con stock").containsExactly("ACTIVO");

        String idDelOtro = reservaCreada(UUID.randomUUID(), otro, 1);
        MvcResult r = cliente().consumir(cliente().pedidos(), idDelOtro);

        estado(r, 200);
        assertThat(existencias(otro)).isEqualTo("0/0");
        assertThat(EscenarioDeApi.textos(BASE, "SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(a.producto())))
                .containsExactly("AGOTADO");
        String datos = EscenarioDeApi.textos(BASE, "SELECT datos_despues::text FROM catalogo.auditoria WHERE entidad_id = '%s' AND accion = 'CONSUMIR_RESERVA'"
                .formatted(idDelOtro)).getFirst();
        assertThat(datos).contains(a.producto().toString());
    }

    // ------------------------------------------------------------------ RV14, RV15, liberar

    @Test
    void rv14_una_reserva_consumida_no_se_libera() throws Exception {
        Articulo a = articulo(5, 0);
        String id = reservaCreada(UUID.randomUUID(), a.id(), 2);
        estado(cliente().consumir(cliente().pedidos(), id), 200);

        MvcResult r = cliente().liberar(cliente().pedidos(), id);

        estado(r, 409);
        assertThat(cliente().codigoDe(r)).isEqualTo("RESERVA_CONSUMIDA");
        assertThat(existencias(a.id())).isEqualTo("3/0");
        assertThat(estadoEnBase(id)).isEqualTo("CONSUMIDA");
    }

    @Test
    void rv15_una_reserva_liberada_no_se_consume_y_liberar_repetido_no_baja_lo_reservado_dos_veces() throws Exception {
        Articulo a = articulo(5, 0);
        String id = reservaCreada(UUID.randomUUID(), a.id(), 2);
        MvcResult liberada = cliente().liberar(cliente().pedidos(), id);
        estado(liberada, 200);
        assertThat(cliente().cuerpoDe(liberada).get("estado").asText()).isEqualTo("LIBERADA");
        assertThat(existencias(a.id())).isEqualTo("5/0");
        assertThat(auditorias(id, "LIBERAR_RESERVA")).isEqualTo(1);

        MvcResult consumir = cliente().consumir(cliente().pedidos(), id);
        estado(consumir, 409);
        assertThat(cliente().codigoDe(consumir)).isEqualTo("RESERVA_LIBERADA");

        UUID otroPedido = UUID.randomUUID();
        String otra = reservaCreada(otroPedido, a.id(), 4);
        estado(cliente().liberar(cliente().pedidos(), id), 200);
        assertThat(existencias(a.id())).as("la segunda liberación de la primera no toca lo de la otra").isEqualTo("5/4");
        assertThat(auditorias(id, "LIBERAR_RESERVA")).isEqualTo(1);
        assertThat(estadoEnBase(otra)).isEqualTo("ACTIVA");
    }

    @Test
    void rv15_un_pedido_liberado_que_se_vuelve_a_reservar_con_el_mismo_cuerpo_es_409_reserva_liberada() throws Exception {
        Articulo a = articulo(5, 0);
        UUID pedido = UUID.randomUUID();
        String id = reservaCreada(pedido, a.id(), 2);
        estado(cliente().liberar(cliente().pedidos(), id), 200);

        MvcResult r = cliente().reservar(pedido, a.id(), 2);

        estado(r, 409);
        assertThat(cliente().codigoDe(r)).isEqualTo("RESERVA_LIBERADA");
        assertThat(existencias(a.id())).isEqualTo("5/0");
    }

    // ------------------------------------------------------------------ RV17

    @Test
    void rv17_consumir_o_liberar_una_reserva_que_no_existe_o_con_formato_invalido_es_404() throws Exception {
        for (String id : List.of(UUID.randomUUID().toString(), "no-es-uuid", "1-1-1-1-1", "0".repeat(300))) {
            MvcResult consumir = cliente().consumir(cliente().pedidos(), id);
            MvcResult liberar = cliente().liberar(cliente().pedidos(), id);
            assertThat(consumir.getResponse().getStatus()).as("consumir %s", id).isEqualTo(404);
            assertThat(liberar.getResponse().getStatus()).as("liberar %s", id).isEqualTo(404);
            assertThat(cliente().codigoDe(consumir)).isEqualTo("RESERVA_NO_ENCONTRADA");
            assertThat(consumir.getResponse().getContentAsString()).doesNotContain("no-es-uuid");
        }
    }

    // ------------------------------------------------------------------ RV18 y RV19

    private List<String> tokensQueNoSonDeServicio() {
        TokensDePrueba.Par ajeno = TokensDePrueba.nuevoPar();
        UUID usuario = UUID.randomUUID();
        List<String> tokens = new ArrayList<>();
        for (String rol : List.of("cliente", "dueno:%s".formatted(UUID.randomUUID()), "empleado:%s".formatted(UUID.randomUUID()), "admin")) {
            tokens.add("Bearer %s".formatted(TokensDePrueba.acceso(PAR, usuario, rol)));
        }
        tokens.add("Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos", c -> c.expirationTime(java.util.Date.from(Instant.now().minusSeconds(3600)))
                .issueTime(java.util.Date.from(Instant.now().minusSeconds(7200))))));
        tokens.add("Bearer %s".formatted(TokensDePrueba.servicio(ajeno, "pedidos")));
        tokens.add("Bearer %s".formatted(TokensDePrueba.firmarConKid(PAR, "kid-ajeno", TokensDePrueba.claimsDeServicio("pedidos").build())));
        tokens.add("Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos", c -> c.audience("otro-servicio"))));
        tokens.add("Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos", c -> c.audience(List.of("catalogo", "otro")).claim("tipo", "acceso"))));
        tokens.add("Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos", c -> c.claim("tipo", null))));
        tokens.add("Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos", c -> c.issuer("otro-emisor"))));
        tokens.add("Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos", c -> c.claim("prp", "mfa"))));
        tokens.add("Bearer %s".formatted(TokensDePrueba.servicio(PAR, "pedidos", c -> c.audience((String) null))));
        tokens.add("Bearer %s".formatted(TokensDePrueba.hs256(new byte[32], PAR.kid(), TokensDePrueba.claimsDeServicio("pedidos").build())));
        tokens.add("Bearer %s".formatted(TokensDePrueba.sinFirma(PAR.kid(), TokensDePrueba.claimsDeServicio("pedidos").build())));
        tokens.add("Bearer basura");
        tokens.add(null);
        return tokens;
    }

    private record Respuesta(int estado, String cuerpoSinTraza) {
    }

    private Respuesta resumida(MvcResult r) throws Exception {
        var nodo = (com.fasterxml.jackson.databind.node.ObjectNode) cliente().cuerpoDe(r);
        nodo.remove("traza");
        return new Respuesta(r.getResponse().getStatus(), nodo.toString());
    }

    @Test
    void rv18_sin_un_token_de_servicio_valido_toda_ruta_interna_da_el_mismo_401_y_no_toca_datos() throws Exception {
        Articulo a = articulo(5, 0);
        UUID pedido = UUID.randomUUID();
        String reserva = reservaCreada(UUID.randomUUID(), a.id(), 1);
        String antes = existencias(a.id());
        Respuesta primera = null;
        for (String token : tokensQueNoSonDeServicio()) {
            List<MvcResult> llamadas = List.of(cliente().reservar(token, ClienteInterno.cuerpo(pedido, a.id(), 1)),
                    cliente().consumir(token, reserva), cliente().liberar(token, reserva), cliente().articulo(token, a.id().toString()));
            for (MvcResult r : llamadas) {
                Respuesta actual = resumida(r);
                if (primera == null) {
                    primera = actual;
                }
                assertThat(actual.estado()).as("token %s", token == null ? "ninguno" : token.substring(0, Math.min(25, token.length()))).isEqualTo(401);
                assertThat(actual).as("el cuerpo no dice cuál fue la causa").isEqualTo(primera);
            }
        }
        assertThat(existencias(a.id())).isEqualTo(antes);
        assertThat(filasDeReserva(pedido)).isZero();
        assertThat(estadoEnBase(reserva)).isEqualTo("ACTIVA");
    }

    @Test
    void rv19_un_token_de_servicio_valido_de_otro_servicio_recibe_403_en_reservar_consumir_liberar_y_leer() throws Exception {
        Articulo a = articulo(5, 0);
        UUID pedido = UUID.randomUUID();
        String reserva = reservaCreada(UUID.randomUUID(), a.id(), 1);
        String envios = "Bearer %s".formatted(TokensDePrueba.servicio(PAR, "envios"));
        List<MvcResult> llamadas = List.of(cliente().reservar(envios, ClienteInterno.cuerpo(pedido, a.id(), 1)),
                cliente().consumir(envios, reserva), cliente().liberar(envios, reserva), cliente().articulo(envios, a.id().toString()));
        Respuesta primera = resumida(llamadas.getFirst());
        for (MvcResult r : llamadas) {
            assertThat(resumida(r)).isEqualTo(primera);
            assertThat(r.getResponse().getStatus()).isEqualTo(403);
        }
        assertThat(cliente().codigoDe(llamadas.getFirst())).isEqualTo("ACCESO_DENEGADO");
        assertThat(existencias(a.id())).isEqualTo("5/1");
        assertThat(filasDeReserva(pedido)).isZero();
        assertThat(estadoEnBase(reserva)).isEqualTo("ACTIVA");
    }

    @Test
    void rv19_el_servicio_que_llama_es_el_sub_del_token_y_el_cuerpo_no_puede_decir_otro() throws Exception {
        Articulo a = articulo(5, 0);
        UUID pedido = UUID.randomUUID();
        String cuerpo = "{\"pedido_id\":\"%s\",\"servicio\":\"envios\",\"renglones\":[%s]}".formatted(pedido, renglon(a.id(), "1"));
        // Un campo «servicio» en el cuerpo se rechaza (lectura estricta): el servicio solo sale del token.
        MvcResult r = cliente().reservar(cliente().pedidos(), cuerpo);
        estado(r, 400);
        assertThat(filasDeReserva(pedido)).isZero();
        estado(cliente().reservar(cliente().pedidos(), ClienteInterno.cuerpo(pedido, a.id(), 1)), 201);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT servicio FROM catalogo.reserva_stock WHERE pedido_id = '%s'".formatted(pedido)))
                .containsExactly("pedidos");
    }

    // ------------------------------------------------------------------ RV20

    @Test
    void rv20_leer_un_articulo_trae_lo_necesario_y_nunca_el_costo() throws Exception {
        Articulo a = articulo(5, 2);

        MvcResult r = cliente().articulo(cliente().pedidos(), a.id().toString());

        estado(r, 200);
        JsonNode cuerpo = cliente().cuerpoDe(r);
        assertThat(cuerpo.get("id").asText()).isEqualTo(a.id().toString());
        assertThat(cuerpo.get("negocio_id").asText()).isEqualTo(a.negocio().toString());
        assertThat(cuerpo.get("producto_id").asText()).isEqualTo(a.producto().toString());
        assertThat(cuerpo.get("nombre").asText()).isEqualTo("Pieza");
        assertThat(cuerpo.get("precio").decimalValue()).isEqualByComparingTo("12.50");
        assertThat(cuerpo.get("moneda").asText()).isEqualToIgnoringCase("mxn");
        assertThat(cuerpo.get("unidad_venta").asText()).isEqualTo("pieza");
        assertThat(cuerpo.get("estado").asText()).isEqualTo("ACTIVO");
        assertThat(cuerpo.get("disponible").asInt()).isEqualTo(3);
        String texto = r.getResponse().getContentAsString();
        assertThat(texto).doesNotContainIgnoringCase("costo").doesNotContain("7.77");

        DATOS.ponerEstadoDeNegocio(a.negocio(), "SUSPENDIDO");
        assertThat(cliente().cuerpoDe(cliente().articulo(cliente().pedidos(), a.id().toString())).get("estado").asText())
                .isEqualTo("NO_DISPONIBLE");
    }

    @Test
    void rv20_un_articulo_que_no_existe_o_con_id_invalido_es_404() throws Exception {
        for (String id : List.of(UUID.randomUUID().toString(), "no-es-uuid", "1-1-1-1-1")) {
            MvcResult r = cliente().articulo(cliente().pedidos(), id);
            estado(r, 404);
            assertThat(cliente().codigoDe(r)).isEqualTo("ARTICULO_NO_ENCONTRADO");
        }
    }

    // ------------------------------------------------------------------ RV22

    @Test
    void rv22_con_el_negocio_suspendido_se_puede_consumir_y_liberar_pero_no_reservar_de_nuevo() throws Exception {
        Articulo a = articulo(5, 0);
        String paraConsumir = reservaCreada(UUID.randomUUID(), a.id(), 2);
        String paraLiberar = reservaCreada(UUID.randomUUID(), a.id(), 1);
        DATOS.ponerEstadoDeNegocio(a.negocio(), "SUSPENDIDO");

        estado(cliente().consumir(cliente().pedidos(), paraConsumir), 200);
        estado(cliente().liberar(cliente().pedidos(), paraLiberar), 200);
        assertThat(existencias(a.id())).isEqualTo("3/0");
        MvcResult nueva = cliente().reservar(UUID.randomUUID(), a.id(), 1);
        estado(nueva, 409);
        assertThat(cliente().codigoDe(nueva)).isEqualTo("ARTICULO_NO_DISPONIBLE");
    }

    // ------------------------------------------------------------------ RV25

    private static final String ROMPER_AUDITORIA = """
            CREATE FUNCTION catalogo.romper_auditoria() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN RAISE EXCEPTION 'auditoria rota a proposito'; END $$;
            CREATE TRIGGER trg_romper_auditoria BEFORE INSERT ON catalogo.auditoria
                FOR EACH ROW EXECUTE FUNCTION catalogo.romper_auditoria();
            """;

    @Test
    void rv25_si_la_auditoria_falla_no_queda_reserva_ni_stock_a_medias_en_reservar_consumir_y_liberar() throws Exception {
        Articulo a = articulo(5, 0);
        String viva = reservaCreada(UUID.randomUUID(), a.id(), 2);
        UUID pedido = UUID.randomUUID();
        EscenarioDeApi.ejecutar(BASE, ROMPER_AUDITORIA);

        MvcResult reservar = cliente().reservar(pedido, a.id(), 1);
        MvcResult consumir = cliente().consumir(cliente().pedidos(), viva);
        MvcResult liberar = cliente().liberar(cliente().pedidos(), viva);

        for (MvcResult r : List.of(reservar, consumir, liberar)) {
            assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isGreaterThanOrEqualTo(500);
            assertThat(r.getResponse().getContentAsString()).doesNotContain("auditoria rota");
        }
        assertThat(filasDeReserva(pedido)).isZero();
        assertThat(existencias(a.id())).isEqualTo("5/2");
        assertThat(estadoEnBase(viva)).isEqualTo("ACTIVA");
    }

    // ------------------------------------------------------------------ RV26

    @Test
    void rv26_la_busqueda_publica_no_ofrece_lo_reservado_y_lo_vuelve_a_ofrecer_al_liberar_sin_cambiar_el_estado_del_producto() throws Exception {
        UUID categoria = DATOS.categoria("Cat %s".formatted(UUID.randomUUID()), null);
        UUID negocio = DATOS.negocioActivo("Busqueda %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Buscable", null, "ACTIVO", categoria, Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 5, 0);
        String id = reservaCreada(UUID.randomUUID(), articulo, 5);

        assertThat(buscar(categoria)).isEmpty();
        assertThat(EscenarioDeApi.textos(BASE, "SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(producto)))
                .containsExactly("ACTIVO");

        estado(cliente().liberar(cliente().pedidos(), id), 200);

        assertThat(buscar(categoria)).containsExactly(producto.toString());
        assertThat(EscenarioDeApi.textos(BASE, "SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(producto)))
                .containsExactly("ACTIVO");
    }

    private List<String> buscar(UUID categoria) throws Exception {
        MvcResult r = mvc.perform(MockMvcRequestBuilders.get("/v1/catalogo/productos").param("categoria", categoria.toString())
                .accept(MediaType.APPLICATION_JSON)).andReturn();
        estado(r, 200);
        List<String> ids = new ArrayList<>();
        json.readTree(r.getResponse().getContentAsString()).get("productos").forEach(p -> ids.add(p.get("id").asText()));
        return ids;
    }
}
