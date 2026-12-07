package mx.rutaluvianos.identidad.adapter.in.rest;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.PerfilRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.IdentidadDelToken;
import mx.rutaluvianos.identidad.application.dto.Perfil;
import mx.rutaluvianos.identidad.application.port.entrada.ConsultarPerfil;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * {@code GET /v1/usuarios/yo} — el perfil de la propia cuenta (docs/59 seccion 3.7).
 *
 * <p><strong>Sin logica de negocio:</strong> toma el identificador del <strong>token ya
 * autenticado</strong> (claim {@code sub}, docs/70 §3.1), llama a {@link ConsultarPerfil} y traduce
 * la salida. No ve la cabecera ni decide permisos: desde la entrega 7b-1 el Bearer lo valida
 * {@code oauth2ResourceServer().jwt()} antes de que la peticion llegue aqui.</p>
 *
 * <p>Un token ausente, vencido, con la firma cambiada o que no sea un JWT lo rechaza la cadena de
 * seguridad con 401 {@code SESION_INVALIDA} y el mismo cuerpo RFC 7807 (docs/70 §4); este metodo no
 * llega a ejecutarse.</p>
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
    public PerfilRespuesta yo(@AuthenticationPrincipal Jwt token) {
        if (token == null) {
            // La ruta exige token: si no hay principal, es una sesion invalida, no un 500.
            throw new SesionInvalida();
        }
        Perfil perfil = consultarPerfil.ejecutar(IdentidadDelToken.usuarioDe(token));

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
