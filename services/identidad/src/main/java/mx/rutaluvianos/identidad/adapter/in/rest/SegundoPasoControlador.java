package mx.rutaluvianos.identidad.adapter.in.rest;

import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.CodigoAceptado;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.ConfiguracionDeAppRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SesionRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeSegundoPasoRest;
import mx.rutaluvianos.identidad.adapter.out.seguridad.EmisorDeTokensJwt;
import mx.rutaluvianos.identidad.application.dto.CodigoEnviado;
import mx.rutaluvianos.identidad.application.dto.ConfiguracionDeApp;
import mx.rutaluvianos.identidad.application.dto.ContextoDeSegundoPaso;
import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeSegundoPaso;
import mx.rutaluvianos.identidad.application.port.entrada.CompletarSegundoPaso;
import mx.rutaluvianos.identidad.application.port.entrada.ConfigurarSegundoPaso;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Rutas del segundo paso del personal de plataforma (docs/83 §3, decisiones 231 y 256).
 *
 * <p><strong>Solo las atiende el acceso intermedio</strong> ({@code ConfiguracionDeSeguridad}, cadena de
 * orden 0): el token que devuelve {@code POST /v1/sesiones} cuando la contraseña es correcta y el rol
 * exige segundo paso. Quién es la persona sale del {@code sub} de ese token, nunca del cuerpo (un
 * código de otra persona no sirve: S18).</p>
 *
 * <ul>
 *   <li>{@code POST /app}: empieza la configuración con app autenticadora. Devuelve el secreto y los 8
 *       códigos de recuperación <strong>una sola vez</strong> (S5).</li>
 *   <li>{@code POST /correo}: elige el código por correo (S16) y manda el primero.</li>
 *   <li>{@code POST /correo/reenvio}: manda otro, no antes de {@code espera-reenvio} (S19).</li>
 *   <li>{@code POST /verificacion}: escribe el código (app, correo o recuperación). Si es bueno, es lo
 *       único que emite la sesión completa, con la marca {@code amr} (S7, S21).</li>
 * </ul>
 *
 * <p>Sin lógica de negocio: valida formato, traduce y llama al caso de uso. No registra códigos ni tokens.</p>
 */
@RestController
@RequestMapping("/v1/sesiones/segundo-paso")
@Validated
public class SegundoPasoControlador {

    private final ConfigurarSegundoPaso configurar;
    private final CompletarSegundoPaso completar;
    private final ResolvedorDeIp resolvedorDeIp;

    public SegundoPasoControlador(ConfigurarSegundoPaso configurar, CompletarSegundoPaso completar,
            ResolvedorDeIp resolvedorDeIp) {
        this.resolvedorDeIp = resolvedorDeIp;
        this.configurar = configurar;
        this.completar = completar;
    }

    @PostMapping("/app")
    public ConfiguracionDeAppRespuesta configurarApp(@AuthenticationPrincipal Jwt acceso,
            HttpServletRequest peticion) {
        ConfiguracionDeApp configuracion = configurar.configurarApp(contexto(acceso, peticion));
        return new ConfiguracionDeAppRespuesta(configuracion.secreto(), configuracion.enlace(),
                configuracion.codigosDeRecuperacion());
    }

    @PostMapping("/correo")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public CodigoAceptado elegirCorreo(@AuthenticationPrincipal Jwt acceso, HttpServletRequest peticion) {
        CodigoEnviado enviado = configurar.elegirCorreo(contexto(acceso, peticion));
        return new CodigoAceptado(enviado.enviado(), enviado.canal());
    }

    @PostMapping("/correo/reenvio")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public CodigoAceptado reenviar(@AuthenticationPrincipal Jwt acceso, HttpServletRequest peticion) {
        CodigoEnviado enviado = configurar.reenviarCodigoPorCorreo(contexto(acceso, peticion));
        return new CodigoAceptado(enviado.enviado(), enviado.canal());
    }

    @PostMapping("/verificacion")
    public SesionRespuesta verificar(@AuthenticationPrincipal Jwt acceso,
            @Valid @RequestBody SolicitudDeSegundoPasoRest solicitud, HttpServletRequest peticion) {
        UsuarioId usuarioId = usuarioDe(acceso);
        Boolean recordarme = acceso.getClaim(EmisorDeTokensJwt.CLAIM_RECORDARME);
        SesionIniciada iniciada = completar.ejecutar(new SolicitudDeSegundoPaso(
                usuarioId,
                solicitud.codigo(),
                solicitud.codigoDeRecuperacion(),
                Boolean.TRUE.equals(recordarme),
                acceso.getClaimAsString(EmisorDeTokensJwt.CLAIM_DISPOSITIVO),
                resolvedorDeIp.ipDe(peticion),
                peticion.getHeader(HttpHeaders.USER_AGENT),
                acceso.getId(),
                acceso.getExpiresAt()));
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

    private ContextoDeSegundoPaso contexto(Jwt acceso, HttpServletRequest peticion) {
        return new ContextoDeSegundoPaso(usuarioDe(acceso), resolvedorDeIp.ipDe(peticion),
                peticion.getHeader(HttpHeaders.USER_AGENT));
    }

    private static UsuarioId usuarioDe(Jwt acceso) {
        try {
            return new UsuarioId(UUID.fromString(acceso.getSubject()));
        } catch (IllegalArgumentException | NullPointerException sinSujeto) {
            throw new SesionInvalida();
        }
    }
}
