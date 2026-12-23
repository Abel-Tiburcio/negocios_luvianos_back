package mx.rutaluvianos.catalogo.application.caso;

import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.ProductoConArticulos;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarProducto;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioValoresDeAtributo;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.soporte.LecturaDeProductos;
import mx.rutaluvianos.catalogo.domain.error.ProductoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAcceso;

/** Un producto del negocio con sus artículos y valores (3 consultas). El rol se comprueba antes de abrir la transacción. */
public final class ServicioConsultarProducto implements ConsultarProducto {

    private final Transaccion transaccion;
    private final RepositorioProductos productos;
    private final RepositorioArticulos articulos;
    private final RepositorioValoresDeAtributo valores;

    public ServicioConsultarProducto(Transaccion transaccion, RepositorioProductos productos, RepositorioArticulos articulos,
            RepositorioValoresDeAtributo valores) {
        this.transaccion = Objects.requireNonNull(transaccion);
        this.productos = Objects.requireNonNull(productos);
        this.articulos = Objects.requireNonNull(articulos);
        this.valores = Objects.requireNonNull(valores);
    }

    @Override
    public ProductoConArticulos ejecutar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId) {
        PoliticaDeAcceso.exigirLeer(contexto.actor(), negocioId);
        return transaccion.ejecutarEnNegocio(negocioId, () -> LecturaDeProductos.completo(articulos, valores,
                productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new)));
    }
}
