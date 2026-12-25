package mx.rutaluvianos.catalogo.domain.politica;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.ArticuloNoDisponible;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.error.StockInsuficiente;
import mx.rutaluvianos.catalogo.domain.instantanea.ArticuloParaReservar;
import mx.rutaluvianos.catalogo.domain.valor.Cantidad;
import mx.rutaluvianos.catalogo.domain.valor.LimitesDeReserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonSolicitado;

/**
 * Las reglas puras de reservar (docs/84 R8; docs/94 RV2, RV3, RV8, RV9): qué solicitud es válida, cuánto dura la reserva y cuándo
 * un artículo se puede apartar. Los errores no repiten lo recibido (ni el valor ni el id): son textos fijos.
 */
public final class PoliticaDeReservas {

    private PoliticaDeReservas() {
    }

    /** El pedido es obligatorio (un UUID mal escrito ya lo rechazó la lectura del cuerpo). */
    public static UUID exigirPedido(UUID pedidoId) {
        if (pedidoId == null) {
            throw new SolicitudDeCatalogoInvalida("Falta el pedido");
        }
        return pedidoId;
    }

    /**
     * Los renglones válidos: de 1 al máximo configurado, sin artículo repetido, cada cantidad un entero de 1 al tope. Una
     * cantidad decimal, cero, negativa o enorme es 400. Se devuelven ordenados por artículo (solo para que el resultado sea
     * estable; el orden de los candados lo decide la consulta de la base, no esta lista).
     */
    public static List<RenglonDeReserva> renglones(List<RenglonSolicitado> pedidos, LimitesDeReserva limites) {
        if (pedidos == null || pedidos.isEmpty()) {
            throw new SolicitudDeCatalogoInvalida("La reserva necesita al menos un artículo");
        }
        if (pedidos.size() > limites.maxRenglones()) {
            throw new SolicitudDeCatalogoInvalida("La reserva trae demasiados artículos");
        }
        List<RenglonDeReserva> renglones = new ArrayList<>();
        Set<UUID> vistos = new HashSet<>();
        for (RenglonSolicitado pedido : pedidos) {
            if (pedido == null || pedido.articuloId() == null) {
                throw new SolicitudDeCatalogoInvalida("Falta el artículo de un renglón");
            }
            int cantidad = Cantidad.entera(pedido.cantidad(), "la cantidad");
            if (cantidad < 1) {
                throw new SolicitudDeCatalogoInvalida("La cantidad debe ser mayor a 0");
            }
            if (cantidad > limites.maxCantidad()) {
                throw new SolicitudDeCatalogoInvalida("La cantidad pasa del tope permitido");
            }
            if (!vistos.add(pedido.articuloId())) {
                throw new SolicitudDeCatalogoInvalida("Un artículo no puede repetirse en la misma reserva");
            }
            renglones.add(new RenglonDeReserva(pedido.articuloId(), cantidad));
        }
        renglones.sort(Comparator.comparing(RenglonDeReserva::articuloId));
        return List.copyOf(renglones);
    }

    /** Cuánto dura la reserva: la de siempre si no se pide nada; con {@code minutos}, de 1 hasta el tope configurado. */
    public static Duration vigencia(BigDecimal minutosPedidos, LimitesDeReserva limites) {
        if (minutosPedidos == null) {
            return limites.vigenciaPorDefecto();
        }
        long tope = limites.vigenciaMaxima().toMinutes();
        long minutos;
        try {
            minutos = Cantidad.entera(minutosPedidos, "los minutos");
        } catch (SolicitudDeCatalogoInvalida invalida) {
            throw new SolicitudDeCatalogoInvalida("Los minutos de la reserva van de 1 a %d".formatted(tope));
        }
        if (minutos < 1 || minutos > tope) {
            throw new SolicitudDeCatalogoInvalida("Los minutos de la reserva van de 1 a %d".formatted(tope));
        }
        return Duration.ofMinutes(minutos);
    }

    /** Una reserva es de UN negocio (decisión 5 de docs/94): artículos de dos negocios son 400. Devuelve ese negocio. */
    public static UUID unSoloNegocio(Collection<ArticuloParaReservar> articulos) {
        Set<UUID> negocios = new HashSet<>();
        articulos.forEach(a -> negocios.add(a.negocioId()));
        if (negocios.size() != 1) {
            throw new SolicitudDeCatalogoInvalida("Una reserva solo puede ser de artículos de un mismo negocio");
        }
        return negocios.iterator().next();
    }

    /**
     * Se puede apartar {@code cantidad} de este artículo si se vende (negocio y producto {@code ACTIVO}, RV8) y alcanza lo
     * DISPONIBLE, que es {@code stock − reservado} y no solo {@code stock} (RV3).
     */
    public static void exigirQueSePuedeApartar(ArticuloParaReservar articulo, int cantidad) {
        if (!articulo.seVende()) {
            throw new ArticuloNoDisponible();
        }
        if (articulo.disponible() < cantidad) {
            throw new StockInsuficiente(articulo.id());
        }
    }
}
