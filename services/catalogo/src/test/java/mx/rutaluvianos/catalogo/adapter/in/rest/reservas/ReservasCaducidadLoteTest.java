package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import mx.rutaluvianos.catalogo.application.dto.ResumenDeCaducidad;
import mx.rutaluvianos.catalogo.application.port.entrada.CaducarReservas;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.RelojFijo;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * Con un lote de 2, tres reservas venenosas más viejas que cinco sanas no tapan a las sanas: la pasada pide de más las ya intentadas
 * ({@code lote + yaIntentadas}) y sigue hasta liberarlas todas (docs/94 RV27).
 */
@SpringBootTest
class ReservasCaducidadLoteTest {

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
        registro.add("rutaluvianos.reservas.caducidad.lote", () -> "2");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    CaducarReservas caducar;

    private static void sembrar(UUID negocio, UUID articulo, UUID reserva, String antiguedad) {
        EscenarioDeApi.ejecutar(BASE, "SELECT set_config('app.servicio', 'true', false)", """
                INSERT INTO catalogo.reserva_stock (id, reserva_id, articulo_id, negocio_id, pedido_id, cantidad, expira_en, estado,
                    servicio, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%1$s', '%2$s', '%3$s', gen_random_uuid(), 1, '%4$s'::timestamptz - interval '%5$s',
                    'ACTIVA', 'pedidos', '%4$s'::timestamptz - interval '10 hours', '%4$s'::timestamptz - interval '10 hours')
                """.formatted(reserva, articulo, negocio, RELOJ.ahora(), antiguedad),
                "UPDATE catalogo.articulo SET stock_reservado = stock_reservado + 1 WHERE id = '%s'".formatted(articulo));
    }

    @Test
    void rv27_tantas_reservas_venenosas_viejas_como_el_lote_no_tapan_a_las_sanas() {
        UUID negocio = DATOS.negocioActivo("Lote %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 100, 0);
        // Las venenosas vencieron hace 5 horas (las primeras en el orden de la caducidad); las sanas, hace 1 hora.
        UUID[] venenosas = {UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()};
        for (UUID venenosa : venenosas) {
            sembrar(negocio, articulo, venenosa, "5 hours");
        }
        for (int i = 0; i < 5; i++) {
            sembrar(negocio, articulo, UUID.randomUUID(), "1 hour");
        }
        EscenarioDeApi.ejecutar(BASE, """
                CREATE FUNCTION catalogo.romper_lote() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    IF NEW.entidad_id IN ('%s', '%s', '%s') THEN RAISE EXCEPTION 'fallo a proposito'; END IF;
                    RETURN NEW;
                END $$;
                CREATE TRIGGER trg_romper_lote BEFORE INSERT ON catalogo.auditoria
                    FOR EACH ROW EXECUTE FUNCTION catalogo.romper_lote();
                """.formatted(venenosas[0], venenosas[1], venenosas[2]));
        try {
            ResumenDeCaducidad resumen = caducar.ejecutar();

            assertThat(resumen.caducadas()).as("las 5 sanas se liberan aunque las venenosas ocupen todo el primer lote").isEqualTo(5);
            assertThat(resumen.fallidas()).isEqualTo(3);
            assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.reserva_stock WHERE negocio_id = '%s' AND estado = 'LIBERADA'"
                    .formatted(negocio))).isEqualTo(5);
            assertThat(EscenarioDeApi.contar(BASE, "SELECT stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(articulo)))
                    .isEqualTo(3);
        } finally {
            EscenarioDeApi.ejecutar(BASE, "DROP TRIGGER trg_romper_lote ON catalogo.auditoria");
            caducar.ejecutar();
        }
    }
}
