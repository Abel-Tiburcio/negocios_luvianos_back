package mx.rutaluvianos.catalogo.application.dto;

import java.util.UUID;

/**
 * Cambiar un atributo. Los datos nulos no se tocan. {@code version} es obligatoria: la que la persona vio al cargar.
 */
public record SolicitudDeCambioDeAtributo(UUID categoriaId, UUID atributoId, String nombre, Boolean obligatorio,
        Boolean visibleEnFiltro, Long version) {
}
