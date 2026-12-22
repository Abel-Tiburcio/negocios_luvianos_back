package mx.rutaluvianos.identidad.application.caso;

import static mx.rutaluvianos.identidad.application.caso.ContextoDeInvitaciones.NEGOCIO_X;
import static mx.rutaluvianos.identidad.application.caso.ContextoDeInvitaciones.NEGOCIO_Y;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dto.InvitacionCreada;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAnulacionDeInvitacion;
import mx.rutaluvianos.identidad.domain.error.InvitacionInvalida;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;

/** Cambio I, anular (docs/83 I14, I22): quién puede, de qué negocio, idempotencia y rastro. */
class ServicioAnularInvitacionTest {

    private ContextoDeInvitaciones c;
    private Usuario dueno;
    private Usuario admin;
    private InvitacionCreada invitacion;

    @BeforeEach
    void preparar() {
        c = new ContextoDeInvitaciones();
        dueno = c.sembrarConRol("dueno@negocio.com", Rol.DUENO, NEGOCIO_X);
        admin = c.sembrarConRol("admin@plataforma.com", Rol.ADMIN, null);
        invitacion = c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);
    }

    @Test
    @DisplayName("I14 [abuso]: el dueño anula antes de que se acepte y el enlace deja de valer")
    void i14_elDuenoAnula() {
        String enlace = c.ultimoEnlace();

        c.anular().ejecutar(c.anulacion(dueno.id(), invitacion.id()));

        assertEquals(EstadoInvitacion.ANULADA, c.invitaciones.buscarPorId(invitacion.id()).orElseThrow().estado());
        assertThrows(InvitacionInvalida.class, () -> c.aceptar().crearCuentaYAceptar(c.alta(enlace)),
                "el enlace anulado no abre nada");
        assertEquals(0, c.usuarios.buscarPorCorreo(new mx.rutaluvianos.identidad.domain.valor.Correo("ana@correo.com"))
                .stream().count(), "no se creó cuenta");
    }

    @Test
    @DisplayName("I14 [abuso]: un empleado de X no puede anular invitaciones de X")
    void i14_unEmpleadoNoAnula() {
        Usuario empleado = c.sembrarConRol("empleado@negocio.com", Rol.EMPLEADO, NEGOCIO_X);

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.anular().ejecutar(c.anulacion(empleado.id(), invitacion.id())));
        assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.buscarPorId(invitacion.id()).orElseThrow().estado());
    }

    @Test
    @DisplayName("I3 / I14 [abuso]: el dueño de Y no puede anular una invitación de X aunque conozca su identificador")
    void i14_unDuenoAjenoNoAnula() {
        Usuario duenoY = c.sembrarConRol("dueno.y@negocio.com", Rol.DUENO, NEGOCIO_Y);

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.anular().ejecutar(c.anulacion(duenoY.id(), invitacion.id())));
        assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.buscarPorId(invitacion.id()).orElseThrow().estado());
    }

    @Test
    @DisplayName("I14 [abuso]: el admin no anula invitaciones de un negocio (solo las de plataforma)")
    void i14_elAdminNoAnulaLasDeUnNegocio() {
        assertThrows(SinPermisoParaAsignar.class,
                () -> c.anular().ejecutar(c.anulacion(admin.id(), invitacion.id())));
    }

    @Test
    @DisplayName("I14: el admin anula las invitaciones de plataforma; el dueño no")
    void i14_soloElAdminAnulaLasDePlataforma() {
        InvitacionCreada dePlataforma = c.invitarComo(admin.id(), "luis@plataforma.com", "soporte", null);

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.anular().ejecutar(c.anulacion(dueno.id(), dePlataforma.id())));
        c.anular().ejecutar(c.anulacion(admin.id(), dePlataforma.id()));

        assertEquals(EstadoInvitacion.ANULADA, c.invitaciones.buscarPorId(dePlataforma.id()).orElseThrow().estado());
    }

    @Test
    @DisplayName("I14: anular es idempotente: repetir, o pedir una que no existe, responde igual y sin error")
    void i14_esIdempotente() {
        c.anular().ejecutar(c.anulacion(dueno.id(), invitacion.id()));

        assertDoesNotThrow(() -> c.anular().ejecutar(c.anulacion(dueno.id(), invitacion.id())));
        assertDoesNotThrow(() -> c.anular().ejecutar(c.anulacion(dueno.id(), InvitacionId.generar())),
                "una invitación inexistente no se distingue de una anulada");
    }

    @Test
    @DisplayName("I14: una invitación ya aceptada no se puede anular (409), no se des-acepta")
    void i14_unaAceptadaNoSeAnula() {
        c.aceptar().crearCuentaYAceptar(c.alta(c.ultimoEnlace()));

        assertThrows(TransicionInvalida.class,
                () -> c.anular().ejecutar(c.anulacion(dueno.id(), invitacion.id())));
        assertEquals(EstadoInvitacion.ACEPTADA, c.invitaciones.buscarPorId(invitacion.id()).orElseThrow().estado());
    }

    @Test
    @DisplayName("S22: un admin sin la marca del segundo paso no anula")
    void s22_unAdminSinMarcaNoAnula() {
        InvitacionCreada dePlataforma = c.invitarComo(admin.id(), "luis@plataforma.com", "soporte", null);
        var sinMarca = new SolicitudDeAnulacionDeInvitacion(admin.id(), dePlataforma.id(), false, null, null);

        assertThrows(SegundoPasoRequerido.class, () -> c.anular().ejecutar(sinMarca));
        assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.buscarPorId(dePlataforma.id()).orElseThrow().estado());
    }

    @Test
    @DisplayName("I22: anular deja una fila OK con quién, cuál y de qué negocio; un rechazo deja NEGADO")
    void i22_anularDejaRastro() {
        c.libreta.auditorias.clear();
        c.anular().ejecutar(c.anulacion(dueno.id(), invitacion.id()));
        Usuario empleado = c.sembrarConRol("empleado@negocio.com", Rol.EMPLEADO, NEGOCIO_X);
        assertThrows(SinPermisoParaAsignar.class,
                () -> c.anular().ejecutar(c.anulacion(empleado.id(), invitacion.id())));

        assertEquals(2, c.libreta.auditorias.size());
        EventoDeAuditoria ok = c.libreta.auditorias.getFirst();
        EventoDeAuditoria negado = c.libreta.auditorias.get(1);
        assertAll(
                () -> assertEquals("ANULAR_INVITACION", ok.accion()),
                () -> assertEquals(ResultadoDeAuditoria.OK, ok.resultado()),
                () -> assertEquals(dueno.id().valor(), ok.usuarioId()),
                () -> assertEquals(invitacion.id().valor(), ok.entidadId()),
                () -> assertEquals(NEGOCIO_X, ok.negocioId()),
                () -> assertEquals(ResultadoDeAuditoria.NEGADO, negado.resultado()),
                () -> assertEquals(empleado.id().valor(), negado.usuarioId()));
    }
}
