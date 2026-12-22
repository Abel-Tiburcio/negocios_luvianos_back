package mx.rutaluvianos.identidad.application.caso;

import static mx.rutaluvianos.identidad.application.caso.ContextoDeInvitaciones.NEGOCIO_X;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.DemasiadasPeticiones;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;

/** R7 (docs/85 §5, docs/83 §9): el tope de invitaciones por persona que invita: 20 por hora por defecto. */
class ServicioInvitarPersonaLimiteTest {

    private final ContextoDeInvitaciones c = new ContextoDeInvitaciones();

    @Test
    @DisplayName("R7 [abuso]: un dueño manda 20 invitaciones en una hora y la 21.ª da 429 sin guardar, sin correo y sin auditoría")
    void r7_laVeintiunaEsRechazada() {
        Usuario dueno = c.sembrarConRol("dueno@negocio.com", Rol.DUENO, NEGOCIO_X);
        for (int i = 0; i < 20; i++) {
            c.invitarComo(dueno.id(), "ana%d@correo.com".formatted(i), "empleado", NEGOCIO_X);
        }
        int auditorias = c.libreta.auditorias.size();

        DemasiadasPeticiones error = assertThrows(DemasiadasPeticiones.class,
                () -> c.invitarComo(dueno.id(), "ana99@correo.com", "empleado", NEGOCIO_X));

        assertEquals(20, c.enviador.enviados().size(), "las 20 anteriores se atendieron y la 21.ª no manda correo");
        assertEquals(auditorias, c.libreta.auditorias.size(), "R12: el rechazo por tasa no se audita");
        assertTrue(error.espera().toSeconds() >= 1);
    }

    @Test
    @DisplayName("R7: el tope es por persona: otro dueño tiene su propio cupo; y pasada la hora el primero vuelve a poder")
    void r7_porPersonaYSeLibera() {
        Usuario dueno = c.sembrarConRol("dueno@negocio.com", Rol.DUENO, NEGOCIO_X);
        UUID otroNegocio = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Usuario otro = c.sembrarConRol("otro@negocio.com", Rol.DUENO, otroNegocio);
        for (int i = 0; i < 20; i++) {
            c.invitarComo(dueno.id(), "ana%d@correo.com".formatted(i), "empleado", NEGOCIO_X);
        }
        assertThrows(DemasiadasPeticiones.class,
                () -> c.invitarComo(dueno.id(), "ana99@correo.com", "empleado", NEGOCIO_X));

        c.invitarComo(otro.id(), "bea@correo.com", "empleado", otroNegocio);
        c.reloj.avanzar(Duration.ofMinutes(61));
        c.invitarComo(dueno.id(), "ana99@correo.com", "empleado", NEGOCIO_X);
    }
}
