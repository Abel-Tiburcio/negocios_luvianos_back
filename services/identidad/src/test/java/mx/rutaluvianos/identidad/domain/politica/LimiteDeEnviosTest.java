package mx.rutaluvianos.identidad.domain.politica;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios;

class LimiteDeEnviosTest {

    @Test
    @DisplayName("Los límites son los de docs/54 §6.9.3: 3 por hora y 10 por día")
    void losLimitesSonLosDocumentados() {
        assertAll(
                () -> assertEquals(3, LimiteDeEnvios.MAXIMO_POR_HORA),
                () -> assertEquals(10, LimiteDeEnvios.MAXIMO_POR_DIA),
                () -> assertEquals(Duration.ofHours(1), LimiteDeEnvios.VENTANA_POR_HORA),
                () -> assertEquals(Duration.ofHours(24), LimiteDeEnvios.VENTANA_POR_DIA));
    }

    @Test
    @DisplayName("Deja pasar hasta tres códigos en la hora")
    void permiteHastaTresEnLaHora() {
        assertAll(
                () -> assertTrue(LimiteDeEnvios.puedeEnviar(0, 0)),
                () -> assertTrue(LimiteDeEnvios.puedeEnviar(2, 2)),
                () -> assertTrue(LimiteDeEnvios.puedeEnviar(2, 9)));
    }

    @Test
    @DisplayName("El cuarto de la hora se rechaza con el mensaje fijo y la espera de una hora")
    void rechazaElCuartoEnLaHora() {
        DemasiadosEnvios error = assertThrows(DemasiadosEnvios.class,
                () -> LimiteDeEnvios.puedeEnviar(3, 4));

        assertAll(
                () -> assertEquals(DemasiadosEnvios.MENSAJE, error.getMessage()),
                () -> assertEquals("Pediste muchos códigos. Espera un momento e intenta de nuevo",
                        error.getMessage()),
                () -> assertEquals(Duration.ofHours(1), error.espera()));
    }

    @Test
    @DisplayName("Deja pasar hasta diez códigos en el día si la hora está libre")
    void permiteHastaDiezEnElDia() {
        assertTrue(LimiteDeEnvios.puedeEnviar(0, 9));
    }

    @Test
    @DisplayName("El onceavo del día se rechaza y la espera es de un día")
    void rechazaElOnceavoEnElDia() {
        DemasiadosEnvios error = assertThrows(DemasiadosEnvios.class,
                () -> LimiteDeEnvios.puedeEnviar(0, 10));

        assertAll(
                () -> assertEquals(DemasiadosEnvios.MENSAJE, error.getMessage()),
                () -> assertEquals(Duration.ofHours(24), error.espera()));
    }

    @Test
    @DisplayName("Si las dos ventanas están llenas, avisa la espera más corta")
    void laHoraMandaSobreElDia() {
        DemasiadosEnvios error = assertThrows(DemasiadosEnvios.class,
                () -> LimiteDeEnvios.puedeEnviar(3, 10));

        assertEquals(Duration.ofHours(1), error.espera());
    }

    @Test
    @DisplayName("Un contador negativo es un error de programación, no del usuario")
    void rechazaContadoresNegativos() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> LimiteDeEnvios.puedeEnviar(-1, 0)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> LimiteDeEnvios.puedeEnviar(0, -1)));
    }
}
