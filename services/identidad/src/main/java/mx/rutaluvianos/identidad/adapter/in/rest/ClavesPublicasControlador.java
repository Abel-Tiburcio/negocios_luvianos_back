package mx.rutaluvianos.identidad.adapter.in.rest;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nimbusds.jose.jwk.JWKSet;

/**
 * La dirección pública de claves (JWKS, RFC 7517) con la que los demás servicios validan el JWT de
 * acceso sin tener nunca la clave que firma (decisión 241, docs/83 J12).
 *
 * <p>Ruta: {@code GET /.well-known/jwks.json}, la convención estándar para un JWKS (docs/70 no fija
 * otra). Va <strong>fuera de {@code /v1}</strong> a propósito: no es parte del contrato de negocio de
 * la API sino un descubrimiento estándar que los validadores esperan en esa ruta.</p>
 *
 * <p>Es pública (sin autenticación) y solo devuelve el conjunto público: el bean que inyecta pasó por
 * {@link JWKSet#toPublicJWKSet()}, que descarta los parámetros privados ({@code d}, {@code p},
 * {@code q}, {@code dp}, {@code dq}, {@code qi}). Se sirve con {@code toJSONObject(true)}: el
 * argumento {@code publicKeysOnly} es una segunda red por si algún día el bean cambiara.</p>
 */
@RestController
public class ClavesPublicasControlador {

    private final JWKSet clavesPublicas;

    public ClavesPublicasControlador(JWKSet conjuntoPublicoDeClaves) {
        this.clavesPublicas = conjuntoPublicoDeClaves;
    }

    @GetMapping(path = "/.well-known/jwks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> claves() {
        return clavesPublicas.toJSONObject(true);
    }
}
