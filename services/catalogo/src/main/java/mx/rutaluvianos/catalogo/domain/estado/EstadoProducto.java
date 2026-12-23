package mx.rutaluvianos.catalogo.domain.estado;

/**
 * Estados del producto (docs/84 §4.2). Un producto nunca se borra: se pausa. {@code AGOTADO} lo calcula el sistema según el
 * stock de sus artículos; el negocio nunca lo marca.
 *
 * <p>Los pasos permitidos son los mismos que vigila la base con su disparador:
 * {@code BORRADOR → ACTIVO} (publicar), {@code ACTIVO → PAUSADO} (pausar), {@code PAUSADO → ACTIVO} (reactivar),
 * {@code ACTIVO ↔ AGOTADO} y {@code PAUSADO → AGOTADO} (el sistema, por el stock) y {@code AGOTADO → PAUSADO} (pausar).
 * Nada vuelve a {@code BORRADOR}.</p>
 */
public enum EstadoProducto {
    BORRADOR,
    ACTIVO,
    PAUSADO,
    AGOTADO;

    /** {@code true} si el producto puede pasar de este estado a {@code otro}. */
    public boolean puedePasarA(EstadoProducto otro) {
        return switch (this) {
            case BORRADOR -> otro == ACTIVO;
            case ACTIVO -> otro == PAUSADO || otro == AGOTADO;
            case PAUSADO -> otro == ACTIVO || otro == AGOTADO;
            case AGOTADO -> otro == ACTIVO || otro == PAUSADO;
        };
    }

    /** {@code true} si ya se publicó alguna vez y no está pausado: es el que el sistema mueve entre ACTIVO y AGOTADO. */
    public boolean esPublicado() {
        return this == ACTIVO || this == AGOTADO;
    }
}
