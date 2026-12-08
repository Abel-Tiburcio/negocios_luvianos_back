package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.time.Instant;

import mx.rutaluvianos.identidad.application.dto.RolAsignado;

/**
 * Un rol en la respuesta de los endpoints de roles (docs/69 §7).
 *
 * <p>{@code rol} viaja con su <strong>código</strong> ({@code dueno}, {@code encargado}), que es la
 * forma del catálogo y la que la app usa como llave; {@code ambito} dice si es de plataforma, de
 * negocio o global, y {@code negocioId} cuál es cuando aplica. {@code hasta} nulo = indefinido.</p>
 *
 * <p>Solo identificadores: ni nombre ni correo de la persona. La app ya sabe a quién corresponde el
 * {@code usuarioId} por la petición que hizo.</p>
 */
public record RolAsignadoRespuesta(String id,
                                   String usuarioId,
                                   String rol,
                                   String ambito,
                                   String negocioId,
                                   String estado,
                                   Instant desde,
                                   Instant hasta,
                                   String asignadoPor) {

    /** Traduce el DTO de aplicación al contrato HTTP; no decide nada. */
    public static RolAsignadoRespuesta de(RolAsignado rol) {
        return new RolAsignadoRespuesta(
                rol.id().valor().toString(),
                rol.usuarioId().valor().toString(),
                rol.rol().codigo(),
                rol.rol().ambito().name(),
                rol.negocioId() == null ? null : rol.negocioId().toString(),
                rol.estado().name(),
                rol.desde(),
                rol.hasta(),
                rol.asignadoPor() == null ? null : rol.asignadoPor().toString());
    }
}
