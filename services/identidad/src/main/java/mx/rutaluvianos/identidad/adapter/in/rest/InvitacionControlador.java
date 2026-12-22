package mx.rutaluvianos.identidad.adapter.in.rest;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.InvitacionAceptadaRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.InvitacionRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeAceptacionRest;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeAltaPorInvitacionRest;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeInvitacionRest;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.AutorizacionDeSegundoPaso;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.IdentidadDelToken;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAceptacionConSesion;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAltaPorInvitacion;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAnulacionDeInvitacion;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeInvitacion;
import mx.rutaluvianos.identidad.application.port.entrada.AceptarInvitacion;
import mx.rutaluvianos.identidad.application.port.entrada.AnularInvitacion;
import mx.rutaluvianos.identidad.application.port.entrada.InvitarPersona;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Invitación de empleados y de personal de plataforma (API 1.8.0; decisiones 218, 257 y 258; docs/83 §4).
 *
 * <table>
 *   <caption>Contrato</caption>
 *   <tr><th>Método y ruta</th><th>Quién</th><th>Qué hace</th></tr>
 *   <tr><td>{@code POST /v1/negocios/{negocioId}/invitaciones}</td><td>dueño de ESE negocio</td><td>201, manda el correo con el enlace</td></tr>
 *   <tr><td>{@code POST /v1/plataforma/personal/invitaciones}</td><td>admin (con segundo paso)</td><td>201, personal de plataforma</td></tr>
 *   <tr><td>{@code DELETE /v1/invitaciones/{id}}</td><td>dueño de ese negocio o admin</td><td>204, el enlace deja de valer</td></tr>
 *   <tr><td>{@code POST /v1/invitaciones/aceptar}</td><td>público (el enlace es la credencial)</td><td>201, crea la cuenta y el rol</td></tr>
 *   <tr><td>{@code POST /v1/usuarios/yo/invitaciones/aceptar}</td><td>quien tiene sesión</td><td>201, da el rol a su cuenta</td></tr>
 * </table>
 *
 * <p>Sin lógica de negocio: quién invita o acepta sale del {@code sub} del token ya validado, nunca del
 * cuerpo; el negocio, de la ruta. <strong>El enlace viaja en el cuerpo</strong> de las dos rutas de
 * aceptar (no en la URL) y no se registra aquí ni en ningún otro lado.</p>
 */
@RestController
@RequestMapping("/v1")
public class InvitacionControlador {

    private final InvitarPersona invitar;
    private final AnularInvitacion anular;
    private final AceptarInvitacion aceptar;
    private final ResolvedorDeIp resolvedorDeIp;

    public InvitacionControlador(InvitarPersona invitar, AnularInvitacion anular, AceptarInvitacion aceptar,
            ResolvedorDeIp resolvedorDeIp) {
        this.resolvedorDeIp = resolvedorDeIp;
        this.invitar = invitar;
        this.anular = anular;
        this.aceptar = aceptar;
    }

    /** El dueño invita a un encargado o empleado de SU negocio. */
    @PostMapping("/negocios/{negocioId}/invitaciones")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitacionRespuesta invitarAlNegocio(@AuthenticationPrincipal Jwt token,
            @PathVariable UUID negocioId, @Valid @RequestBody SolicitudDeInvitacionRest solicitud,
            HttpServletRequest peticion) {
        return invitarA(token, negocioId, solicitud, peticion);
    }

    /** El admin invita a operador, soporte o cobranza (no hay negocio: es la plataforma). */
    @PostMapping("/plataforma/personal/invitaciones")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitacionRespuesta invitarALaPlataforma(@AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudDeInvitacionRest solicitud, HttpServletRequest peticion) {
        return invitarA(token, null, solicitud, peticion);
    }

    /** Anula una pendiente; idempotente. */
    @DeleteMapping("/invitaciones/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void anular(@AuthenticationPrincipal Jwt token, @PathVariable UUID id,
            HttpServletRequest peticion) {
        anular.ejecutar(new SolicitudDeAnulacionDeInvitacion(usuarioDe(token), new InvitacionId(id),
                AutorizacionDeSegundoPaso.pasoElSegundoPaso(token), resolvedorDeIp.ipDe(peticion),
                peticion.getHeader(HttpHeaders.USER_AGENT)));
    }

    /** Acepta sin cuenta: ruta pública, el enlace es la credencial. */
    @PostMapping("/invitaciones/aceptar")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitacionAceptadaRespuesta aceptarSinCuenta(
            @Valid @RequestBody SolicitudDeAltaPorInvitacionRest solicitud, HttpServletRequest peticion) {
        return InvitacionAceptadaRespuesta.de(aceptar.crearCuentaYAceptar(new SolicitudDeAltaPorInvitacion(
                solicitud.token(), solicitud.nombre(), solicitud.apellidos(), solicitud.telefono(),
                solicitud.contrasena(), resolvedorDeIp.ipDe(peticion),
                peticion.getHeader(HttpHeaders.USER_AGENT))));
    }

    /** Acepta con la sesión de una cuenta que ya existe (decisión 258). */
    @PostMapping("/usuarios/yo/invitaciones/aceptar")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitacionAceptadaRespuesta aceptarConSesion(@AuthenticationPrincipal Jwt token,
            @Valid @RequestBody SolicitudDeAceptacionRest solicitud, HttpServletRequest peticion) {
        return InvitacionAceptadaRespuesta.de(aceptar.aceptarConSesion(new SolicitudDeAceptacionConSesion(
                usuarioDe(token), solicitud.token(), AutorizacionDeSegundoPaso.pasoElSegundoPaso(token),
                resolvedorDeIp.ipDe(peticion), peticion.getHeader(HttpHeaders.USER_AGENT))));
    }

    private InvitacionRespuesta invitarA(Jwt token, UUID negocioId, SolicitudDeInvitacionRest solicitud,
            HttpServletRequest peticion) {
        return InvitacionRespuesta.de(invitar.ejecutar(new SolicitudDeInvitacion(
                usuarioDe(token), solicitud.correo(), solicitud.rol(), negocioId,
                AutorizacionDeSegundoPaso.pasoElSegundoPaso(token), resolvedorDeIp.ipDe(peticion),
                peticion.getHeader(HttpHeaders.USER_AGENT))));
    }

    /** Sin principal no hay quién pide: es una sesión inválida, no un 500. */
    private static UsuarioId usuarioDe(Jwt token) {
        if (token == null) {
            throw new SesionInvalida();
        }
        return IdentidadDelToken.usuarioDe(token);
    }
}
