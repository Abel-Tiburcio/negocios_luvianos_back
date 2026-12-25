package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeReserva;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;

/** La caducidad en el dominio (docs/94 RV10): solo una reserva ACTIVA que ya venció pasa a LIBERADA; nada más cambia. */
class ReservaTest {

    private static final Instant AHORA = Instant.parse("2026-12-25T10:00:00Z");

    private static Reserva activa() {
        return Reserva.nueva(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "pedidos",
                List.of(new RenglonDeReserva(UUID.randomUUID(), 2)), AHORA, Duration.ofMinutes(15));
    }

    @Test
    void caducar_no_toca_una_reserva_que_todavia_no_vence() {
        Reserva reserva = activa();

        assertThat(reserva.caducar(AHORA)).isEqualTo(reserva);
        assertThat(reserva.caducar(reserva.expiraEn().minusNanos(1000)).estado()).isEqualTo(EstadoDeReserva.ACTIVA);
    }

    @Test
    void caducar_libera_desde_la_hora_exacta_de_vencimiento() {
        Reserva reserva = activa();
        Instant venceEn = reserva.expiraEn();

        assertThat(reserva.caducar(venceEn).estado()).isEqualTo(EstadoDeReserva.LIBERADA);
        assertThat(reserva.caducar(venceEn.plusSeconds(60)).estado()).isEqualTo(EstadoDeReserva.LIBERADA);
    }

    @Test
    void caducar_no_toca_una_consumida_aunque_este_vencida() {
        Reserva consumida = activa().consumir(AHORA);

        assertThat(consumida.caducar(AHORA.plus(Duration.ofHours(2)))).isEqualTo(consumida);
    }

    @Test
    void caducar_no_toca_una_liberada() {
        Reserva liberada = activa().liberar(AHORA);

        assertThat(liberada.caducar(AHORA.plus(Duration.ofHours(2)))).isEqualTo(liberada);
    }
}
