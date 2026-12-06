package mx.rutaluvianos.identidad.application;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dto.SolicitudRegistro;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.application.port.PublicadorEventos;
import mx.rutaluvianos.identidad.domain.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.TipoCodigo;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.error.CorreoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.NombreInvalido;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;

class RegistrarUsuarioTest {

    @Test
    @DisplayName("Registra la cuenta en PENDIENTE con los datos públicos")
    void registraEnPendiente() {
        ContextoDePrueba contexto = new ContextoDePrueba();

        UsuarioCreado creado = contexto.registrar();
        Usuario guardado = contexto.usuarios.buscarPorCorreo(new Correo(ContextoDePrueba.CORREO))
                .orElseThrow();

        assertAll(
                () -> assertEquals(EstadoUsuario.PENDIENTE, creado.estado()),
                () -> assertEquals(creado.id(), guardado.id()),
                () -> assertEquals(EstadoUsuario.PENDIENTE, guardado.estado()),
                () -> assertEquals("María López Ramírez", guardado.nombre().nombreCompleto()),
                () -> assertEquals("+527891234567", guardado.telefono().valor()),
                () -> assertEquals(1, contexto.usuarios.cuantos()));
    }

    @Test
    @DisplayName("Guarda la contraseña cifrada y nunca el texto en claro")
    void guardaLaContrasenaCifrada() {
        ContextoDePrueba contexto = new ContextoDePrueba();

        UsuarioCreado creado = contexto.registrar();
        Usuario guardado = contexto.usuario(creado.id());

        assertAll(
                () -> assertEquals("hash:" + ContextoDePrueba.CONTRASENA, guardado.contrasenaHash()),
                () -> assertNotEquals(ContextoDePrueba.CONTRASENA, guardado.contrasenaHash()),
                () -> assertFalse(guardado.toString().contains(ContextoDePrueba.CONTRASENA)));
    }

    @Test
    @DisplayName("Crea y envía el código del correo con vigencia de 24 h, sin guardarlo en claro")
    void creaYEnviaElCodigoDelCorreo() {
        ContextoDePrueba contexto = new ContextoDePrueba();

        UsuarioCreado creado = contexto.registrar();
        EnviadorCodigoFalso.Envio envio = contexto.enviador.porCorreo().get(0);
        CodigoAcceso codigo = contexto.codigos
                .buscarVigente(creado.id(), TipoCodigo.VERIFICAR_CORREO)
                .orElseThrow();

        assertAll(
                () -> assertEquals(1, contexto.enviador.porCorreo().size()),
                () -> assertEquals(ContextoDePrueba.CORREO, envio.destino()),
                () -> assertEquals(GeneradorCodigoFijo.CODIGO, envio.codigo()),
                () -> assertTrue(contexto.enviador.porSms().isEmpty()),
                () -> assertEquals("hash:" + GeneradorCodigoFijo.CODIGO, codigo.hash()),
                () -> assertNotEquals(GeneradorCodigoFijo.CODIGO, codigo.hash()),
                () -> assertEquals(0, codigo.intentos()),
                () -> assertEquals(contexto.reloj.ahora().plus(Duration.ofHours(24)), codigo.expiraEn()),
                () -> assertEquals(1, contexto.codigos.invalidaciones()));
    }

    @Test
    @DisplayName("Publica UsuarioRegistrado solo después de guardar al usuario")
    void publicaDespuesDeGuardar() {
        ContextoDePrueba contexto = new ContextoDePrueba();
        List<String> rastro = new ArrayList<>();
        PublicadorEventos vigilante = eventos -> {
            boolean yaGuardado = contexto.usuarios.existeCorreo(new Correo(ContextoDePrueba.CORREO));
            rastro.add(yaGuardado + ":" + eventos.get(0).getClass().getSimpleName());
        };

        contexto.registrarCon(vigilante).ejecutar(contexto.solicitud());

        assertEquals(List.of("true:UsuarioRegistrado"), rastro);
    }

    @Test
    @DisplayName("Rechaza un correo ya registrado y no guarda ni envía nada")
    void rechazaCorreoYaRegistrado() {
        ContextoDePrueba contexto = new ContextoDePrueba();
        contexto.sembrarUsuario(ContextoDePrueba.CORREO, "5512345678");

        assertThrows(CorreoYaRegistrado.class, () -> contexto.registrar());

        assertAll(
                () -> assertEquals(1, contexto.usuarios.cuantos()),
                () -> assertTrue(contexto.enviador.porCorreo().isEmpty()));
    }

    @Test
    @DisplayName("Rechaza un teléfono ya registrado aunque el correo sea nuevo")
    void rechazaTelefonoYaRegistrado() {
        ContextoDePrueba contexto = new ContextoDePrueba();
        contexto.sembrarUsuario("otra@correo.com", ContextoDePrueba.TELEFONO);

        assertThrows(TelefonoYaRegistrado.class, () -> contexto.registrar());

        assertAll(
                () -> assertEquals(1, contexto.usuarios.cuantos()),
                () -> assertTrue(contexto.enviador.porCorreo().isEmpty()));
    }

    @Test
    @DisplayName("Un nombre con números se rechaza antes de tocar el repositorio")
    void rechazaNombreInvalido() {
        ContextoDePrueba contexto = new ContextoDePrueba();
        SolicitudRegistro invalida = new SolicitudRegistro(
                "Mar1a", "López", ContextoDePrueba.CORREO, ContextoDePrueba.TELEFONO,
                ContextoDePrueba.CONTRASENA, ContextoDePrueba.NACIMIENTO, false);

        assertThrows(NombreInvalido.class,
                () -> contexto.registrarUsuario().ejecutar(invalida));

        assertAll(
                () -> assertEquals(0, contexto.usuarios.cuantos()),
                () -> assertEquals(0, contexto.codigos.invalidaciones()));
    }
}
