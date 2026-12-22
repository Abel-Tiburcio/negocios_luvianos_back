package mx.rutaluvianos.identidad.adapter.out.notificacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.valor.Correo;

/** I15 / H-03: el enviador de desarrollo no deja el enlace ni el correo en claro en ningún mensaje. */
class EnviadorDeInvitacionesDeDesarrolloTest {

    @Test
    @DisplayName("I15: ningún mensaje del registro contiene el enlace ni el correo completo")
    void elRegistroNoTraeElEnlace() {
        Logger logger = (Logger) LoggerFactory.getLogger(EnviadorDeInvitacionesDeDesarrollo.class);
        ListAppender<ILoggingEvent> registros = new ListAppender<>();
        registros.start();
        logger.addAppender(registros);
        try {
            String enlace = "ENLACE-SECRETO-DE-PRUEBA-1234567890abcdefghijklmnop";
            new EnviadorDeInvitacionesDeDesarrollo().enviarPorCorreo(new Correo("ana@correo.com"), enlace,
                    Rol.EMPLEADO, UUID.randomUUID(), Instant.now());

            assertEquals(1, registros.list.size());
            ILoggingEvent evento = registros.list.getFirst();
            assertFalse(evento.getFormattedMessage().contains(enlace), evento.getFormattedMessage());
            assertFalse(evento.getFormattedMessage().contains("ana@correo.com"), evento.getFormattedMessage());
            assertFalse(evento.getArgumentArray() != null
                    && Arrays.toString(evento.getArgumentArray()).contains(enlace));
        } finally {
            logger.detachAppender(registros);
        }
    }
}
