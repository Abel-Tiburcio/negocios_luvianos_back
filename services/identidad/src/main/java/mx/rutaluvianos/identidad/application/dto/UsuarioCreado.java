package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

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
        return "UsuarioCreado[id=%s, estado=%s, correo=%s, telefono=%s]"
                .formatted(id, estado, Enmascarador.correo(correo == null ? null : correo.valor()),
                        Enmascarador.telefono(telefono == null ? null : telefono.valor()));
    }
}
