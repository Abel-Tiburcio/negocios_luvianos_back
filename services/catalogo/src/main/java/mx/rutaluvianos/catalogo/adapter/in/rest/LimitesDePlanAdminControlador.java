package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.LimitesDePlanRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.LimitesDePlanRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.ActorDelToken;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.entrada.FijarLimitesDePlan;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;

/**
 * El admin fija los límites del plan de un negocio mientras {@code pagos} no exista (docs/84 K5). {@code /v1/admin/**} exige
 * admin con segundo paso en la cadena de seguridad y el caso de uso lo vuelve a exigir. La persona dueña no puede cambiar el de
 * su propio negocio.
 */
@RestController
@RequestMapping("/v1/admin/negocios/{negocioId}/limites-de-plan")
public class LimitesDePlanAdminControlador {

    private final FijarLimitesDePlan fijar;
    private final ResolvedorDeIp resolvedorDeIp;

    public LimitesDePlanAdminControlador(FijarLimitesDePlan fijar, ResolvedorDeIp resolvedorDeIp) {
        this.fijar = fijar;
        this.resolvedorDeIp = resolvedorDeIp;
    }

    @PutMapping
    public LimitesDePlanRespuesta fijar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @RequestBody Map<String, BigDecimal> crudo, HttpServletRequest peticion) {
        LimitesDePlanRest cuerpo = LimitesDePlanRest.de(crudo);
        ContextoDeLlamada contexto = new ContextoDeLlamada(ActorDelToken.de(token), OrigenDeAuditoria.WEB,
                resolvedorDeIp.ipParaAuditoria(peticion), peticion.getHeader(HttpHeaders.USER_AGENT));
        return LimitesDePlanRespuesta.de(fijar.ejecutar(contexto, negocioId, new SolicitudDeLimitesDePlan(
                cuerpo.maxProductos(), cuerpo.maxUnidades(), cuerpo.maxFotos(), cuerpo.maxZonas()), cuerpo.version()));
    }
}
