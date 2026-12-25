package mx.rutaluvianos.catalogo.domain.estado;

import java.util.Optional;

/**
 * Cómo se ordena la búsqueda pública (docs/93 B13). El texto de la petición se compara contra {@link #clave()} y nada más: cualquier
 * otro valor no es un orden. El desempate por id lo pone quien consulta, para que dos páginas nunca repitan ni salten un producto.
 */
public enum OrdenDeBusqueda {

    PRECIO_ASC("precio_asc"),
    PRECIO_DESC("precio_desc"),
    RECIENTE("reciente"),
    /** Exige texto de búsqueda: sin él no hay nada que medir. */
    RELEVANCIA("relevancia");

    private final String clave;

    OrdenDeBusqueda(String clave) {
        this.clave = clave;
    }

    public String clave() {
        return clave;
    }

    /** El orden que se escribe así (en minúsculas, exacto), o vacío. */
    public static Optional<OrdenDeBusqueda> desdeClave(String texto) {
        for (OrdenDeBusqueda orden : values()) {
            if (orden.clave.equals(texto)) {
                return Optional.of(orden);
            }
        }
        return Optional.empty();
    }
}
