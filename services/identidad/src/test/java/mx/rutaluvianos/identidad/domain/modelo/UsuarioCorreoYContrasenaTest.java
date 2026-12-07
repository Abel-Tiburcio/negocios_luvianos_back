package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.valor.Correo;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.evento.CorreoVerificado;

import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.HashInvalido;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;

class UsuarioCorreoYContrasenaTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;

    @Test
    @DisplayName("Cambiar contrasena guarda el hash nuevo, la fecha del cambio y la de actualizacion")
    void cambiarContrasenaGuardaHashYFecha() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.cambiarContrasena("$argon2id$v=19$nuevoHash", AHORA.plusSeconds(900));

        assertAll(
                () -> assertEquals("$argon2id$v=19$nuevoHash", usuario.contrasenaHash()),
                () -> assertEquals(AHORA.plusSeconds(900), usuario.contrasenaActualizadaEn().orElseThrow()),
                () -> assertEquals(AHORA.plusSeconds(900), usuario.actualizadoEn()),
                () -> assertNotEquals(UsuarioDePrueba.HASH, usuario.contrasenaHash()));
    }

    @Test
    @DisplayName("Cambiar contrasena rechaza hash vacio y hash repetido")
    void cambiarContrasenaValidaHash() {
        Usuario usuario = UsuarioDePrueba.activo();

        assertAll(
                () -> assertThrows(HashInvalido.class, () -> usuario.cambiarContrasena("  ", AHORA)),
                () -> assertThrows(HashInvalido.class,
                        () -> usuario.cambiarContrasena(UsuarioDePrueba.HASH, AHORA)),
                () -> assertEquals(UsuarioDePrueba.HASH, usuario.contrasenaHash()),
                () -> assertTrue(usuario.contrasenaActualizadaEn().isEmpty()));
    }

    @Test
    @DisplayName("Invariante 2: pedir correo nuevo no cambia el correo hasta confirmarlo")
    void solicitarCambioNoCambiaElCorreo() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.solicitarCambioCorreo(new Correo("Nueva@Correo.COM"), AHORA.plusSeconds(30));

        assertAll(
                () -> assertEquals(new Correo("maria@correo.com"), usuario.correo()),
                () -> assertEquals(new Correo("nueva@correo.com"), usuario.correoPendiente().orElseThrow()),
                () -> assertEquals(AHORA.plusSeconds(30),
                        usuario.correoPendienteVerificacionEn().orElseThrow(),
                        "la fecha de solicitud la escribe este unico metodo"),
                () -> assertTrue(usuario.eventosPendientes().isEmpty()));
    }

    @Test
    @DisplayName("El correo nuevo tiene que ser distinto al actual")
    void solicitarCambioRechazaElMismoCorreo() {
        Usuario usuario = UsuarioDePrueba.activo();
        assertThrows(CorreoInvalido.class,
                () -> usuario.solicitarCambioCorreo(new Correo("MARIA@correo.com"), AHORA));
        assertTrue(usuario.correoPendienteVerificacionEn().isEmpty());
    }

    @Test
    @DisplayName("Confirmar el cambio aplica el correo, lo marca verificado y emite evento")
    void confirmarCambioAplicaCorreo() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.solicitarCambioCorreo(new Correo("nueva@correo.com"), AHORA);
        usuario.confirmarCambioCorreo(AHORA.plusSeconds(120));

        assertAll(
                () -> assertEquals(new Correo("nueva@correo.com"), usuario.correo()),
                () -> assertTrue(usuario.correoPendiente().isEmpty()),
                () -> assertTrue(usuario.correoPendienteVerificacionEn().isEmpty(),
                        "al confirmar se limpia la fecha de solicitud"),
                () -> assertEquals(AHORA.plusSeconds(120), usuario.correoVerificadoEn().orElseThrow()),
                () -> assertTrue(usuario.eventosPendientes().getFirst() instanceof CorreoVerificado),
                () -> assertTrue(usuario.puedeComprar()));
    }

    @Test
    @DisplayName("Confirmar un cambio sin haberlo solicitado es un error de programacion")
    void confirmarSinPendienteFalla() {
        Usuario usuario = UsuarioDePrueba.activo();
        assertThrows(TransicionInvalida.class, () -> usuario.confirmarCambioCorreo(AHORA));
    }
}
