package mx.rutaluvianos.identidad.application.caso;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dobles.EmisorDeTokensFijo;
import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudInicio;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;
import mx.rutaluvianos.identidad.domain.error.CuentaBloqueada;
import mx.rutaluvianos.identidad.domain.error.DemasiadosIntentos;

class IniciarSesionTest {

    private final ContextoDePrueba contexto = new ContextoDePrueba();

    @Test
    @DisplayName("Entrada correcta: dos tokens (acceso JWT y refresco) y en la base solo el hash del refresco")
    void entradaCorrectaGuardaSoloElHash() {
        UsuarioCreado creado = contexto.registrar();
        contexto.activar(creado.id());

        SesionIniciada resultado = contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());
        Sesion guardada = contexto.sesiones.buscarPorId(resultado.sesionId()).orElseThrow();

        assertAll(
                () -> assertEquals("jwt-1", resultado.token(),
                        "el acceso lo emite el puerto, no el caso de uso"),
                () -> assertEquals("refresco-1", resultado.tokenDeRefresco()),
                () -> assertEquals(contexto.reloj.ahora().plus(EmisorDeTokensFijo.VIGENCIA),
                        resultado.expiraEn(), "el acceso vence con el TTL configurado"),
                () -> assertEquals(contexto.reloj.ahora().plus(Duration.ofHours(12)),
                        resultado.expiraRefresco(), "el refresco vence con su propia vigencia"),
                () -> assertEquals(creado.id(), guardada.usuarioId()),
                () -> assertEquals(contexto.reloj.ahora(), guardada.creadoEn()),
                () -> assertEquals(ContextoDePrueba.DISPOSITIVO, guardada.dispositivo()),
                () -> assertEquals(ContextoDePrueba.IP, guardada.ip()),
                () -> assertTrue(guardada.revocadaEn().isEmpty()),
                () -> assertNotEquals(resultado.tokenDeRefresco(), guardada.tokenHash()),
                () -> assertEquals(huella(resultado.tokenDeRefresco()), guardada.tokenHash(),
                        "en la base va el SHA-256 del refresco, nunca el del acceso"),
                () -> assertEquals(resultado.sesionId(), contexto.emisorDeTokens.ultimaSesion(),
                        "el claim sid tiene que ser la sesión que se guarda"),
                () -> assertEquals(creado.id(), contexto.emisorDeTokens.ultimoUsuario()),
                () -> assertEquals(EstadoUsuario.ACTIVO, resultado.estado()),
                () -> assertEquals(EstadoUsuario.ACTIVO, contexto.emisorDeTokens.ultimoEstado()),
                () -> assertTrue(resultado.puedeComprar()),
                () -> assertFalse(resultado.puedeVender()),
                () -> assertTrue(resultado.motivoSuspension().isEmpty()),
                () -> assertEquals(1, contexto.sesiones.cuantas()));
    }

    @Test
    @DisplayName("Contraseña mala y correo inexistente dan el mismo mensaje exacto")
    void contrasenaMalaYCorreoInexistenteDanElMismoMensaje() {
        contexto.registrar();

        CredencialesInvalidas mala = assertThrows(CredencialesInvalidas.class,
                () -> contexto.iniciarSesion().ejecutar(
                        contexto.solicitudInicio(ContextoDePrueba.CORREO,
                                ContextoDePrueba.CONTRASENA_MALA, false)));
        CredencialesInvalidas inexistente = assertThrows(CredencialesInvalidas.class,
                () -> contexto.iniciarSesion().ejecutar(
                        contexto.solicitudInicio("nadie@correo.com",
                                ContextoDePrueba.CONTRASENA, false)));

        assertAll(
                () -> assertEquals(CredencialesInvalidas.MENSAJE, mala.getMessage()),
                () -> assertEquals("El correo o la contraseña no son correctos", inexistente.getMessage()),
                () -> assertEquals(mala.getMessage(), inexistente.getMessage()),
                () -> assertEquals(2, contexto.intentos.cuantos()),
                () -> assertTrue(contexto.sesiones.todas().isEmpty()));
    }

    @Test
    @DisplayName("Un correo mal escrito también es credencial inválida, sin anotar intento")
    void correoMalEscritoSinAnotarIntento() {
        CredencialesInvalidas error = assertThrows(CredencialesInvalidas.class,
                () -> contexto.iniciarSesion().ejecutar(
                        contexto.solicitudInicio("no-es-un-correo",
                                ContextoDePrueba.CONTRASENA, false)));

        assertAll(
                () -> assertEquals(CredencialesInvalidas.MENSAJE, error.getMessage()),
                () -> assertEquals(0, contexto.intentos.cuantos()));
    }

    @Test
    @DisplayName("Con 5 fallos recientes, el sexto intento da DemasiadosIntentos y no se anota")
    void cincoFallosFrenanElSextoIntento() {
        contexto.registrar();
        for (int fallo = 0; fallo < 5; fallo++) {
            contexto.intentos.registrar(ContextoDePrueba.CORREO, ContextoDePrueba.IP, false,
                    contexto.reloj.ahora().minusSeconds(60 + fallo));
        }

        DemasiadosIntentos error = assertThrows(DemasiadosIntentos.class,
                () -> contexto.iniciarSesion().ejecutar(contexto.solicitudInicio()));

        assertAll(
                () -> assertEquals(DemasiadosIntentos.MENSAJE, error.getMessage()),
                () -> assertEquals(Duration.ofMinutes(15), error.espera()),
                () -> assertFalse(error.requiereCaptcha()),
                () -> assertEquals(5, contexto.intentos.cuantos()),
                () -> assertTrue(contexto.sesiones.todas().isEmpty()));
    }

    @Test
    @DisplayName("Con 10 fallos en la hora se exige una hora de espera y captcha")
    void diezFallosExigenCaptcha() {
        contexto.registrar();
        for (int fallo = 1; fallo <= 10; fallo++) {
            contexto.intentos.registrar(ContextoDePrueba.CORREO, ContextoDePrueba.IP, false,
                    contexto.reloj.ahora().minus(Duration.ofMinutes(6L * fallo)));
        }

        DemasiadosIntentos error = assertThrows(DemasiadosIntentos.class,
                () -> contexto.iniciarSesion().ejecutar(contexto.solicitudInicio()));

        assertAll(
                () -> assertEquals(Duration.ofHours(1), error.espera()),
                () -> assertTrue(error.requiereCaptcha()),
                () -> assertTrue(contexto.sesiones.todas().isEmpty()));
    }

    @Test
    @DisplayName("Una cuenta BLOQUEADA sí se anuncia al entrar con su contraseña")
    void cuentaBloqueadaSeAnuncia() {
        UsuarioCreado creado = contexto.registrar();
        contexto.activar(creado.id());
        Usuario bloqueada = contexto.usuario(creado.id());
        bloqueada.bloquear("fraude", contexto.reloj.ahora());
        contexto.usuarios.guardar(bloqueada);

        CuentaBloqueada error = assertThrows(CuentaBloqueada.class,
                () -> contexto.iniciarSesion().ejecutar(contexto.solicitudInicio()));

        assertAll(
                () -> assertEquals("Tu cuenta está bloqueada. Escríbenos", error.getMessage()),
                () -> assertTrue(contexto.sesiones.todas().isEmpty()));
    }

    @Test
    @DisplayName("Una cuenta BAJA no se anuncia: responde CredencialesInvalidas")
    void cuentaDeBajaRespondeCredencialesInvalidas() {
        UsuarioCreado creado = contexto.registrar();
        Usuario baja = contexto.usuario(creado.id());
        baja.darDeBaja("ya no la quiero", contexto.reloj.ahora());
        contexto.usuarios.guardar(baja);

        CredencialesInvalidas error = assertThrows(CredencialesInvalidas.class,
                () -> contexto.iniciarSesion().ejecutar(contexto.solicitudInicio()));

        assertAll(
                () -> assertEquals(CredencialesInvalidas.MENSAJE, error.getMessage()),
                () -> assertTrue(contexto.sesiones.todas().isEmpty()));
    }

    @Test
    @DisplayName("Una cuenta PENDIENTE sí entra, pero con puedeComprar = false")
    void cuentaPendienteEntraSinPoderComprar() {
        contexto.registrar();

        SesionIniciada resultado = contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());

        assertAll(
                () -> assertEquals(EstadoUsuario.PENDIENTE, resultado.estado()),
                () -> assertFalse(resultado.puedeComprar()),
                () -> assertFalse(resultado.puedeVender()),
                () -> assertTrue(resultado.token().startsWith("jwt-"),
                        "el acceso es un JWT emitido por el puerto"),
                () -> assertEquals(1, contexto.sesiones.cuantas()));
    }

    @Test
    @DisplayName("Una cuenta SUSPENDIDA entra con su estado, sin comprar y con el motivo real")
    void cuentaSuspendidaEntraConSuEstado() {
        UsuarioCreado creado = contexto.registrar();
        contexto.activar(creado.id());
        Usuario suspendida = contexto.usuario(creado.id());
        suspendida.suspender("documentos vencidos", contexto.reloj.ahora());
        contexto.usuarios.guardar(suspendida);

        SesionIniciada resultado = contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());

        assertAll(
                () -> assertEquals(EstadoUsuario.SUSPENDIDO, resultado.estado()),
                () -> assertFalse(resultado.puedeComprar()),
                () -> assertEquals("documentos vencidos", resultado.motivoSuspension().orElseThrow()),
                () -> assertEquals(1, contexto.sesiones.cuantas()));
    }

    @Test
    @DisplayName("recordarme alarga el REFRESCO: 30 días con él y 12 horas sin él (docs/55 §2.2)")
    void recordarmeAlargaLaSesion() {
        UsuarioCreado creado = contexto.registrar();
        contexto.activar(creado.id());

        SesionIniciada normal = contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());
        SesionIniciada recordada = contexto.iniciarSesion().ejecutar(
                contexto.solicitudInicio(ContextoDePrueba.CORREO,
                        ContextoDePrueba.CONTRASENA, true));

        assertAll(
                () -> assertEquals(contexto.reloj.ahora().plus(Duration.ofHours(12)),
                        normal.expiraRefresco()),
                () -> assertEquals(contexto.reloj.ahora().plus(Duration.ofDays(30)),
                        recordada.expiraRefresco()),
                // El ACCESO no cambia con «recordarme»: es el JWT y dura lo que diga acceso-ttl.
                () -> assertEquals(normal.expiraEn(), recordada.expiraEn(),
                        "recordarme no alarga el token de acceso"),
                () -> assertNotEquals(normal.token(), recordada.token()),
                () -> assertEquals(2, contexto.sesiones.cuantas()));
    }

    @Test
    @DisplayName("Un éxito borra los fallos viejos: no se arrastran a la ventana siguiente")
    void elExitoNoArrastraLosFallosViejos() {
        contexto.registrar();
        for (int fallo = 0; fallo < 4; fallo++) {
            contexto.intentos.registrar(ContextoDePrueba.CORREO, ContextoDePrueba.IP, false,
                    contexto.reloj.ahora().minusSeconds(120 + fallo));
        }
        contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());
        for (int fallo = 0; fallo < 4; fallo++) {
            contexto.intentos.registrar(ContextoDePrueba.CORREO, ContextoDePrueba.IP, false,
                    contexto.reloj.ahora().plusSeconds(10L + fallo));
        }

        // Si los 8 fallos contaran juntos, la politica frenaria con DemasiadosIntentos.
        assertThrows(CredencialesInvalidas.class, () -> contexto.iniciarSesion().ejecutar(
                contexto.solicitudInicio(ContextoDePrueba.CORREO,
                        ContextoDePrueba.CONTRASENA_MALA, false)));
    }

    @Test
    @DisplayName("H-01: la solicitud no imprime la contraseña en claro")
    void toStringNoLlevaLaContrasena() {
        SolicitudInicio solicitud = contexto.solicitudInicio();
        String texto = solicitud.toString();

        assertAll(
                () -> assertFalse(texto.contains(ContextoDePrueba.CONTRASENA),
                        "la contraseña no puede aparecer en un log"),
                () -> assertTrue(texto.contains("contrasena=oculta")),
                () -> assertTrue(texto.contains("ma***@correo.com"),
                        "el resto de campos sí se puede ver, el correo enmascarado (docs/50 §14)"));
    }

    @Test
    @DisplayName("§14: la solicitud enmascara el correo (ma***@correo.com)")
    void toStringEnmascaraElCorreo() {
        String texto = contexto.solicitudInicio().toString();

        assertAll(
                () -> assertFalse(texto.contains(ContextoDePrueba.CORREO),
                        "el correo completo es un dato personal y no va al log"),
                () -> assertTrue(texto.contains("ma***@correo.com"),
                        "se dejan los dos primeros caracteres y el dominio"));
    }

    @Test
    @DisplayName("§14: la solicitud enmascara la IP (192.***.***.20)")
    void toStringEnmascaraLaIp() {
        String texto = contexto.solicitudInicio().toString();

        assertAll(
                () -> assertFalse(texto.contains(ContextoDePrueba.IP),
                        "la IP completa no va al log"),
                () -> assertTrue(texto.contains("192.***.***.20"),
                        "se dejan la primera y la última parte"));
    }

    @Test
    @DisplayName("H-01: la sesión iniciada no imprime ninguno de los dos tokens")
    void toStringNoLlevaElToken() {
        contexto.registrar();
        SesionIniciada resultado = contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());
        String texto = resultado.toString();

        assertAll(
                () -> assertFalse(texto.contains(resultado.token()),
                        "un log con el token es una sesión regalada"),
                () -> assertFalse(texto.contains(resultado.tokenDeRefresco()),
                        "el refresco tampoco se imprime"),
                () -> assertTrue(texto.contains("tokens ocultos")),
                () -> assertTrue(texto.contains(resultado.sesionId().toString())));
    }

    @Test
    @DisplayName("Los fallos de otra IP no frenan a la persona legítima (docs/55 §3)")
    void fallosDeOtraIpNoFrenanALaPersonaLegitima() {
        contexto.registrar();
        for (int fallo = 0; fallo < 10; fallo++) {
            contexto.intentos.registrar(ContextoDePrueba.CORREO, "10.0.0.9", false,
                    contexto.reloj.ahora().minusSeconds(60L + fallo));
        }

        SesionIniciada resultado = contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());

        assertAll(
                () -> assertEquals(EstadoUsuario.PENDIENTE, resultado.estado()),
                () -> assertEquals(1, contexto.sesiones.cuantas()));
    }

    @Test
    @DisplayName("Una IP nula o vacía sigue contando por correo, como documenta el puerto")
    void ipNulaOVaciaCuentaSoloPorCorreo() {
        contexto.intentos.registrar(ContextoDePrueba.CORREO, ContextoDePrueba.IP, false,
                contexto.reloj.ahora());

        assertAll(
                () -> assertEquals(1, contexto.intentos.contarFallidos(ContextoDePrueba.CORREO,
                        null, contexto.reloj.ahora().minusSeconds(1))),
                () -> assertEquals(1, contexto.intentos.contarFallidos(ContextoDePrueba.CORREO,
                        "   ", contexto.reloj.ahora().minusSeconds(1))),
                () -> assertEquals(0, contexto.intentos.contarFallidos(ContextoDePrueba.CORREO,
                        "10.0.0.9", contexto.reloj.ahora().minusSeconds(1))));
    }

    /** SHA-256 calculado aparte, para comprobar la huella sin llamar al codigo de produccion. */
    private static String huella(String token) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen);
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException(imposible);
        }
    }
}
