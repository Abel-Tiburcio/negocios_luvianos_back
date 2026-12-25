package mx.rutaluvianos.catalogo.domain.modelo;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.ReservaConsumida;
import mx.rutaluvianos.catalogo.domain.error.ReservaLiberada;
import mx.rutaluvianos.catalogo.domain.error.ReservaVencida;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeReserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;

/**
 * Lo que {@code pedidos} aparta de UN negocio para UN pedido (docs/84 §5.4, docs/94). Todos los renglones comparten el
 * identificador y el estado: se consumen o se liberan juntos (todo o nada). Inmutable: cada paso devuelve otra reserva.
 *
 * <p><strong>La hora manda:</strong> una reserva ya no es vigente desde su {@code expiraEn} (esa hora exacta ya es vencida),
 * aunque la tarea de caducidad todavía no la haya liberado (RV11). Consumir y liberar son <strong>idempotentes</strong>: repetirlos
 * sobre una reserva que ya quedó así devuelve la misma reserva, sin cambiar nada (RV13 y RV16).</p>
 *
 * @param id        el identificador de la reserva (el de la llamada, no el de un renglón)
 * @param servicio  quién la pidió ({@code sub} del token de servicio)
 * @param renglones al menos uno, sin artículos repetidos
 */
public record Reserva(UUID id, UUID pedidoId, UUID negocioId, String servicio, EstadoDeReserva estado, Instant creadaEn,
        Instant expiraEn, Instant actualizadaEn, List<RenglonDeReserva> renglones) {

    public Reserva {
        Objects.requireNonNull(id, "La reserva necesita identificador");
        Objects.requireNonNull(pedidoId, "La reserva necesita pedido");
        Objects.requireNonNull(negocioId, "La reserva necesita negocio");
        Objects.requireNonNull(servicio, "La reserva necesita saber quien la pidio");
        Objects.requireNonNull(estado, "La reserva necesita estado");
        Objects.requireNonNull(creadaEn, "La reserva necesita fecha de creacion");
        Objects.requireNonNull(expiraEn, "La reserva necesita hora de vencimiento");
        Objects.requireNonNull(actualizadaEn, "La reserva necesita fecha de cambio");
        renglones = List.copyOf(Objects.requireNonNull(renglones, "La reserva necesita renglones"));
        if (renglones.isEmpty()) {
            throw new IllegalArgumentException("La reserva necesita al menos un renglon");
        }
        if (!expiraEn.isAfter(creadaEn)) {
            throw new IllegalArgumentException("La reserva vence despues de crearse");
        }
    }

    /** Una reserva nueva: {@code ACTIVA}, y vence {@code vigencia} después de {@code ahora}. */
    public static Reserva nueva(UUID id, UUID pedidoId, UUID negocioId, String servicio, List<RenglonDeReserva> renglones,
            Instant ahora, Duration vigencia) {
        // La base guarda microsegundos: se corta aquí para que lo que se devuelve al crear sea idéntico a lo que se lee después.
        Instant creada = ahora.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        return new Reserva(id, pedidoId, negocioId, servicio, EstadoDeReserva.ACTIVA, creada, creada.plus(vigencia), creada,
                renglones);
    }

    /** {@code true} desde la hora exacta de vencimiento. */
    public boolean estaVencida(Instant ahora) {
        return !ahora.isBefore(expiraEn);
    }

    /** Cuánto duró (o durará) desde que se creó: es el {@code minutos} que se pidió. */
    public Duration vigencia() {
        return Duration.between(creadaEn, expiraEn);
    }

    /**
     * {@code true} si pedir esto mismo otra vez es una repetición de la llamada (RV4): mismos artículos con las mismas
     * cantidades y la misma vigencia. Cualquier otra cosa con el mismo pedido es un conflicto (RV5).
     */
    public boolean esLaMismaSolicitud(List<RenglonDeReserva> pedidos, Duration vigenciaPedida) {
        return vigencia().equals(vigenciaPedida)
                && renglones.size() == pedidos.size()
                && renglones.containsAll(pedidos);
    }

    /**
     * Consume la reserva: el pedido se pagó. Solo una reserva {@code ACTIVA} y vigente (RV11); una {@code CONSUMIDA} se
     * devuelve igual (idempotente); una {@code LIBERADA} no se consume (RV15, el pedido decide qué hacer).
     */
    public Reserva consumir(Instant ahora) {
        return switch (estado) {
            case CONSUMIDA -> this;
            case LIBERADA -> throw new ReservaLiberada();
            case ACTIVA -> {
                if (estaVencida(ahora)) {
                    throw new ReservaVencida(expiraEn);
                }
                yield conEstado(EstadoDeReserva.CONSUMIDA, ahora);
            }
        };
    }

    /**
     * Libera la reserva (el pedido se canceló). Una {@code ACTIVA} (vigente o ya vencida) pasa a {@code LIBERADA}; una
     * {@code LIBERADA} se devuelve igual (idempotente); un pedido pagado no se destruye: una {@code CONSUMIDA} es 409 (RV14).
     */
    public Reserva liberar(Instant ahora) {
        return switch (estado) {
            case LIBERADA -> this;
            case CONSUMIDA -> throw new ReservaConsumida();
            case ACTIVA -> conEstado(EstadoDeReserva.LIBERADA, ahora);
        };
    }

    /** La caducidad: libera solo una reserva {@code ACTIVA} que ya venció; cualquier otra se devuelve igual. */
    public Reserva caducar(Instant ahora) {
        return estado == EstadoDeReserva.ACTIVA && estaVencida(ahora) ? conEstado(EstadoDeReserva.LIBERADA, ahora) : this;
    }

    private Reserva conEstado(EstadoDeReserva nuevo, Instant ahora) {
        if (!estado.puedePasarA(nuevo)) {
            throw new IllegalStateException("Transicion de reserva no permitida");
        }
        return new Reserva(id, pedidoId, negocioId, servicio, nuevo, creadaEn, expiraEn, ahora, renglones);
    }
}
