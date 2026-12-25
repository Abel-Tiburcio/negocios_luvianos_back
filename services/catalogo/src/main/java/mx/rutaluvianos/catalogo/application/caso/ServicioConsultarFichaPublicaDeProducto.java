package mx.rutaluvianos.catalogo.application.caso;

import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.FichaPublicaDeProducto;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarFichaPublicaDeProducto;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioImagenes;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionPublica;
import mx.rutaluvianos.catalogo.domain.error.ProductoNoEncontrado;

/**
 * La ficha pública de un producto: sin sesión y sin negocio activo. Corre en la transacción pública: la base solo deja ver un
 * producto {@code ACTIVO} de un negocio {@code ACTIVO}, y con él sus artículos y sus fotos. Uno que no existe, uno en borrador,
 * pausado o agotado y uno de un negocio no aprobado dan el MISMO 404 (3 consultas).
 */
public final class ServicioConsultarFichaPublicaDeProducto implements ConsultarFichaPublicaDeProducto {

    private final TransaccionPublica transaccion;
    private final RepositorioProductos productos;
    private final RepositorioArticulos articulos;
    private final RepositorioImagenes imagenes;

    public ServicioConsultarFichaPublicaDeProducto(TransaccionPublica transaccion, RepositorioProductos productos,
            RepositorioArticulos articulos, RepositorioImagenes imagenes) {
        this.transaccion = Objects.requireNonNull(transaccion);
        this.productos = Objects.requireNonNull(productos);
        this.articulos = Objects.requireNonNull(articulos);
        this.imagenes = Objects.requireNonNull(imagenes);
    }

    @Override
    public FichaPublicaDeProducto ejecutar(UUID productoId) {
        return transaccion.ejecutarComoPublico(() -> {
            var producto = productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new);
            return new FichaPublicaDeProducto(producto, articulos.listarDeProducto(productoId),
                    imagenes.listarDeProducto(productoId));
        });
    }
}
