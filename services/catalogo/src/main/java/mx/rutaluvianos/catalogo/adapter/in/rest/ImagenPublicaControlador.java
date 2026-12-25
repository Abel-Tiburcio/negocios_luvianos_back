package mx.rutaluvianos.catalogo.adapter.in.rest;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mx.rutaluvianos.catalogo.application.port.entrada.LeerImagenPublica;

import java.time.Duration;

/**
 * {@code GET /v1/catalogo/imagenes/{negocio}/{archivo}}: el archivo de una foto, de solo lectura y sin sesión (docs/90 F19). Siempre
 * {@code image/webp} con {@code nosniff}. Las rutas llevan un UUID nuevo por foto, así que el navegador puede guardarlas un año.
 * Los dos tramos llegan como texto: lo que no tenga la forma exacta de una ruta del servidor es 404, no 400.
 */
@RestController
@RequestMapping("/v1/catalogo/imagenes")
public class ImagenPublicaControlador {

    private static final MediaType WEBP = MediaType.parseMediaType("image/webp");

    private final LeerImagenPublica leer;

    public ImagenPublicaControlador(LeerImagenPublica leer) {
        this.leer = leer;
    }

    @GetMapping("/{negocio}/{archivo}")
    public ResponseEntity<byte[]> archivo(@PathVariable String negocio, @PathVariable String archivo) {
        byte[] contenido = leer.ejecutar(negocio, archivo);
        return ResponseEntity.ok()
                .contentType(WEBP)
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(contenido);
    }
}
