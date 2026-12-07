package mx.rutaluvianos.identidad.adapter.out.seguridad;

import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeRefresco;

/**
 * Token de refresco con {@link SecureRandom}: 32 bytes aleatorios en base64url (docs/70 §3.2).
 *
 * <p>Antes este adaptador generaba el token de sesión completo; desde la decisión 192 lo único
 * opaco que queda es el <strong>refresco</strong>, porque el acceso es un JWT firmado. El refresco
 * tiene que poder revocarse en el acto y eso se hace con una fila, no con un token autónomo.</p>
 *
 * <p>Base64url y sin relleno para que pueda viajar en un cuerpo JSON sin escapes (43 caracteres).
 * El valor en claro solo se devuelve al caso de uso; este adaptador no lo registra, no lo cachea y
 * no lo guarda. Lo que se persiste es su {@code SHA-256}.</p>
 */
@Component
public class GeneradorRefrescoSeguro implements GeneradorDeRefresco {

    /** 32 bytes = 256 bits de entropía (docs/70 §3.2). */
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
