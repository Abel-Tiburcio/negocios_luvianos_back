package mx.rutaluvianos.catalogo.application.dto;

import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;

/** Crear una categoría. {@code padreId} nulo = de nivel 1; {@code estado} nulo = {@code CERRADA} (lo más seguro). */
public record SolicitudDeCategoria(String nombre, UUID padreId, EstadoDeApertura estado) {
}
