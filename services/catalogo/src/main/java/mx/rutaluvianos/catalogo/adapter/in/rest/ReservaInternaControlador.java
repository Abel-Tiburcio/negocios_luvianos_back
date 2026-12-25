package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ArticuloInternoRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ReservaRespuesta;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;
import mx.rutaluvianos.catalogo.application.dto.ResultadoDeReserva;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsumirReserva;
import mx.rutaluvianos.catalogo.application.port.entrada.LeerArticuloInterno;
import mx.rutaluvianos.catalogo.application.port.entrada.LiberarReserva;
import mx.rutaluvianos.catalogo.application.port.entrada.ReservarStock;
import mx.rutaluvianos.catalogo.domain.error.ArticuloNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.ReservaNoEncontrada;

/**
 * Las llamadas ENTRE SERVICIOS de `catalogo` (docs/84 §5.4; docs/94): reservar, consumir, liberar y leer un artículo. Viven bajo
 * {@code /interno}, fuera de {@code /v1}: el gateway no las publica y la cadena de seguridad exige un token de servicio
 * ({@code tipo=servicio}, audiencia de `catalogo`) de un servicio autorizado para esa ruta. El servicio que llama sale del
 * {@code sub} del token, nunca del cuerpo. Un identificador de la ruta mal escrito es 404, igual que uno que no existe.
 */
@RestController
@RequestMapping("/interno")
public class ReservaInternaControlador {

    private static final Pattern UUID_CANONICO = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private final ReservarStock reservar;
    private final ConsumirReserva consumir;
    private final LiberarReserva liberar;
    private final LeerArticuloInterno leerArticulo;
    private final ResolvedorDeIp resolvedorDeIp;
    private final ObjectMapper json;

    public ReservaInternaControlador(ReservarStock reservar, ConsumirReserva consumir, LiberarReserva liberar,
            LeerArticuloInterno leerArticulo, ResolvedorDeIp resolvedorDeIp, ObjectMapper json) {
        this.reservar = reservar;
        this.consumir = consumir;
        this.liberar = liberar;
        this.leerArticulo = leerArticulo;
        this.resolvedorDeIp = resolvedorDeIp;
        this.json = json;
    }

    @PostMapping(path = "/reservas", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ReservaRespuesta> reservar(@AuthenticationPrincipal Jwt token, @RequestBody String cuerpo,
            HttpServletRequest peticion) {
        ResultadoDeReserva resultado = reservar.ejecutar(contexto(token, peticion), LectorEstrictoDeReserva.leer(cuerpo, json));
        return ResponseEntity.status(resultado.creada() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ReservaRespuesta.de(resultado.reserva()));
    }

    @PostMapping("/reservas/{id}/consumir")
    public ReservaRespuesta consumir(@AuthenticationPrincipal Jwt token, @PathVariable String id, HttpServletRequest peticion) {
        UUID reservaId = uuid(id).orElseThrow(ReservaNoEncontrada::new);
        return ReservaRespuesta.de(consumir.ejecutar(contexto(token, peticion), reservaId));
    }

    @PostMapping("/reservas/{id}/liberar")
    public ReservaRespuesta liberar(@AuthenticationPrincipal Jwt token, @PathVariable String id, HttpServletRequest peticion) {
        UUID reservaId = uuid(id).orElseThrow(ReservaNoEncontrada::new);
        return ReservaRespuesta.de(liberar.ejecutar(contexto(token, peticion), reservaId));
    }

    @GetMapping("/articulos/{id}")
    public ArticuloInternoRespuesta articulo(@AuthenticationPrincipal Jwt token, @PathVariable String id,
            HttpServletRequest peticion) {
        UUID articuloId = uuid(id).orElseThrow(ArticuloNoEncontrado::new);
        return ArticuloInternoRespuesta.de(leerArticulo.ejecutar(contexto(token, peticion), articuloId));
    }

    private ContextoDeServicio contexto(Jwt token, HttpServletRequest peticion) {
        return new ContextoDeServicio(token.getSubject(), resolvedorDeIp.ipParaAuditoria(peticion), peticion.getHeader("User-Agent"));
    }

    /** Un UUID en su forma canónica de 36 caracteres; {@code UUID.fromString} acepta formas raras como {@code 1-1-1-1-1}. */
    private static Optional<UUID> uuid(String texto) {
        if (texto == null || !UUID_CANONICO.matcher(texto).matches()) {
            return Optional.empty();
        }
        return Optional.of(UUID.fromString(texto));
    }
}
