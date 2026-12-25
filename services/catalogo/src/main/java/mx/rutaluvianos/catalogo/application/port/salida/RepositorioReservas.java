package mx.rutaluvianos.catalogo.application.port.salida;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.Reserva;

/** Puerto de salida de las reservas. Exige la transacción de servicio. */
public interface RepositorioReservas {

    /** Las reservas de ese pedido (hay a lo más una), sin tomar candados. */
    List<Reserva> buscarDelPedido(UUID pedidoId);

    /**
     * La reserva con TODOS sus renglones, tomando el candado de las filas en orden fijo por identificador. Es lo primero que
     * hacen consumir y liberar: ninguna otra transacción cambia su estado mientras esta no termine.
     */
    Optional<Reserva> buscarBloqueando(UUID reservaId);

    /** Guarda la reserva nueva (todos sus renglones, estado {@code ACTIVA}). */
    void guardarNueva(Reserva reserva);

    /** Guarda el nuevo estado de la reserva en todos sus renglones (lo único que puede cambiar). */
    void cambiarEstado(Reserva reserva);

    /** Hasta {@code maximo} reservas {@code ACTIVA} cuya hora ya pasó, las más viejas primero, sin tomar candados. */
    List<UUID> vencidas(Instant ahora, int maximo);

    /**
     * De esas reservas, las que esta transacción puede liberar AHORA: les toma el candado saltándose las que otra instancia o
     * otra llamada ya tiene tomadas ({@code SKIP LOCKED}), y devuelve solo las que quedaron completas, {@code ACTIVA} y vencidas.
     */
    List<Reserva> bloquearVencidas(Collection<UUID> reservaIds, Instant ahora);
}
