package mx.rutaluvianos.identidad.application.port.salida;

import java.util.Optional;

import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Puerto de salida para guardar y buscar usuarios (docs/50 seccion 5).
 * Lo implementa {@code adapter/out/persistencia}; el dominio no sabe que existe SQL.
 */
public interface RepositorioUsuarios {

    Optional<Usuario> buscarPorCorreo(Correo correo);

    Optional<Usuario> buscarPorTelefono(Telefono telefono);

    /** Consultar el perfil o cerrar sesion sin volver a buscar por correo (docs/55 seccion 4). */
    Optional<Usuario> buscarPorId(UsuarioId id);

    void guardar(Usuario usuario);

    boolean existeCorreo(Correo correo);

    boolean existeTelefono(Telefono telefono);
}
