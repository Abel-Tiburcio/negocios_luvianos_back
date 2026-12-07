package mx.rutaluvianos.identidad.domain.valor;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;

class CorreoTest {

    @Test
    @DisplayName("CP-IDENT-002: Maria@Correo.COM se guarda como maria@correo.com")
    void normalizaMayusculasYEspacios() {
        Correo correo = new Correo("  Maria@Correo.COM ");

        assertAll(
                () -> assertEquals("maria@correo.com", correo.valor()),
                () -> assertEquals(new Correo("maria@correo.com"), correo,
                        "dos escrituras del mismo correo deben ser el mismo objeto de valor"),
                () -> assertTrue(correo.mismoQue(new Correo("MARIA@correo.com"))));
    }

    @Test
    @DisplayName("El dominio del correo se puede consultar sin volver a partir el texto")
    void exponeElDominio() {
        assertEquals("correo.com", new Correo("maria@correo.com").dominio());
    }

    @Test
    @DisplayName("Sin arroba o sin punto en el dominio el correo es invalido")
    void rechazaFormatosIncompletos() {
        assertAll(
                () -> assertThrows(CorreoInvalido.class, () -> new Correo("maria.correo.com")),
                () -> assertThrows(CorreoInvalido.class, () -> new Correo("maria@correo")),
                () -> assertThrows(CorreoInvalido.class, () -> new Correo("maria@@correo.com")),
                () -> assertThrows(CorreoInvalido.class, () -> new Correo("maria con espacio@correo.com")));
    }

    @Test
    @DisplayName("Correo nulo o vacio lanza correo invalido con mensaje al usuario")
    void rechazaVacioYNulo() {
        CorreoInvalido error = assertThrows(CorreoInvalido.class, () -> new Correo(null));
        assertEquals("Revisa tu correo", error.getMessage());
        assertThrows(CorreoInvalido.class, () -> new Correo("   "));
    }

    @Test
    @DisplayName("El punto inicial o doble en la parte local no es un correo valido")
    void rechazaPuntosMalPuestos() {
        assertAll(
                () -> assertThrows(CorreoInvalido.class, () -> new Correo(".maria@correo.com")),
                () -> assertThrows(CorreoInvalido.class, () -> new Correo("maria..lopez@correo.com")),
                () -> assertNotEquals(new Correo("maria@correo.com"), new Correo("lopez@correo.com")));
    }
}
