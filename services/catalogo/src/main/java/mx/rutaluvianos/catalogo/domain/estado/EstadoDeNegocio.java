package mx.rutaluvianos.catalogo.domain.estado;

/**
 * El estado de un negocio (docs/84 §4.1): {@code BORRADOR → EN_REVISION → ACTIVO ⇄ SUSPENDIDO}, y dos vueltas:
 * el admin devuelve a {@code BORRADOR} al rechazar, y un cambio de domicilio o de categorías de un {@code ACTIVO}
 * lo manda de nuevo a {@code EN_REVISION} (decisión 262). Solo un negocio {@code ACTIVO} sale en la ficha pública.
 */
public enum EstadoDeNegocio {
    BORRADOR,
    EN_REVISION,
    ACTIVO,
    SUSPENDIDO;

    /** {@code true} si el estado puede pasar a {@code destino}. Quedarse en el mismo estado no es una transición. */
    public boolean puedePasarA(EstadoDeNegocio destino) {
        return switch (this) {
            case BORRADOR -> destino == EN_REVISION;
            case EN_REVISION -> destino == ACTIVO || destino == BORRADOR;
            case ACTIVO -> destino == SUSPENDIDO || destino == EN_REVISION;
            case SUSPENDIDO -> destino == ACTIVO;
        };
    }

    /** {@code true} si el negocio sale al público (ficha, búsqueda). */
    public boolean esPublico() {
        return this == ACTIVO;
    }
}
