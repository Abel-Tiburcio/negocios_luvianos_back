package mx.rutaluvianos.catalogo.application.caso;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.port.entrada.ListarProductosDelNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAcceso;

/**
 * Lista los productos del negocio. El permiso se comprueba primero; después la lectura corre con el
 * negocio activo fijado en la base (RLS) <em>y</em> filtrando por {@code negocio_id}.
 */
public final class ServicioListarProductosDelNegocio implements ListarProductosDelNegocio {

    private final Transaccion transaccion;
    private final RepositorioProductos productos;
    private final int maximo;

    public ServicioListarProductosDelNegocio(Transaccion transaccion, RepositorioProductos productos, int maximo) {
        this.transaccion = Objects.requireNonNull(transaccion);
        this.productos = Objects.requireNonNull(productos);
        if (maximo < 1) {
            throw new IllegalArgumentException("El maximo del listado debe ser al menos 1");
        }
        this.maximo = maximo;
    }

    @Override
    public List<Producto> ejecutar(ContextoDeLlamada contexto, UUID negocioId) {
        PoliticaDeAcceso.exigirLeer(contexto.actor(), negocioId);
        return transaccion.ejecutarEnNegocio(negocioId, () -> productos.listarDelNegocio(negocioId, maximo));
    }
}
