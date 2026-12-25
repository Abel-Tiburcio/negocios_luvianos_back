package mx.rutaluvianos.catalogo.application.caso;

import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ArticuloInterno;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;
import mx.rutaluvianos.catalogo.application.port.entrada.LeerArticuloInterno;
import mx.rutaluvianos.catalogo.application.port.salida.LectorDeArticulosInternos;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeServicio;
import mx.rutaluvianos.catalogo.domain.error.ArticuloNoEncontrado;

/** Lectura interna de un artículo (docs/94 RV20): una consulta, sin costo y sin tocar nada. */
public final class ServicioLeerArticuloInterno implements LeerArticuloInterno {

    private final TransaccionDeServicio transaccion;
    private final LectorDeArticulosInternos lector;

    public ServicioLeerArticuloInterno(TransaccionDeServicio transaccion, LectorDeArticulosInternos lector) {
        this.transaccion = Objects.requireNonNull(transaccion, "La transaccion es obligatoria");
        this.lector = Objects.requireNonNull(lector, "El lector es obligatorio");
    }

    @Override
    public ArticuloInterno ejecutar(ContextoDeServicio contexto, UUID articuloId) {
        return transaccion.ejecutarComoServicio(() -> lector.buscar(articuloId).orElseThrow(ArticuloNoEncontrado::new));
    }
}
