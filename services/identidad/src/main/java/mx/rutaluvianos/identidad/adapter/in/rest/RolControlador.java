package mx.rutaluvianos.identidad.adapter.in.rest;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.RolAsignadoRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.RolesRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeRol;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.AutorizacionDeSegundoPaso;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.IdentidadDelToken;
import mx.rutaluvianos.identidad.application.caso.AsignarRol;
import mx.rutaluvianos.identidad.application.caso.ConsultarRoles;
import mx.rutaluvianos.identidad.application.caso.RevocarRol;
import mx.rutaluvianos.identidad.application.dto.RolAsignado;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAsignacionDeRol;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Los cuatro endpoints de roles de la entrega 7a (docs/69 §7).
 *
 * <table>
 *   <caption>Contrato</caption>
 *   <tr><th>Método y ruta</th><th>Quién</th><th>Qué hace</th></tr>
 *   <tr><td>{@code GET /v1/usuarios/yo/roles}</td><td>el propio usuario</td><td>200 con sus roles vigentes</td></tr>
 *   <tr><td>{@code POST /v1/roles}</td><td>dueño del negocio o admin</td><td>201 con el rol creado</td></tr>
 *   <tr><td>{@code DELETE /v1/roles/{id}}</td><td>dueño del negocio o admin</td><td>204, deja {@code REVOCADO}</td></tr>
 *   <tr><td>{@code GET /v1/negocios/{negocioId}/roles}</td><td>dueño de ese negocio o admin</td><td>200 con quién tiene qué</td></tr>
 * </table>
 *
 * <p><strong>Sin lógica de negocio:</strong> el controlador toma <strong>quién pide</strong> del claim
 * {@code sub} del token ya validado —nunca del cuerpo, que cualquiera puede escribir—, traduce el JSON
 * y llama al caso de uso. Quién puede asignar, cuándo un rol es inválido y qué sesiones mueren al
 * revocar lo deciden {@link AsignarRol}, {@link RevocarRol} y {@link ConsultarRoles} con el dominio.</p>
 *
 * <p>Los errores salen como RFC 7807 por {@link ManejadorDeErrores}: 400 de ámbito o catálogo, 403
 * sin permiso, 409 de rol ya asignado o autoasignación, 404 si la cuenta no existe. Las cuatro rutas
 * exigen token: están fuera de la lista de rutas públicas de {@code ConfiguracionDeSeguridad} y un
 * Bearer ausente o vencido lo corta el resource server con 401 antes de llegar aquí.</p>
 */
@RestController
@RequestMapping("/v1")
public class RolControlador {

    private final ConsultarRoles consultarRoles;
    private final AsignarRol asignarRol;
    private final RevocarRol revocarRol;

    public RolControlador(ConsultarRoles consultarRoles,
                          AsignarRol asignarRol,
                          RevocarRol revocarRol) {
        this.consultarRoles = consultarRoles;
        this.asignarRol = asignarRol;
        this.revocarRol = revocarRol;
    }

    /** {@code GET /v1/usuarios/yo/roles}: lo que el token puede ejercer hoy, en cualquier ámbito. */
    @GetMapping("/usuarios/yo/roles")
    public RolesRespuesta mios(@AuthenticationPrincipal Jwt token) {
        List<RolAsignado> roles = consultarRoles.mios(usuarioDe(token));
        return RolesRespuesta.de(roles);
    }

    /**
     * {@code POST /v1/roles}: da un rol a la cuenta del correo.
     *
     * <p>201 con el rol creado —incluido su {@code id}, que es lo que se usa para revocarlo—. El
     * {@code solicitante} sale del token; {@code correo}, {@code rol} y {@code negocioId} del cuerpo.</p>
     */
    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    public RolAsignadoRespuesta asignar(@AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudDeRol solicitud) {
        RolAsignado creado = asignarRol.ejecutar(new SolicitudDeAsignacionDeRol(
                usuarioDe(token),
                solicitud.correo(),
                solicitud.rol(),
                solicitud.negocioId()),
                AutorizacionDeSegundoPaso.pasoElSegundoPaso(token));
        return RolAsignadoRespuesta.de(creado);
    }

    /**
     * {@code DELETE /v1/roles/{id}}: deja el rol {@code REVOCADO} y mata las sesiones del afectado.
     *
     * <p>204 sin cuerpo. Idempotente: repetir el borrado o pedir uno que no existe responde lo mismo,
     * así el endpoint no sirve para averiguar qué identificadores son reales.</p>
     */
    @DeleteMapping("/roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revocar(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        revocarRol.ejecutar(usuarioDe(token), new AsignacionDeRolId(id),
                AutorizacionDeSegundoPaso.pasoElSegundoPaso(token));
    }

    /** {@code GET /v1/negocios/{negocioId}/roles}: quién manda en ese negocio y desde cuándo. */
    @GetMapping("/negocios/{negocioId}/roles")
    public RolesRespuesta delNegocio(@AuthenticationPrincipal Jwt token,
            @PathVariable UUID negocioId) {
        List<RolAsignado> roles = consultarRoles.deUnNegocio(negocioId, usuarioDe(token));
        return RolesRespuesta.de(roles);
    }

    /** Sin principal no hay quién pide: es una sesión inválida, no un 500 (mismo criterio que el perfil). */
    private static UsuarioId usuarioDe(Jwt token) {
        if (token == null) {
            throw new SesionInvalida();
        }
        return IdentidadDelToken.usuarioDe(token);
    }
}
