package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import mx.rutaluvianos.catalogo.application.caso.ServicioCaducarReservas;
import mx.rutaluvianos.catalogo.application.dto.ResumenDeCaducidad;
import mx.rutaluvianos.catalogo.application.port.entrada.CaducarReservas;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.soporte.ClienteInterno;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.RelojFijo;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * La caducidad de las reservas (docs/94 RV10 y RV27) con reloj controlado: libera lo vencido (y solo eso), por lotes, sin pisarse
 * con otra instancia, sin que una reserva con problemas detenga a las demás y sin registrar datos de pedidos.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReservasCaducidadTest {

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
        registro.add("rutaluvianos.reservas.caducidad.lote", () -> "500");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @AfterEach
    void repararLaAuditoria() {
        EscenarioDeApi.ejecutar(BASE, "DROP TRIGGER IF EXISTS trg_romper_caducidad ON catalogo.auditoria",
                "DROP FUNCTION IF EXISTS catalogo.romper_caducidad()");
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    CaducarReservas caducar;

    private ClienteInterno cliente() {
        return new ClienteInterno(mvc, json, PAR);
    }

    private static String existencias(UUID articulo) {
        return EscenarioDeApi.textos(BASE, "SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(articulo)).getFirst();
    }

    private static long contar(String sql) {
        return EscenarioDeApi.contar(BASE, sql);
    }

    // ------------------------------------------------------------------ RV10

    @Test
    void rv10_pasados_15_minutos_la_caducidad_libera_la_reserva_y_las_unidades_vuelven_a_estar_disponibles() throws Exception {
        UUID negocio = DATOS.negocioActivo("Caducidad %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 5, 0);
        MvcResult creada = cliente().reservar(UUID.randomUUID(), articulo, 5);
        assertThat(creada.getResponse().getStatus()).isEqualTo(201);
        String id = cliente().idDe(creada);
        // Esta otra todavía no vence y no se toca.
        UUID otro = DATOS.articulo(negocio, producto, "Otra", "5.00", 5, 0);
        RELOJ.avanzar(Duration.ofMinutes(10));
        MvcResult reciente = cliente().reservar(UUID.randomUUID(), otro, 2);
        assertThat(reciente.getResponse().getStatus()).isEqualTo(201);

        RELOJ.avanzar(Duration.ofMinutes(5).minusMillis(1));
        caducar.ejecutar();
        assertThat(existencias(articulo)).as("un instante antes de vencer sigue reservada").isEqualTo("5/5");

        RELOJ.avanzar(Duration.ofMillis(1));
        ResumenDeCaducidad resumen = caducar.ejecutar();

        assertThat(resumen.caducadas()).isGreaterThanOrEqualTo(1);
        assertThat(resumen.fallidas()).isZero();
        assertThat(existencias(articulo)).isEqualTo("5/0");
        assertThat(existencias(otro)).as("la que no venció sigue apartada").isEqualTo("5/2");
        assertThat(EscenarioDeApi.textos(BASE, "SELECT DISTINCT estado FROM catalogo.reserva_stock WHERE reserva_id = '%s'".formatted(id)))
                .containsExactly("LIBERADA");
        assertThat(contar("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CADUCAR_RESERVA' AND entidad_id = '%s'".formatted(id))).isEqualTo(1);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT datos_despues->>'motivo' FROM catalogo.auditoria WHERE accion = 'CADUCAR_RESERVA' AND entidad_id = '%s'"
                .formatted(id))).containsExactly("caducada");

        // Otra pasada no libera dos veces ni audita otra vez.
        caducar.ejecutar();
        assertThat(existencias(articulo)).isEqualTo("5/0");
        assertThat(contar("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CADUCAR_RESERVA' AND entidad_id = '%s'".formatted(id))).isEqualTo(1);
        // Y lo caducado no se consume (RV15): el pedido debe decidir qué hacer.
        MvcResult consumir = cliente().consumir(cliente().pedidos(), id);
        assertThat(consumir.getResponse().getStatus()).isEqualTo(409);
        assertThat(cliente().codigoDe(consumir)).isEqualTo("RESERVA_LIBERADA");
    }

    // ------------------------------------------------------------------ RV27

    @Test
    void rv27_lo_que_otra_instancia_tiene_tomado_se_salta_sin_esperar_y_se_libera_en_la_siguiente_pasada() throws Exception {
        UUID negocio = DATOS.negocioActivo("Saltar %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 10, 0);
        Instant ahora = RELOJ.ahora();
        List<String> reservas = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            String reserva = UUID.randomUUID().toString();
            reservas.add(reserva);
            EscenarioDeApi.ejecutar(BASE, "SELECT set_config('app.servicio', 'true', false)", """
                    INSERT INTO catalogo.reserva_stock (id, reserva_id, articulo_id, negocio_id, pedido_id, cantidad, expira_en, estado,
                        servicio, creado_en, actualizado_en)
                    VALUES (gen_random_uuid(), '%1$s', '%2$s', '%3$s', gen_random_uuid(), 1, '%4$s'::timestamptz - interval '1 hour',
                        'ACTIVA', 'pedidos', '%4$s'::timestamptz - interval '2 hours', '%4$s'::timestamptz - interval '2 hours')
                    """.formatted(reserva, articulo, negocio, ahora),
                    "UPDATE catalogo.articulo SET stock_reservado = stock_reservado + 1 WHERE id = '%s'".formatted(articulo));
        }
        String tomada = reservas.getFirst();
        ExecutorService hilo = Executors.newSingleThreadExecutor();
        try (java.sql.Connection otraInstancia = PostgresDePrueba.superusuario(BASE)) {
            otraInstancia.setAutoCommit(false);
            otraInstancia.createStatement().execute("SELECT 1 FROM catalogo.reserva_stock WHERE reserva_id = '%s' FOR UPDATE".formatted(tomada));

            ResumenDeCaducidad resumen = hilo.submit(() -> caducar.ejecutar()).get(25, TimeUnit.SECONDS);

            assertThat(resumen.caducadas()).as("libera las dos libres sin esperar a la que otra instancia tiene tomada").isEqualTo(2);
            assertThat(resumen.fallidas()).isZero();
            assertThat(contar("SELECT count(*) FROM catalogo.reserva_stock WHERE negocio_id = '%s' AND estado = 'LIBERADA'".formatted(negocio)))
                    .isEqualTo(2);
            assertThat(EscenarioDeApi.textos(BASE, "SELECT estado FROM catalogo.reserva_stock WHERE reserva_id = '%s'".formatted(tomada)))
                    .containsExactly("ACTIVA");
            otraInstancia.rollback();
        } finally {
            hilo.shutdownNow();
        }

        assertThat(caducar.ejecutar().caducadas()).isEqualTo(1);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(articulo)))
                .containsExactly("10/0");
    }

    @Test
    void rv27_varias_reservas_venenosas_dejan_una_sola_linea_por_pasada_con_el_conteo_y_no_detienen_a_las_demas() {
        UUID negocio = DATOS.negocioActivo("Veneno %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 100, 0);
        Instant ahora = RELOJ.ahora();
        List<String> reservas = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String reserva = UUID.randomUUID().toString();
            reservas.add(reserva);
            EscenarioDeApi.ejecutar(BASE, "SELECT set_config('app.servicio', 'true', false)", """
                    INSERT INTO catalogo.reserva_stock (id, reserva_id, articulo_id, negocio_id, pedido_id, cantidad, expira_en, estado,
                        servicio, creado_en, actualizado_en)
                    VALUES (gen_random_uuid(), '%1$s', '%2$s', '%3$s', gen_random_uuid(), 1, '%4$s'::timestamptz - interval '1 hour',
                        'ACTIVA', 'pedidos', '%4$s'::timestamptz - interval '2 hours', '%4$s'::timestamptz - interval '2 hours')
                    """.formatted(reserva, articulo, negocio, ahora),
                    "UPDATE catalogo.articulo SET stock_reservado = stock_reservado + 1 WHERE id = '%s'".formatted(articulo));
        }
        List<String> venenosas = reservas.subList(0, 3);
        EscenarioDeApi.ejecutar(BASE, """
                CREATE FUNCTION catalogo.romper_varias() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    IF NEW.entidad_id IN ('%s', '%s', '%s') THEN RAISE EXCEPTION 'fallo a proposito de una reserva'; END IF;
                    RETURN NEW;
                END $$;
                CREATE TRIGGER trg_romper_varias BEFORE INSERT ON catalogo.auditoria
                    FOR EACH ROW EXECUTE FUNCTION catalogo.romper_varias();
                """.formatted(venenosas.getFirst(), venenosas.get(1), venenosas.get(2)));

        java.util.logging.Logger jul = java.util.logging.Logger.getLogger(ServicioCaducarReservas.class.getName());
        List<String> advertencias = java.util.Collections.synchronizedList(new ArrayList<>());
        java.util.logging.Handler escucha = new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord registroJul) {
                if (registroJul.getLevel().intValue() >= java.util.logging.Level.WARNING.intValue()) {
                    advertencias.add(new java.util.logging.SimpleFormatter().formatMessage(registroJul));
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        java.util.logging.Level nivelAnterior = jul.getLevel();
        jul.setLevel(java.util.logging.Level.ALL);
        jul.addHandler(escucha);
        try {
            ResumenDeCaducidad primera = caducar.ejecutar();
            assertThat(primera.caducadas()).as("las 3 sanas se liberan").isEqualTo(3);
            assertThat(primera.fallidas()).isEqualTo(3);
            assertThat(advertencias).as("UNA línea por pasada, no una por reserva ni una por lote").hasSize(1);
            assertThat(advertencias.getFirst()).contains("3 no se pudieron liberar").doesNotContain("fallo a proposito");
            reservas.forEach(r -> assertThat(advertencias.getFirst()).doesNotContain(r));

            ResumenDeCaducidad segunda = caducar.ejecutar();
            assertThat(segunda.caducadas()).isZero();
            assertThat(segunda.fallidas()).as("el problema no se oculta: la siguiente pasada lo vuelve a contar").isEqualTo(3);
            assertThat(advertencias).as("otra línea, nunca tres más").hasSize(2);
        } finally {
            jul.removeHandler(escucha);
            jul.setLevel(nivelAnterior);
            // Que no quede nada venenoso para las demás pruebas de la clase (comparten base).
            EscenarioDeApi.ejecutar(BASE, "DROP TRIGGER trg_romper_varias ON catalogo.auditoria");
        }
        assertThat(caducar.ejecutar().caducadas()).as("arreglado el problema, la siguiente pasada libera las 3").isEqualTo(3);
        assertThat(contar("SELECT count(*) FROM catalogo.reserva_stock WHERE negocio_id = '%s' AND estado = 'LIBERADA'".formatted(negocio))).isEqualTo(6);
        assertThat(contar("SELECT stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(articulo))).isZero();
    }

    private static final String ROMPER = """
            CREATE FUNCTION catalogo.romper_caducidad() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN
                IF NEW.entidad_id = '%s' THEN RAISE EXCEPTION 'fallo a proposito de la reserva %s'; END IF;
                RETURN NEW;
            END $$;
            CREATE TRIGGER trg_romper_caducidad BEFORE INSERT ON catalogo.auditoria
                FOR EACH ROW EXECUTE FUNCTION catalogo.romper_caducidad();
            """;

    @Test
    void rv27_5000_reservas_vencidas_con_dos_instancias_a_la_vez_se_liberan_una_sola_vez_y_una_que_falla_no_detiene_a_las_demas()
            throws Exception {
        UUID negocio = DATOS.negocioActivo("Lote %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        List<UUID> articulos = new ArrayList<>();
        Instant ahora = RELOJ.ahora();
        for (int i = 0; i < 5; i++) {
            UUID articulo = DATOS.articulo(negocio, producto, "Pieza %d".formatted(i), "5.00", 10000, 0);
            articulos.add(articulo);
            EscenarioDeApi.ejecutar(BASE, "SELECT set_config('app.servicio', 'true', false)", """
                    INSERT INTO catalogo.reserva_stock (id, reserva_id, articulo_id, negocio_id, pedido_id, cantidad, expira_en, estado,
                        servicio, creado_en, actualizado_en)
                    SELECT gen_random_uuid(), gen_random_uuid(), '%1$s', '%2$s', gen_random_uuid(), 1,
                        '%3$s'::timestamptz - interval '1 hour', 'ACTIVA', 'pedidos',
                        '%3$s'::timestamptz - interval '2 hours', '%3$s'::timestamptz - interval '2 hours'
                    FROM generate_series(1, 1000)
                    """.formatted(articulo, negocio, ahora),
                    "UPDATE catalogo.articulo SET stock_reservado = 1000 WHERE id = '%s'".formatted(articulo));
        }
        String envenenada = EscenarioDeApi.textos(BASE, "SELECT reserva_id::text FROM catalogo.reserva_stock WHERE negocio_id = '%s' LIMIT 1"
                .formatted(negocio)).getFirst();
        String pedidoEnvenenado = EscenarioDeApi.textos(BASE, "SELECT pedido_id::text FROM catalogo.reserva_stock WHERE reserva_id = '%s'"
                .formatted(envenenada)).getFirst();
        EscenarioDeApi.ejecutar(BASE, ROMPER.formatted(envenenada, envenenada));
        Logger raiz = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> registro = new ListAppender<>();
        registro.start();
        raiz.addAppender(registro);
        // System.Logger de la caducidad = java.util.logging; que llegue a logback depende del puente de Spring Boot, que otros
        // contextos pueden quitar (orden aleatorio). Se escucha también directamente el logger de la caducidad.
        java.util.logging.Logger julCaducidad = java.util.logging.Logger.getLogger(ServicioCaducarReservas.class.getName());
        List<String> mensajesJul = java.util.Collections.synchronizedList(new ArrayList<>());
        java.util.logging.Handler escuchaJul = new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord registroJul) {
                mensajesJul.add(new java.util.logging.SimpleFormatter().formatMessage(registroJul));
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        java.util.logging.Level nivelAnterior = julCaducidad.getLevel();
        julCaducidad.setLevel(java.util.logging.Level.ALL);
        julCaducidad.addHandler(escuchaJul);

        List<ResumenDeCaducidad> resumenes = new ArrayList<>();
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch salida = new CountDownLatch(1);
            List<Future<ResumenDeCaducidad>> futuros = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Callable<ResumenDeCaducidad> instancia = () -> {
                    salida.await();
                    return caducar.ejecutar();
                };
                futuros.add(hilos.submit(instancia));
            }
            salida.countDown();
            for (Future<ResumenDeCaducidad> futuro : futuros) {
                resumenes.add(futuro.get(280, TimeUnit.SECONDS));
            }
        } finally {
            hilos.shutdownNow();
            raiz.detachAppender(registro);
            julCaducidad.removeHandler(escuchaJul);
            julCaducidad.setLevel(nivelAnterior);
        }

        assertThat(resumenes.stream().mapToInt(ResumenDeCaducidad::caducadas).sum()).as("cada reserva se libera una sola vez").isEqualTo(4999);
        assertThat(resumenes.stream().mapToInt(ResumenDeCaducidad::fallidas).sum()).isGreaterThanOrEqualTo(1);
        assertThat(contar("SELECT count(*) FROM catalogo.reserva_stock WHERE negocio_id = '%s' AND estado = 'LIBERADA'".formatted(negocio))).isEqualTo(4999);
        assertThat(contar("SELECT count(*) FROM catalogo.reserva_stock WHERE reserva_id = '%s' AND estado = 'ACTIVA'".formatted(envenenada)))
                .as("la que falló se queda para la siguiente pasada").isEqualTo(1);
        assertThat(contar("SELECT sum(stock_reservado) FROM catalogo.articulo WHERE negocio_id = '%s'".formatted(negocio))).isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM catalogo.articulo WHERE negocio_id = '%s' AND stock_reservado < 0".formatted(negocio))).isZero();
        assertThat(contar("SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CADUCAR_RESERVA' AND negocio_id = '%s'".formatted(negocio)))
                .as("una fila de auditoría por reserva liberada, ninguna repetida").isEqualTo(4999);
        assertThat(contar("SELECT count(DISTINCT entidad_id) FROM catalogo.auditoria WHERE accion = 'CADUCAR_RESERVA' AND negocio_id = '%s'".formatted(negocio)))
                .isEqualTo(4999);
        assertThat(registro.list).as("el registro de la caducidad no trae pedidos, reservas ni mensajes de la base")
                .allSatisfy(e -> assertThat(e.getFormattedMessage()).doesNotContain(envenenada).doesNotContain(pedidoEnvenenado)
                        .doesNotContain("fallo a proposito"));
        assertThat(mensajesJul).as("la caducidad sí deja rastro de lo que falló, sin pedidos, reservas ni mensajes de la base")
                .isNotEmpty()
                .allSatisfy(m -> assertThat(m).doesNotContain(envenenada).doesNotContain(pedidoEnvenenado).doesNotContain("fallo a proposito"));

        // Arreglado el problema, la siguiente pasada libera la que quedó.
        EscenarioDeApi.ejecutar(BASE, "DROP TRIGGER trg_romper_caducidad ON catalogo.auditoria");
        ResumenDeCaducidad siguiente = caducar.ejecutar();
        assertThat(siguiente.caducadas()).isEqualTo(1);
        assertThat(contar("SELECT sum(stock_reservado) FROM catalogo.articulo WHERE negocio_id = '%s'".formatted(negocio))).isZero();
    }
}
