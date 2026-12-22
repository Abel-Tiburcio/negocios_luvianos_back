package mx.rutaluvianos.identidad.adapter.out.codigos;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.valor.Contrasena;

/** docs/83 A2: la contraseña temporal es aleatoria, larga y cumple las reglas de contraseña. */
@org.junit.jupiter.api.Timeout(60)
class GeneradorDeContrasenaTemporalSeguraTest {

    private final GeneradorDeContrasenaTemporalSegura generador = new GeneradorDeContrasenaTemporalSegura();

    @Test
    @DisplayName("A2 [H-01]: la fuente de azar de produccion es SecureRandom (java.util.Random seria predecible)")
    void usaSecureRandom() {
        assertEquals(java.security.SecureRandom.class, generador.azarEnUso().getClass());
    }

    @Test
    @DisplayName("A2 [H-01]: cada caracter sale de la fuente de azar inyectada (no de otra escondida)")
    void usaLaFuenteInyectada() {
        int[] llamadas = {0};
        java.util.random.RandomGenerator contador = new java.util.Random(7) {
            private static final long serialVersionUID = 1L;

            @Override
            public int nextInt(int limite) {
                llamadas[0]++;
                return super.nextInt(limite);
            }
        };
        new GeneradorDeContrasenaTemporalSegura(contador).generar();
        assertTrue(llamadas[0] >= 25, "pidio al menos 25 caracteres a la fuente inyectada: " + llamadas[0]);
    }

    @Test
    @DisplayName("A2: 5 grupos de 5 caracteres sin los confusos, siempre con mayuscula, minuscula y numero")
    void tieneLaForma() {
        for (int i = 0; i < 500; i++) {
            String clave = generador.generar();
            assertAll(clave,
                    () -> assertTrue(clave.matches("([a-km-zA-HJ-NP-Z2-9]{5}-){4}[a-km-zA-HJ-NP-Z2-9]{5}"), "forma"),
                    () -> assertTrue(clave.chars().anyMatch(Character::isLowerCase)),
                    () -> assertTrue(clave.chars().anyMatch(Character::isUpperCase)),
                    () -> assertTrue(clave.chars().anyMatch(Character::isDigit)),
                    () -> assertFalse(clave.matches(".*[0O1lI].*"), "sin caracteres que se confunden"),
                    () -> assertTrue(new Contrasena(clave).longitud() >= 10, "pasa la regla de contraseña"));
        }
    }

    @Test
    @DisplayName("A2: no se repite (si dos corridas dieran la misma, seria una contraseña fija)")
    void noSeRepite() {
        Set<String> vistas = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            vistas.add(generador.generar());
        }
        assertEquals(2000, vistas.size());
    }

    @Test
    @DisplayName("A2: cada posicion usa todo el alfabeto (no hay un caracter pegado ni un patron fijo)")
    void todasLasPosicionesVarian() {
        Set<Character> primeraPosicion = new HashSet<>();
        Set<Character> ultimaPosicion = new HashSet<>();
        for (int i = 0; i < 3000; i++) {
            String clave = generador.generar();
            primeraPosicion.add(clave.charAt(0));
            ultimaPosicion.add(clave.charAt(clave.length() - 1));
        }
        assertAll(
                () -> assertTrue(primeraPosicion.size() >= 40, "primera posicion: " + primeraPosicion.size()),
                () -> assertTrue(ultimaPosicion.size() >= 40, "ultima posicion: " + ultimaPosicion.size()));
    }
}
