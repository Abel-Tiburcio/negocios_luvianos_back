package mx.rutaluvianos.identidad.adapter.out.seguridad;

import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorToken;

/**
 * Token de sesion con {@link SecureRandom}: 32 bytes aleatorios en base64url (docs/55 seccion 4).
 *
 * <p>Base64url y sin relleno para que pueda viajar en una cabecera {@code Authorization: Bearer}
 * sin escapes. El token en claro solo se devuelve al caso de uso; este adaptador no lo registra,
 * no lo cachea y no lo guarda.</p>
 */
@Component
public class GeneradorTokenSeguro implements GeneradorToken {

    /** 32 bytes = 256 bits de entropia (docs/59 seccion 3.5). */
    private static final int BYTES = 32;

    private static final Base64.Encoder CODIFICADOR = Base64.getUrlEncoder().withoutPadding();

    private final SecureRandom azar = new SecureRandom();

    @Override
    public String generar() {
        byte[] valores = new byte[BYTES];
        azar.nextBytes(valores);
        return CODIFICADOR.encodeToString(valores);
    }
}
