package mx.rutaluvianos.identidad.domain.politica;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * TOTP según el RFC 6238 (docs/83 S7 a S9). Los vectores son los del Apéndice B del RFC (SHA-1,
 * secreto ASCII «12345678901234567890», 8 dígitos): si el cálculo se desvía un bit, estas pruebas
 * fallan. Los casos de ventana y de reutilización se esperan de S8 y S9, no del código.
 */
class TotpTest {

    private static final byte[] SECRETO_RFC = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final Duration TREINTA = Duration.ofSeconds(30);

    private static String conVector(long segundos) {
        return Totp.codigo(SECRETO_RFC, Totp.pasoDe(Instant.ofEpochSecond(segundos), TREINTA), 8);
    }

    @Test
    @DisplayName("RFC 6238 Apéndice B: los seis vectores de SHA-1 dan el código esperado")
    void losVectoresDelRfc() {
        assertEquals("94287082", conVector(59L));
        assertEquals("07081804", conVector(1_111_111_109L));
        assertEquals("14050471", conVector(1_111_111_111L));
        assertEquals("89005924", conVector(1_234_567_890L));
        assertEquals("69279037", conVector(2_000_000_000L));
        assertEquals("65353130", conVector(20_000_000_000L));
    }

    @Test
    @DisplayName("Con 6 dígitos son los últimos 6 del de 8 (truncado de RFC 4226) y conserva ceros a la izquierda")
    void seisDigitosYCeros() {
        assertEquals("287082", Totp.codigo(SECRETO_RFC, 1L, 6));
        // 07081804 -> 081804: el cero inicial no se pierde.
        assertEquals("081804", Totp.codigo(SECRETO_RFC, Totp.pasoDe(Instant.ofEpochSecond(1_111_111_109L), TREINTA), 6));
    }

    @Test
    @DisplayName("S8: el código actual, el de hace 30 s y el de dentro de 30 s valen; el de hace 60 s no")
    void laVentanaEsActualMasMenosUno() {
        Instant ahora = Instant.ofEpochSecond(1_700_000_010L);
        long actual = Totp.pasoDe(ahora, TREINTA);
        assertAll6(
                Totp.pasoQueCoincide(SECRETO_RFC, Totp.codigo(SECRETO_RFC, actual, 6), ahora, TREINTA, 1, 6, -1).isPresent(),
                Totp.pasoQueCoincide(SECRETO_RFC, Totp.codigo(SECRETO_RFC, actual - 1, 6), ahora, TREINTA, 1, 6, -1).isPresent(),
                Totp.pasoQueCoincide(SECRETO_RFC, Totp.codigo(SECRETO_RFC, actual + 1, 6), ahora, TREINTA, 1, 6, -1).isPresent(),
                Totp.pasoQueCoincide(SECRETO_RFC, Totp.codigo(SECRETO_RFC, actual - 2, 6), ahora, TREINTA, 1, 6, -1).isEmpty(),
                Totp.pasoQueCoincide(SECRETO_RFC, Totp.codigo(SECRETO_RFC, actual + 2, 6), ahora, TREINTA, 1, 6, -1).isEmpty());
    }

    @Test
    @DisplayName("La ventana sale de la configuración: con 0 solo vale el código actual")
    void laVentanaEsConfigurable() {
        Instant ahora = Instant.ofEpochSecond(1_700_000_010L);
        long actual = Totp.pasoDe(ahora, TREINTA);
        assertTrue(Totp.pasoQueCoincide(SECRETO_RFC, Totp.codigo(SECRETO_RFC, actual - 1, 6), ahora, TREINTA, 0, 6, -1).isEmpty());
        assertTrue(Totp.pasoQueCoincide(SECRETO_RFC, Totp.codigo(SECRETO_RFC, actual, 6), ahora, TREINTA, 0, 6, -1).isPresent());
    }

    @Test
    @DisplayName("S9: un paso ya usado (o anterior al último aceptado) no se acepta otra vez")
    void unCodigoUsadoNoSeReutiliza() {
        Instant ahora = Instant.ofEpochSecond(1_700_000_010L);
        long actual = Totp.pasoDe(ahora, TREINTA);
        String codigo = Totp.codigo(SECRETO_RFC, actual, 6);
        assertEquals(actual, Totp.pasoQueCoincide(SECRETO_RFC, codigo, ahora, TREINTA, 1, 6, -1).getAsLong());
        assertTrue(Totp.pasoQueCoincide(SECRETO_RFC, codigo, ahora, TREINTA, 1, 6, actual).isEmpty(),
                "el mismo paso ya aceptado");
        assertTrue(Totp.pasoQueCoincide(SECRETO_RFC, Totp.codigo(SECRETO_RFC, actual - 1, 6), ahora, TREINTA, 1, 6, actual).isEmpty(),
                "uno anterior al último aceptado tampoco");
        assertTrue(Totp.pasoQueCoincide(SECRETO_RFC, Totp.codigo(SECRETO_RFC, actual + 1, 6), ahora, TREINTA, 1, 6, actual).isPresent(),
                "uno posterior sí");
    }

    @Test
    @DisplayName("S10: lo que no son 6 dígitos exactos se rechaza sin calcular nada")
    void formatoInvalido() {
        Instant ahora = Instant.ofEpochSecond(1_700_000_010L);
        for (String malo : new String[] {null, "", "12345", "1234567", "12345a", "12 456", "٠٠٠٠٠٠"}) {
            assertFalse(Totp.pasoQueCoincide(SECRETO_RFC, malo, ahora, TREINTA, 1, 6, -1).isPresent(), "«%s»".formatted(malo));
        }
    }

    @Test
    @DisplayName("Base32 (RFC 4648) sin relleno: vectores del RFC")
    void base32() {
        assertEquals("", Base32.codificar(new byte[0]));
        assertEquals("MY", Base32.codificar("f".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("MZXQ", Base32.codificar("fo".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("MZXW6", Base32.codificar("foo".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("MZXW6YQ", Base32.codificar("foob".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("MZXW6YTB", Base32.codificar("fooba".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("MZXW6YTBOI", Base32.codificar("foobar".getBytes(StandardCharsets.US_ASCII)));
    }

    private static void assertAll6(boolean... condiciones) {
        for (int i = 0; i < condiciones.length; i++) {
            assertTrue(condiciones[i], "condición %d".formatted(i));
        }
    }
}
