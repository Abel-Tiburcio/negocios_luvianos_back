package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.evento.UsuarioBloqueado;
import mx.rutaluvianos.identidad.domain.evento.UsuarioSuspendido;

import mx.rutaluvianos.identidad.domain.error.MotivoRequerido;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;

class UsuarioEstadoTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;

    @Test
    @DisplayName("Suspender y bloquear exigen motivo")
    void suspenderExigeMotivo() {
        Usuario usuario = UsuarioDePrueba.activo();

        assertAll(
                () -> assertThrows(MotivoRequerido.class, () -> usuario.suspender(null, AHORA)),
                () -> assertThrows(MotivoRequerido.class, () -> usuario.suspender("   ", AHORA)),
                () -> assertThrows(MotivoRequerido.class, () -> usuario.bloquear("", AHORA)),
                () -> assertEquals(EstadoUsuario.ACTIVO, usuario.estado()));
    }

    @Test
    @DisplayName("Suspender deja SUSPENDIDO, guarda la fecha y emite UsuarioSuspendido")
    void suspenderEmiteEvento() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.suspender("  Pago rechazado  ", AHORA.plusSeconds(120));

        assertAll(
                () -> assertEquals(EstadoUsuario.SUSPENDIDO, usuario.estado()),
                () -> assertEquals(AHORA.plusSeconds(120), usuario.actualizadoEn()),
                () -> assertTrue(usuario.eventosPendientes().getFirst() instanceof UsuarioSuspendido),
                () -> assertEquals("Pago rechazado",
                        ((UsuarioSuspendido) usuario.eventosPendientes().getFirst()).motivo()));
    }

    @Test
    @DisplayName("138: suspender guarda la fecha y el motivo junto al evento")
    void suspenderGuardaFechaYMomentoYMotivo() {
        Usuario usuario = UsuarioDePrueba.activo();
        Instant cuando = AHORA.plusSeconds(120);
        usuario.suspender("  Pago rechazado  ", cuando);

        assertAll(
                () -> assertEquals(cuando, usuario.suspensionEn().orElseThrow()),
                () -> assertEquals("Pago rechazado", usuario.suspensionMotivo().orElseThrow()),
                () -> assertEquals(EstadoUsuario.SUSPENDIDO, usuario.estado()),
                () -> assertEquals("Pago rechazado",
                        ((UsuarioSuspendido) usuario.eventosPendientes().getFirst()).motivo()));
    }

    @Test
    @DisplayName("138: reactivar borra la fecha y el motivo de la suspensión")
    void reactivarLimpiaLaSuspension() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.suspender("Apelación en curso", AHORA);

        assertAll(
                () -> assertTrue(usuario.suspensionEn().isPresent()),
                () -> assertTrue(usuario.suspensionMotivo().isPresent()));

        usuario.reactivar(AHORA.plusSeconds(600));

        assertAll(
                () -> assertEquals(EstadoUsuario.ACTIVO, usuario.estado()),
                () -> assertTrue(usuario.suspensionEn().isEmpty()),
                () -> assertTrue(usuario.suspensionMotivo().isEmpty()));
    }

    @Test
    @DisplayName("138: salir de SUSPENDIDO por bloqueo o baja también limpia sus datos")
    void bloquearODarDeBajaLimpiaLaSuspension() {
        Usuario bloqueado = UsuarioDePrueba.activo();
        bloqueado.suspender("Revisión", AHORA);
        bloqueado.bloquear("Orden judicial", AHORA.plusSeconds(60));

        Usuario baja = UsuarioDePrueba.activo();
        baja.suspender("Revisión", AHORA);
        baja.darDeBaja("Ya no quiero la cuenta", AHORA.plusSeconds(60));

        assertAll(
                () -> assertTrue(bloqueado.suspensionEn().isEmpty()),
                () -> assertTrue(bloqueado.suspensionMotivo().isEmpty()),
                () -> assertFalse(bloqueado.puedeEntrar()),
                () -> assertTrue(baja.suspensionEn().isEmpty()),
                () -> assertTrue(baja.suspensionMotivo().isEmpty()),
                () -> assertFalse(baja.puedeEntrar()));
    }

    @Test
    @DisplayName("No se puede suspender una cuenta bloqueada ni dos veces seguidas")
    void suspenderRespetaTransiciones() {
        Usuario bloqueado = UsuarioDePrueba.activo();
        bloqueado.bloquear("Fraude", AHORA);
        Usuario suspendido = UsuarioDePrueba.activo();
        suspendido.suspender("Revisión", AHORA);

        assertAll(
                () -> assertThrows(TransicionInvalida.class, () -> bloqueado.suspender("Otra vez", AHORA)),
                () -> assertThrows(TransicionInvalida.class, () -> suspendido.suspender("Otra vez", AHORA)));
    }

    @Test
    @DisplayName("Reactivar solo funciona desde SUSPENDIDO y deja la fecha del cambio")
    void reactivarSoloDesdeSuspendido() {
        Usuario suspendido = UsuarioDePrueba.activo();
        suspendido.suspender("Apelación en curso", AHORA);
        suspendido.reactivar(AHORA.plusSeconds(600));

        Usuario activo = UsuarioDePrueba.activo();
        Usuario pendiente = UsuarioDePrueba.registrado();
        Usuario bloqueado = UsuarioDePrueba.activo();
        bloqueado.bloquear("Orden judicial", AHORA);

        assertAll(
                () -> assertEquals(EstadoUsuario.ACTIVO, suspendido.estado()),
                () -> assertEquals(AHORA.plusSeconds(600), suspendido.actualizadoEn()),
                () -> assertTrue(suspendido.puedeComprar()),
                () -> assertThrows(TransicionInvalida.class, () -> activo.reactivar(AHORA)),
                () -> assertThrows(TransicionInvalida.class, () -> pendiente.reactivar(AHORA)),
                () -> assertThrows(TransicionInvalida.class, () -> bloqueado.reactivar(AHORA)));
    }

    @Test
    @DisplayName("Bloquear guarda motivo y fecha, y emite UsuarioBloqueado para auditoria")
    void bloquearGuardaMotivoYFecha() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.bloquear("  Orden de autoridad  ", AHORA.plusSeconds(5));

        assertAll(
                () -> assertEquals(EstadoUsuario.BLOQUEADO, usuario.estado()),
                () -> assertEquals(AHORA.plusSeconds(5), usuario.bloqueadoEn().orElseThrow()),
                () -> assertEquals("Orden de autoridad", usuario.bloqueoMotivo().orElseThrow()),
                () -> assertEquals(AHORA.plusSeconds(5), usuario.actualizadoEn()),
                () -> assertFalse(usuario.puedeIniciarSesion()),
                () -> assertFalse(usuario.puedeComprar()),
                () -> assertFalse(usuario.puedeVender(true)),
                () -> assertEquals(1, usuario.eventosPendientes().size()),
                () -> assertTrue(usuario.eventosPendientes().getFirst() instanceof UsuarioBloqueado),
                () -> assertEquals("Orden de autoridad",
                        ((UsuarioBloqueado) usuario.eventosPendientes().getFirst()).motivo()));
    }

    @Test
    @DisplayName("Una cuenta PENDIENTE fraudulenta si se puede bloquear (docs/50 seccion 4)")
    void bloquearDesdePendiente() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.tomarEventos();
        usuario.bloquear("Registro con datos falsos", AHORA);

        assertAll(
                () -> assertEquals(EstadoUsuario.BLOQUEADO, usuario.estado()),
                () -> assertEquals("Registro con datos falsos", usuario.bloqueoMotivo().orElseThrow()),
                () -> assertFalse(usuario.puedeIniciarSesion()),
                () -> assertTrue(usuario.eventosPendientes().getFirst() instanceof UsuarioBloqueado));
    }

    @Test
    @DisplayName("Una cuenta bloqueada no se vuelve a bloquear")
    void bloquearEsTerminalHaciaSiMismo() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.bloquear("Fraude", AHORA);

        TransicionInvalida error = assertThrows(TransicionInvalida.class,
                () -> usuario.bloquear("Fraude otra vez", AHORA));
        assertTrue(error.getMessage().contains("ya está bloqueada"));
    }

    @Test
    @DisplayName("Una cuenta dada de baja no se bloquea")
    void bloquearEnBajaFalla() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.darDeBaja("Terminé", AHORA);

        assertThrows(TransicionInvalida.class, () -> usuario.bloquear("Fraude", AHORA));
    }

    @Test
    @DisplayName("El diagrama de docs/50 seccion 4 solo permite las transiciones declaradas")
    void transicionesDeclaradas() {
        assertAll(
                () -> assertTrue(EstadoUsuario.PENDIENTE.puedeTransicionarA(EstadoUsuario.ACTIVO)),
                () -> assertTrue(EstadoUsuario.PENDIENTE.puedeTransicionarA(EstadoUsuario.BLOQUEADO)),
                () -> assertTrue(EstadoUsuario.ACTIVO.puedeTransicionarA(EstadoUsuario.SUSPENDIDO)),
                () -> assertTrue(EstadoUsuario.SUSPENDIDO.puedeTransicionarA(EstadoUsuario.ACTIVO)),
                () -> assertTrue(EstadoUsuario.ACTIVO.puedeTransicionarA(EstadoUsuario.BLOQUEADO)),
                () -> assertTrue(EstadoUsuario.ACTIVO.puedeTransicionarA(EstadoUsuario.BAJA)),
                () -> assertTrue(EstadoUsuario.PENDIENTE.puedeTransicionarA(EstadoUsuario.BAJA),
                        "N-07: la baja voluntaria se permite desde PENDIENTE"),
                () -> assertTrue(EstadoUsuario.SUSPENDIDO.puedeTransicionarA(EstadoUsuario.BAJA),
                        "N-07: la baja voluntaria se permite desde SUSPENDIDO"),
                () -> assertTrue(EstadoUsuario.BLOQUEADO.puedeTransicionarA(EstadoUsuario.BAJA),
                        "N-07: la baja forzada la ejecuta el admin"),
                () -> assertFalse(EstadoUsuario.BAJA.puedeTransicionarA(EstadoUsuario.BAJA)),
                () -> assertFalse(EstadoUsuario.PENDIENTE.puedeTransicionarA(EstadoUsuario.SUSPENDIDO)),
                () -> assertFalse(EstadoUsuario.BLOQUEADO.puedeTransicionarA(EstadoUsuario.ACTIVO)),
                () -> assertFalse(EstadoUsuario.BAJA.puedeTransicionarA(EstadoUsuario.ACTIVO)));
    }

    @Test
    @DisplayName("BAJA es terminal para todos los estados")
    void bajaEsTerminal() {
        assertAll(
                () -> assertTrue(EstadoUsuario.BAJA.esTerminal()),
                () -> assertFalse(EstadoUsuario.BAJA.puedeTransicionarA(EstadoUsuario.BAJA)),
                () -> assertFalse(EstadoUsuario.BAJA.puedeTransicionarA(EstadoUsuario.PENDIENTE)),
                () -> assertFalse(EstadoUsuario.BAJA.puedeTransicionarA(EstadoUsuario.ACTIVO)),
                () -> assertFalse(EstadoUsuario.BAJA.puedeTransicionarA(EstadoUsuario.SUSPENDIDO)),
                () -> assertFalse(EstadoUsuario.BAJA.puedeTransicionarA(EstadoUsuario.BLOQUEADO)),
                () -> assertTrue(EstadoUsuario.values().length > 0
                        && java.util.Arrays.stream(EstadoUsuario.values())
                                .allMatch(destino -> !EstadoUsuario.BAJA.puedeTransicionarA(destino))),
                () -> assertFalse(EstadoUsuario.ACTIVO.esTerminal()),
                () -> assertFalse(EstadoUsuario.ACTIVO.puedeTransicionarA(EstadoUsuario.PENDIENTE)));
    }

    @Test
    @DisplayName("Los mensajes dicen el estado real y no mandan a reactivar cuando no aplica")
    void mensajesDeEstadoSonEspecificos() {
        Usuario dadoDeBaja = UsuarioDePrueba.activo();
        dadoDeBaja.darDeBaja("Terminé", AHORA);
        Usuario bloqueado = UsuarioDePrueba.activo();
        bloqueado.bloquear("Fraude", AHORA);

        TransicionInvalida desdeBaja = assertThrows(TransicionInvalida.class,
                () -> dadoDeBaja.activar(AHORA));
        TransicionInvalida desdeBloqueo = assertThrows(TransicionInvalida.class,
                () -> bloqueado.activar(AHORA));
        TransicionInvalida reactivarBloqueado = assertThrows(TransicionInvalida.class,
                () -> bloqueado.reactivar(AHORA));

        assertAll(
                () -> assertTrue(desdeBaja.getMessage().contains("baja")),
                () -> assertFalse(desdeBaja.getMessage().contains("usa reactivar")),
                () -> assertTrue(desdeBloqueo.getMessage().contains("bloqueada")),
                () -> assertFalse(desdeBloqueo.getMessage().contains("usa reactivar")),
                () -> assertTrue(reactivarBloqueado.getMessage().contains("bloqueada")));
    }
}
