package mx.rutaluvianos.identidad.adapter.out.codigos;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeSecretosDeSegundoPaso;

/**
 * Secretos del segundo paso con {@link SecureRandom}: 20 bytes para la app y códigos de recuperación de
 * 10 caracteres (50 bits) con un alfabeto sin letras que se confunden ({@code 0/O}, {@code 1/I/L}).
 * No registra ni conserva nada de lo que genera.
 */
@Component
public class GeneradorDeSecretosDeSegundoPasoSeguro implements GeneradorDeSecretosDeSegundoPaso {

    private static final int BYTES_SECRETO = 20;
    private static final char[] ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int LARGO_CODIGO = 10;

    private final SecureRandom azar = new SecureRandom();

    @Override
    public byte[] nuevoSecretoDeApp() {
        byte[] secreto = new byte[BYTES_SECRETO];
        azar.nextBytes(secreto);
        return secreto;
    }

    @Override
    public String nuevoCodigoDeRecuperacion() {
        StringBuilder codigo = new StringBuilder(LARGO_CODIGO + 1);
        for (int i = 0; i < LARGO_CODIGO; i++) {
            if (i == LARGO_CODIGO / 2) {
                codigo.append('-');
            }
            codigo.append(ALFABETO[azar.nextInt(ALFABETO.length)]);
        }
        return codigo.toString();
    }
}
