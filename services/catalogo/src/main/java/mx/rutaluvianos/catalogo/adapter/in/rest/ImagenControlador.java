package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ImagenRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.ImagenesRespuesta;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.OrdenDeImagenesRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.dto.VersionRest;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.ActorDelToken;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarImagenes;
import mx.rutaluvianos.catalogo.domain.error.ImagenInvalida;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;

/**
 * Las fotos de un producto (docs/84 §5.2; docs/90). El negocio sale de la ruta y se contrasta con los roles del token: sin rol en
 * ese negocio es 403 con el mismo cuerpo exista o no. La foto llega como {@code multipart/form-data} en la parte {@code archivo};
 * <strong>el nombre del archivo y su {@code Content-Type} se ignoran</strong> (el formato se decide por los bytes y las rutas las
 * genera el servidor).
 */
@RestController
@RequestMapping("/v1/negocios/{negocioId}/productos/{productoId}/imagenes")
public class ImagenControlador {

    private final AdministrarImagenes imagenes;
    private final ResolvedorDeIp resolvedorDeIp;

    public ImagenControlador(AdministrarImagenes imagenes, ResolvedorDeIp resolvedorDeIp) {
        this.imagenes = imagenes;
        this.resolvedorDeIp = resolvedorDeIp;
    }

    @GetMapping
    public ImagenesRespuesta listar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, HttpServletRequest peticion) {
        return ImagenesRespuesta.de(imagenes.listar(contexto(token, peticion), negocioId, productoId));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImagenRespuesta> subir(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, @RequestPart("archivo") MultipartFile archivo, HttpServletRequest peticion) {
        byte[] contenido;
        try {
            contenido = archivo.getBytes();
        } catch (IOException e) {
            throw new ImagenInvalida("No se pudo leer el archivo enviado");
        }
        var creada = imagenes.subir(contexto(token, peticion), negocioId, productoId, contenido);
        return ResponseEntity.status(HttpStatus.CREATED).body(ImagenRespuesta.de(creada));
    }

    @DeleteMapping("/{imagenId}")
    public ImagenesRespuesta borrar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, @PathVariable UUID imagenId, HttpServletRequest peticion) {
        return ImagenesRespuesta.de(imagenes.borrar(contexto(token, peticion), negocioId, productoId, imagenId));
    }

    @PutMapping("/orden")
    public ImagenesRespuesta reordenar(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, @RequestBody OrdenDeImagenesRest cuerpo, HttpServletRequest peticion) {
        return ImagenesRespuesta.de(imagenes.reordenar(contexto(token, peticion), negocioId, productoId, cuerpo.orden(),
                cuerpo.version()));
    }

    @PutMapping("/{imagenId}/principal")
    public ImagenesRespuesta marcarPrincipal(@AuthenticationPrincipal Jwt token, @PathVariable UUID negocioId,
            @PathVariable UUID productoId, @PathVariable UUID imagenId, @RequestBody(required = false) VersionRest cuerpo,
            HttpServletRequest peticion) {
        return ImagenesRespuesta.de(imagenes.marcarPrincipal(contexto(token, peticion), negocioId, productoId, imagenId,
                cuerpo == null ? null : cuerpo.version()));
    }

    private ContextoDeLlamada contexto(Jwt token, HttpServletRequest peticion) {
        return new ContextoDeLlamada(ActorDelToken.de(token), OrigenDeAuditoria.WEB,
                resolvedorDeIp.ipParaAuditoria(peticion), peticion.getHeader(HttpHeaders.USER_AGENT));
    }
}
