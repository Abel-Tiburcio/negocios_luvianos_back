package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.Perfil;
import mx.rutaluvianos.identidad.application.port.entrada.ConsultarPerfil;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.PermisosPorRol;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * Implementacion de {@link ConsultarPerfil}: lee la cuenta de la sesion y arma su perfil
 * (docs/59 seccion 3.7).
 *
 * <p>Coordina y traduce; <strong>no decide permisos</strong>: {@code puedeComprar} sale del agregado
 * {@link Usuario} y {@code puedeVender} de los roles vigentes que devuelve
 * {@link RepositorioRoles}. Tampoco conoce el token ni HTTP: el filtro ya valido el Bearer y entrego
 * el identificador.</p>
 *
 * <p><strong>Decisión 139 cerrada (entrega 7a):</strong> {@code puedeVender} era siempre {@code false}
 * porque no existía el repositorio de roles. Ahora se pregunta en cada consulta —la de hoy, sin caché:
 * si algún día es cuello de botella, se cachea por {@code sid}, docs/69 §10— y es {@code true} cuando
 * hay al menos una fila {@code ACTIVO} con rol de negocio dentro de su vigencia. Al revocar el rol
 * vuelve a {@code false} sin que nadie limpie nada, porque la consulta filtra por estado y fechas.</p>
 *
 * <p>Si la cuenta desaparecio entre la validacion de la sesion y esta lectura, responde
 * {@link SesionInvalida} (401): esa sesion ya no identifica a nadie.</p>
 */
public final class ServicioConsultarPerfil implements ConsultarPerfil {

    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final Reloj reloj;

    public ServicioConsultarPerfil(RepositorioUsuarios usuarios, RepositorioRoles roles, Reloj reloj) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
    }

    @Override
    public Perfil ejecutar(UsuarioId usuarioId) {
        Objects.requireNonNull(usuarioId, "El usuario de la sesión es obligatorio");
        Optional<Usuario> encontrado = usuarios.buscarPorId(usuarioId);
        Usuario usuario = encontrado.orElseThrow(SesionInvalida::new);

        Instant ahora = reloj.ahora();
        List<AsignacionDeRol> rolesVigentes = roles.vigentesDe(usuario.id(), ahora);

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
                usuario.puedeVender(
                        PermisosPorRol.hayRolDeNegocioVigente(rolesVigentes, ahora)));
    }
}
