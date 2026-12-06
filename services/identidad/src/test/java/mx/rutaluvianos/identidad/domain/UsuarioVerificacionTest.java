package mx.rutaluvianos.identidad.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.evento.CorreoVerificado;
import mx.rutaluvianos.identidad.domain.evento.TelefonoConfirmado;

import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoActivo;

class UsuarioVerificacionTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;

    @Test
    @DisplayName("Verificar el correo guarda la fecha y emite CorreoVerificado")
    void verificarCorreoEmiteEvento() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.tomarEventos();
        usuario.verificarCorreo(AHORA.plusSeconds(30));

        assertAll(
                () -> assertTrue(usuario.estaCorreoVerificado()),
                () -> assertEquals(AHORA.plusSeconds(30), usuario.correoVerificadoEn().orElseThrow()),
                () -> assertTrue(usuario.tomarEventos().get(0) instanceof CorreoVerificado));
    }

    @Test
    @DisplayName("Verificar dos veces el correo es idempotente: no falla ni repite evento")
    void verificarCorreoEsIdempotente() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.tomarEventos();
        usuario.verificarCorreo(AHORA);
        usuario.verificarCorreo(AHORA.plusSeconds(3600));

        assertAll(
                () -> assertEquals(1, usuario.eventosPendientes().size()),
                () -> assertEquals(AHORA, usuario.correoVerificadoEn().orElseThrow()),
                () -> assertEquals(AHORA, usuario.actualizadoEn()));
    }

    @Test
    @DisplayName("Confirmar el telefono guarda la fecha y emite TelefonoConfirmado")
    void confirmarTelefonoEmiteEvento() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.tomarEventos();
        usuario.confirmarTelefono(AHORA.plusSeconds(10));

        assertAll(
                () -> assertTrue(usuario.estaTelefonoConfirmado()),
                () -> assertEquals(AHORA.plusSeconds(10), usuario.telefonoVerificadoEn().orElseThrow()),
                () -> assertTrue(usuario.tomarEventos().get(0) instanceof TelefonoConfirmado));
    }

    @Test
    @DisplayName("Confirmar dos veces el telefono tambien es idempotente")
    void confirmarTelefonoEsIdempotente() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.tomarEventos();
        usuario.confirmarTelefono(AHORA);
        usuario.confirmarTelefono(AHORA.plusSeconds(5));

        assertEquals(1, usuario.eventosPendientes().size());
    }

    @Test
    @DisplayName("Invariante 3: sin telefono confirmado no se puede activar")
    void noActivaSinTelefono() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.verificarCorreo(AHORA);

        UsuarioNoActivo error = assertThrows(UsuarioNoActivo.class, () -> usuario.activar(AHORA));
        assertAll(
                () -> assertEquals(EstadoUsuario.PENDIENTE, usuario.estado()),
                () -> assertEquals("Confirma tu correo y teléfono para continuar", error.getMessage()));
    }

    @Test
    @DisplayName("Invariante 3: sin correo verificado no se puede activar")
    void noActivaSinCorreo() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.confirmarTelefono(AHORA);

        assertThrows(UsuarioNoActivo.class, () -> usuario.activar(AHORA));
        assertEquals(EstadoUsuario.PENDIENTE, usuario.estado());
    }

    @Test
    @DisplayName("Con correo y telefono verificados la cuenta queda ACTIVA y actualizada")
    void activaConAmbasVerificaciones() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.verificarCorreo(AHORA);
        usuario.confirmarTelefono(AHORA);
        usuario.activar(AHORA.plusSeconds(60));

        assertAll(
                () -> assertEquals(EstadoUsuario.ACTIVO, usuario.estado()),
                () -> assertTrue(usuario.puedeComprar()),
                () -> assertTrue(usuario.puedeIniciarSesion()),
                () -> assertEquals(AHORA.plusSeconds(60), usuario.actualizadoEn()));
    }

    @Test
    @DisplayName("Activar una cuenta ya activa no falla (idempotente)")
    void activarEsIdempotente() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.activar(AHORA.plusSeconds(1));
        assertEquals(EstadoUsuario.ACTIVO, usuario.estado());
    }

    @Test
    @DisplayName("Una cuenta suspendida no se activa con activar(): se reactiva")
    void activarNoReviveSuspendidos() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.suspender("Revisión de datos", AHORA.plusSeconds(10));

        TransicionInvalida error = assertThrows(TransicionInvalida.class,
                () -> usuario.activar(AHORA.plusSeconds(20)));
        assertAll(
                () -> assertEquals(EstadoUsuario.SUSPENDIDO, usuario.estado()),
                () -> assertTrue(error.getMessage().contains("usa reactivar")));
    }
}
