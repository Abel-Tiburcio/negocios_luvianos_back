package mx.rutaluvianos.identidad.adapter.in.rest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

import org.springframework.http.ResponseEntity;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.bind.annotation.RequestHeader;
import jakarta.validation.Valid;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.CambioDeContrasenaRequeridoRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.DesafioDeSegundoPasoRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.RefrescoRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SesionRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeInicio;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeRefresco;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.IdentidadDelToken;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.application.caso.CerrarSesion;
import mx.rutaluvianos.identidad.application.caso.IniciarSesion;
import mx.rutaluvianos.identidad.application.dto.DesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.application.dto.ResultadoDeInicio;
import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SesionRefrescada;
import mx.rutaluvianos.identidad.application.dto.SolicitudInicio;
import mx.rutaluvianos.identidad.application.port.entrada.RefrescarSesion;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.estado.MetodoDeSegundoPaso;

/**
 * {@code POST /v1/sesiones} y {@code DELETE /v1/sesiones/actual} (docs/59 secciones 3.5 y 3.6).
 *
 * <p><strong>Sin logica de negocio:</strong> valida el formato, traduce el JSON al DTO de
 * aplicacion, llama al caso de uso y traduce la salida. Quien entra, con que error y cuanto dura
 * la sesion lo deciden {@link IniciarSesion}, el dominio y la politica de intentos.</p>
 *
 * <p>La IP de origen sale de {@link ResolvedorDeIp} (la de la conexion; {@code CF-Connecting-IP} solo con proxy confiable), no de una cabecera que el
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
    private final RefrescarSesion refrescarSesion;
    private final CerrarSesion cerrarSesion;
    private final JwtDecoder decodificadorDeCierre;
    private final ResolvedorDeIp resolvedorDeIp;

    private static final String PREFIJO_BEARER = "Bearer ";

    public SesionControlador(IniciarSesion iniciarSesion,
                             RefrescarSesion refrescarSesion,
                             CerrarSesion cerrarSesion,
                             @Qualifier("decodificadorDeCierre") JwtDecoder decodificadorDeCierre,
                             ResolvedorDeIp resolvedorDeIp) {
        this.resolvedorDeIp = resolvedorDeIp;
        this.iniciarSesion = iniciarSesion;
        this.refrescarSesion = refrescarSesion;
        this.cerrarSesion = cerrarSesion;
        this.decodificadorDeCierre = decodificadorDeCierre;
    }

    /**
     * Inicia sesión. Con la contraseña correcta puede pasar una de dos cosas: si el rol no exige segundo
     * paso, la {@link SesionRespuesta} de siempre; si lo exige (admin, operador, soporte, cobranza), un
     * {@link DesafioDeSegundoPasoRespuesta} con un acceso intermedio y <strong>sin</strong> acceso
     * completo (docs/83 S1, S3). Es compatible: quien no tiene esos roles no ve ningún cambio (S2).
     */
    @PostMapping
    public ResponseEntity<Object> iniciar(@Valid @RequestBody SolicitudDeInicio solicitud,
            HttpServletRequest peticion) {
        ResultadoDeInicio resultado = iniciarSesion.iniciar(new SolicitudInicio(
                solicitud.correo(),
                solicitud.contrasena(),
                solicitud.recordarme(),
                solicitud.dispositivo(),
                resolvedorDeIp.ipDe(peticion)));

        return switch (resultado) {
            case ResultadoDeInicio.Completo completo -> {
                SesionIniciada iniciada = completo.sesion();
                yield ResponseEntity.ok(new SesionRespuesta(
                        iniciada.token(),
                        iniciada.expiraEn(),
                        iniciada.tokenDeRefresco(),
                        iniciada.expiraRefresco(),
                        iniciada.estado(),
                        iniciada.puedeComprar(),
                        iniciada.puedeVender(),
                        iniciada.motivoSuspension().orElse(null)));
            }
            case ResultadoDeInicio.RequiereCambioDeContrasena cambio -> ResponseEntity.ok(
                    new CambioDeContrasenaRequeridoRespuesta(true, cambio.accesoIntermedio().valor(),
                            cambio.accesoIntermedio().expiraEn()));
            case ResultadoDeInicio.RequiereSegundoPaso exige -> {
                DesafioDeSegundoPaso desafio = exige.desafio();
                yield ResponseEntity.ok(new DesafioDeSegundoPasoRespuesta(
                        true,
                        desafio.accesoIntermedio().valor(),
                        desafio.accesoIntermedio().expiraEn(),
                        desafio.pendiente().name(),
                        desafio.metodo().map(MetodoDeSegundoPaso::codigo).orElse(null),
                        List.of(MetodoDeSegundoPaso.APP.codigo(), MetodoDeSegundoPaso.CORREO.codigo())));
            }
        };
    }

    /**
     * Renueva el acceso con el refresco y rota el refresco (docs/71 §2.2–§2.3).
     *
     * <p>Ruta publica: no exige {@code Authorization} (la cadena la deja pasar sin mirar la
     * cabecera, aunque llegue un Bearer viejo). Todo lo demas —existencia, vencimiento, reuso,
     * cuenta bloqueada y rotacion— lo decide {@link RefrescarSesion}. El controlador no interpreta
     * ni registra el token.</p>
     */
    @PostMapping("/refrescar")
    public RefrescoRespuesta refrescar(@Valid @RequestBody SolicitudDeRefresco solicitud) {
        SesionRefrescada refrescada = refrescarSesion.ejecutar(solicitud.tokenDeRefresco());
        return new RefrescoRespuesta(
                refrescada.token(),
                refrescada.expiraEn(),
                refrescada.tokenDeRefresco(),
                refrescada.expiraRefresco());
    }

    /**
     * Cierra la sesión del token autenticado (docs/59 §3.6, docs/70 §1).
     *
     * <p>El {@code sid} sale del JWT que ya validó el resource server; aquí no se lee la cabecera ni
     * se busca ningún token en la base. Siempre responde 204: cerrar dos veces no es un fallo y la
     * respuesta no debe revelar si la sesión existía. Desde la decisión 194, el caso de uso mete el
     * {@code sid} en la lista negra, así que este mismo acceso ya no sirve después.</p>
     */
    /**
     * Cerrar la sesión actual. <strong>Idempotente</strong> (docs/59 §3.6): siempre 204.
     *
     * <p>La ruta no exige token porque un cierre repetido —o con un token ya vencido— no es un error.
     * La firma <strong>sí</strong> se verifica (con el decodificador tolerante): así nadie revoca una
     * sesión ajena inventándose un {@code sid}. Si no hay cabecera o la firma no vale, no hay nada que
     * cerrar y también se responde 204.</p>
     */
    @DeleteMapping("/actual")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cerrar(@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String cabecera) {
        sesionQueSeCierra(cabecera).ifPresent(cerrarSesion::ejecutar);
    }

    private Optional<SesionId> sesionQueSeCierra(String cabecera) {
        // H1 (revision 7b-2): el esquema del Bearer no distingue mayusculas (RFC 6750 §2.1).
        // Con startsWith("Bearer ") un cliente que mandaba "bearer" recibia 204 SIN revocar: creia
        // haber cerrado sesion y el token seguia vivo.
        if (cabecera == null || !cabecera.regionMatches(true, 0, PREFIJO_BEARER, 0, PREFIJO_BEARER.length())) {
            return Optional.empty();
        }
        try {
            Jwt token = decodificadorDeCierre.decode(cabecera.substring(PREFIJO_BEARER.length()).trim());
            return Optional.of(IdentidadDelToken.sesionDe(token));
        } catch (JwtException firmaInvalida) {
            // No se distingue «token falso» de «sin token»: las dos cosas acaban en 204 sin efecto.
            return Optional.empty();
        }
    }
}
