package mx.rutaluvianos.identidad.domain.valor;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.ContrasenaDebil;

class ContrasenaTest {

    @Test
    @DisplayName("CP-IDENT-003: ocho caracteres se rechaza con 'Mínimo 10 caracteres'")
    void rechazaContrasenaCorta() {
        ContrasenaDebil error = assertThrows(ContrasenaDebil.class, () -> new Contrasena("12345678"));

        assertAll(
                () -> assertEquals("Mínimo 10 caracteres", error.getMessage()),
                () -> assertThrows(ContrasenaDebil.class, () -> new Contrasena("         ")),
                () -> assertThrows(ContrasenaDebil.class, () -> new Contrasena(null)));
    }

    @Test
    @DisplayName("Diez caracteres ya es una contrasena valida")
    void aceptaDiezCaracteres() {
        Contrasena contrasena = new Contrasena("0123456789");
        assertAll(
                () -> assertEquals(10, contrasena.longitud()),
                () -> assertTrue(contrasena.esIgualA("0123456789")),
                () -> assertFalse(contrasena.esIgualA("012345678")));
    }

    @Test
    @DisplayName("La contrasena no puede ser el correo del usuario")
    void rechazaIgualAlCorreo() {
        Correo correo = new Correo("maria@correo.com");
        Contrasena contrasena = new Contrasena("Maria@Correo.com");

        ContrasenaDebil error = assertThrows(ContrasenaDebil.class,
                () -> contrasena.validarDistintaDe(correo, new Telefono("7891234567")));
        assertTrue(error.getMessage().contains("correo"));
    }

    @Test
    @DisplayName("La contrasena no puede ser el telefono del usuario, ni con prefijo ni sin el")
    void rechazaIgualAlTelefono() {
        Correo correo = new Correo("maria@correo.com");
        Telefono telefono = new Telefono("7891234567");

        assertAll(
                () -> assertThrows(ContrasenaDebil.class,
                        () -> new Contrasena("7891234567").validarDistintaDe(correo, telefono)),
                () -> assertThrows(ContrasenaDebil.class,
                        () -> new Contrasena("+527891234567").validarDistintaDe(correo, telefono)));
    }

    @Test
    @DisplayName("H-08: la regla no se evade escribiendo el telefono con guiones, espacios o puntos")
    void rechazaTelefonoConSeparadores() {
        Correo correo = new Correo("maria@correo.com");
        Telefono telefono = new Telefono("7891234567");

        assertAll(
                () -> assertThrows(ContrasenaDebil.class,
                        () -> new Contrasena("789-123-4567").validarDistintaDe(correo, telefono)),
                () -> assertThrows(ContrasenaDebil.class,
                        () -> new Contrasena("789 123 4567").validarDistintaDe(correo, telefono)),
                () -> assertThrows(ContrasenaDebil.class,
                        () -> new Contrasena("789.123.4567").validarDistintaDe(correo, telefono)),
                () -> assertThrows(ContrasenaDebil.class,
                        () -> new Contrasena("(789) 123-4567").validarDistintaDe(correo, telefono)));
    }

    @Test
    @DisplayName("Una contrasena distinta de correo y telefono pasa la validacion")
    void aceptaContrasenaDistinta() {
        new Contrasena("gato-azul-2026").validarDistintaDe(new Correo("maria@correo.com"), new Telefono("7891234567"));
    }

    @Test
    @DisplayName("La contrasena en claro nunca aparece al imprimir el objeto")
    void toStringNoLlevaLaContrasena() {
        Contrasena contrasena = new Contrasena("secreto-largo-2026");
        assertFalse(contrasena.toString().contains("secreto"));
    }
}
