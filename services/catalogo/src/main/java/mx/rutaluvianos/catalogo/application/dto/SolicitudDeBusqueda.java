package mx.rutaluvianos.catalogo.application.dto;

import java.util.List;

/**
 * Lo que llegó en la petición de búsqueda, tal cual (texto crudo, {@code null} si el parámetro no vino). Nada aquí está revisado:
 * el caso de uso lo revisa antes de tocar la base.
 */
public record SolicitudDeBusqueda(String texto, String categoria, List<String> atributos, String precioMin, String precioMax,
        String zona, String orden, String pagina, String tamano) {

    public SolicitudDeBusqueda {
        atributos = atributos == null ? List.of() : List.copyOf(atributos);
    }
}
