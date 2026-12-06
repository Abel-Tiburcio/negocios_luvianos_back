package mx.rutaluvianos.identidad.adapter.in.rest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.SesionRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeInicio;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.TokenBearer;
import mx.rutaluvianos.identidad.application.caso.CerrarSesion;
import mx.rutaluvianos.identidad.application.caso.IniciarSesion;
import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudInicio;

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
 * <p><strong>Cerrar es idempotente:</strong> siempre responde 204, exista o no la sesion, porque
 * cerrar dos veces no es un fallo y la respuesta no debe revelar si el token era real
 * (docs/59 seccion 3.6). No cierra las demas sesiones de la persona.</p>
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
                iniciada.estado(),
                iniciada.puedeComprar(),
                iniciada.puedeVender(),
                iniciada.motivoSuspension().orElse(null));
    }

    @DeleteMapping("/actual")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cerrar(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String cabecera) {
        // Sin cabecera o con una mal escrita tambien es 204: el caso de uso no revela nada.
        cerrarSesion.ejecutar(TokenBearer.de(cabecera));
    }
}
