package mx.rutaluvianos.identidad.adapter.out.seguridad;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** I10: el valor del enlace es aleatorio, largo (32 bytes), base64url y distinto cada vez. */
class GeneradorDeTokenDeInvitacionSeguroTest {

    private final GeneradorDeTokenDeInvitacionSeguro generador = new GeneradorDeTokenDeInvitacionSeguro();

    @Test
    @DisplayName("I10: decodifica a 32 bytes o más, solo caracteres base64url y sin relleno")
    void esLargoYBase64Url() {
        String token = generador.generar();

        assertTrue(Pattern.matches("[A-Za-z0-9_-]{43,}", token), token.length() + " caracteres base64url");
        assertTrue(Base64.getUrlDecoder().decode(token).length >= 32, "al menos 256 bits");
    }

    @Test
    @DisplayName("I10: mil valores seguidos, mil valores distintos")
    void nuncaSeRepite() {
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            vistos.add(generador.generar());
        }
        assertEquals(1000, vistos.size());
    }
}
