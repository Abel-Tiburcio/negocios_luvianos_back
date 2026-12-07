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
import mx.rutaluvianos.identidad.domain.error.CodigoAgotado;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.CodigoVencido;
import mx.rutaluvianos.identidad.domain.evento.CorreoVerificado;

class VerificarCorreoTest {

    private static final String CODIGO_MALO = "000000";

    private final ContextoDePrueba contexto = new ContextoDePrueba();
    private final Correo correo = new Correo(ContextoDePrueba.CORREO);

    @Test
    @DisplayName("El código enviado verifica el correo y deja la cuenta PENDIENTE")
    void verificaElCorreo() {
        UsuarioCreado creado = contexto.registrar();

        ResultadoVerificacion resultado = contexto.verificarCorreo()
                .ejecutar(correo, GeneradorCodigoFijo.CODIGO);

        Usuario usuario = contexto.usuario(creado.id());
        assertAll(
                () -> assertEquals(creado.id(), resultado.id()),
                () -> assertEquals(EstadoUsuario.PENDIENTE, resultado.estado()),
                () -> assertTrue(usuario.estaCorreoVerificado()),
                () -> assertFalse(usuario.estaTelefonoConfirmado()),
                () -> assertEquals(contexto.reloj.ahora(), usuario.correoVerificadoEn().orElseThrow()),
                () -> assertTrue(contexto.codigos
                        .buscarVigente(creado.id(), TipoCodigo.VERIFICAR_CORREO).isEmpty()),
                () -> assertTrue(contexto.publicador.publicados().stream()
                        .anyMatch(CorreoVerificado.class::isInstance)));
    }

    @Test
    @DisplayName("El código viejo no verifica nada: a las 24 h ya venció")
    void elCodigoVencidoNoVerifica() {
        UsuarioCreado creado = contexto.registrar();
        contexto.reloj.avanzar(Duration.ofHours(24));

        CodigoVencido error = assertThrows(CodigoVencido.class,
                () -> contexto.verificarCorreo().ejecutar(correo, GeneradorCodigoFijo.CODIGO));

        assertAll(
                () -> assertEquals(CodigoVencido.MENSAJE, error.getMessage()),
                () -> assertFalse(contexto.usuario(creado.id()).estaCorreoVerificado()));
    }

    @Test
    @DisplayName("Cinco fallos agotan el código: ni el código correcto vuelve a servir")
    void cincoFallosAgotanElCodigo() {
        UsuarioCreado creado = contexto.registrar();

        for (int intento = 1; intento <= 5; intento++) {
            int esperado = intento;
            assertThrows(CodigoInvalido.class,
                    () -> contexto.verificarCorreo().ejecutar(correo, CODIGO_MALO));
            assertEquals(esperado, contexto.codigos
                    .buscarVigente(creado.id(), TipoCodigo.VERIFICAR_CORREO)
                    .orElseThrow()
                    .intentos());
        }

        assertThrows(CodigoAgotado.class,
                () -> contexto.verificarCorreo().ejecutar(correo, GeneradorCodigoFijo.CODIGO));
        assertFalse(contexto.usuario(creado.id()).estaCorreoVerificado());
    }

    @Test
    @DisplayName("Un código ya usado no sirve otra vez (el repositorio ya no lo entrega)")
    void elCodigoNoSirveDosVeces() {
        UsuarioCreado creado = contexto.registrar();
        contexto.verificarCorreo().ejecutar(correo, GeneradorCodigoFijo.CODIGO);

        assertThrows(CodigoInvalido.class,
                () -> contexto.verificarCorreo().ejecutar(correo, GeneradorCodigoFijo.CODIGO));

        assertTrue(contexto.usuario(creado.id()).estaCorreoVerificado());
    }

    @Test
    @DisplayName("Un correo sin cuenta responde lo mismo que un código equivocado")
    void correoInexistenteNoSeRevela() {
        contexto.registrar();

        String sinCuenta = assertThrows(CodigoInvalido.class,
                () -> contexto.verificarCorreo()
                        .ejecutar(new Correo("nadie@correo.com"), GeneradorCodigoFijo.CODIGO))
                .getMessage();
        String codigoMalo = assertThrows(CodigoInvalido.class,
                () -> contexto.verificarCorreo().ejecutar(correo, CODIGO_MALO))
                .getMessage();

        assertAll(
                () -> assertEquals(CodigoInvalido.MENSAJE, sinCuenta),
                () -> assertEquals(sinCuenta, codigoMalo));
    }

    @Test
    @DisplayName("Si el teléfono ya estaba confirmado, verificar el correo activa la cuenta")
    void activaLaCuentaCuandoYaEstabaElTelefono() {
        UsuarioCreado creado = contexto.registrar();
        contexto.sembrarCodigo(creado.id(), TipoCodigo.VERIFICAR_TELEFONO, "654321");
        ResultadoVerificacion trasTelefono = contexto.confirmarTelefono()
                .ejecutar(new Telefono(ContextoDePrueba.TELEFONO), "654321");

        ResultadoVerificacion resultado = contexto.verificarCorreo()
                .ejecutar(correo, GeneradorCodigoFijo.CODIGO);

        assertAll(
                () -> assertEquals(EstadoUsuario.PENDIENTE, trasTelefono.estado()),
                () -> assertEquals(EstadoUsuario.ACTIVO, resultado.estado()),
                () -> assertEquals(EstadoUsuario.ACTIVO, contexto.usuario(creado.id()).estado()));
    }
}
