package mx.rutaluvianos.catalogo.domain.valor;

import java.util.Objects;
import java.util.UUID;

/** Un artículo y cuántas unidades se apartan de él. La cantidad es un entero mayor a 0 (ya validado por la política). */
public record RenglonDeReserva(UUID articuloId, int cantidad) {

    public RenglonDeReserva {
        Objects.requireNonNull(articuloId, "El articulo es obligatorio");
        if (cantidad <= 0) {
            throw new IllegalArgumentException("La cantidad de un renglon es mayor a 0");
        }
    }
}
