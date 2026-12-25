package mx.rutaluvianos.catalogo.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsumirReserva;
import mx.rutaluvianos.catalogo.application.port.salida.InventarioDeReservas;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioReservas;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeServicio;
import mx.rutaluvianos.catalogo.domain.error.ReservaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeReserva;
import mx.rutaluvianos.catalogo.domain.instantanea.ArticuloParaReservar;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;

/**
 * Consumir (docs/94 RV11 a RV13, RV15, RV22, RV25). En una transacción de servicio, siempre en este orden (el mismo de liberar y
 * de la caducidad, para que no se interbloqueen): las filas de la reserva, los artículos y los productos, cada grupo en orden fijo
 * por identificador. La hora de {@code expira_en} manda sobre el reloj de la tarea de caducidad. Repetir la llamada sobre una
 * reserva ya consumida devuelve lo mismo y no descuenta otra vez. El estado del negocio no se mira: un pedido pagado se termina
 * aunque el negocio se suspenda.
 */
public final class ServicioConsumirReserva implements ConsumirReserva {

    private final TransaccionDeServicio transaccion;
    private final RepositorioReservas reservas;
    private final InventarioDeReservas inventario;
    private final RegistroDeAuditoria auditoria;
    private final Reloj reloj;

    public ServicioConsumirReserva(TransaccionDeServicio transaccion, RepositorioReservas reservas,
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
            Reserva consumida = actual.consumir(ahora);
            if (consumida.equals(actual)) {
                return actual;
            }
            List<ArticuloParaReservar> articulos = inventario.bloquearArticulos(
                    actual.renglones().stream().map(RenglonDeReserva::articuloId).toList());
            List<UUID> productos = articulos.stream().map(ArticuloParaReservar::productoId).distinct().toList();
            inventario.bloquearProductos(productos);
            consumida.renglones().forEach(r -> inventario.descontar(r.articuloId(), r.cantidad(), ahora));
            reservas.cambiarEstado(consumida);
            List<String> agotados = inventario.productosAgotados(productos).stream().map(UUID::toString).toList();
            auditoria.registrar(EventosDeReserva.consumida(
                    new EventosDeReserva.Llamada(contexto.servicio(), contexto.ip(), contexto.userAgent()), actual, consumida,
                    ahora, agotados));
            return consumida;
        });
    }
}
