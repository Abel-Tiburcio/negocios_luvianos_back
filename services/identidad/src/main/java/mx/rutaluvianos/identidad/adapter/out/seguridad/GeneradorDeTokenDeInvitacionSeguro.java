package mx.rutaluvianos.identidad.adapter.out.seguridad;

import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeTokenDeInvitacion;

/**
 * El valor secreto del enlace de invitación: {@link SecureRandom}, 32 bytes (256 bits) en base64url sin
 * relleno (43 caracteres). Como el refresco, no se registra, no se cachea y no se guarda: la base solo
 * recibe su huella SHA-256 (docs/83 I10). Un valor nuevo e independiente cada vez.
 */
@Component
public class GeneradorDeTokenDeInvitacionSeguro implements GeneradorDeTokenDeInvitacion {

    /** 32 bytes = 256 bits; no baja de ahí (docs/83 I10). */
    static final int BYTES = 32;

    private static final Base64.Encoder CODIFICADOR = Base64.getUrlEncoder().withoutPadding();

    private final SecureRandom azar = new SecureRandom();

    @Override
    public String generar() {
        byte[] valores = new byte[BYTES];
        azar.nextBytes(valores);
        return CODIFICADOR.encodeToString(valores);
    }
}
