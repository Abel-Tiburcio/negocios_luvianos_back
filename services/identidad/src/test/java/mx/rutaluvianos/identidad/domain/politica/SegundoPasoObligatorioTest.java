package mx.rutaluvianos.identidad.domain.politica;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.estado.Rol;

/** S1 y S2: quién tiene que pasar el segundo paso y quién no (decisión 64). */
class SegundoPasoObligatorioTest {

    @Test
    @DisplayName("S1: admin, operador, soporte y cobranza lo exigen")
    void exigenElPersonalDePlataforma() {
        assertEquals(Set.of(Rol.ADMIN, Rol.OPERADOR, Rol.SOPORTE, Rol.COBRANZA), SegundoPasoObligatorio.roles());
        for (Rol rol : Set.of(Rol.ADMIN, Rol.OPERADOR, Rol.SOPORTE, Rol.COBRANZA)) {
            assertTrue(SegundoPasoObligatorio.exige(rol), rol.name());
            assertTrue(SegundoPasoObligatorio.exigeElCodigo(rol.codigo()), rol.name());
        }
    }

    @Test
    @DisplayName("S2: cliente, dueño, encargado, empleado y repartidor (y transportista) no lo exigen")
    void losDemasNoCambian() {
        for (Rol rol : Set.of(Rol.CLIENTE, Rol.DUENO, Rol.ENCARGADO, Rol.EMPLEADO, Rol.REPARTIDOR, Rol.TRANSPORTISTA)) {
            assertFalse(SegundoPasoObligatorio.exige(rol), rol.name());
            assertFalse(SegundoPasoObligatorio.exigeElCodigo(rol.codigo()), rol.name());
        }
        assertFalse(SegundoPasoObligatorio.exigeElCodigo("inventado"));
        assertFalse(SegundoPasoObligatorio.exigeElCodigo(null));
    }
}
