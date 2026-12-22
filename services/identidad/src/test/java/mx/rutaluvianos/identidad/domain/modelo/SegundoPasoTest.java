package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.CodigoYaUsado;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoBloqueado;
import mx.rutaluvianos.identidad.domain.estado.EstadoDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.politica.PoliticaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.politica.Totp;
import mx.rutaluvianos.identidad.domain.valor.CodigoDeRecuperacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Reglas del segundo paso (docs/83 S7 a S11, S13 y decisión 256). Los límites vienen de la política. */
class SegundoPasoTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:10Z");
    private static final byte[] SECRETO = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final PoliticaDelSegundoPaso POLITICA = new PoliticaDelSegundoPaso(
            Duration.ofMinutes(10), 5, Duration.ofMinutes(15), Duration.ofSeconds(60), 8, 1, Duration.ofSeconds(30), 3, 10);

    private static SegundoPaso nuevoDeApp() {
        return SegundoPaso.iniciarApp(UsuarioId.generar(), "v1.cifrado", AHORA);
    }

    private static String codigoDe(long paso) {
        return Totp.codigo(SECRETO, paso, 6);
    }

    @Test
    @DisplayName("S7: nace PENDIENTE y el primer código bueno lo deja ACTIVO")
    void seActivaConElPrimerCodigoBueno() {
        SegundoPaso paso = nuevoDeApp();
        assertEquals(EstadoDelSegundoPaso.PENDIENTE, paso.estado());
        assertTrue(paso.aceptarCodigoDeApp(codigoDe(Totp.pasoDe(AHORA, Duration.ofSeconds(30))), SECRETO, AHORA, POLITICA));
        paso.registrarExito(AHORA);
        assertTrue(paso.estaActivo());
        assertEquals(AHORA, paso.activadoEn().orElseThrow());
    }

    @Test
    @DisplayName("S9: el mismo código aceptado dos veces: la segunda no")
    void noSeReutiliza() {
        SegundoPaso paso = nuevoDeApp();
        String codigo = codigoDe(Totp.pasoDe(AHORA, Duration.ofSeconds(30)));
        assertTrue(paso.aceptarCodigoDeApp(codigo, SECRETO, AHORA, POLITICA));
        assertFalse(paso.aceptarCodigoDeApp(codigo, SECRETO, AHORA.plusSeconds(5), POLITICA));
    }

    @Test
    @DisplayName("S10 y S11: 5 fallos seguidos bloquean 15 minutos; el 5.º es el que lo impone")
    void cincoFallosBloquean() {
        SegundoPaso paso = nuevoDeApp();
        for (int i = 1; i <= 4; i++) {
            assertFalse(paso.registrarFallo(AHORA, POLITICA), "el fallo %d no bloquea".formatted(i));
            assertFalse(paso.estaBloqueado(AHORA));
        }
        assertTrue(paso.registrarFallo(AHORA, POLITICA), "el 5.º bloquea");
        assertTrue(paso.estaBloqueado(AHORA));
        assertTrue(paso.estaBloqueado(AHORA.plus(Duration.ofMinutes(14))));
        assertFalse(paso.estaBloqueado(AHORA.plus(Duration.ofMinutes(15))), "pasados los 15 minutos ya no");
        SegundoPasoBloqueado error = assertThrows(SegundoPasoBloqueado.class, () -> paso.exigirNoBloqueado(AHORA));
        assertEquals(Duration.ofMinutes(15), error.espera());
    }

    @Test
    @DisplayName("El límite sale de la política: con 2 intentos el 2.º bloquea")
    void elLimiteEsConfigurable() {
        PoliticaDelSegundoPaso dos = new PoliticaDelSegundoPaso(Duration.ofMinutes(10), 2, Duration.ofMinutes(1),
                Duration.ofSeconds(60), 8, 1, Duration.ofSeconds(30), 3, 10);
        SegundoPaso paso = nuevoDeApp();
        assertFalse(paso.registrarFallo(AHORA, dos));
        assertTrue(paso.registrarFallo(AHORA, dos));
        assertTrue(paso.estaBloqueado(AHORA.plusSeconds(59)));
        assertFalse(paso.estaBloqueado(AHORA.plusSeconds(60)));
    }

    @Test
    @DisplayName("Un éxito limpia la cuenta de fallos; después del bloqueo la cuenta empieza de cero")
    void exitoLimpiaYElBloqueoVence() {
        SegundoPaso paso = nuevoDeApp();
        paso.registrarFallo(AHORA, POLITICA);
        paso.registrarFallo(AHORA, POLITICA);
        paso.registrarExito(AHORA);
        assertEquals(0, paso.intentosFallidos());

        SegundoPaso otro = nuevoDeApp();
        for (int i = 0; i < 5; i++) {
            otro.registrarFallo(AHORA, POLITICA);
        }
        Instant despues = AHORA.plus(Duration.ofMinutes(16));
        assertFalse(otro.registrarFallo(despues, POLITICA), "tras vencer el bloqueo un fallo suelto no vuelve a bloquear");
        assertFalse(otro.estaBloqueado(despues));
    }

    @Test
    @DisplayName("H-04: al reemplazar un segundo paso PENDIENTE se conservan los intentos, el bloqueo y la versión")
    void reemplazarConservaLosContadores() {
        SegundoPaso anterior = nuevoDeApp();
        anterior.anotarVersion(7);
        for (int i = 0; i < 5; i++) {
            anterior.registrarFallo(AHORA, POLITICA);
        }
        SegundoPaso conBloqueo = SegundoPaso.iniciarCorreo(anterior.usuarioId(), AHORA);
        conBloqueo.conservarContadoresDe(anterior);
        assertTrue(conBloqueo.estaBloqueado(AHORA), "el bloqueo sigue");
        assertEquals(anterior.bloqueadoHasta(), conBloqueo.bloqueadoHasta());
        assertEquals(7, conBloqueo.version());

        SegundoPaso conFallos = nuevoDeApp();
        conFallos.registrarFallo(AHORA, POLITICA);
        conFallos.registrarFallo(AHORA, POLITICA);
        SegundoPaso nuevo = nuevoDeApp();
        nuevo.conservarContadoresDe(conFallos);
        assertEquals(2, nuevo.intentosFallidos());
    }

    @Test
    @DisplayName("El correo no tiene secreto y su método no acepta códigos de app")
    void elCorreoNoTieneSecreto() {
        SegundoPaso porCorreo = SegundoPaso.iniciarCorreo(UsuarioId.generar(), AHORA);
        assertTrue(porCorreo.secretoCifrado().isEmpty());
        assertFalse(porCorreo.aceptarCodigoDeApp(codigoDe(Totp.pasoDe(AHORA, Duration.ofSeconds(30))), SECRETO, AHORA, POLITICA));
    }

    @Test
    @DisplayName("toString no imprime el secreto cifrado")
    void toStringSinSecretos() {
        assertFalse(nuevoDeApp().toString().contains("v1.cifrado"));
    }

    @Test
    @DisplayName("S13: un código de recuperación se gasta una vez; la segunda lanza")
    void recuperacionDeUnSoloUso() {
        CodigoDeRecuperacion codigo = CodigoDeRecuperacion.nuevo(CodigoDeRecuperacionId.generar(), UsuarioId.generar(), "hash", AHORA);
        assertFalse(codigo.estaGastado());
        codigo.gastar(AHORA);
        assertTrue(codigo.estaGastado());
        assertThrows(CodigoYaUsado.class, () -> codigo.gastar(AHORA));
        assertEquals("ABCDEFGHJK", CodigoDeRecuperacion.normalizar("abcde-fghjk"));
        assertEquals("ABCDEFGHJK", CodigoDeRecuperacion.normalizar(" ABCDE FGHJK "));
        assertFalse(codigo.toString().contains("hash"));
    }

    @Test
    @DisplayName("La política exige valores positivos y no tiene valores por defecto")
    void politicaValida() {
        assertThrows(IllegalArgumentException.class, () -> new PoliticaDelSegundoPaso(Duration.ZERO, 5,
                Duration.ofMinutes(15), Duration.ofSeconds(60), 8, 1, Duration.ofSeconds(30), 3, 10));
        assertThrows(IllegalArgumentException.class, () -> new PoliticaDelSegundoPaso(Duration.ofMinutes(10), 0,
                Duration.ofMinutes(15), Duration.ofSeconds(60), 8, 1, Duration.ofSeconds(30), 3, 10));
        assertThrows(IllegalArgumentException.class, () -> new PoliticaDelSegundoPaso(Duration.ofMinutes(10), 5,
                Duration.ofMinutes(15), Duration.ofSeconds(60), 0, 1, Duration.ofSeconds(30), 3, 10));
    }
}
