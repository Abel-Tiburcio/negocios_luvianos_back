package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.NivelConfianza;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDelUsuario;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Dinero;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.HashInvalido;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;

class UsuarioReconstruccionTest {

    private static final Instant CREADO = UsuarioDePrueba.REGISTRO;
    private static final Instant ACTUALIZADO = CREADO.plusSeconds(500);

    @Test
    @DisplayName("H-04: reconstruir restaura TODO el estado de una cuenta dada de baja")
    void reconstruyeCuentaDadaDeBajaConTodoSuEstado() {
        UsuarioId id = UsuarioId.generar();

        Usuario usuario = Usuario.reconstruir(new EstadoDelUsuario(
                id,
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                Telefono.anonimizado(),
                UsuarioDePrueba.HASH,
                CREADO.plusSeconds(10),
                CREADO.plusSeconds(20),
                EstadoUsuario.BAJA,
                NivelConfianza.CONFIABLE,
                7,
                Dinero.pesos(2500),
                new BigDecimal("4.5"),
                LocalDate.of(1990, 1, 1),
                true,
                CREADO,
                ACTUALIZADO,
                CREADO.plusSeconds(100),
                null,
                null,
                CREADO.plusSeconds(300),
                "Fraude",
                null,
                null,
                ACTUALIZADO,
                "Ya no quiero la cuenta"));

        assertAll(
                () -> assertEquals(id, usuario.id()),
                () -> assertEquals(new NombrePersona("Ana", "Pérez"), usuario.nombre()),
                () -> assertEquals(new Correo("ana@correo.com"), usuario.correo()),
                () -> assertEquals(Telefono.anonimizado(), usuario.telefono()),
                () -> assertEquals(UsuarioDePrueba.HASH, usuario.contrasenaHash()),
                () -> assertEquals(EstadoUsuario.BAJA, usuario.estado()),
                () -> assertEquals(NivelConfianza.CONFIABLE, usuario.nivelConfianza()),
                () -> assertEquals(7, usuario.pedidosEntregados()),
                () -> assertEquals(Dinero.pesos(2500), usuario.montoCompradoTotal()),
                () -> assertEquals(new BigDecimal("4.5"), usuario.calificacionInterna().orElseThrow()),
                () -> assertEquals(LocalDate.of(1990, 1, 1), usuario.fechaNacimiento().orElseThrow()),
                () -> assertTrue(usuario.aceptaMarketing()),
                () -> assertEquals(CREADO, usuario.creadoEn()),
                () -> assertEquals(ACTUALIZADO, usuario.actualizadoEn()),
                () -> assertEquals(CREADO.plusSeconds(10), usuario.correoVerificadoEn().orElseThrow()),
                () -> assertEquals(CREADO.plusSeconds(20), usuario.telefonoVerificadoEn().orElseThrow()),
                () -> assertEquals(CREADO.plusSeconds(100), usuario.contrasenaActualizadaEn().orElseThrow()),
                () -> assertEquals(CREADO.plusSeconds(300), usuario.bloqueadoEn().orElseThrow()),
                () -> assertEquals("Fraude", usuario.bloqueoMotivo().orElseThrow()),
                () -> assertEquals(ACTUALIZADO, usuario.bajaEn().orElseThrow()),
                () -> assertEquals("Ya no quiero la cuenta", usuario.bajaMotivo().orElseThrow()));
    }

    @Test
    @DisplayName("H-04: reconstruir NO emite eventos, ni siquiera al reconstruir una cuenta viva")
    void reconstruirNoEmiteEventos() {
        Usuario usuario = Usuario.reconstruir(new EstadoDelUsuario(
                UsuarioId.generar(),
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                new Telefono("7891234567"),
                UsuarioDePrueba.HASH,
                CREADO,
                CREADO,
                EstadoUsuario.ACTIVO,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                new Correo("nueva@correo.com"),
                CREADO.plusSeconds(30),
                null,
                null,
                null,
                null,
                null,
                null));

        assertAll(
                () -> assertTrue(usuario.eventosPendientes().isEmpty()),
                () -> assertTrue(usuario.tomarEventos().isEmpty()),
                () -> assertEquals(EstadoUsuario.ACTIVO, usuario.estado()),
                () -> assertEquals(new Correo("nueva@correo.com"), usuario.correoPendiente().orElseThrow()),
                () -> assertEquals(CREADO.plusSeconds(30),
                        usuario.correoPendienteVerificacionEn().orElseThrow()));
    }

    @Test
    @DisplayName("H-04: la cuenta reconstruyeda sigue siendo terminal si estaba dada de baja")
    void cuentaRehidratadaEnBajaSigueSiendoTerminal() {
        Usuario usuario = reconstruyedaEnBaja();

        assertAll(
                () -> assertTrue(usuario.estado().esTerminal()),
                () -> assertEquals("Ya no quiero la cuenta", usuario.bajaMotivo().orElseThrow()));
    }

    private static Usuario reconstruyedaEnBaja() {
        return Usuario.reconstruir(new EstadoDelUsuario(
                UsuarioId.generar(),
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                Telefono.anonimizado(),
                UsuarioDePrueba.HASH,
                CREADO,
                CREADO,
                EstadoUsuario.BAJA,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                CREADO,
                "Ya no quiero la cuenta"));
    }

    @Test
    @DisplayName("N-01: reconstruir acepta hash nulo: la cuenta que solo entra con codigo puede entrar")
    void reconstruyeCuentaSinContrasena() {
        Usuario usuario = conEstado(EstadoUsuario.ACTIVO, null, CREADO, CREADO, null, null, null);

        assertAll(
                () -> assertNull(usuario.contrasenaHash(), "la cuenta no tiene contrasena guardada"),
                () -> assertTrue(usuario.estaCorreoVerificado()),
                () -> assertTrue(usuario.estaTelefonoConfirmado()),
                () -> assertTrue(usuario.puedeIniciarSesion(), "entra con codigo por correo"),
                () -> assertTrue(usuario.puedeComprar()));
    }

    @Test
    @DisplayName("N-01: reconstruir un hash vacio sigue siendo un dato corrupto")
    void reconstruirRechazaHashEnBlanco() {
        assertThrows(HashInvalido.class,
                () -> conEstado(EstadoUsuario.ACTIVO, "   ", CREADO, CREADO, null, null, null));
    }

    @Test
    @DisplayName("N-02: un ACTIVO sin las dos verificaciones no se puede reconstruir")
    void reconstruirActivoSinVerificacionesFalla() {
        TransicionInvalida sinCorreo = assertThrows(TransicionInvalida.class,
                () -> conEstado(EstadoUsuario.ACTIVO, UsuarioDePrueba.HASH, null, CREADO, null, null, null));
        TransicionInvalida sinTelefono = assertThrows(TransicionInvalida.class,
                () -> conEstado(EstadoUsuario.ACTIVO, UsuarioDePrueba.HASH, CREADO, null, null, null, null));

        assertAll(
                () -> assertTrue(sinCorreo.getMessage().contains("ACTIVO")),
                () -> assertTrue(sinTelefono.getMessage().contains("ACTIVO")));
    }

    @Test
    @DisplayName("N-02: un BAJA sin fecha o sin motivo no se puede reconstruir")
    void reconstruirBajaIncompletaFalla() {
        assertAll(
                () -> assertThrows(TransicionInvalida.class,
                        () -> conEstado(EstadoUsuario.BAJA, UsuarioDePrueba.HASH, CREADO, CREADO,
                                null, null, "Baja")),
                () -> assertThrows(TransicionInvalida.class,
                        () -> conEstado(EstadoUsuario.BAJA, UsuarioDePrueba.HASH, CREADO, CREADO,
                                null, CREADO, null)),
                () -> assertThrows(TransicionInvalida.class,
                        () -> conEstado(EstadoUsuario.BAJA, UsuarioDePrueba.HASH, CREADO, CREADO,
                                null, CREADO, "  ")));
    }

    @Test
    @DisplayName("N-02: un BAJA con correo pendiente no se puede reconstruir")
    void reconstruirBajaConCorreoPendienteFalla() {
        TransicionInvalida error = assertThrows(TransicionInvalida.class,
                () -> conEstado(EstadoUsuario.BAJA, UsuarioDePrueba.HASH, CREADO, CREADO,
                        new Correo("nueva@correo.com"), CREADO, "Baja"));

        assertTrue(error.getMessage().contains("correo pendiente"));
    }

    @Test
    @DisplayName("N-02: la combinacion valida si se reconstruye (BAJA con fecha y motivo)")
    void reconstruirBajaCoherenteFunciona() {
        Usuario usuario = conEstado(EstadoUsuario.BAJA, UsuarioDePrueba.HASH, CREADO, CREADO,
                null, ACTUALIZADO, "Baja voluntaria");

        assertAll(
                () -> assertEquals(EstadoUsuario.BAJA, usuario.estado()),
                () -> assertEquals(ACTUALIZADO, usuario.bajaEn().orElseThrow()),
                () -> assertEquals("Baja voluntaria", usuario.bajaMotivo().orElseThrow()),
                () -> assertFalse(usuario.puedeIniciarSesion()));
    }

    @Test
    @DisplayName("138: reconstruir restaura la fecha y el motivo de la suspensión")
    void reconstruirSuspendidoConservaFechaYMotivo() {
        Usuario usuario = conEstadoYSuspension(EstadoUsuario.SUSPENDIDO, UsuarioDePrueba.HASH,
                CREADO, CREADO, null, null, null,
                CREADO.plusSeconds(90), "Documentos vencidos");

        assertAll(
                () -> assertEquals(EstadoUsuario.SUSPENDIDO, usuario.estado()),
                () -> assertEquals(CREADO.plusSeconds(90), usuario.suspensionEn().orElseThrow()),
                () -> assertEquals("Documentos vencidos", usuario.suspensionMotivo().orElseThrow()),
                () -> assertTrue(usuario.puedeEntrar()),
                () -> assertFalse(usuario.puedeComprar()));
    }

    @Test
    @DisplayName("138: un SUSPENDIDO sin fecha o sin motivo no se puede reconstruir")
    void reconstruirSuspendidoIncompletoFalla() {
        assertAll(
                () -> assertThrows(TransicionInvalida.class,
                        () -> conEstadoYSuspension(EstadoUsuario.SUSPENDIDO, UsuarioDePrueba.HASH,
                                CREADO, CREADO, null, null, null, null, "Motivo")),
                () -> assertThrows(TransicionInvalida.class,
                        () -> conEstadoYSuspension(EstadoUsuario.SUSPENDIDO, UsuarioDePrueba.HASH,
                                CREADO, CREADO, null, null, null, CREADO, null)),
                () -> assertThrows(TransicionInvalida.class,
                        () -> conEstadoYSuspension(EstadoUsuario.SUSPENDIDO, UsuarioDePrueba.HASH,
                                CREADO, CREADO, null, null, null, CREADO, "  ")));
    }

    @Test
    @DisplayName("138: un estado que no es SUSPENDIDO no puede traer datos de suspensión")
    void reconstruirNoSuspendidoConSuspensionFalla() {
        TransicionInvalida conFecha = assertThrows(TransicionInvalida.class,
                () -> conEstadoYSuspension(EstadoUsuario.ACTIVO, UsuarioDePrueba.HASH,
                        CREADO, CREADO, null, null, null, CREADO, null));
        TransicionInvalida conMotivo = assertThrows(TransicionInvalida.class,
                () -> conEstadoYSuspension(EstadoUsuario.ACTIVO, UsuarioDePrueba.HASH,
                        CREADO, CREADO, null, null, null, null, "Motivo"));

        assertAll(
                () -> assertTrue(conFecha.getMessage().contains("suspendida")),
                () -> assertTrue(conMotivo.getMessage().contains("suspendida")));
    }

    /** Rehidrata con valores por omision para probar solo la combinacion que importa. */
    private static Usuario conEstado(EstadoUsuario estado,
                                     String hash,
                                     Instant correoVerificadoEn,
                                     Instant telefonoVerificadoEn,
                                     Correo correoPendiente,
                                     Instant bajaEn,
                                     String bajaMotivo) {
        return conEstadoYSuspension(estado, hash, correoVerificadoEn, telefonoVerificadoEn,
                correoPendiente, bajaEn, bajaMotivo, null, null);
    }

    /** Igual que {@link #conEstado}, con la fecha y el motivo de la suspension (decision 138). */
    private static Usuario conEstadoYSuspension(EstadoUsuario estado,
                                                String hash,
                                                Instant correoVerificadoEn,
                                                Instant telefonoVerificadoEn,
                                                Correo correoPendiente,
                                                Instant bajaEn,
                                                String bajaMotivo,
                                                Instant suspensionEn,
                                                String suspensionMotivo) {
        return Usuario.reconstruir(new EstadoDelUsuario(
                UsuarioId.generar(),
                new NombrePersona("Ana", "Pérez"),
                new Correo("ana@correo.com"),
                new Telefono("7891234567"),
                hash,
                correoVerificadoEn,
                telefonoVerificadoEn,
                estado,
                NivelConfianza.NUEVO,
                0,
                Dinero.cero(),
                null,
                null,
                false,
                CREADO,
                CREADO,
                null,
                correoPendiente,
                correoPendiente == null ? null : CREADO.plusSeconds(30),
                null,
                null,
                suspensionEn,
                suspensionMotivo,
                bajaEn,
                bajaMotivo));
    }
}
