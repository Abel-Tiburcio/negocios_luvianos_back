package mx.rutaluvianos.catalogo.application.caso;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContadorDelPlan;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.ListadoDeProductos;
import mx.rutaluvianos.catalogo.application.dto.ProductoConArticulos;
import mx.rutaluvianos.catalogo.application.port.entrada.ListarProductosDelNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAcceso;

/**
 * Lista los productos del negocio con sus artículos y el contador del plan. El permiso se comprueba primero; después la lectura
 * corre con el negocio activo fijado en la base (RLS) <em>y</em> filtrando por {@code negocio_id}. <strong>3 consultas</strong>
 * (productos, artículos de todos ellos, plan y contador), no una por producto.
 */
public final class ServicioListarProductosDelNegocio implements ListarProductosDelNegocio {

    private final Transaccion transaccion;
    private final RepositorioProductos productos;
    private final RepositorioArticulos articulos;
    private final RepositorioLimitesDePlan limites;
    private final int maximo;

    public ServicioListarProductosDelNegocio(Transaccion transaccion, RepositorioProductos productos,
            RepositorioArticulos articulos, RepositorioLimitesDePlan limites, int maximo) {
        this.transaccion = Objects.requireNonNull(transaccion);
        this.productos = Objects.requireNonNull(productos);
        this.articulos = Objects.requireNonNull(articulos);
        this.limites = Objects.requireNonNull(limites);
        if (maximo < 1) {
            throw new IllegalArgumentException("El maximo del listado debe ser al menos 1");
        }
        this.maximo = maximo;
    }

    @Override
    public ListadoDeProductos ejecutar(ContextoDeLlamada contexto, UUID negocioId) {
        PoliticaDeAcceso.exigirLeer(contexto.actor(), negocioId);
        return transaccion.ejecutarEnNegocio(negocioId, () -> {
            List<Producto> deLaPagina = productos.listarDelNegocio(negocioId, maximo);
            Map<UUID, List<Articulo>> porProducto = new HashMap<>();
            if (!deLaPagina.isEmpty()) {
                articulos.listarDeProductos(deLaPagina.stream().map(Producto::id).toList())
                        .forEach(a -> porProducto.computeIfAbsent(a.productoId(), k -> new ArrayList<>()).add(a));
            }
            List<ProductoConArticulos> filas = deLaPagina.stream()
                    .map(p -> ProductoConArticulos.sinValores(p, porProducto.getOrDefault(p.id(), List.of())))
                    .toList();
            ContadorDelPlan contador = limites.contador(negocioId);
            return new ListadoDeProductos(filas, contador);
        });
    }
}
