package mx.rutaluvianos.identidad.domain.politica;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.DemasiadosIntentos;

class LimiteDeIntentosTest {

    @Test
    @DisplayName("Los límites son los de docs/55 §3: 5 fallos, 10 fallos, 15 min y 1 h")
    void losLimitesSonLosDocumentados() {
        assertAll(
                () -> assertEquals(5, LimiteDeIntentos.FALLOS_PARA_PAUSA),
                () -> assertEquals(10, LimiteDeIntentos.FALLOS_PARA_CAPTCHA),
                () -> assertEquals(Duration.ofMinutes(15), LimiteDeIntentos.PAUSA),
                () -> assertEquals(Duration.ofHours(1), LimiteDeIntentos.PAUSA_LARGA));
    }

    @Test
    @DisplayName("Con cuatro fallos todavía deja intentar")
    void cuatroFallosTodaviaPasan() {
        assertTrue(LimiteDeIntentos.puedeIntentar(4, 9));
    }

    @Test
    @DisplayName("El quinto fallo impone la pausa de 15 minutos, sin captcha")
    void cincoFallosImponenPausaCorta() {
        DemasiadosIntentos error = assertThrows(DemasiadosIntentos.class,
                () -> LimiteDeIntentos.puedeIntentar(5, 5));

        assertAll(
                () -> assertEquals(DemasiadosIntentos.MENSAJE, error.getMessage()),
                () -> assertEquals(Duration.ofMinutes(15), error.espera()),
                () -> assertFalse(error.requiereCaptcha()));
    }

    @Test
    @DisplayName("El décimo fallo impone una hora y captcha")
    void diezFallosExigenCaptcha() {
        DemasiadosIntentos error = assertThrows(DemasiadosIntentos.class,
                () -> LimiteDeIntentos.puedeIntentar(3, 10));

        assertAll(
                () -> assertEquals(Duration.ofHours(1), error.espera()),
                () -> assertTrue(error.requiereCaptcha()));
    }

    @Test
    @DisplayName("Con diez fallos manda la pausa larga aunque la ventana corta esté llena")
    void laPausaLargaMandaSobreLaCorta() {
        DemasiadosIntentos error = assertThrows(DemasiadosIntentos.class,
                () -> LimiteDeIntentos.puedeIntentar(7, 10));

        assertEquals(Duration.ofHours(1), error.espera());
    }

    @Test
    @DisplayName("Un contador negativo es un error de programación, no del usuario")
    void rechazaContadoresNegativos() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> LimiteDeIntentos.puedeIntentar(-1, 0)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> LimiteDeIntentos.puedeIntentar(0, -1)));
    }
}
