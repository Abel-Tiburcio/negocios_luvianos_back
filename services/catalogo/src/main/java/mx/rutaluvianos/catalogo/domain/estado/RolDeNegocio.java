package mx.rutaluvianos.catalogo.domain.estado;

import java.util.Optional;

/**
 * Roles de negocio que viajan en el claim {@code rol} del token (docs/70 §0): {@code dueno:<negocioId>},
 * {@code encargado:<negocioId>} y {@code empleado:<negocioId>}. Los de plataforma ({@code admin}, ...)
 * no llevan negocio y no dan acceso a las rutas de un negocio.
 */
public enum RolDeNegocio {
    DUENO("dueno"),
    ENCARGADO("encargado"),
    EMPLEADO("empleado");

    private final String codigo;

    RolDeNegocio(String codigo) {
        this.codigo = codigo;
    }

    /** Texto estable con el que viaja en el token. */
    public String codigo() {
        return codigo;
    }

    /** El rol que tiene ese código exacto (sin cambiar mayúsculas), o vacío si no es de negocio. */
    public static Optional<RolDeNegocio> deCodigo(String codigo) {
        for (RolDeNegocio rol : values()) {
            if (rol.codigo.equals(codigo)) {
                return Optional.of(rol);
            }
        }
        return Optional.empty();
    }
}
