package mx.rutaluvianos.identidad.application.caso;

import static mx.rutaluvianos.identidad.application.caso.ContextoDeInvitaciones.NEGOCIO_X;
import static mx.rutaluvianos.identidad.application.caso.ContextoDeInvitaciones.NEGOCIO_Y;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dto.InvitacionCreada;
import mx.rutaluvianos.identidad.application.soporte.HuellaDeToken;
import mx.rutaluvianos.identidad.domain.error.AmbitoInvalido;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.NoPuedesAsignarteEseRol;
import mx.rutaluvianos.identidad.domain.error.RolInvalido;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar;
import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.Invitacion;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;

/**
 * Cambio I, crear la invitación (docs/83 §4.1 casos I1 a I9, §4.2 I10 e I15 en lo que toca a este caso y
 * §4.3 I22 para el rastro de invitar). Las pruebas salen de la columna «Entonces» de docs/83, no del código.
 */
class ServicioInvitarPersonaTest {

    private ContextoDeInvitaciones c;
    private Usuario dueno;
    private Usuario admin;

    @BeforeEach
    void preparar() {
        c = new ContextoDeInvitaciones();
        dueno = c.sembrarConRol("dueno@negocio.com", Rol.DUENO, NEGOCIO_X);
        admin = c.sembrarConRol("admin@plataforma.com", Rol.ADMIN, null);
    }

    @Test
    @DisplayName("I1: el dueño de X invita a ana como empleado de X: queda PENDIENTE, vence en 48 h y se manda el correo con el enlace")
    void i1_elDuenoInvitaAUnEmpleado() {
        InvitacionCreada creada = c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);

        Invitacion guardada = c.invitaciones.buscarPorId(creada.id()).orElseThrow();
        assertAll(
                () -> assertEquals(EstadoInvitacion.PENDIENTE, guardada.estado()),
                () -> assertEquals(Rol.EMPLEADO, guardada.rol()),
                () -> assertEquals(NEGOCIO_X, guardada.negocioId().orElseThrow()),
                () -> assertEquals(dueno.id().valor(), guardada.invitadoPor(), "queda quién invitó"),
                () -> assertEquals("ana@correo.com", guardada.correo().valor()),
                () -> assertEquals(ContextoDeInvitaciones.INICIO.plus(Duration.ofHours(48)), guardada.venceEn(),
                        "el enlace dura 48 horas (decisión 257)"),
                () -> assertEquals(1, c.enviador.enviados().size(), "un correo, uno solo"),
                () -> assertEquals("ana@correo.com", c.enviador.ultimo().destino()),
                () -> assertEquals(Rol.EMPLEADO, c.enviador.ultimo().rol()),
                () -> assertEquals(NEGOCIO_X, c.enviador.ultimo().negocioId()));
    }

    @Test
    @DisplayName("I1: la vigencia es configuración: con 2 horas el enlace vence en 2 horas")
    void i1_laVigenciaEsConfiguracion() {
        InvitacionCreada creada = c.invitarConVigencia(Duration.ofHours(2))
                .ejecutar(c.pedir(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X));

        assertEquals(ContextoDeInvitaciones.INICIO.plus(Duration.ofHours(2)), creada.venceEn());
    }

    @Test
    @DisplayName("I1: el dueño también invita encargados")
    void i1_elDuenoInvitaEncargados() {
        InvitacionCreada creada = c.invitarComo(dueno.id(), "luis@correo.com", "encargado", NEGOCIO_X);

        assertEquals(Rol.ENCARGADO, creada.rol());
    }

    @Test
    @DisplayName("I2 [abuso]: un empleado de X no puede invitar: SIN_PERMISO_PARA_ASIGNAR, nada se guarda ni se manda")
    void i2_unEmpleadoNoPuedeInvitar() {
        Usuario empleado = c.sembrarConRol("empleado@negocio.com", Rol.EMPLEADO, NEGOCIO_X);

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(empleado.id(), "ana@correo.com", "empleado", NEGOCIO_X));

        assertAll(
                () -> assertEquals(0, c.invitaciones.todas().size()),
                () -> assertEquals(0, c.enviador.enviados().size()));
    }

    @Test
    @DisplayName("I2 [abuso]: un encargado de X tampoco puede invitar")
    void i2_unEncargadoNoPuedeInvitar() {
        Usuario encargado = c.sembrarConRol("encargado@negocio.com", Rol.ENCARGADO, NEGOCIO_X);

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(encargado.id(), "ana@correo.com", "empleado", NEGOCIO_X));
        assertEquals(0, c.invitaciones.todas().size());
    }

    @Test
    @DisplayName("I2 [abuso]: una persona sin ningún rol no puede invitar")
    void i2_sinRolNoPuedeInvitar() {
        Usuario nadie = c.sembrarUsuario("nadie@correo.com");

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(nadie.id(), "ana@correo.com", "empleado", NEGOCIO_X));
    }

    @Test
    @DisplayName("I2 [abuso]: un rol de dueño REVOCADO ya no invita (la base manda, no un token viejo)")
    void i2_unDuenoRevocadoNoInvita() {
        Usuario exDueno = c.sembrarConRol("exdueno@negocio.com", Rol.DUENO, NEGOCIO_X);
        var asignacion = c.roles.todas().stream()
                .filter(a -> a.usuarioId().equals(exDueno.id())).findFirst().orElseThrow();
        asignacion.revocar(c.reloj.ahora());
        c.roles.guardar(asignacion);

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(exDueno.id(), "ana@correo.com", "empleado", NEGOCIO_X));
    }

    @Test
    @DisplayName("I3 [abuso]: el dueño de X no puede invitar al negocio Y (de otro dueño)")
    void i3_unNegocioAjenoNoSeInvita() {
        c.sembrarConRol("dueno.y@negocio.com", Rol.DUENO, NEGOCIO_Y);

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_Y));

        assertAll(
                () -> assertEquals(0, c.invitaciones.todas().size()),
                () -> assertEquals(0, c.enviador.enviados().size()));
    }

    @Test
    @DisplayName("I3 [abuso]: el admin tampoco invita a un negocio que no es suyo: invitar es de quien manda en ese equipo")
    void i3_elAdminNoInvitaAUnNegocio() {
        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(admin.id(), "ana@correo.com", "empleado", NEGOCIO_X));
    }

    @Test
    @DisplayName("I4 [abuso]: el dueño no puede invitar con el rol admin ni con uno de plataforma (sin negocio: 403)")
    void i4_elDuenoNoInvitaPlataforma() {
        for (String rol : List.of("admin", "operador", "soporte", "cobranza")) {
            assertThrows(SinPermisoParaAsignar.class,
                    () -> c.invitarComo(dueno.id(), "ana@correo.com", rol, null), rol);
        }
        assertEquals(0, c.invitaciones.todas().size());
    }

    @Test
    @DisplayName("I4 [abuso]: el dueño que ata un rol de plataforma a su negocio recibe 400 de ámbito (como POST /v1/roles), nunca 201")
    void i4_unRolDePlataformaConNegocioEsAmbitoInvalido() {
        assertThrows(AmbitoInvalido.class,
                () -> c.invitarComo(dueno.id(), "ana@correo.com", "admin", NEGOCIO_X));
        assertEquals(0, c.invitaciones.todas().size());
    }

    @Test
    @DisplayName("I5 [abuso]: el dueño no puede invitar a otro dueño (más permisos que el techo del dueño)")
    void i5_elDuenoNoInvitaOtroDueno() {
        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(dueno.id(), "ana@correo.com", "dueno", NEGOCIO_X));
        assertEquals(0, c.invitaciones.todas().size());
    }

    @Test
    @DisplayName("I5 [abuso]: ni roles globales (repartidor, transportista, cliente) ni uno inventado salen de una invitación")
    void i5_losRolesFueraDelTechoNoSeInvitan() {
        for (String rol : List.of("repartidor", "transportista", "cliente")) {
            assertThrows(SinPermisoParaAsignar.class,
                    () -> c.invitarComo(dueno.id(), "ana@correo.com", rol, null), rol);
            assertThrows(SinPermisoParaAsignar.class,
                    () -> c.invitarComo(admin.id(), "ana@correo.com", rol, null), rol);
        }
        assertThrows(RolInvalido.class, () -> c.invitarComo(dueno.id(), "ana@correo.com", "superadmin", NEGOCIO_X));
        assertEquals(0, c.invitaciones.todas().size());
    }

    @Test
    @DisplayName("I6: el admin invita a operador, soporte y cobranza")
    void i6_elAdminInvitaAlPersonalDePlataforma() {
        for (String rol : List.of("operador", "soporte", "cobranza")) {
            InvitacionCreada creada = c.invitarComo(admin.id(), "%s@plataforma.com".formatted(rol), rol, null);
            assertEquals(Rol.deCodigo(rol), creada.rol());
            assertEquals(null, creada.negocioId());
        }
        assertEquals(3, c.enviador.enviados().size());
    }

    @Test
    @DisplayName("I7 [abuso]: el admin no puede invitar a otro admin (decisión 234: un solo admin en el MVP)")
    void i7_elAdminNoInvitaOtroAdmin() {
        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(admin.id(), "otro@plataforma.com", "admin", null));
        assertEquals(0, c.invitaciones.todas().size());
        assertEquals(0, c.enviador.enviados().size());
    }

    @Test
    @DisplayName("I7 [abuso]: un operador no invita a nadie (solo el admin lo hace)")
    void i7_unOperadorNoInvita() {
        Usuario operador = c.sembrarConRol("operador@plataforma.com", Rol.OPERADOR, null);

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(operador.id(), "ana@correo.com", "soporte", null));
    }

    @Test
    @DisplayName("I8: reinvitar al mismo correo, rol y negocio anula la anterior (su enlace deja de valer) y deja una sola PENDIENTE")
    void i8_reinvitarAnulaLaAnterior() {
        InvitacionCreada primera = c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);
        String enlaceViejo = c.ultimoEnlace();

        InvitacionCreada segunda = c.invitarComo(dueno.id(), "ANA@correo.com", "empleado", NEGOCIO_X);

        assertAll(
                () -> assertNotEquals(primera.id(), segunda.id()),
                () -> assertEquals(EstadoInvitacion.ANULADA,
                        c.invitaciones.buscarPorId(primera.id()).orElseThrow().estado()),
                () -> assertEquals(EstadoInvitacion.PENDIENTE,
                        c.invitaciones.buscarPorId(segunda.id()).orElseThrow().estado()),
                () -> assertEquals(1, c.invitaciones.pendientesDe("ana@correo.com", Rol.EMPLEADO),
                        "no se duplican"),
                () -> assertNotEquals(enlaceViejo, c.ultimoEnlace(), "el correo nuevo trae otro enlace"),
                () -> assertEquals(2, c.enviador.enviados().size()),
                () -> assertTrue(c.invitaciones.buscarPorHuella(HuellaDeToken.de(enlaceViejo)).orElseThrow()
                        .estado().esFinal(), "el enlace viejo ya no vale"));
    }

    @Test
    @DisplayName("I8: la reinvitación a OTRO rol o a OTRO negocio no anula la primera")
    void i8_otroRolOtroNegocioNoAnula() {
        c.sembrarConRol("dueno.y@negocio.com", Rol.DUENO, NEGOCIO_Y);
        InvitacionCreada empleado = c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);
        c.invitarComo(dueno.id(), "ana@correo.com", "encargado", NEGOCIO_X);

        assertEquals(EstadoInvitacion.PENDIENTE,
                c.invitaciones.buscarPorId(empleado.id()).orElseThrow().estado());
    }

    @Test
    @DisplayName("I8: una pendiente que ya venció pasa a VENCIDA (no a ANULADA) al reinvitar")
    void i8_laVencidaPasaAVencida() {
        InvitacionCreada vieja = c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);
        c.reloj.avanzar(Duration.ofHours(49));

        c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);

        assertEquals(EstadoInvitacion.VENCIDA, c.invitaciones.buscarPorId(vieja.id()).orElseThrow().estado());
    }

    @Test
    @DisplayName("I9: la respuesta es idéntica exista o no una cuenta con ese correo")
    void i9_laRespuestaNoDependeDeLaCuenta() {
        c.sembrarUsuario("conCuenta@correo.com");

        InvitacionCreada conCuenta = c.invitarComo(dueno.id(), "conCuenta@correo.com", "empleado", NEGOCIO_X);
        InvitacionCreada sinCuenta = c.invitarComo(dueno.id(), "sinCuenta@correo.com", "empleado", NEGOCIO_X);

        assertAll(
                () -> assertEquals(conCuenta.rol(), sinCuenta.rol()),
                () -> assertEquals(conCuenta.negocioId(), sinCuenta.negocioId()),
                () -> assertEquals(Duration.between(ContextoDeInvitaciones.INICIO, conCuenta.venceEn()),
                        Duration.between(ContextoDeInvitaciones.INICIO, sinCuenta.venceEn())),
                () -> assertEquals(2, c.enviador.enviados().size(), "en los dos casos se manda el correo"),
                () -> assertEquals(c.invitaciones.todas().getFirst().estado(), c.invitaciones.todas().getLast().estado()),
                () -> assertEquals(conCuenta.correoEnmascarado().length(),
                        "co***@correo.com".length(), "solo la forma enmascarada del correo que se escribió"));
    }

    @Test
    @DisplayName("I9 [abuso]: invitar a un correo cuya cuenta está de baja o bloqueada responde igual (no se mira la cuenta)")
    void i9_noSeMiraElEstadoDeLaCuenta() {
        Usuario deBaja = c.sembrarUsuario("baja@correo.com");
        deBaja.darDeBaja("se fue", c.reloj.ahora());
        c.usuarios.guardar(deBaja);

        InvitacionCreada creada = c.invitarComo(dueno.id(), "baja@correo.com", "empleado", NEGOCIO_X);

        assertEquals(Rol.EMPLEADO, creada.rol());
    }

    @Test
    @DisplayName("I10: lo guardado es la huella SHA-256 del enlace y nunca el enlace; el enlace solo viaja en el correo")
    void i10_soloSeGuardaLaHuella() {
        InvitacionCreada creada = c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);
        String enlace = c.ultimoEnlace();

        Invitacion guardada = c.invitaciones.buscarPorId(creada.id()).orElseThrow();
        assertAll(
                () -> assertEquals(HuellaDeToken.de(enlace), guardada.huellaDelEnlace()),
                () -> assertNotEquals(enlace, guardada.huellaDelEnlace()),
                () -> assertFalse(guardada.toString().contains(enlace)),
                () -> assertFalse(creada.toString().contains(enlace)),
                () -> assertEquals(64, guardada.huellaDelEnlace().length(), "SHA-256 en hexadecimal"));
    }

    @Test
    @DisplayName("I15: el valor del enlace no aparece en la respuesta ni en la auditoría de invitar")
    void i15_elEnlaceNoSaleEnLaRespuestaNiEnLaAuditoria() {
        InvitacionCreada creada = c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);
        String enlace = c.ultimoEnlace();
        String huella = HuellaDeToken.de(enlace);

        String auditoria = c.libreta.auditorias.toString();
        assertAll(
                () -> assertFalse(creada.toString().contains(enlace)),
                () -> assertFalse(auditoria.contains(enlace), "ni el enlace"),
                () -> assertFalse(auditoria.contains(huella), "ni su huella"),
                () -> assertFalse(auditoria.contains("ana@correo.com"), "el correo va enmascarado"));
    }

    @Test
    @DisplayName("I22: invitar deja una fila OK con quién, a quién (enmascarado), qué rol, qué negocio y cuándo")
    void i22_invitarDejaRastro() {
        InvitacionCreada creada = c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);

        assertEquals(1, c.libreta.auditorias.size());
        EventoDeAuditoria evento = c.libreta.auditorias.getFirst();
        assertAll(
                () -> assertEquals("INVITAR_PERSONA", evento.accion()),
                () -> assertEquals("invitacion", evento.entidad()),
                () -> assertEquals(ResultadoDeAuditoria.OK, evento.resultado()),
                () -> assertEquals(dueno.id().valor(), evento.usuarioId()),
                () -> assertEquals(creada.id().valor(), evento.entidadId()),
                () -> assertEquals(NEGOCIO_X, evento.negocioId()),
                () -> assertEquals(ContextoDeInvitaciones.INICIO, evento.creadoEn()),
                () -> assertEquals("empleado", evento.datosDespues().get("rol")),
                () -> assertEquals("an***@correo.com", evento.datosDespues().get("correo")),
                () -> assertEquals("192.168.1.20", evento.ip()));
    }

    @Test
    @DisplayName("I22 / U2: un rechazo (empleado intenta invitar) deja una fila NEGADO y ninguna invitación")
    void i22_unRechazoDejaRastro() {
        Usuario empleado = c.sembrarConRol("empleado@negocio.com", Rol.EMPLEADO, NEGOCIO_X);

        assertThrows(SinPermisoParaAsignar.class,
                () -> c.invitarComo(empleado.id(), "ana@correo.com", "empleado", NEGOCIO_X));

        assertEquals(1, c.libreta.auditorias.size());
        EventoDeAuditoria evento = c.libreta.auditorias.getFirst();
        assertAll(
                () -> assertEquals("INVITAR_PERSONA", evento.accion()),
                () -> assertEquals(ResultadoDeAuditoria.NEGADO, evento.resultado()),
                () -> assertEquals(empleado.id().valor(), evento.usuarioId()),
                () -> assertEquals("SinPermisoParaAsignar", evento.datosDespues().get("motivo")),
                () -> assertEquals("an***@correo.com", evento.datosDespues().get("correo")));
    }

    @Test
    @DisplayName("decisión 254: si la auditoría de un éxito falla, no se manda el correo (no hay rastro, no hay operación)")
    void d254_siFallaLaAuditoriaNoSeManda() {
        c.libreta.fallaAlAuditar = new IllegalStateException("auditoría caída");

        assertThrows(RuntimeException.class,
                () -> c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X));

        assertEquals(0, c.enviador.enviados().size(), "el correo no sale si no quedó rastro");
    }

    @Test
    @DisplayName("nadie se invita a sí mismo (misma regla 1 que dar un rol): 409 NoPuedesAsignarteEseRol")
    void nadieSeInvitaASiMismo() {
        assertThrows(NoPuedesAsignarteEseRol.class,
                () -> c.invitarComo(admin.id(), "admin@plataforma.com", "operador", null));
        assertEquals(0, c.invitaciones.todas().size());
    }

    @Test
    @DisplayName("un correo mal escrito es CorreoInvalido (400) y no crea nada")
    void unCorreoMalEscritoSeRechaza() {
        assertThrows(CorreoInvalido.class, () -> c.invitarComo(dueno.id(), "no-es-correo", "empleado", NEGOCIO_X));
        assertEquals(0, c.invitaciones.todas().size());
    }

    @Test
    @DisplayName("S22: un admin cuyo acceso no trae la marca del segundo paso no puede invitar (la base manda, no el token)")
    void s22_unAdminSinSegundoPasoNoInvita() {
        var sinMarca = new mx.rutaluvianos.identidad.application.dto.SolicitudDeInvitacion(
                admin.id(), "ana@correo.com", "operador", null, false, null, null);

        assertThrows(SegundoPasoRequerido.class, () -> c.invitar().ejecutar(sinMarca));
        assertEquals(0, c.invitaciones.todas().size());
    }
}
