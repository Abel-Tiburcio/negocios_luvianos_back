package mx.rutaluvianos.identidad.application.dobles;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Doble en memoria de {@link RepositorioUsuarios}: guarda por id y busca como lo haria la base. */
public final class RepositorioUsuariosEnMemoria implements RepositorioUsuarios {

    private final Map<UsuarioId, Usuario> porId = new LinkedHashMap<>();

    @Override
    public Optional<Usuario> buscarPorCorreo(Correo correo) {
        return porId.values().stream()
                .filter(usuario -> usuario.correo().mismoQue(correo))
                .findFirst();
    }

    @Override
    public Optional<Usuario> buscarPorTelefono(Telefono telefono) {
        return porId.values().stream()
                .filter(usuario -> usuario.telefono().mismoQue(telefono))
                .findFirst();
    }

    @Override
    public void guardar(Usuario usuario) {
        porId.put(usuario.id(), usuario);
    }

    @Override
    public boolean existeCorreo(Correo correo) {
        return buscarPorCorreo(correo).isPresent();
    }

    @Override
    public boolean existeTelefono(Telefono telefono) {
        return buscarPorTelefono(telefono).isPresent();
    }

    @Override
    public Optional<Usuario> buscarPorId(UsuarioId id) {
        return Optional.ofNullable(porId.get(id));
    }

    public int cuantos() {
        return porId.size();
    }
}
