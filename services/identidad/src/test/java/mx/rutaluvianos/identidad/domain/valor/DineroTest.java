package mx.rutaluvianos.identidad.domain.valor;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.MontoInvalido;

class DineroTest {

    @Test
    @DisplayName("Un monto negativo no es dinero")
    void rechazaNegativo() {
        assertAll(
                () -> assertThrows(MontoInvalido.class, () -> Dinero.pesos("-1")),
                () -> assertThrows(MontoInvalido.class, () -> new Dinero(new BigDecimal("-0.01"))),
                () -> assertThrows(NullPointerException.class, () -> new Dinero(null)));
    }

    @Test
    @DisplayName("H-12: un texto que no es numero es MontoInvalido, no NumberFormatException")
    void rechazaTextoQueNoEsNumero() {
        assertAll(
                () -> assertThrows(MontoInvalido.class, () -> Dinero.pesos("abc")),
                () -> assertThrows(MontoInvalido.class, () -> Dinero.pesos("")),
                () -> assertThrows(MontoInvalido.class, () -> Dinero.pesos("12,50")),
                () -> assertEquals(Dinero.pesos("12.50"), Dinero.pesos(" 12.50 ")));
    }

    @Test
    @DisplayName("Mas de dos decimales se rechaza en vez de redondear en silencio")
    void rechazaMasDeDosDecimales() {
        assertThrows(MontoInvalido.class, () -> new Dinero(new BigDecimal("10.005")));
        assertEquals(new BigDecimal("10.00"), new Dinero(new BigDecimal("10")).monto());
    }

    @Test
    @DisplayName("La suma no pierde centavos (BigDecimal, nunca float)")
    void sumaConPrecision() {
        Dinero total = Dinero.pesos("1499.50").sumar(Dinero.pesos("0.50"));
        assertEquals(new BigDecimal("1500.00"), total.monto());
    }

    @Test
    @DisplayName("Se compara por valor y no por identidad")
    void comparaPorValor() {
        Dinero monto = Dinero.pesos(1500);
        assertAll(
                () -> assertTrue(monto.esMayorOIgualA(Dinero.pesos("1499.99"))),
                () -> assertTrue(monto.esMayorOIgualA(Dinero.pesos(1500))),
                () -> assertFalse(monto.esMayorOIgualA(Dinero.pesos("1500.01"))),
                () -> assertTrue(monto.compararCon(Dinero.pesos(1500)) == 0));
    }

    @Test
    @DisplayName("Cero no es positivo: no se pueden registrar pedidos de cero pesos")
    void ceroNoEsPositivo() {
        assertAll(
                () -> assertTrue(Dinero.cero().esCero()),
                () -> assertFalse(Dinero.cero().esPositivo()),
                () -> assertTrue(Dinero.pesos(1).esPositivo()));
    }
}
