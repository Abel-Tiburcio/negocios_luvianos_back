package mx.rutaluvianos.identidad.application.soporte;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dobles.LibretaEnMemoria;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;

/**
 * El orden y la cancelacion de {@link OperacionAuditadaTransaccional} en Java puro (docs/83 U1, U2
 * y U5; decision 254). La prueba contra PostgreSQL real, con rollback de verdad, es
 * {@code AuditoriaTransaccionalTest}.
 */
class OperacionAuditadaTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");

    private final LibretaEnMemoria libreta = new LibretaEnMemoria();
    private final OperacionAuditada ejecutor =
            new OperacionAuditadaTransaccional(libreta.transaccion(), libreta.registro());

    private static EventoDeAuditoria evento(ResultadoDeAuditoria resultado) {
        return EventoDeAuditoria.nuevo("DAR_ROL", "usuario_rol", resultado, OrigenDeAuditoria.WEB, AHORA);
    }

    @Test
    @DisplayName("U1: si la operacion sale bien, queda la operacion y exactamente una fila de auditoria OK")
    void exitoDejaUnaFila() {
        String resultado = ejecutor.ejecutar(
                () -> {
                    libreta.operaciones.add("rol dado");
                    return "listo";
                },
                r -> evento(ResultadoDeAuditoria.OK),
                rechazo -> evento(ResultadoDeAuditoria.NEGADO));

        assertEquals("listo", resultado);
        assertEquals(List.of("rol dado"), libreta.operaciones);
        assertEquals(1, libreta.auditorias.size());
        assertEquals(ResultadoDeAuditoria.OK, libreta.auditorias.getFirst().resultado());
    }

    @Test
    @DisplayName("U2: si el dominio rechaza, no queda la operacion pero si una fila NEGADO, y el rechazo sigue igual")
    void rechazoDejaFilaNegado() {
        CodigoInvalido rechazo = new CodigoInvalido();

        CodigoInvalido lanzado = assertThrows(CodigoInvalido.class, () -> ejecutor.ejecutar(
                () -> {
                    libreta.operaciones.add("escritura a medias");
                    throw rechazo;
                },
                r -> evento(ResultadoDeAuditoria.OK),
                e -> evento(ResultadoDeAuditoria.NEGADO)));

        assertSame(rechazo, lanzado);
        assertTrue(libreta.operaciones.isEmpty(), "la operacion rechazada no deja nada");
        assertEquals(1, libreta.auditorias.size());
        assertEquals(ResultadoDeAuditoria.NEGADO, libreta.auditorias.getFirst().resultado());
    }

    @Test
    @DisplayName("U5: si falla escribir la auditoria de un exito, la operacion se cancela y se avisa")
    void fallaLaAuditoriaSeCancelaLaOperacion() {
        libreta.fallaAlAuditar = new IllegalStateException("base caida");

        assertThrows(IllegalStateException.class, () -> ejecutor.ejecutar(
                () -> {
                    libreta.operaciones.add("rol dado");
                    return "listo";
                },
                r -> evento(ResultadoDeAuditoria.OK),
                e -> evento(ResultadoDeAuditoria.NEGADO)));

        assertTrue(libreta.operaciones.isEmpty(), "sin rastro no hay operacion");
        assertTrue(libreta.auditorias.isEmpty());
    }

    @Test
    @DisplayName("si falla la auditoria de un rechazo, se lanza el rechazo original con el fallo anotado")
    void fallaAuditarUnRechazo() {
        libreta.fallaAlAuditar = new AuditoriaNoRegistrada("DAR_ROL", "org.postgresql.util.PSQLException", "23514");
        CodigoInvalido rechazo = new CodigoInvalido();

        CodigoInvalido lanzado = assertThrows(CodigoInvalido.class, () -> ejecutor.ejecutar(
                () -> {
                    throw rechazo;
                },
                r -> evento(ResultadoDeAuditoria.OK),
                e -> evento(ResultadoDeAuditoria.NEGADO)));

        assertSame(rechazo, lanzado);
        assertEquals(1, lanzado.getSuppressed().length);
    }

    @Test
    @DisplayName("R-4: si el fallo de auditar el rechazo es de otra clase, NO se adjunta al rechazo (puede traer la fila)")
    void otroFalloNoSeAdjunta() {
        libreta.fallaAlAuditar = new IllegalStateException("fila: clave=SECRETO");
        CodigoInvalido rechazo = new CodigoInvalido();

        CodigoInvalido lanzado = assertThrows(CodigoInvalido.class, () -> ejecutor.ejecutar(
                () -> {
                    throw rechazo;
                },
                r -> evento(ResultadoDeAuditoria.OK),
                e -> evento(ResultadoDeAuditoria.NEGADO)));

        assertSame(rechazo, lanzado);
        assertEquals(0, lanzado.getSuppressed().length);
    }

    @Test
    @DisplayName("un error tecnico de la operacion no se audita como negado")
    void errorTecnicoNoEsNegado() {
        assertThrows(IllegalStateException.class, () -> ejecutor.ejecutar(
                () -> {
                    throw new IllegalStateException("fallo tecnico");
                },
                r -> evento(ResultadoDeAuditoria.OK),
                e -> evento(ResultadoDeAuditoria.NEGADO)));

        assertTrue(libreta.auditorias.isEmpty());
    }

    @Test
    @DisplayName("H-5: si falla auditar un rechazo queda un log con la clase del fallo y SIN su mensaje")
    void fallaAuditarUnRechazoDejaLogSinDatos() {
        java.util.logging.Logger logger = java.util.logging.Logger.getLogger(
                OperacionAuditadaTransaccional.class.getName());
        List<String> mensajes = new java.util.ArrayList<>();
        java.util.logging.Handler capturador = new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord registro) {
                mensajes.add(new java.util.logging.SimpleFormatter().formatMessage(registro));
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        logger.addHandler(capturador);
        libreta.fallaAlAuditar = new IllegalStateException("fila: ip=10.9.8.7 clave=SECRETO-EN-EL-MENSAJE");
        try {
            assertThrows(CodigoInvalido.class, () -> ejecutor.ejecutar(
                    () -> {
                        throw new CodigoInvalido();
                    },
                    r -> evento(ResultadoDeAuditoria.OK),
                    e -> evento(ResultadoDeAuditoria.NEGADO)));
        } finally {
            logger.removeHandler(capturador);
        }

        assertEquals(1, mensajes.size(), "debe quedar exactamente un log");
        assertTrue(mensajes.getFirst().contains("IllegalStateException"), mensajes.getFirst());
        assertFalse(mensajes.getFirst().contains("SECRETO-EN-EL-MENSAJE"), mensajes.getFirst());
        assertFalse(mensajes.getFirst().contains("10.9.8.7"), mensajes.getFirst());
    }
}
