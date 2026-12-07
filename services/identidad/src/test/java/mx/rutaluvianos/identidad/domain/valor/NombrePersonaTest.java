package mx.rutaluvianos.identidad.domain.valor;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.NombreInvalido;

class NombrePersonaTest {

    @Test
    @DisplayName("Nombre y apellidos con acentos son validos y se normalizan los espacios")
    void aceptaNombreYApellidos() {
        NombrePersona persona = new NombrePersona("  María  Fernanda ", "López   Ramírez");

        assertAll(
                () -> assertEquals("María Fernanda", persona.nombre()),
                () -> assertEquals("López Ramírez", persona.apellidos()),
                () -> assertEquals("María Fernanda López Ramírez", persona.nombreCompleto()));
    }

    @Test
    @DisplayName("CP-IDENT-010: sin apellidos no hay cuenta")
    void rechazaApellidosAusentes() {
        assertAll(
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona("María", null)),
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona("María", "")),
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona("María", "    ")));
    }

    @Test
    @DisplayName("CP-IDENT-010: el nombre solo con espacios o con numeros se rechaza")
    void rechazaEspaciosYNumeros() {
        assertAll(
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona("   ", "López")),
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona("María2", "López")),
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona("María", "123")),
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona(null, "López")));
    }

    @Test
    @DisplayName("Un nombre de un solo caracter o de mas de 60 no es valido")
    void rechazaLongitudesFueraDeRango() {
        String largo = "A".repeat(61);
        assertAll(
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona("M", "López")),
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona("María", largo)));
    }

    @Test
    @DisplayName("Guiones y apostrofos son parte legitima de un nombre")
    void aceptaGuionesYApostrofos() {
        NombrePersona persona = new NombrePersona("Ana-Marié", "O'Connor de la Cruz");
        assertEquals("Ana-Marié O'Connor de la Cruz", persona.nombreCompleto());
    }

    @Test
    @DisplayName("El nombre anonimizado que se guarda al dar de baja sigue siendo valido")
    void nombreAnonimizadoEsValido() {
        NombrePersona anonimo = NombrePersona.anonimizado();
        assertAll(
                () -> assertEquals("Usuario Anónimo", anonimo.nombreCompleto()),
                () -> assertThrows(NombreInvalido.class, () -> new NombrePersona(anonimo.nombre(), " ")));
    }
}
