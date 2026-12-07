package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.NivelConfianza;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Dinero;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.evento.UsuarioRegistrado;

import mx.rutaluvianos.identidad.domain.error.ContrasenaDebil;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.error.FechaNacimientoInvalida;
import mx.rutaluvianos.identidad.domain.error.HashInvalido;
import mx.rutaluvianos.identidad.domain.error.NombreInvalido;
import mx.rutaluvianos.identidad.domain.error.TelefonoInvalido;

class UsuarioRegistroTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;

    @Test
    @DisplayName("El registro nace PENDIENTE, sin verificar, sin compras y con evento UsuarioRegistrado")
    void registraCuentaPendiente() {
        Usuario usuario = UsuarioDePrueba.registrado();

        assertAll(
                () -> assertEquals(EstadoUsuario.PENDIENTE, usuario.estado()),
                () -> assertFalse(usuario.estaCorreoVerificado()),
                () -> assertFalse(usuario.estaTelefonoConfirmado()),
                () -> assertFalse(usuario.puedeComprar()),
                () -> assertEquals(0, usuario.pedidosEntregados()),
                () -> assertEquals(Dinero.cero(), usuario.montoCompradoTotal()),
                () -> assertEquals(NivelConfianza.NUEVO, usuario.nivelConfianza()),
                () -> assertEquals(AHORA, usuario.creadoEn()),
                () -> assertEquals(AHORA, usuario.actualizadoEn()),
                () -> assertTrue(usuario.bajaEn().isEmpty()));
    }

    @Test
    @DisplayName("El registro emite un solo evento con correo y telefono a verificar")
    void emiteUsuarioRegistrado() {
        Usuario usuario = UsuarioDePrueba.registrado();
        List<Object> eventos = usuario.tomarEventos();

        assertEquals(1, eventos.size());
        UsuarioRegistrado evento = (UsuarioRegistrado) eventos.getFirst();
        assertAll(
                () -> assertEquals(usuario.id(), evento.usuarioId()),
                () -> assertEquals(new Correo("maria@correo.com"), evento.correo()),
                () -> assertEquals(new Telefono("7891234567"), evento.telefono()),
                () -> assertEquals(AHORA, evento.ocurridoEn()));
    }

    @Test
    @DisplayName("Invariante 8: solo se guarda el hash, nunca la contrasena en claro")
    void noGuardaLaContrasenaEnClaro() {
        Usuario usuario = UsuarioDePrueba.registrado();

        assertAll(
                () -> assertEquals(UsuarioDePrueba.HASH, usuario.contrasenaHash()),
                () -> assertNotEquals(UsuarioDePrueba.CONTRASENA, usuario.contrasenaHash()),
                () -> assertFalse(usuario.contrasenaHash().contains(UsuarioDePrueba.CONTRASENA)),
                () -> assertFalse(usuario.toString().contains(UsuarioDePrueba.CONTRASENA)));
    }

    @Test
    @DisplayName("El hash vacio se rechaza: una cuenta sin hash tendria contrasena en claro")
    void rechazaHashVacio() {
        assertAll(
                () -> assertThrows(HashInvalido.class, () -> registrar("  ")),
                () -> assertThrows(HashInvalido.class, () -> registrar(null)));
    }

    @Test
    @DisplayName("El 'hash' no puede ser la contrasena en claro")
    void rechazaHashIgualALaContrasena() {
        HashInvalido error = assertThrows(HashInvalido.class, () -> registrar(UsuarioDePrueba.CONTRASENA));
        assertTrue(error.getMessage().contains("cifrada"));
    }

    @Test
    @DisplayName("La contrasena no puede ser igual al correo ni al telefono, ni con separadores")
    void rechazaContrasenaQueRepiteDatos() {
        assertAll(
                () -> assertThrows(ContrasenaDebil.class, () -> Usuario.registrar(
                        UsuarioId.generar(), new NombrePersona("María", "López"),
                        new Correo("maria@correo.com"), new Telefono("7891234567"),
                        new Contrasena("Maria@Correo.com"), UsuarioDePrueba.HASH, null, false, AHORA)),
                () -> assertThrows(ContrasenaDebil.class, () -> Usuario.registrar(
                        UsuarioId.generar(), new NombrePersona("María", "López"),
                        new Correo("maria@correo.com"), new Telefono("7891234567"),
                        new Contrasena("7891234567"), UsuarioDePrueba.HASH, null, false, AHORA)),
                () -> assertThrows(ContrasenaDebil.class, () -> Usuario.registrar(
                        UsuarioId.generar(), new NombrePersona("María", "López"),
                        new Correo("maria@correo.com"), new Telefono("7891234567"),
                        new Contrasena("789-123-4567"), UsuarioDePrueba.HASH, null, false, AHORA)),
                () -> assertThrows(ContrasenaDebil.class, () -> Usuario.registrar(
                        UsuarioId.generar(), new NombrePersona("María", "López"),
                        new Correo("maria@correo.com"), new Telefono("7891234567"),
                        new Contrasena("789 123 4567"), UsuarioDePrueba.HASH, null, false, AHORA)));
    }

    @Test
    @DisplayName("CP-IDENT-008: sin telefono no se crea la cuenta")
    void rechazaSinTelefono() {
        TelefonoInvalido error = assertThrows(TelefonoInvalido.class, () -> Usuario.registrar(
                UsuarioId.generar(), new NombrePersona("María", "López"),
                new Correo("maria@correo.com"), null,
                new Contrasena(UsuarioDePrueba.CONTRASENA), UsuarioDePrueba.HASH, null, false, AHORA));

        assertEquals("El teléfono es obligatorio", error.getMessage());
    }

    @Test
    @DisplayName("Sin correo o sin nombre tampoco hay cuenta")
    void rechazaSinCorreoNiNombre() {
        assertAll(
                () -> assertThrows(CorreoInvalido.class, () -> Usuario.registrar(
                        UsuarioId.generar(), new NombrePersona("María", "López"), null,
                        new Telefono("7891234567"), new Contrasena(UsuarioDePrueba.CONTRASENA),
                        UsuarioDePrueba.HASH, null, false, AHORA)),
                () -> assertThrows(NombreInvalido.class, () -> Usuario.registrar(
                        UsuarioId.generar(), null, new Correo("maria@correo.com"),
                        new Telefono("7891234567"), new Contrasena(UsuarioDePrueba.CONTRASENA),
                        UsuarioDePrueba.HASH, null, false, AHORA)));
    }

    @Test
    @DisplayName("H-09: identificador, contrasena o fecha nulos son errores de dominio, no NPE")
    void datosObligatoriosNulosSonErroresDeDominio() {
        UsuarioId id = UsuarioId.generar();
        NombrePersona nombre = new NombrePersona("María", "López");
        Correo correo = new Correo("maria@correo.com");
        Telefono telefono = new Telefono("7891234567");
        Contrasena contrasena = new Contrasena(UsuarioDePrueba.CONTRASENA);

        ErrorDominio sinId = assertThrows(ErrorDominio.class, () -> Usuario.registrar(
                null, nombre, correo, telefono, contrasena, UsuarioDePrueba.HASH, null, false, AHORA));
        ErrorDominio sinContrasena = assertThrows(ErrorDominio.class, () -> Usuario.registrar(
                id, nombre, correo, telefono, null, UsuarioDePrueba.HASH, null, false, AHORA));
        ErrorDominio sinFecha = assertThrows(ErrorDominio.class, () -> Usuario.registrar(
                id, nombre, correo, telefono, contrasena, UsuarioDePrueba.HASH, null, false, null));

        assertAll(
                () -> assertTrue(sinId.getMessage().contains("identificador")),
                () -> assertTrue(sinContrasena.getMessage().contains("contraseña")),
                () -> assertTrue(sinFecha.getMessage().contains("fecha")),
                () -> assertFalse(sinId.getMessage().isBlank()));
    }

    @Test
    @DisplayName("Una fecha de nacimiento futura es un dato imposible")
    void rechazaFechaDeNacimientoFutura() {
        LocalDate manana = LocalDate.ofInstant(AHORA, java.time.ZoneOffset.UTC).plusDays(1);
        assertThrows(FechaNacimientoInvalida.class, () -> registrar(UsuarioDePrueba.HASH, manana, false));
    }

    @Test
    @DisplayName("La fecha de nacimiento es opcional y el marketing se guarda tal cual llega")
    void fechaOpcionalYMarketing() {
        Usuario sinFecha = registrar(UsuarioDePrueba.HASH, null, true);

        assertAll(
                () -> assertTrue(sinFecha.fechaNacimiento().isEmpty()),
                () -> assertTrue(sinFecha.aceptaMarketing()),
                () -> assertTrue(UsuarioDePrueba.registrado().fechaNacimiento().isPresent()));
    }

    private static Usuario registrar(String hash) {
        return registrar(hash, null, false);
    }

    private static Usuario registrar(String hash, LocalDate nacimiento, boolean marketing) {
        return Usuario.registrar(
                UsuarioId.generar(),
                new NombrePersona("María", "López Ramírez"),
                new Correo("maria@correo.com"),
                new Telefono("7891234567"),
                new Contrasena(UsuarioDePrueba.CONTRASENA),
                hash,
                nacimiento,
                marketing,
                AHORA);
    }
}
