package mx.rutaluvianos.catalogo.application.dto;

import java.util.UUID;

/** Lo que hace falta para crear un producto en borrador. */
public record SolicitudDeProductoBorrador(UUID negocioId, String nombre, String descripcion) {
}
