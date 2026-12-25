package mx.rutaluvianos.catalogo.application.caso;

import java.util.Objects;

import mx.rutaluvianos.catalogo.application.port.entrada.LeerImagenPublica;
import mx.rutaluvianos.catalogo.application.port.salida.AlmacenDeImagenes;
import mx.rutaluvianos.catalogo.domain.error.ImagenNoEncontrada;
import mx.rutaluvianos.catalogo.domain.valor.RutaDeImagen;

/**
 * Entrega el archivo de una foto. Antes de tocar el almacenamiento la ruta tiene que tener EXACTAMENTE la forma que arma el
 * servidor ({@code <negocio>/<foto>_<tamaño>.webp}, con UUID en minúsculas): un {@code ..}, una barra de más, otra extensión o
 * un nombre inventado nunca llegan al disco. Lo que no existe y lo que no es válido dan el mismo 404.
 */
public final class ServicioLeerImagenPublica implements LeerImagenPublica {

    private final AlmacenDeImagenes almacen;

    public ServicioLeerImagenPublica(AlmacenDeImagenes almacen) {
        this.almacen = Objects.requireNonNull(almacen);
    }

    @Override
    public byte[] ejecutar(String negocio, String archivo) {
        String ruta = "%s/%s".formatted(negocio, archivo);
        if (!RutaDeImagen.esValida(ruta)) {
            throw new ImagenNoEncontrada();
        }
        return almacen.leer(ruta).orElseThrow(ImagenNoEncontrada::new);
    }
}
