package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.util.List;

import mx.rutaluvianos.identidad.application.dto.RolAsignado;

/**
 * Respuesta de los dos {@code GET} de roles (docs/69 §7).
 *
 * <p>Envuelve la lista en {@code roles} en vez de devolver un array suelto: deja sitio para añadir
 * metadatos —paginación, docs/69 §10— sin romper el contrato, y hace que un cliente distinga «sin
 * roles» ({@code {"roles":[]}}) de una respuesta vacía por error.</p>
 */
public record RolesRespuesta(List<RolAsignadoRespuesta> roles) {

    /** Traduce la lista del caso de uso; nunca devuelve {@code null}. */
    public static RolesRespuesta de(List<RolAsignado> roles) {
        return new RolesRespuesta(roles.stream().map(RolAsignadoRespuesta::de).toList());
    }
}
