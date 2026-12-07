package mx.rutaluvianos.identidad.adapter.in.rest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.PerfilRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.FiltroDeToken;
import mx.rutaluvianos.identidad.application.dto.Perfil;
import mx.rutaluvianos.identidad.application.port.entrada.ConsultarPerfil;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * {@code GET /v1/usuarios/yo} — el perfil de la propia cuenta (docs/59 seccion 3.7).
 *
 * <p><strong>Sin logica de negocio:</strong> toma el identificador que dejo el
 * {@link FiltroDeToken} despues de validar el Bearer, llama a {@link ConsultarPerfil} y traduce la
 * salida. No ve el token ni decide permisos.</p>
 *
 * <p>Si no hay sesion en la peticion (sin cabecera), responde 401 {@code SESION_INVALIDA} a traves
 * del manejador de errores. Un token inventado, vencido o revocado ni siquiera llega aqui: el
 * filtro lo rechaza con el mismo 401.</p>
 *
 * <p>El correo y el telefono salen <strong>completos</strong> porque es la propia cuenta; nunca
 * sale el hash, el motivo de bloqueo ni la calificacion interna.</p>
 */
@RestController
@RequestMapping("/v1/usuarios")
public class PerfilControlador {

    private final ConsultarPerfil consultarPerfil;

    public PerfilControlador(ConsultarPerfil consultarPerfil) {
        this.consultarPerfil = consultarPerfil;
    }

    @GetMapping("/yo")
    public PerfilRespuesta yo(HttpServletRequest peticion) {
        if (!(peticion.getAttribute(FiltroDeToken.ATRIBUTO_USUARIO) instanceof UsuarioId idUsuario)) {
            throw new SesionInvalida();
        }
        Perfil perfil = consultarPerfil.ejecutar(idUsuario);

        return new PerfilRespuesta(
                perfil.id().valor().toString(),
                perfil.nombre().nombre(),
                perfil.nombre().apellidos(),
                perfil.correo().valor(),
                perfil.telefono().valor(),
                perfil.estado().name(),
                perfil.nivelConfianza().orden(),
                perfil.correoVerificado(),
                perfil.telefonoVerificado(),
                perfil.fechaNacimiento(),
                perfil.aceptaMarketing(),
                perfil.creadoEn(),
                perfil.puedeComprar(),
                perfil.puedeVender());
    }
}
