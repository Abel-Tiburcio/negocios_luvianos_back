package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.NombrePersona;
import mx.rutaluvianos.identidad.domain.Telefono;
import mx.rutaluvianos.identidad.domain.UsuarioId;

/**
 * <p>Lo que devuelve {@code RegistrarUsuario}: los datos publicos de la cuenta recien creada
 * (docs/54 seccion 3, CU-01). Nunca incluye la contrasena ni su hash.</p>
 *
 * <p>En un log basta el id y el estado: el nombre no se imprime y el correo y el telefono van
 * enmascarados (docs/50 seccion 14).</p>
 */
public record UsuarioCreado(UsuarioId id,
                            EstadoUsuario estado,
                            Correo correo,
                            NombrePersona nombre,
                            Telefono telefono) {

    @Override
    public String toString() {
        return "UsuarioCreado[id=" + id + ", estado=" + estado
                + ", correo=" + Enmascarador.correo(correo == null ? null : correo.valor())
                + ", telefono=" + Enmascarador.telefono(telefono == null ? null : telefono.valor())
                + "]";
    }
}
