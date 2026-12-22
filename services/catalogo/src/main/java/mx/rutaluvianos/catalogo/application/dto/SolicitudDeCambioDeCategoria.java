package mx.rutaluvianos.catalogo.application.dto;

import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;

/**
 * Cambiar una categoría. {@code nombre} o {@code estado} nulos = no se tocan. {@code version} es obligatoria: la
 * que la persona vio al cargar.
 */
public record SolicitudDeCambioDeCategoria(UUID categoriaId, String nombre, EstadoDeApertura estado, Long version) {
}
