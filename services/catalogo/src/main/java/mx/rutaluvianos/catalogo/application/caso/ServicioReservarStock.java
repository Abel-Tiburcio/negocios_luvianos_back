package mx.rutaluvianos.catalogo.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;
import mx.rutaluvianos.catalogo.application.dto.ResultadoDeReserva;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeReserva;
import mx.rutaluvianos.catalogo.application.port.entrada.ReservarStock;
import mx.rutaluvianos.catalogo.application.port.salida.CandadoDePedido;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.InventarioDeReservas;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioReservas;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeServicio;
import mx.rutaluvianos.catalogo.domain.error.ArticuloNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.ReservaEnConflicto;
import mx.rutaluvianos.catalogo.domain.error.ReservaLiberada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeReserva;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeReserva;
import mx.rutaluvianos.catalogo.domain.instantanea.ArticuloParaReservar;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeReservas;
import mx.rutaluvianos.catalogo.domain.valor.LimitesDeReserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;

/**
 * Reservar (docs/94 RV1 a RV9, RV25). Primero se valida lo que llega (400, sin tocar la base); luego, en UNA transacción de
 * servicio:
 *
 * <ol>
 *   <li>el candado del pedido: dos llamadas del mismo pedido no se cruzan (la segunda ve lo que hizo la primera);</li>
 *   <li>si el pedido ya tiene reserva: la misma llamada devuelve la misma reserva (RV4) y otra distinta es 409 (RV5);</li>
 *   <li>el candado de los artículos <strong>en orden fijo por identificador</strong> (lo hace el almacenamiento): evita el
 *       interbloqueo de dos pedidos con los mismos artículos en orden distinto (RV7) y serializa la última unidad (RV6);</li>
 *   <li>todo o nada: si un renglón no alcanza o no se vende, nada se aparta (RV2);</li>
 *   <li>las filas, lo apartado y la auditoría se confirman juntos o no se confirma nada (RV25).</li>
 * </ol>
 */
public final class ServicioReservarStock implements ReservarStock {

    private final TransaccionDeServicio transaccion;
    private final CandadoDePedido candado;
    private final RepositorioReservas reservas;
    private final InventarioDeReservas inventario;
    private final RegistroDeAuditoria auditoria;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final LimitesDeReserva limites;

    public ServicioReservarStock(TransaccionDeServicio transaccion, CandadoDePedido candado, RepositorioReservas reservas,
            InventarioDeReservas inventario, RegistroDeAuditoria auditoria, GeneradorId ids, Reloj reloj,
            LimitesDeReserva limites) {
        this.transaccion = Objects.requireNonNull(transaccion, "La transaccion es obligatoria");
        this.candado = Objects.requireNonNull(candado, "El candado del pedido es obligatorio");
        this.reservas = Objects.requireNonNull(reservas, "El repositorio de reservas es obligatorio");
        this.inventario = Objects.requireNonNull(inventario, "El inventario es obligatorio");
        this.auditoria = Objects.requireNonNull(auditoria, "La auditoria es obligatoria");
        this.ids = Objects.requireNonNull(ids, "El generador de ids es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.limites = Objects.requireNonNull(limites, "Los limites son obligatorios");
    }

    @Override
    public ResultadoDeReserva ejecutar(ContextoDeServicio contexto, SolicitudDeReserva solicitud) {
        UUID pedido = PoliticaDeReservas.exigirPedido(solicitud.pedidoId());
        List<RenglonDeReserva> renglones = PoliticaDeReservas.renglones(solicitud.renglones(), limites);
        Duration vigencia = PoliticaDeReservas.vigencia(solicitud.minutos(), limites);
        return transaccion.ejecutarComoServicio(() -> {
            candado.tomar(pedido);
            List<Reserva> existentes = reservas.buscarDelPedido(pedido);
            if (!existentes.isEmpty()) {
                return repetir(existentes.getFirst(), renglones, vigencia);
            }
            Instant ahora = reloj.ahora();
            List<ArticuloParaReservar> articulos = inventario.bloquearArticulos(renglones.stream().map(RenglonDeReserva::articuloId).toList());
            if (articulos.size() != renglones.size()) {
                throw new ArticuloNoEncontrado();
            }
            UUID negocio = PoliticaDeReservas.unSoloNegocio(articulos);
            Map<UUID, ArticuloParaReservar> porId = new HashMap<>();
            articulos.forEach(a -> porId.put(a.id(), a));
            for (RenglonDeReserva renglon : renglones) {
                PoliticaDeReservas.exigirQueSePuedeApartar(porId.get(renglon.articuloId()), renglon.cantidad());
            }
            Reserva reserva = Reserva.nueva(ids.nuevo(), pedido, negocio, contexto.servicio(), renglones, ahora, vigencia);
            reservas.guardarNueva(reserva);
            renglones.forEach(r -> inventario.apartar(r.articuloId(), r.cantidad(), ahora));
            auditoria.registrar(EventosDeReserva.reservada(
                    new EventosDeReserva.Llamada(contexto.servicio(), contexto.ip(), contexto.userAgent()), reserva, ahora));
            return new ResultadoDeReserva(reserva, true);
        });
    }

    /** El pedido ya tiene reserva: la misma solicitud devuelve esa reserva; otra distinta es un conflicto; una liberada, también. */
    private static ResultadoDeReserva repetir(Reserva existente, List<RenglonDeReserva> renglones, Duration vigencia) {
        if (!existente.esLaMismaSolicitud(renglones, vigencia)) {
            throw new ReservaEnConflicto();
        }
        if (existente.estado() == EstadoDeReserva.LIBERADA) {
            throw new ReservaLiberada();
        }
        return new ResultadoDeReserva(existente, false);
    }
}
