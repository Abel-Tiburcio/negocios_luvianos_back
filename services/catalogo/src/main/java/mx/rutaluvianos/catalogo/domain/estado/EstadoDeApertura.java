package mx.rutaluvianos.catalogo.domain.estado;

/**
 * Qué tan abierta está una categoría (docs/05 §4 bis, docs/84 §3): {@code ABIERTA} se vende desde el día 1,
 * {@code CERRADA} necesita un permiso que el admin carga a un negocio, {@code PROHIBIDA} nunca se vende ni cambia.
 */
public enum EstadoDeApertura {
    ABIERTA,
    CERRADA,
    PROHIBIDA
}
