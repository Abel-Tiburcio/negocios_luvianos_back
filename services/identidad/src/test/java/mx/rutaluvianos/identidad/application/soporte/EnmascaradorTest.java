package mx.rutaluvianos.identidad.application.soporte;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La politica de datos personales en un log (docs/50 seccion 14): cada enmascarado deja ver lo
 * justo para reconocer el dato y nada mas. Un dato nulo o demasiado corto se imprime
 * {@code (oculto)}, nunca completo.
 */
class EnmascaradorTest {

    @Test
    @DisplayName("§14: el correo deja los dos primeros caracteres y el dominio")
    void correoEnmascaraElLocal() {
        assertAll(
                () -> assertEquals("ma***@correo.com", Enmascarador.correo("maria@correo.com")),
                () -> assertEquals("ju***@negocio.mx", Enmascarador.correo("  juan@negocio.mx  ")),
                () -> assertEquals("(oculto)", Enmascarador.correo(null)),
                () -> assertEquals("(oculto)", Enmascarador.correo("")),
                () -> assertEquals("(oculto)", Enmascarador.correo("   ")),
                () -> assertEquals("(oculto)", Enmascarador.correo("a@correo.com"),
                        "un local de un solo caracter no se puede enmascarar"),
                () -> assertEquals("(oculto)", Enmascarador.correo("sin-arroba")),
                () -> assertEquals("(oculto)", Enmascarador.correo("maria@")));
    }

    @Test
    @DisplayName("§14: la IP deja la primera y la última parte")
    void ipEnmascaraLasPartesDeEnMedio() {
        assertAll(
                () -> assertEquals("189.***.***.10", Enmascarador.ip("189.203.45.10")),
                () -> assertEquals("192.***.***.20", Enmascarador.ip("192.168.1.20")),
                () -> assertEquals("(oculto)", Enmascarador.ip(null)),
                () -> assertEquals("(oculto)", Enmascarador.ip("")),
                () -> assertEquals("(oculto)", Enmascarador.ip("1.2.3"),
                        "sin las cuatro partes no se puede enmascarar"),
                () -> assertEquals("(oculto)", Enmascarador.ip("192..1.20")),
                () -> assertEquals("(oculto)", Enmascarador.ip("localhost")));
    }

    @Test
    @DisplayName("§14: el teléfono deja los dos primeros y los dos últimos caracteres")
    void telefonoEnmascaraElCentro() {
        assertAll(
                () -> assertEquals("78***67", Enmascarador.telefono("7891234567")),
                () -> assertEquals("(oculto)", Enmascarador.telefono(null)),
                () -> assertEquals("(oculto)", Enmascarador.telefono("")),
                () -> assertEquals("(oculto)", Enmascarador.telefono("12345"),
                        "con menos de seis caracteres se solaparían los visibles"));
    }

    @Test
    @DisplayName("§14: el identificador se enmascara como correo o como teléfono")
    void identificadorEligeElEnmascarado() {
        assertAll(
                () -> assertEquals("ma***@correo.com",
                        Enmascarador.identificador("maria@correo.com")),
                () -> assertEquals("78***67", Enmascarador.identificador("7891234567")),
                () -> assertEquals("(oculto)", Enmascarador.identificador(null)),
                () -> assertEquals("(oculto)", Enmascarador.identificador("")),
                () -> assertEquals("(oculto)", Enmascarador.identificador("ab"),
                        "con dos caracteres el teléfono no se puede enmascarar sin mostrarlo entero"));
    }
}
