package mx.rutaluvianos.identidad.adapter.out.limitedetasa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import mx.rutaluvianos.identidad.application.dto.TopeDeTasa;

/** El límite de tasa en memoria (docs/85 §5: R1 a R4, R9 y R13) con un reloj que se mueve a mano, sin dormir. */
class LimitadorDeTasaEnMemoriaTest {

    private static final TopeDeTasa TRES_POR_MINUTO = new TopeDeTasa(3, Duration.ofMinutes(1));

    private final RelojFijo reloj = new RelojFijo(Instant.parse("2026-12-22T10:00:00Z"));
    private final LimitadorDeTasaEnMemoria limitador = new LimitadorDeTasaEnMemoria(reloj, 1000);

    @Test
    @DisplayName("R1: menos peticiones que el tope: todas se atienden")
    void r1_bajoElTope() {
        for (int i = 0; i < 3; i++) {
            assertTrue(limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO).permitida(), "petición " + (i + 1));
        }
    }

    @Test
    @DisplayName("R2 [abuso]: la que pasa el tope se niega, con una espera de al menos un segundo, y seguir insistiendo no la alarga")
    void r2_pasarseDelTope() {
        for (int i = 0; i < 3; i++) {
            limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO);
        }
        reloj.avanzar(Duration.ofSeconds(10));

        var negada = limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO);
        reloj.avanzar(Duration.ofSeconds(5));
        for (int i = 0; i < 50; i++) {
            limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO);
        }
        var otraVez = limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO);

        assertFalse(negada.permitida());
        assertEquals(Duration.ofSeconds(50), negada.esperar(), "sale la más vieja a los 60 s; ya pasaron 10");
        assertEquals(Duration.ofSeconds(45), otraVez.esperar(), "lo negado no se anota: la espera solo baja");
    }

    @Test
    @DisplayName("R2/H-06: con 300 ms de espera restante, la espera que se informa es 1 s (Retry-After nunca es 0)")
    void r2_retryAfterNuncaEsCero() {
        TopeDeTasa unoPorSegundo = new TopeDeTasa(1, Duration.ofSeconds(1));
        limitador.intentar("ip:1.1.1.1", unoPorSegundo);
        reloj.avanzar(Duration.ofMillis(700));

        var negada = limitador.intentar("ip:1.1.1.1", unoPorSegundo);

        assertFalse(negada.permitida());
        assertEquals(Duration.ofSeconds(1), negada.esperar());
        assertTrue(negada.esperar().toSeconds() >= 1);
    }

    @Test
    @DisplayName("R3 [abuso]: pasada la ventana la misma IP vuelve a poder; la ventana es deslizante, no por bloques")
    void r3_vuelveAPoder() {
        limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO);
        reloj.avanzar(Duration.ofSeconds(30));
        limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO);
        limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO);
        assertFalse(limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO).permitida());

        reloj.avanzar(Duration.ofSeconds(30));
        assertTrue(limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO).permitida(), "salió la primera");
        assertFalse(limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO).permitida(), "las otras dos siguen dentro");

        reloj.avanzar(Duration.ofSeconds(31));
        assertTrue(limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO).permitida());
    }

    @Test
    @DisplayName("R4: dos llaves distintas no se afectan")
    void r4_llavesIndependientes() {
        for (int i = 0; i < 10; i++) {
            limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO);
        }

        assertFalse(limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO).permitida());
        assertTrue(limitador.intentar("ip:2.2.2.2", TRES_POR_MINUTO).permitida());
    }

    @Test
    @DisplayName("R9 [abuso]: con muchísimas llaves distintas la memoria no pasa del tope y las más viejas se olvidan")
    void r9_memoriaAcotada() {
        LimitadorDeTasaEnMemoria chico = new LimitadorDeTasaEnMemoria(reloj, 100);
        for (int i = 0; i < 10_000; i++) {
            chico.intentar("ip:10.0.%d.%d".formatted(i / 256, i % 256), TRES_POR_MINUTO);
        }

        assertTrue(chico.llavesRecordadas() <= 100, "llaves recordadas: " + chico.llavesRecordadas());
    }

    @Test
    @DisplayName("R9 [abuso]: las llaves cuya ventana ya pasó se descartan solas")
    void r9_seDescartanLasVencidas() {
        for (int i = 0; i < 500; i++) {
            limitador.intentar("ip:1.1.%d.%d".formatted(i / 256, i % 256), TRES_POR_MINUTO);
        }
        assertEquals(500, limitador.llavesRecordadas());

        reloj.avanzar(Duration.ofMinutes(2));
        limitador.intentar("ip:9.9.9.9", TRES_POR_MINUTO);

        assertEquals(1, limitador.llavesRecordadas(), "solo queda la viva");
    }

    @Test
    @DisplayName("R9 [abuso]: una llave no guarda más peticiones que el tope aunque la inunden")
    void r9_unaLlaveNoCrece() {
        for (int i = 0; i < 100_000; i++) {
            limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO);
        }

        assertEquals(1, limitador.llavesRecordadas());
        reloj.avanzar(Duration.ofSeconds(61));
        assertTrue(limitador.intentar("ip:1.1.1.1", TRES_POR_MINUTO).permitida());
    }

    @Test
    @DisplayName("R13: cada llamada trae su propio tope: el mismo limitador sirve a topes distintos y los números no están fijos")
    void r13_elTopeLoPoneQuienLlama() {
        TopeDeTasa dos = new TopeDeTasa(2, Duration.ofHours(1));
        TopeDeTasa cuatro = new TopeDeTasa(4, Duration.ofHours(1));
        for (int i = 0; i < 2; i++) {
            limitador.intentar("a", dos);
        }
        for (int i = 0; i < 4; i++) {
            limitador.intentar("b", cuatro);
        }

        assertFalse(limitador.intentar("a", dos).permitida());
        assertFalse(limitador.intentar("b", cuatro).permitida());
        assertTrue(limitador.intentar("c", cuatro).permitida());
    }

    @Test
    @DisplayName("R13 [abuso]: un tope en cero, negativo o sin ventana no arranca (un límite mal puesto no queda apagado en silencio)")
    void r13_topesInvalidosNoArrancan() {
        assertThrows(IllegalArgumentException.class, () -> new TopeDeTasa(0, Duration.ofMinutes(1)));
        assertThrows(IllegalArgumentException.class, () -> new TopeDeTasa(-5, Duration.ofMinutes(1)));
        assertThrows(IllegalArgumentException.class, () -> new TopeDeTasa(5, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new LimitadorDeTasaEnMemoria(reloj, 0));
    }
}
