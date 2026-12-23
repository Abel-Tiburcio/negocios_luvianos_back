package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.util.Locale;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.CategoriaAutorizadaRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.DecisionSobreNegocioRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.NegocioRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.NegociosRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.SolicitudDeCategoriaAutorizadaRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.ActorDelToken;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarNegocios;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.CategoriaAutorizada;

/**
 * Las decisiones del admin sobre los negocios (docs/84 §5.3). {@code /v1/admin/**} exige admin con segundo paso en la
 * cadena de seguridad y los casos de uso lo vuelven a exigir. No hay {@code DELETE}: un negocio no se borra, se suspende.
 */
@RestController
@RequestMapping("/v1/admin/negocios")
public class NegocioAdminControlador {

    private final AdministrarNegocios administrar;
    private final ResolvedorDeIp resolvedorDeIp;

    public NegocioAdminControlador(AdministrarNegocios administrar, ResolvedorDeIp resolvedorDeIp) {
        this.administrar = administrar;
        this.resolvedorDeIp = resolvedorDeIp;
    }

    @GetMapping
    public NegociosRespuesta listar(@AuthenticationPrincipal Jwt token, @RequestParam(required = false) String estado,
            HttpServletRequest peticion) {
        return new NegociosRespuesta(administrar.listar(contexto(token, peticion), estado(estado)).stream()
                .map(n -> NegocioRespuesta.de(n, true)).toList());
    }

    @PostMapping("/{negocioId}/aprobar")
    public NegocioRespuesta aprobar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @RequestBody(required = false) DecisionSobreNegocioRest cuerpo, HttpServletRequest peticion) {
        return NegocioRespuesta.de(administrar.aprobar(contexto(token, peticion), negocioId, version(cuerpo)), true);
    }

    @PostMapping("/{negocioId}/rechazar")
    public NegocioRespuesta rechazar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @RequestBody(required = false) DecisionSobreNegocioRest cuerpo, HttpServletRequest peticion) {
        return NegocioRespuesta.de(administrar.rechazar(contexto(token, peticion), negocioId, motivo(cuerpo),
                version(cuerpo)), true);
    }

    @PostMapping("/{negocioId}/suspender")
    public NegocioRespuesta suspender(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @RequestBody(required = false) DecisionSobreNegocioRest cuerpo, HttpServletRequest peticion) {
        return NegocioRespuesta.de(administrar.suspender(contexto(token, peticion), negocioId, motivo(cuerpo),
                version(cuerpo)), true);
    }

    @PostMapping("/{negocioId}/reactivar")
    public NegocioRespuesta reactivar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @RequestBody(required = false) DecisionSobreNegocioRest cuerpo, HttpServletRequest peticion) {
        return NegocioRespuesta.de(administrar.reactivar(contexto(token, peticion), negocioId, version(cuerpo)), true);
    }

    @PostMapping("/{negocioId}/categorias-autorizadas")
    public ResponseEntity<CategoriaAutorizadaRespuesta> autorizarCategoria(@AuthenticationPrincipal Jwt token,
            @PathVariable UUID negocioId, @RequestBody SolicitudDeCategoriaAutorizadaRest cuerpo,
            HttpServletRequest peticion) {
        CategoriaAutorizada a = administrar.autorizarCategoria(contexto(token, peticion), negocioId, cuerpo.categoriaId(),
                cuerpo.evidencia());
        return ResponseEntity.status(HttpStatus.CREATED).body(new CategoriaAutorizadaRespuesta(a.id(), a.negocioId(),
                a.categoriaId(), a.evidencia().texto(), a.autorizadoPor(), a.autorizadoEn()));
    }

    private static EstadoDeNegocio estado(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return EstadoDeNegocio.valueOf(texto.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new SolicitudDeCatalogoInvalida("El estado no es válido");
        }
    }

    private static String motivo(DecisionSobreNegocioRest cuerpo) {
        return cuerpo == null ? null : cuerpo.motivo();
    }

    private static Long version(DecisionSobreNegocioRest cuerpo) {
        return cuerpo == null ? null : cuerpo.version();
    }

    private ContextoDeLlamada contexto(Jwt token, HttpServletRequest peticion) {
        return new ContextoDeLlamada(ActorDelToken.de(token), OrigenDeAuditoria.WEB,
                resolvedorDeIp.ipParaAuditoria(peticion), peticion.getHeader(HttpHeaders.USER_AGENT));
    }
}
