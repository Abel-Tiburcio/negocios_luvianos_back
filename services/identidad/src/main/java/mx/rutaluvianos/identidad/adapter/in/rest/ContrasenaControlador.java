package mx.rutaluvianos.identidad.adapter.in.rest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeCambioDeContrasenaRest;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeCambioForzosoRest;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeRestablecimientoRest;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.AutorizacionDeSegundoPaso;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.IdentidadDelToken;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeCambioDeContrasena;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeCambioForzoso;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeRestablecimiento;
import mx.rutaluvianos.identidad.application.port.entrada.CambiarContrasena;
import mx.rutaluvianos.identidad.application.port.entrada.CompletarCambioDeContrasena;
import mx.rutaluvianos.identidad.application.port.entrada.RestablecerContrasena;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;

/**
 * Las tres rutas de la contraseña (docs/85, API 1.9.0). Sin lógica de negocio: valida el formato,
 * traduce al DTO de aplicación y responde 204.
 *
 * <ul>
 *   <li>{@code POST /v1/contrasena/restablecimiento}: pública, el código que llegó al correo es la
 *       credencial.</li>
 *   <li>{@code PUT /v1/usuarios/yo/contrasena}: con sesión. <strong>La persona sale del token</strong>
 *       ({@code sub}) y la sesión que se conserva del {@code sid}; ni el cuerpo ni la ruta pueden señalar a
 *       otra persona (W8).</li>
 *   <li>{@code POST /v1/sesiones/cambio-contrasena}: solo con el acceso intermedio de propósito
 *       {@code cambio-contrasena}; su cadena de seguridad no acepta otro.</li>
 * </ul>
 *
 * <p>La IP sale de {@link ResolvedorDeIp} (la de la conexión; {@code CF-Connecting-IP} solo con proxy
 * confiable) y solo se usa para auditoría y para contar fallos. Ni contraseñas ni códigos se registran.</p>
 */
@RestController
@RequestMapping("/v1")
@Validated
public class ContrasenaControlador {

    private final RestablecerContrasena restablecer;
    private final CambiarContrasena cambiar;
    private final CompletarCambioDeContrasena completarCambio;
    private final ResolvedorDeIp resolvedorDeIp;

    public ContrasenaControlador(RestablecerContrasena restablecer, CambiarContrasena cambiar,
            CompletarCambioDeContrasena completarCambio, ResolvedorDeIp resolvedorDeIp) {
        this.restablecer = restablecer;
        this.cambiar = cambiar;
        this.completarCambio = completarCambio;
        this.resolvedorDeIp = resolvedorDeIp;
    }

    @PostMapping("/contrasena/restablecimiento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restablecer(@Valid @RequestBody SolicitudDeRestablecimientoRest solicitud,
            HttpServletRequest peticion) {
        restablecer.ejecutar(new SolicitudDeRestablecimiento(
                solicitud.correo(),
                solicitud.codigo(),
                solicitud.nuevaContrasena(),
                resolvedorDeIp.ipDe(peticion),
                peticion.getHeader(HttpHeaders.USER_AGENT)));
    }

    @PutMapping("/usuarios/yo/contrasena")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cambiar(@AuthenticationPrincipal Jwt acceso,
            @Valid @RequestBody SolicitudDeCambioDeContrasenaRest solicitud, HttpServletRequest peticion) {
        if (acceso == null) {
            // La ruta exige token: si no hay principal, es una sesión inválida, no un 500.
            throw new SesionInvalida();
        }
        cambiar.ejecutar(new SolicitudDeCambioDeContrasena(
                IdentidadDelToken.usuarioDe(acceso),
                IdentidadDelToken.sesionDe(acceso),
                solicitud.actual(),
                solicitud.nueva(),
                AutorizacionDeSegundoPaso.pasoElSegundoPaso(acceso),
                resolvedorDeIp.ipDe(peticion),
                peticion.getHeader(HttpHeaders.USER_AGENT)));
    }

    @PostMapping("/sesiones/cambio-contrasena")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cambiarLaTemporal(@AuthenticationPrincipal Jwt intermedio,
            @Valid @RequestBody SolicitudDeCambioForzosoRest solicitud, HttpServletRequest peticion) {
        if (intermedio == null) {
            throw new SesionInvalida();
        }
        completarCambio.ejecutar(new SolicitudDeCambioForzoso(
                IdentidadDelToken.usuarioDe(intermedio),
                solicitud.nueva(),
                intermedio.getId(),
                intermedio.getExpiresAt(),
                resolvedorDeIp.ipDe(peticion),
                peticion.getHeader(HttpHeaders.USER_AGENT)));
    }
}
