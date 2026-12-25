package mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ReservaStockFila;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeReserva;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;

/** De los renglones de la base a la reserva del dominio (y de vuelta): una reserva son todos los renglones con el mismo {@code reserva_id}. */
public final class MapeadorReserva {

    /** Agrupa los renglones por reserva, en el orden en que aparece cada una. Cada reserva trae sus renglones ordenados por artículo. */
    public List<Reserva> aDominio(List<ReservaStockFila> filas) {
        Map<UUID, List<ReservaStockFila>> grupos = new LinkedHashMap<>();
        for (ReservaStockFila fila : filas) {
            grupos.computeIfAbsent(fila.getReservaId(), id -> new ArrayList<>()).add(fila);
        }
        List<Reserva> reservas = new ArrayList<>();
        grupos.values().forEach(grupo -> reservas.add(aReserva(grupo)));
        return reservas;
    }

    private Reserva aReserva(List<ReservaStockFila> grupo) {
        ReservaStockFila primera = grupo.getFirst();
        List<RenglonDeReserva> renglones = grupo.stream()
                .map(f -> new RenglonDeReserva(f.getArticuloId(), f.getCantidad()))
                .sorted(Comparator.comparing(RenglonDeReserva::articuloId))
                .toList();
        return new Reserva(primera.getReservaId(), primera.getPedidoId(), primera.getNegocioId(), primera.getServicio(),
                EstadoDeReserva.valueOf(primera.getEstado()), primera.getCreadoEn(), primera.getExpiraEn(),
                primera.getActualizadoEn(), renglones);
    }

    /** Un renglón de la base por cada renglón de la reserva nueva; {@code idDelRenglon} da el identificador de cada uno. */
    public List<ReservaStockFila> aFilasNuevas(Reserva reserva, java.util.function.Supplier<UUID> idDelRenglon) {
        List<ReservaStockFila> filas = new ArrayList<>();
        for (RenglonDeReserva renglon : reserva.renglones()) {
            ReservaStockFila fila = new ReservaStockFila();
            fila.setId(idDelRenglon.get());
            fila.setReservaId(reserva.id());
            fila.setArticuloId(renglon.articuloId());
            fila.setNegocioId(reserva.negocioId());
            fila.setPedidoId(reserva.pedidoId());
            fila.setCantidad(renglon.cantidad());
            fila.setExpiraEn(reserva.expiraEn());
            fila.setEstado(reserva.estado().name());
            fila.setServicio(reserva.servicio());
            fila.setCreadoEn(reserva.creadaEn());
            fila.setActualizadoEn(reserva.actualizadaEn());
            filas.add(fila);
        }
        return filas;
    }
}
