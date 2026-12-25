package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ArticuloInterno;

/** Puerto de salida de la lectura interna de un artículo. Exige la transacción de servicio. Nunca lee el costo. */
public interface LectorDeArticulosInternos {

    Optional<ArticuloInterno> buscar(UUID articuloId);
}
