package mx.rutaluvianos.identidad.application.caso;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.application.dobles.EnviadorCodigoFalso;
import mx.rutaluvianos.identidad.application.dobles.GeneradorCodigoFijo;
import mx.rutaluvianos.identidad.domain.evento.UsuarioRegistrado;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.caso.RegistrarUsuario;
import mx.rutaluvianos.identidad.application.dto.SolicitudRegistro;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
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
    @DisplayName("H-01: la solicitud de registro no imprime la contraseña en claro")
    void toStringNoLlevaLaContrasena() {
        ContextoDePrueba contexto = new ContextoDePrueba();
        SolicitudRegistro solicitud = contexto.solicitud();
        String texto = solicitud.toString();

        assertAll(
                () -> assertFalse(texto.contains(ContextoDePrueba.CONTRASENA),
                        "la contraseña no puede aparecer en un log"),
                () -> assertTrue(texto.contains("contrasena=oculta")));
    }

    @Test
    @DisplayName("§14: la solicitud de registro enmascara el correo y el teléfono y no imprime el nombre")
    void toStringEnmascaraLosDatosPersonales() {
        SolicitudRegistro solicitud = new ContextoDePrueba().solicitud();
        String texto = solicitud.toString();

        assertAll(
                () -> assertTrue(texto.contains("ma***@correo.com"),
                        "se dejan los dos primeros caracteres y el dominio"),
                () -> assertFalse(texto.contains(ContextoDePrueba.CORREO)),
                () -> assertTrue(texto.contains("78***67"),
                        "del teléfono solo quedan los extremos"),
                () -> assertFalse(texto.contains(ContextoDePrueba.TELEFONO)),
                () -> assertFalse(texto.contains("López"),
                        "el nombre no se imprime en un DTO de entrada"));
    }

    @Test
    @DisplayName("§14: el usuario creado se imprime con id, estado y datos enmascarados")
    void usuarioCreadoNoImprimeDatosPersonalesCompletos() {
        UsuarioCreado creado = new ContextoDePrueba().registrar();
        String texto = creado.toString();

        assertAll(
                () -> assertTrue(texto.contains(creado.id().toString())),
                () -> assertTrue(texto.contains(creado.estado().etiqueta())),
                () -> assertTrue(texto.contains("ma***@correo.com")),
                () -> assertFalse(texto.contains(ContextoDePrueba.CORREO)),
                () -> assertFalse(texto.contains(ContextoDePrueba.TELEFONO)),
                () -> assertFalse(texto.contains("López"),
                        "en un log basta el id"));
    }

    @Test
    @DisplayName("Crea y envía el código del correo con vigencia de 24 h, sin guardarlo en claro")
    void creaYEnviaElCodigoDelCorreo() {
        ContextoDePrueba contexto = new ContextoDePrueba();

        UsuarioCreado creado = contexto.registrar();
        EnviadorCodigoFalso.Envio envio = contexto.enviador.porCorreo().getFirst();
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
            rastro.add(yaGuardado + ":" + eventos.getFirst().getClass().getSimpleName());
        };

        contexto.registrarCon(vigilante).ejecutar(contexto.solicitud());

        assertEquals(List.of("true:UsuarioRegistrado"), rastro);
    }

    @Test
    @DisplayName("167: guarda cuenta y código en una sola transacción y envía el correo ya fuera")
    void guardaEnUnaTransaccionYEnviaFuera() {
        ContextoDePrueba contexto = new ContextoDePrueba();
        TransaccionVigilada transaccion = new TransaccionVigilada();
        List<Boolean> activaAlEnviar = new ArrayList<>();
        EnviadorCodigo enviadorVigilante = new EnviadorCodigo() {
            @Override
            public void enviarPorCorreo(Correo destino, String codigo) {
                activaAlEnviar.add(transaccion.estaActiva());
            }

            @Override
            public void enviarPorSms(Telefono destino, String codigo) {
                throw new AssertionError("el registro no manda SMS");
            }
        };

        RegistrarUsuario caso = new RegistrarUsuario(contexto.usuarios, contexto.codigos,
                contexto.servicioHash, enviadorVigilante, contexto.reloj, contexto.generadorId,
                contexto.generadorCodigo, contexto.publicador, transaccion);
        caso.ejecutar(contexto.solicitud());

        assertAll(
                () -> assertEquals(1, transaccion.ejecuciones(),
                        "registrar es una sola transacción, no una por guardado"),
                () -> assertEquals(List.of(false), activaAlEnviar,
                        "el correo se envía con la transacción ya cerrada (decisión 167)"),
                () -> assertEquals(1, contexto.usuarios.cuantos()),
                () -> assertEquals(1, contexto.codigos.cuantos()));
    }

    /** Doble que apunta si su bloque está en curso, para vigilar dónde cae cada cosa. */
    private static final class TransaccionVigilada implements Transaccion {

        private boolean activa;
        private int ejecuciones;

        @Override
        public <T> T ejecutar(Supplier<T> trabajo) {
            ejecuciones++;
            activa = true;
            try {
                return trabajo.get();
            } finally {
                activa = false;
            }
        }

        boolean estaActiva() {
            return activa;
        }

        int ejecuciones() {
            return ejecuciones;
        }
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
