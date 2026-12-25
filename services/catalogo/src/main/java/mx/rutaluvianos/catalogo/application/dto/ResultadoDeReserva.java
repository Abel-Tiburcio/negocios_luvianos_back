package mx.rutaluvianos.catalogo.application.dto;

import java.util.Objects;

import mx.rutaluvianos.catalogo.domain.modelo.Reserva;

/** La reserva y si esta llamada la CREÓ ({@code true}, 201) o solo repitió una llamada anterior idéntica ({@code false}, 200). */
public record ResultadoDeReserva(Reserva reserva, boolean creada) {

    public ResultadoDeReserva {
        Objects.requireNonNull(reserva, "La reserva es obligatoria");
    }
}
