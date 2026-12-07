package mx.rutaluvianos.identidad.adapter.in.rest;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.SesionRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeInicio;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.IdentidadDelToken;
import mx.rutaluvianos.identidad.application.caso.CerrarSesion;
import mx.rutaluvianos.identidad.application.caso.IniciarSesion;
import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudInicio;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * {@code POST /v1/sesiones} y {@code DELETE /v1/sesiones/actual} (docs/59 secciones 3.5 y 3.6).
 *
 * <p><strong>Sin logica de negocio:</strong> valida el formato, traduce el JSON al DTO de
 * aplicacion, llama al caso de uso y traduce la salida. Quien entra, con que error y cuanto dura
 * la sesion lo deciden {@link IniciarSesion}, el dominio y la politica de intentos.</p>
 *
 * <p>La IP de origen se toma de la conexion ({@code getRemoteAddr}), no de una cabecera que el
 * cliente pueda inventar; se usa solo para contar intentos por correo + IP (docs/55 seccion 3).</p>
 *
 * <p><strong>Dos tokens desde la entrega 7b-1 (docs/70 §5):</strong> {@code token} es el JWT de
 * acceso y {@code tokenDeRefresco} el opaco que se guarda hasheado. El controlador solo los copia
 * del DTO de aplicacion; no los interpreta ni los registra.</p>
 *
 * <p><strong>Cerrar es idempotente:</strong> siempre responde 204, exista o no la sesion, porque
 * cerrar dos veces no es un fallo y la respuesta no debe revelar si el token era real
 * (docs/59 seccion 3.6). No cierra las demas sesiones de la persona. Desde 7b-1 la sesion sale del
 * claim {@code sid} del JWT ya autenticado, no de la cabecera (docs/70 §1).</p>
 */
@RestController
@RequestMapping("/v1/sesiones")
public class SesionControlador {

    private final IniciarSesion iniciarSesion;
    private final CerrarSesion cerrarSesion;

    public SesionControlador(IniciarSesion iniciarSesion, CerrarSesion cerrarSesion) {
        this.iniciarSesion = iniciarSesion;
        this.cerrarSesion = cerrarSesion;
    }

    @PostMapping
    public SesionRespuesta iniciar(@Valid @RequestBody SolicitudDeInicio solicitud,
            HttpServletRequest peticion) {
        SesionIniciada iniciada = iniciarSesion.ejecutar(new SolicitudInicio(
                solicitud.correo(),
                solicitud.contrasena(),
                solicitud.recordarme(),
                solicitud.dispositivo(),
                peticion.getRemoteAddr()));

        return new SesionRespuesta(
                iniciada.token(),
                iniciada.expiraEn(),
                iniciada.tokenDeRefresco(),
                iniciada.expiraRefresco(),
                iniciada.estado(),
                iniciada.puedeComprar(),
                iniciada.puedeVender(),
                iniciada.motivoSuspension().orElse(null));
    }

    /**
     * Cierra la sesión del token autenticado (docs/59 §3.6, docs/70 §1).
     *
     * <p>El {@code sid} sale del JWT que ya validó el resource server; aquí no se lee la cabecera ni
     * se busca ningún token en la base. Siempre responde 204: cerrar dos veces no es un fallo y la
     * respuesta no debe revelar si la sesión existía.</p>
     */
    @DeleteMapping("/actual")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cerrar(@AuthenticationPrincipal Jwt token) {
        if (token == null) {
            // No debería ocurrir (la ruta exige token), pero un 401 es mejor que un 500.
            throw new SesionInvalida();
        }
        cerrarSesion.ejecutar(IdentidadDelToken.sesionDe(token));
    }
}
