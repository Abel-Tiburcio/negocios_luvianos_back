package mx.rutaluvianos.identidad.domain.politica;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.OptionalLong;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Contraseña de un solo uso basada en el tiempo, RFC 6238, con HMAC-SHA1 (lo que hablan todas las
 * apps autenticadoras) y el truncado dinámico de RFC 4226.
 *
 * <p>Solo usa la JDK. Se verifica contra los vectores de prueba del RFC (apéndice B) en
 * {@code TotpTest}.</p>
 *
 * <p><strong>Reglas de seguridad que vive aquí:</strong></p>
 * <ul>
 *   <li>La ventana es corta: el paso actual y {@code ventana} pasos a cada lado (S8).</li>
 *   <li>Un código no se reutiliza (S9, RFC 6238 §5.2): solo se acepta un paso <em>mayor</em> que el
 *       último ya aceptado.</li>
 *   <li>La comparación es en tiempo constante y se calculan siempre todos los candidatos de la
 *       ventana, para que el tiempo de respuesta no diga cuál coincidió.</li>
 * </ul>
 */
public final class Totp {

    private static final String ALGORITMO = "HmacSHA1";

    private static final int[] POTENCIAS = {1, 10, 100, 1_000, 10_000, 100_000, 1_000_000,
            10_000_000, 100_000_000};

    private Totp() {
    }

    /** El número de paso que le toca a ese instante: {@code floor(T / periodo)}. */
    public static long pasoDe(Instant instante, Duration periodo) {
        Objects.requireNonNull(instante, "El instante es obligatorio");
        Objects.requireNonNull(periodo, "El periodo es obligatorio");
        long segundos = Math.max(1, periodo.toSeconds());
        return Math.floorDiv(instante.getEpochSecond(), segundos);
    }

    /** El código de {@code digitos} dígitos de ese paso (RFC 4226 §5.3). */
    public static String codigo(byte[] secreto, long paso, int digitos) {
        Objects.requireNonNull(secreto, "El secreto es obligatorio");
        if (secreto.length == 0) {
            throw new IllegalArgumentException("El secreto no puede estar vacío");
        }
        if (digitos < 1 || digitos >= POTENCIAS.length) {
            throw new IllegalArgumentException("Los dígitos tienen que estar entre 1 y 8");
        }
        byte[] hmac = hmac(secreto, paso);
        int desplazamiento = hmac[hmac.length - 1] & 0x0F;
        int binario = ((hmac[desplazamiento] & 0x7F) << 24)
                | ((hmac[desplazamiento + 1] & 0xFF) << 16)
                | ((hmac[desplazamiento + 2] & 0xFF) << 8)
                | (hmac[desplazamiento + 3] & 0xFF);
        int valor = binario % POTENCIAS[digitos];
        String texto = Integer.toString(valor);
        return "0".repeat(digitos - texto.length()).concat(texto);
    }

    /**
     * Busca qué paso de la ventana produce {@code escrito}, ignorando los que ya se usaron.
     *
     * @param ultimoPasoAceptado el último paso aceptado para esa cuenta, o {@code -1} si ninguno
     * @return el paso que coincidió, o vacío si el código es incorrecto, está fuera de la ventana o ya se usó
     */
    public static OptionalLong pasoQueCoincide(byte[] secreto, String escrito, Instant ahora,
            Duration periodo, int ventana, int digitos, long ultimoPasoAceptado) {
        if (escrito == null || escrito.length() != digitos || !soloDigitos(escrito)) {
            return OptionalLong.empty();
        }
        long actual = pasoDe(ahora, periodo);
        byte[] buscado = escrito.getBytes(StandardCharsets.US_ASCII);
        long encontrado = -1;
        boolean hay = false;
        for (long paso = actual - ventana; paso <= actual + ventana; paso++) {
            if (paso < 0) {
                continue;
            }
            byte[] candidato = codigo(secreto, paso, digitos)
                    .getBytes(StandardCharsets.US_ASCII);
            boolean igual = MessageDigest.isEqual(candidato, buscado);
            if (igual && paso > ultimoPasoAceptado && (!hay || paso > encontrado)) {
                encontrado = paso;
                hay = true;
            }
        }
        return hay ? OptionalLong.of(encontrado) : OptionalLong.empty();
    }

    private static boolean soloDigitos(String texto) {
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static byte[] hmac(byte[] secreto, long paso) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(secreto, ALGORITMO));
            return mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(paso).array());
        } catch (GeneralSecurityException imposible) {
            // HmacSHA1 viene en toda JDK; sin encadenar la causa (podría citar el secreto).
            throw new IllegalStateException("La JDK no ofrece HmacSHA1");
        }
    }
}
