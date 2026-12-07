package mx.rutaluvianos.identidad.application.caso;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.application.dobles.GeneradorCodigoFijo;
import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dto.ResultadoVerificacion;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.CodigoVencido;
import mx.rutaluvianos.identidad.domain.evento.TelefonoConfirmado;

class ConfirmarTelefonoTest {

    private static final String CODIGO_SMS = "654321";

    private final ContextoDePrueba contexto = new ContextoDePrueba();
    private final Telefono telefono = new Telefono(ContextoDePrueba.TELEFONO);

    @Test
    @DisplayName("El código enviado por SMS confirma el teléfono y deja la cuenta PENDIENTE")
    void confirmaElTelefono() {
        UsuarioCreado creado = contexto.registrar();
        contexto.sembrarCodigo(creado.id(), TipoCodigo.VERIFICAR_TELEFONO, CODIGO_SMS);

        ResultadoVerificacion resultado = contexto.confirmarTelefono().ejecutar(telefono, CODIGO_SMS);

        Usuario usuario = contexto.usuario(creado.id());
        assertAll(
                () -> assertEquals(creado.id(), resultado.id()),
                () -> assertEquals(EstadoUsuario.PENDIENTE, resultado.estado()),
                () -> assertTrue(usuario.estaTelefonoConfirmado()),
                () -> assertFalse(usuario.estaCorreoVerificado()),
                () -> assertEquals(contexto.reloj.ahora(), usuario.telefonoVerificadoEn().orElseThrow()),
                () -> assertTrue(contexto.publicador.publicados().stream()
                        .anyMatch(TelefonoConfirmado.class::isInstance)));
    }

    @Test
    @DisplayName("El código del correo no sirve para confirmar el teléfono")
    void noAceptaElCodigoDelCorreo() {
        UsuarioCreado creado = contexto.registrar();

        assertThrows(CodigoInvalido.class,
                () -> contexto.confirmarTelefono().ejecutar(telefono, GeneradorCodigoFijo.CODIGO));

        assertAll(
                () -> assertFalse(contexto.usuario(creado.id()).estaTelefonoConfirmado()),
                () -> assertTrue(contexto.codigos
                        .buscarVigente(creado.id(), TipoCodigo.VERIFICAR_CORREO).isPresent()));
    }

    @Test
    @DisplayName("El código del SMS vence a los 10 minutos")
    void elCodigoVenceALosDiezMinutos() {
        UsuarioCreado creado = contexto.registrar();
        contexto.sembrarCodigo(creado.id(), TipoCodigo.VERIFICAR_TELEFONO, CODIGO_SMS);
        contexto.reloj.avanzar(Duration.ofMinutes(10));

        CodigoVencido error = assertThrows(CodigoVencido.class,
                () -> contexto.confirmarTelefono().ejecutar(telefono, CODIGO_SMS));

        assertAll(
                () -> assertEquals(CodigoVencido.MENSAJE, error.getMessage()),
                () -> assertFalse(contexto.usuario(creado.id()).estaTelefonoConfirmado()));
    }

    @Test
    @DisplayName("Un teléfono sin cuenta responde el error genérico, no revela nada")
    void telefonoInexistenteNoSeRevela() {
        assertThrows(CodigoInvalido.class, () -> contexto.confirmarTelefono()
                .ejecutar(new Telefono("5512345678"), CODIGO_SMS));
    }

    @Test
    @DisplayName("Si el correo ya estaba verificado, confirmar el teléfono activa la cuenta")
    void activaLaCuentaCuandoYaEstabaElCorreo() {
        UsuarioCreado creado = contexto.registrar();
        contexto.verificarCorreo().ejecutar(new Correo(ContextoDePrueba.CORREO),
                GeneradorCodigoFijo.CODIGO);
        contexto.sembrarCodigo(creado.id(), TipoCodigo.VERIFICAR_TELEFONO, CODIGO_SMS);

        ResultadoVerificacion resultado = contexto.confirmarTelefono().ejecutar(telefono, CODIGO_SMS);

        assertAll(
                () -> assertEquals(EstadoUsuario.ACTIVO, resultado.estado()),
                () -> assertEquals(EstadoUsuario.ACTIVO, contexto.usuario(creado.id()).estado()),
                () -> assertTrue(contexto.usuario(creado.id()).estaCorreoVerificado()));
    }
}
