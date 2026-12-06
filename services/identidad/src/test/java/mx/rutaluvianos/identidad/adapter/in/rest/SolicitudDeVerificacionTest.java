package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeVerificacion;

/**
 * El DTO de verificación nunca deja el código ni el identificador completo en un registro
 * (docs/50 §14) y exige los seis dígitos en el borde. No necesita Spring.
 */
class SolicitudDeVerificacionTest {

    private final Validator validador =
            Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    @DisplayName("toString oculta el código y enmascara el identificador")
    void toStringNoImprimeElCodigo() {
        SolicitudDeVerificacion correo = new SolicitudDeVerificacion(
                "ana.prueba@correo.com", "123456");
        SolicitudDeVerificacion telefono = new SolicitudDeVerificacion(
                "+527891234567", "123456");

        assertFalse(correo.toString().contains("123456"), "el código no se imprime");
        assertFalse(telefono.toString().contains("123456"), "el código no se imprime");
        assertFalse(correo.toString().contains("ana.prueba@correo.com"),
                "el correo completo no se imprime");
        assertFalse(telefono.toString().contains("+527891234567"),
                "el teléfono completo no se imprime");
        assertTrue(correo.toString().contains("an***@correo.com"), "el correo va enmascarado");
        assertTrue(telefono.toString().contains("+5***67"), "el teléfono va enmascarado");
    }

    @Test
    @DisplayName("El borde exige exactamente seis dígitos y un identificador no vacío")
    void validaElFormatoDelCodigo() {
        Set<ConstraintViolation<SolicitudDeVerificacion>> cincoDigitos = validador.validate(
                new SolicitudDeVerificacion("ana.prueba@correo.com", "12345"));
        Set<ConstraintViolation<SolicitudDeVerificacion>> conLetras = validador.validate(
                new SolicitudDeVerificacion("ana.prueba@correo.com", "12a456"));
        Set<ConstraintViolation<SolicitudDeVerificacion>> sinIdentificador = validador.validate(
                new SolicitudDeVerificacion(" ", "123456"));
        Set<ConstraintViolation<SolicitudDeVerificacion>> correcta = validador.validate(
                new SolicitudDeVerificacion("ana.prueba@correo.com", "123456"));

        assertFalse(cincoDigitos.isEmpty(), "cinco dígitos no pasan");
        assertFalse(conLetras.isEmpty(), "las letras no pasan");
        assertFalse(sinIdentificador.isEmpty(), "el identificador es obligatorio");
        assertTrue(correcta.isEmpty(), "seis dígitos y correo: válido");
    }
}
