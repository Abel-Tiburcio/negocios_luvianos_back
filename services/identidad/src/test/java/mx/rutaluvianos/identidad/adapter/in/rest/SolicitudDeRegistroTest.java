package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeRegistro;

/**
 * El DTO de entrada nunca deja la contraseña ni los datos completos en un registro
 * (docs/50 §14). No necesita Spring: es una regla de lo que se imprime.
 */
class SolicitudDeRegistroTest {

    @Test
    @DisplayName("toString oculta la contraseña y enmascara correo y teléfono")
    void toStringNoImprimeDatosSensibles() {
        SolicitudDeRegistro solicitud = new SolicitudDeRegistro(
                "Ana", "López Ramírez", "ana.prueba@correo.com", "+527891234567",
                "una frase muy larga 2026", null, false);

        String texto = solicitud.toString();

        assertFalse(texto.contains("una frase muy larga 2026"), "la contraseña no se imprime");
        assertFalse(texto.contains("ana.prueba@correo.com"), "el correo completo no se imprime");
        assertFalse(texto.contains("+527891234567"), "el teléfono completo no se imprime");
        assertTrue(texto.contains("an***@correo.com"), "el correo va enmascarado");
        assertTrue(texto.contains("+5***67"), "el teléfono va enmascarado");
    }
}
