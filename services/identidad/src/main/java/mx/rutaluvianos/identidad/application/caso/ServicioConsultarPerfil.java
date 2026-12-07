package mx.rutaluvianos.identidad.application.caso;

import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.Perfil;
import mx.rutaluvianos.identidad.application.port.entrada.ConsultarPerfil;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * Implementacion de {@link ConsultarPerfil}: lee la cuenta de la sesion y arma su perfil
 * (docs/59 seccion 3.7).
 *
 * <p>Coordina y traduce; <strong>no decide permisos</strong>: {@code puedeComprar} y
 * {@code puedeVender} salen del agregado {@link Usuario}. Tampoco conoce el token ni HTTP: el
 * filtro ya valido el Bearer y entrego el identificador.</p>
 *
 * <p>Si la cuenta desaparecio entre la validacion de la sesion y esta lectura, responde
 * {@link SesionInvalida} (401): esa sesion ya no identifica a nadie. {@code puedeVender} es hoy
 * siempre {@code false} porque los roles no existen (decision 139); el campo se deja en el
 * contrato para no romperlo despues.</p>
 */
public final class ServicioConsultarPerfil implements ConsultarPerfil {

    /** No hay todavia repositorio de roles: nadie tiene un rol aprobado (decision 139). */
    private static final boolean TIENE_ROL_DE_NEGOCIO_APROBADO = false;

    private final RepositorioUsuarios usuarios;

    public ServicioConsultarPerfil(RepositorioUsuarios usuarios) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
    }

    @Override
    public Perfil ejecutar(UsuarioId usuarioId) {
        Objects.requireNonNull(usuarioId, "El usuario de la sesión es obligatorio");
        Optional<Usuario> encontrado = usuarios.buscarPorId(usuarioId);
        Usuario usuario = encontrado.orElseThrow(SesionInvalida::new);

        return new Perfil(
                usuario.id(),
                usuario.nombre(),
                usuario.correo(),
                usuario.telefono(),
                usuario.estado(),
                usuario.nivelConfianza(),
                usuario.estaCorreoVerificado(),
                usuario.estaTelefonoConfirmado(),
                usuario.fechaNacimiento().orElse(null),
                usuario.aceptaMarketing(),
                usuario.creadoEn(),
                usuario.puedeComprar(),
                usuario.puedeVender(TIENE_ROL_DE_NEGOCIO_APROBADO));
    }
}
