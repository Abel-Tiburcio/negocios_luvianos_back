package mx.rutaluvianos.identidad.domain.valor;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.TelefonoInvalido;

class TelefonoTest {

    @Test
    @DisplayName("Diez digitos nacionales se normalizan a E.164 con +52")
    void normalizaADiezDigitosConPrefijo() {
        assertAll(
                () -> assertEquals("+527891234567", new Telefono("7891234567").valor()),
                () -> assertEquals("+527891234567", new Telefono("+527891234567").valor()),
                () -> assertEquals("+527891234567", new Telefono("527891234567").valor()));
    }

    @Test
    @DisplayName("El formato con espacios, puntos o guiones tambien se acepta")
    void limpiaSeparadores() {
        assertEquals("+527891234567", new Telefono("789 123-4567").valor());
        assertEquals("+527891234567", new Telefono("(789) 123.4567").valor());
    }

    @Test
    @DisplayName("Nueve u once digitos no son un telefono mexicano")
    void rechazaLongitudIncorrecta() {
        TelefonoInvalido error = assertThrows(TelefonoInvalido.class, () -> new Telefono("789123456"));
        assertTrue(error.getMessage().contains("10"));
        assertAll(
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono("78912345678")),
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono("+5278912345")));
    }

    @Test
    @DisplayName("Letras o telefono nulo se rechazan: sin telefono no hay cuenta (CP-IDENT-008)")
    void rechazaLetrasYNulo() {
        assertAll(
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono("78912345AB")),
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono(null)),
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono("")));
    }

    @Test
    @DisplayName("El telefono anonimizado existe pero ya no identifica a nadie")
    void telefonoAnonimizado() {
        Telefono anonimo = Telefono.anonimizado();
        assertAll(
                () -> assertEquals("+520000000000", anonimo.valor()),
                () -> assertEquals("0000000000", anonimo.nacional()),
                () -> assertNotEquals(new Telefono("7891234567"), anonimo));
    }

    @Test
    @DisplayName("H-07: el marcador de baja esta reservado y el constructor normal lo rechaza")
    void marcadorAnonimizadoEstaReservado() {
        assertAll(
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono("0000000000")),
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono("+520000000000")),
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono("520000000000")),
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono("000-000-0000")),
                () -> assertThrows(TelefonoInvalido.class, () -> new Telefono("(000) 000 0000")),
                () -> assertEquals("+520000000000", Telefono.anonimizado().valor()));
    }
}
