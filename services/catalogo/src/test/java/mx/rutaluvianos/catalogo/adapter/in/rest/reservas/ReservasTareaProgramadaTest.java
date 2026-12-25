package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import mx.rutaluvianos.catalogo.adapter.in.programado.TareaDeCaducidad;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * RV10 (docs/94): la tarea programada de verdad (sin llamar al caso de uso a mano) libera sola lo vencido en su intervalo
 * configurado, con el reloj real. Con la tarea apagada ({@code habilitada=false}, el valor de las demás pruebas) no existe.
 */
@SpringBootTest(properties = {"rutaluvianos.reservas.caducidad.habilitada=true", "rutaluvianos.reservas.caducidad.intervalo=PT0.3S"})
class ReservasTareaProgramadaTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
    }

    @Autowired
    ApplicationContext contexto;

    @Test
    void rv10_la_tarea_programada_libera_sola_las_reservas_vencidas() throws Exception {
        assertThat(contexto.getBeansOfType(TareaDeCaducidad.class)).hasSize(1);
        UUID negocio = DATOS.negocioActivo("Tarea %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 5, 0);
        UUID reserva = UUID.randomUUID();
        EscenarioDeApi.ejecutar(BASE, "SELECT set_config('app.servicio', 'true', false)", """
                INSERT INTO catalogo.reserva_stock (id, reserva_id, articulo_id, negocio_id, pedido_id, cantidad, expira_en, estado, servicio,
                    creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', '%s', '%s', gen_random_uuid(), 3, now() - interval '1 minute', 'ACTIVA', 'pedidos',
                    now() - interval '16 minutes', now() - interval '16 minutes')
                """.formatted(reserva, articulo, negocio),
                "UPDATE catalogo.articulo SET stock_reservado = 3 WHERE id = '%s'".formatted(articulo));

        Instant limite = Instant.now().plus(Duration.ofSeconds(30));
        while (Instant.now().isBefore(limite) && !"LIBERADA".equals(estado(reserva))) {
            Thread.sleep(100);
        }

        assertThat(estado(reserva)).isEqualTo("LIBERADA");
        assertThat(EscenarioDeApi.textos(BASE, "SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(articulo)))
                .containsExactly("5/0");
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE accion = 'CADUCAR_RESERVA' AND entidad_id = '%s'"
                .formatted(reserva))).isEqualTo(1);
    }

    private static String estado(UUID reserva) {
        return EscenarioDeApi.textos(BASE, "SELECT estado FROM catalogo.reserva_stock WHERE reserva_id = '%s'".formatted(reserva)).getFirst();
    }
}
