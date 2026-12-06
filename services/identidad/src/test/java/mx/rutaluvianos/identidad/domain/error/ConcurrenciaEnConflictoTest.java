package mx.rutaluvianos.identidad.domain.error;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Prueba de la excepción de conflicto de versión (decisión 158, entrega 5d). */
class ConcurrenciaEnConflictoTest {

    @Test
    @DisplayName("es un ErrorDominio con mensaje fijo y no revela qué dato cambió")
    void esUnErrorDeDominioConMensajeFijo() {
        ConcurrenciaEnConflicto error = new ConcurrenciaEnConflicto();

        assertAll(
                () -> assertInstanceOf(ErrorDominio.class, error),
                () -> assertEquals("Otra operación cambió estos datos. Vuelve a intentarlo",
                        error.getMessage()),
                () -> assertEquals(ConcurrenciaEnConflicto.MENSAJE, error.getMessage()));
    }
}
