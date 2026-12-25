package mx.rutaluvianos.catalogo.domain.valor;

/**
 * Los topes de la búsqueda pública (docs/93 B8, B10, B14). Ningún número está en el código: salen de la configuración
 * ({@code rutaluvianos.busqueda.*}) y aquí solo se exige que tengan sentido, para que un valor mal puesto haga fallar el arranque.
 *
 * @param largoMaximoDelTexto   caracteres que admite {@code q} (más es 400)
 * @param terminosMaximos       palabras que admite {@code q}
 * @param atributosMaximos      filtros {@code atr} por petición
 * @param tamanoPorDefecto      productos por página si no se pide otro
 * @param tamanoMaximo          productos por página como mucho
 * @param filasAlcanzables      hasta qué posición se puede paginar ({@code pagina * tamano}); más es 400
 */
public record LimitesDeBusqueda(int largoMaximoDelTexto, int terminosMaximos, int atributosMaximos, int tamanoPorDefecto,
        int tamanoMaximo, int filasAlcanzables) {

    public LimitesDeBusqueda {
        if (largoMaximoDelTexto <= 0 || terminosMaximos <= 0 || atributosMaximos <= 0 || tamanoPorDefecto <= 0
                || tamanoMaximo <= 0 || filasAlcanzables <= 0) {
            throw new IllegalArgumentException("Los topes de la búsqueda tienen que ser mayores que cero");
        }
        if (tamanoPorDefecto > tamanoMaximo) {
            throw new IllegalArgumentException("El tamaño por defecto de la búsqueda no puede pasar del máximo");
        }
    }
}
