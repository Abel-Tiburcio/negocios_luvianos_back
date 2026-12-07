package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Dinero;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.evento.UsuarioDadoDeBaja;

import mx.rutaluvianos.identidad.domain.error.MotivoRequerido;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;

class UsuarioBajaTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;

    @Test
    @DisplayName("La baja deja el estado BAJA con fecha y motivo")
    void bajaGuardaFechaYEstado() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.darDeBaja("  Ya no quiero la cuenta  ", AHORA.plusSeconds(300));

        assertAll(
                () -> assertEquals(EstadoUsuario.BAJA, usuario.estado()),
                () -> assertEquals(AHORA.plusSeconds(300), usuario.bajaEn().orElseThrow()),
                () -> assertEquals("Ya no quiero la cuenta", usuario.bajaMotivo().orElseThrow()),
                () -> assertFalse(usuario.puedeIniciarSesion()),
                () -> assertFalse(usuario.puedeComprar()));
    }

    @Test
    @DisplayName("La baja anonimiza nombre y telefono (docs/50 seccion 3.2)")
    void bajaAnonimizaDatosPersonales() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.darDeBaja("Derecho de cancelación", AHORA);

        assertAll(
                () -> assertEquals("Usuario Anónimo", usuario.nombre().nombreCompleto()),
                () -> assertEquals(Telefono.anonimizado(), usuario.telefono()),
                () -> assertNotEquals(new NombrePersona("María", "López Ramírez"), usuario.nombre()));
    }

    @Test
    @DisplayName("La baja emite UsuarioDadoDeBaja una sola vez")
    void bajaEmiteEvento() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.darDeBaja("Sin uso", AHORA);

        assertEquals(1, usuario.eventosPendientes().size());
        UsuarioDadoDeBaja evento = (UsuarioDadoDeBaja) usuario.eventosPendientes().getFirst();
        assertAll(
                () -> assertEquals(usuario.id(), evento.usuarioId()),
                () -> assertEquals("Sin uso", evento.motivo()));
    }

    @Test
    @DisplayName("Invariante 4: despues de la baja ninguna operacion revive la cuenta")
    void bajaEsTerminalEnElAgregado() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.darDeBaja("Terminé", AHORA);

        assertAll(
                () -> assertThrows(TransicionInvalida.class, () -> usuario.darDeBaja("Otra vez", AHORA)),
                () -> assertThrows(TransicionInvalida.class, () -> usuario.activar(AHORA)),
                () -> assertThrows(TransicionInvalida.class, () -> usuario.reactivar(AHORA)),
                () -> assertThrows(TransicionInvalida.class, () -> usuario.verificarCorreo(AHORA)),
                () -> assertThrows(TransicionInvalida.class, () -> usuario.confirmarTelefono(AHORA)),
                () -> assertThrows(TransicionInvalida.class, () -> usuario.suspender("motivo", AHORA)),
                () -> assertThrows(TransicionInvalida.class, () -> usuario.bloquear("motivo", AHORA)),
                () -> assertThrows(TransicionInvalida.class,
                        () -> usuario.registrarPedidoEntregado(Dinero.pesos(10), AHORA, Map.of())),
                () -> assertThrows(TransicionInvalida.class,
                        () -> usuario.cambiarContrasena("otro-hash-largo", AHORA)),
                () -> assertThrows(TransicionInvalida.class,
                        () -> usuario.solicitarCambioCorreo(new Correo("otro@correo.com"), AHORA)));
    }

    @Test
    @DisplayName("H-05: una cuenta dada de baja ya no admite calificaciones")
    void bajaNoAdmiteCalificaciones() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.darDeBaja("Terminé", AHORA);

        assertAll(
                () -> assertThrows(TransicionInvalida.class,
                        () -> usuario.actualizarCalificacion(new BigDecimal("3"), AHORA.plusSeconds(10))),
                () -> assertTrue(usuario.calificacionInterna().isEmpty()));
    }

    @Test
    @DisplayName("Una cuenta dada de baja tampoco registra fecha de nacimiento")
    void bajaNoRegistraFechaDeNacimiento() {
        Usuario usuario = UsuarioDePrueba.activoSinFechaDeNacimiento();
        usuario.darDeBaja("Terminé", AHORA);

        assertThrows(TransicionInvalida.class,
                () -> usuario.registrarFechaNacimiento(LocalDate.of(1995, 3, 4), AHORA));
    }

    @Test
    @DisplayName("La baja exige motivo")
    void bajaExigeMotivo() {
        Usuario usuario = UsuarioDePrueba.activo();

        assertAll(
                () -> assertThrows(MotivoRequerido.class, () -> usuario.darDeBaja(null, AHORA)),
                () -> assertThrows(MotivoRequerido.class, () -> usuario.darDeBaja("  ", AHORA)),
                () -> assertEquals(EstadoUsuario.ACTIVO, usuario.estado()));
    }

    @Test
    @DisplayName("La baja descarta el correo pendiente para no dejar datos a medio cambiar")
    void bajaDescartaCorreoPendiente() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.solicitarCambioCorreo(new Correo("nuevo@correo.com"), AHORA.plusSeconds(10));
        usuario.darDeBaja("Baja", AHORA);

        assertAll(
                () -> assertTrue(usuario.correoPendiente().isEmpty()),
                () -> assertTrue(usuario.correoPendienteVerificacionEn().isEmpty()));
    }

    @Test
    @DisplayName("N-07: la baja voluntaria funciona desde PENDIENTE y desde SUSPENDIDO")
    void bajaVoluntariaDesdePendienteYSuspendido() {
        Usuario pendiente = UsuarioDePrueba.registrado();
        pendiente.darDeBaja("Me arrepentí", AHORA);
        Usuario suspendido = UsuarioDePrueba.activo();
        suspendido.suspender("Revisión", AHORA);
        suspendido.darDeBaja("Ya no quiero la cuenta", AHORA);

        assertAll(
                () -> assertEquals(EstadoUsuario.BAJA, pendiente.estado()),
                () -> assertEquals("Me arrepentí", pendiente.bajaMotivo().orElseThrow()),
                () -> assertEquals(EstadoUsuario.BAJA, suspendido.estado()),
                () -> assertEquals(AHORA, suspendido.bajaEn().orElseThrow()),
                () -> assertFalse(pendiente.puedeIniciarSesion()),
                () -> assertFalse(suspendido.puedeIniciarSesion()));
    }

    @Test
    @DisplayName("N-07: desde BLOQUEADO la baja existe pero la ejecuta el admin; BAJA no se repite")
    void bajaDesdeBloqueadoYTerminal() {
        Usuario bloqueado = UsuarioDePrueba.activo();
        bloqueado.bloquear("Orden judicial", AHORA);
        bloqueado.darDeBaja("Baja forzada por el admin", AHORA.plusSeconds(60));

        assertAll(
                () -> assertEquals(EstadoUsuario.BAJA, bloqueado.estado()),
                () -> assertEquals("Baja forzada por el admin", bloqueado.bajaMotivo().orElseThrow()),
                () -> assertThrows(TransicionInvalida.class,
                        () -> bloqueado.darDeBaja("Otra vez", AHORA)));
    }
}
