package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.util.List;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.NegocioRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ResumenesDeNegocioRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.SolicitudDeNegocioRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.ActorDelToken;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeNegocio;
import mx.rutaluvianos.catalogo.application.dto.TramoSolicitado;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarNegociosDelDueno;
import mx.rutaluvianos.catalogo.application.port.entrada.CrearNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.EditarNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.SolicitarRevisionDeNegocio;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;

/**
 * Los negocios de quien llama (docs/84 §5.2). El dueño sale SIEMPRE del {@code sub} del token, nunca del cuerpo; el estado
 * solo cambia por {@code /solicitud} (y por el admin). No hay {@code DELETE}.
 */
@RestController
@RequestMapping("/v1/negocios")
public class NegocioControlador {

    private final CrearNegocio crear;
    private final EditarNegocio editar;
    private final SolicitarRevisionDeNegocio solicitar;
    private final ConsultarNegociosDelDueno consultar;
    private final ResolvedorDeIp resolvedorDeIp;

    public NegocioControlador(CrearNegocio crear, EditarNegocio editar, SolicitarRevisionDeNegocio solicitar,
            ConsultarNegociosDelDueno consultar, ResolvedorDeIp resolvedorDeIp) {
        this.crear = crear;
        this.editar = editar;
        this.solicitar = solicitar;
        this.consultar = consultar;
        this.resolvedorDeIp = resolvedorDeIp;
    }

    @PostMapping
    public ResponseEntity<NegocioRespuesta> crear(@AuthenticationPrincipal Jwt token,
            @RequestBody SolicitudDeNegocioRest cuerpo, HttpServletRequest peticion) {
        var creado = crear.ejecutar(contexto(token, peticion), datos(cuerpo));
        return ResponseEntity.status(HttpStatus.CREATED).body(NegocioRespuesta.de(creado, false));
    }

    @GetMapping
    public ResumenesDeNegocioRespuesta mios(@AuthenticationPrincipal Jwt token, HttpServletRequest peticion) {
        return new ResumenesDeNegocioRespuesta(consultar.listar(contexto(token, peticion)).stream()
                .map(r -> new ResumenesDeNegocioRespuesta.Resumen(r.id(), r.nombreComercial(), r.estado().name(),
                        r.motivoRechazo(), r.motivoSuspension(), r.version(), r.creadoEn()))
                .toList());
    }

    @PutMapping("/{negocioId}")
    public NegocioRespuesta editar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @RequestBody SolicitudDeNegocioRest cuerpo, HttpServletRequest peticion) {
        return NegocioRespuesta.de(editar.ejecutar(contexto(token, peticion), negocioId, datos(cuerpo), cuerpo.version()),
                false);
    }

    @PostMapping("/{negocioId}/solicitud")
    public NegocioRespuesta solicitarRevision(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            HttpServletRequest peticion) {
        return NegocioRespuesta.de(solicitar.ejecutar(contexto(token, peticion), negocioId), false);
    }

    @GetMapping("/{negocioId}/solicitud")
    public NegocioRespuesta solicitud(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            HttpServletRequest peticion) {
        return NegocioRespuesta.de(consultar.solicitud(contexto(token, peticion), negocioId), false);
    }

    private static DatosDeNegocio datos(SolicitudDeNegocioRest c) {
        List<TramoSolicitado> horario = c.horario() == null ? null : c.horario().stream()
                .map(t -> t == null ? new TramoSolicitado(null, null, null) : new TramoSolicitado(t.dia(), t.abre(), t.cierra()))
                .toList();
        return new DatosDeNegocio(c.nombreComercial(), c.descripcion(), c.telefono(), c.categoriaPrincipalId(),
                c.municipioId(), c.direccion(), c.lat(), c.lng(), c.zonaId(), horario);
    }

    private ContextoDeLlamada contexto(Jwt token, HttpServletRequest peticion) {
        return new ContextoDeLlamada(ActorDelToken.de(token), OrigenDeAuditoria.WEB,
                resolvedorDeIp.ipParaAuditoria(peticion), peticion.getHeader(HttpHeaders.USER_AGENT));
    }
}
