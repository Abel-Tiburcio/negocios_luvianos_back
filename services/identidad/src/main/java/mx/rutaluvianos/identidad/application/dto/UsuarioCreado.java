package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.NombrePersona;
import mx.rutaluvianos.identidad.domain.Telefono;
import mx.rutaluvianos.identidad.domain.UsuarioId;

/**
 * Lo que devuelve {@code RegistrarUsuario}: los datos publicos de la cuenta recien creada
 * (docs/54 seccion 3, CU-01). Nunca incluye la contrasena ni su hash.
 */
public record UsuarioCreado(UsuarioId id,
                            EstadoUsuario estado,
                            Correo correo,
                            NombrePersona nombre,
                            Telefono telefono) {
}
