package mx.rutaluvianos.catalogo.application.caso;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;
import mx.rutaluvianos.catalogo.application.port.entrada.LiberarReserva;
import mx.rutaluvianos.catalogo.application.port.salida.InventarioDeReservas;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioReservas;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeServicio;
import mx.rutaluvianos.catalogo.domain.error.ReservaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeReserva;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;

/**
 * Liberar (docs/94 RV14, RV16, RV22, RV25). Mismo orden de candados que consumir (filas de la reserva y luego artículos). Una
 * reserva {@code CONSUMIDA} no se libera (409): un pedido pagado no se destruye. Repetir la llamada sobre una ya liberada devuelve
 * lo mismo y no vuelve a bajar lo apartado, así que {@code stock_reservado} nunca baja de 0.
 */
public final class ServicioLiberarReserva implements LiberarReserva {

    private final TransaccionDeServicio transaccion;
    private final RepositorioReservas reservas;
    private final InventarioDeReservas inventario;
    private final RegistroDeAuditoria auditoria;
    private final Reloj reloj;

    public ServicioLiberarReserva(TransaccionDeServicio transaccion, RepositorioReservas reservas,
            InventarioDeReservas inventario, RegistroDeAuditoria auditoria, Reloj reloj) {
        this.transaccion = Objects.requireNonNull(transaccion, "La transaccion es obligatoria");
        this.reservas = Objects.requireNonNull(reservas, "El repositorio de reservas es obligatorio");
        this.inventario = Objects.requireNonNull(inventario, "El inventario es obligatorio");
        this.auditoria = Objects.requireNonNull(auditoria, "La auditoria es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
    }

    @Override
    public Reserva ejecutar(ContextoDeServicio contexto, UUID reservaId) {
        return transaccion.ejecutarComoServicio(() -> {
            Reserva actual = reservas.buscarBloqueando(reservaId).orElseThrow(ReservaNoEncontrada::new);
            Instant ahora = reloj.ahora();
            Reserva liberada = actual.liberar(ahora);
            if (liberada.equals(actual)) {
                return actual;
            }
            inventario.bloquearArticulos(actual.renglones().stream().map(RenglonDeReserva::articuloId).toList());
            liberada.renglones().forEach(r -> inventario.soltar(r.articuloId(), r.cantidad(), ahora));
            reservas.cambiarEstado(liberada);
            auditoria.registrar(EventosDeReserva.liberada(
                    new EventosDeReserva.Llamada(contexto.servicio(), contexto.ip(), contexto.userAgent()), actual, liberada, ahora));
            return liberada;
        });
    }
}
