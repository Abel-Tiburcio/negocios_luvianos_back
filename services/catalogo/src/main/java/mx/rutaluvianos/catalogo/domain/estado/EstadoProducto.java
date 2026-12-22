package mx.rutaluvianos.catalogo.domain.estado;

/** Estados del producto (docs/84 §4.2). Un producto nunca se borra: se pausa. */
public enum EstadoProducto {
    BORRADOR,
    ACTIVO,
    PAUSADO,
    AGOTADO
}
