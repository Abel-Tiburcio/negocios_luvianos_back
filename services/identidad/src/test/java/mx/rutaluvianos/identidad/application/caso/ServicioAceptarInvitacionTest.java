package mx.rutaluvianos.identidad.application.caso;

import static mx.rutaluvianos.identidad.application.caso.ContextoDeInvitaciones.CONTRASENA;
import static mx.rutaluvianos.identidad.application.caso.ContextoDeInvitaciones.NEGOCIO_X;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dto.InvitacionAceptada;
import mx.rutaluvianos.identidad.application.dto.InvitacionCreada;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAceptacionConSesion;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAltaPorInvitacion;
import mx.rutaluvianos.identidad.domain.error.ContrasenaDebil;
import mx.rutaluvianos.identidad.domain.error.InvitacionInvalida;
import mx.rutaluvianos.identidad.domain.error.InvitacionRequiereSesion;
import mx.rutaluvianos.identidad.domain.error.RolYaAsignado;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoActivo;
import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.evento.CorreoVerificado;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Cambio I, aceptar (docs/83 §4.2 I11 a I13, I19; §4.3 I16 a I22). Los casos de abuso llevan {@code [abuso]}.
 */
class ServicioAceptarInvitacionTest {

    private ContextoDeInvitaciones c;
    private Usuario dueno;
    private Usuario admin;

    @BeforeEach
    void preparar() {
        c = new ContextoDeInvitaciones();
        dueno = c.sembrarConRol("dueno@negocio.com", Rol.DUENO, NEGOCIO_X);
        admin = c.sembrarConRol("admin@plataforma.com", Rol.ADMIN, null);
    }

    private String invitarEmpleada() {
        c.invitarComo(dueno.id(), "ana@correo.com", "empleado", NEGOCIO_X);
        return c.ultimoEnlace();
    }

    private Usuario cuenta(String correo) {
        return c.usuarios.buscarPorCorreo(new Correo(correo)).orElseThrow();
    }

    // ---- I16, I17, I21: persona sin cuenta ----------------------------------------------------

    @Test
    @DisplayName("I16: enlace válido de alguien sin cuenta: se crea la cuenta con el correo YA verificado y recibe el rol en ese negocio")
    void i16_sinCuentaSeCreaLaCuentaYElRol() {
        String enlace = invitarEmpleada();

        InvitacionAceptada aceptada = c.aceptar().crearCuentaYAceptar(c.alta(enlace));

        Usuario usuario = cuenta("ana@correo.com");
        assertAll(
                () -> assertTrue(aceptada.cuentaNueva()),
                () -> assertTrue(usuario.estaCorreoVerificado(), "el enlace llegó a ese correo"),
                () -> assertFalse(usuario.estaTelefonoConfirmado(), "el teléfono sigue pendiente (flujo existente)"),
                () -> assertEquals(EstadoUsuario.PENDIENTE, usuario.estado()),
                () -> assertEquals("Ana", usuario.nombre().nombre()),
                () -> assertFalse(aceptada.requiereSegundoPaso()));
    }

    @Test
    @DisplayName("I21: el rol queda con su negocio_id, quién lo dio y el efecto de POST /v1/roles")
    void i21_elRolQuedaConSuNegocio() {
        String enlace = invitarEmpleada();

        InvitacionAceptada aceptada = c.aceptar().crearCuentaYAceptar(c.alta(enlace));

        List<AsignacionDeRol> roles = c.roles.vigentesDe(cuenta("ana@correo.com").id(), c.reloj.ahora());
        assertEquals(1, roles.size());
        AsignacionDeRol rol = roles.getFirst();
        assertAll(
                () -> assertEquals(Rol.EMPLEADO, rol.rol()),
                () -> assertEquals(NEGOCIO_X, rol.negocioId().orElseThrow()),
                () -> assertEquals(dueno.id().valor(), rol.asignadoPor().orElseThrow()),
                () -> assertEquals(rol.id(), aceptada.rol().id()),
                () -> assertEquals(NEGOCIO_X, aceptada.rol().negocioId()));
    }

    @Test
    @DisplayName("I16: la invitación queda ACEPTADA con quién y cuándo, y se publican los eventos de la cuenta nueva")
    void i16_laInvitacionQuedaAceptada() {
        String enlace = invitarEmpleada();

        c.aceptar().crearCuentaYAceptar(c.alta(enlace));

        var invitacion = c.invitaciones.todas().getFirst();
        assertAll(
                () -> assertEquals(EstadoInvitacion.ACEPTADA, invitacion.estado()),
                () -> assertEquals(cuenta("ana@correo.com").id().valor(), invitacion.usuarioId().orElseThrow()),
                () -> assertEquals(ContextoDeInvitaciones.INICIO, invitacion.aceptadaEn().orElseThrow()),
                () -> assertTrue(c.publicador.publicados().stream().anyMatch(CorreoVerificado.class::isInstance)));
    }

    @Test
    @DisplayName("I17: la contraseña se valida como en el registro (mínimo 10) y el enlace sigue valiendo si fue débil")
    void i17_laContrasenaSeValida() {
        String enlace = invitarEmpleada();
        SolicitudDeAltaPorInvitacion debil = new SolicitudDeAltaPorInvitacion(enlace, "Ana", "Invitada",
                "7011122233", "corta", null, null);

        assertThrows(ContrasenaDebil.class, () -> c.aceptar().crearCuentaYAceptar(debil));

        assertAll(
                () -> assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.todas().getFirst().estado(),
                        "un dato mal escrito no gasta el enlace"),
                () -> assertTrue(c.usuarios.buscarPorCorreo(new Correo("ana@correo.com")).isEmpty()));
        assertDoesNotThrowAlAceptar(enlace);
    }

    private void assertDoesNotThrowAlAceptar(String enlace) {
        c.aceptar().crearCuentaYAceptar(c.alta(enlace));
    }

    @Test
    @DisplayName("I17: la contraseña que escribió la persona es la que se guarda (hash); el dueño nunca la recibe")
    void i17_laContrasenaEsDeLaPersona() {
        String enlace = invitarEmpleada();

        c.aceptar().crearCuentaYAceptar(c.alta(enlace));

        assertEquals("hash:" + CONTRASENA, cuenta("ana@correo.com").contrasenaHash());
    }

    @Test
    @DisplayName("I17 [abuso]: una contraseña igual al correo se rechaza como en el registro")
    void i17_unaContrasenaIgualAlCorreoSeRechaza() {
        String enlace = invitarEmpleada();
        SolicitudDeAltaPorInvitacion igual = new SolicitudDeAltaPorInvitacion(enlace, "Ana", "Invitada",
                "7011122233", "ana@correo.com", null, null);

        assertThrows(ContrasenaDebil.class, () -> c.aceptar().crearCuentaYAceptar(igual));
    }

    @Test
    @DisplayName("un teléfono que ya tiene otra cuenta se rechaza sin gastar el enlace")
    void elTelefonoRepetidoNoGastaElEnlace() {
        String enlace = invitarEmpleada();
        Usuario otra = c.sembrarUsuario("otra@correo.com");
        SolicitudDeAltaPorInvitacion repetido = new SolicitudDeAltaPorInvitacion(enlace, "Ana", "Invitada",
                otra.telefono().valor(), CONTRASENA, null, null);

        assertThrows(TelefonoYaRegistrado.class, () -> c.aceptar().crearCuentaYAceptar(repetido));

        assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.todas().getFirst().estado());
    }

    // ---- I11, I12, I13: un enlace que no sirve responde siempre lo mismo -----------------------

    @Test
    @DisplayName("I11: el enlace se usa una sola vez: la segunda vez es el mismo rechazo y no hay segunda cuenta ni segundo rol")
    void i11_unSoloUso() {
        String enlace = invitarEmpleada();
        c.aceptar().crearCuentaYAceptar(c.alta(enlace));

        assertThrows(InvitacionInvalida.class, () -> c.aceptar().crearCuentaYAceptar(c.alta(enlace)));

        assertEquals(1, c.roles.vigentesDe(cuenta("ana@correo.com").id(), c.reloj.ahora()).size());
    }

    @Test
    @DisplayName("I12 [abuso]: pasadas las 48 h el enlace se rechaza; un segundo antes todavía sirve")
    void i12_vencimientoExacto() {
        String enlace = invitarEmpleada();
        c.reloj.avanzar(Duration.ofHours(48).minusSeconds(1));
        SolicitudDeAltaPorInvitacion justoAntes = c.alta(enlace);
        // Se comprueba en un contexto aparte para no gastar el enlace del caso siguiente.
        ContextoDeInvitaciones otro = new ContextoDeInvitaciones();
        Usuario duenoOtro = otro.sembrarConRol("dueno@negocio.com", Rol.DUENO, NEGOCIO_X);
        otro.invitarComo(duenoOtro.id(), "ana@correo.com", "empleado", NEGOCIO_X);
        String enlaceOtro = otro.ultimoEnlace();
        otro.reloj.avanzar(Duration.ofHours(48));

        assertThrows(InvitacionInvalida.class, () -> otro.aceptar().crearCuentaYAceptar(otro.alta(enlaceOtro)),
                "en el instante exacto del vencimiento ya no vale");
        c.aceptar().crearCuentaYAceptar(justoAntes);
    }

    @Test
    @DisplayName("I13 [abuso]: un enlace inventado o con una letra cambiada es el mismo rechazo que uno vencido (misma clase, mismo mensaje)")
    void i13_inventadoVencidoGastadoYAnuladoSonIguales() {
        String enlace = invitarEmpleada();
        String letraCambiada = enlace.substring(0, enlace.length() - 1)
                + (enlace.endsWith("a") ? "b" : "a");
        InvitacionCreada aAnular = c.invitarComo(dueno.id(), "luis@correo.com", "empleado", NEGOCIO_X);
        String enlaceAnulado = c.ultimoEnlace();
        c.anular().ejecutar(c.anulacion(dueno.id(), aAnular.id()));
        c.invitarComo(dueno.id(), "vieja@correo.com", "empleado", NEGOCIO_X);
        String enlaceVencido = c.ultimoEnlace();
        c.invitarComo(dueno.id(), "gastada@correo.com", "empleado", NEGOCIO_X);
        String enlaceGastado = c.ultimoEnlace();
        c.aceptar().crearCuentaYAceptar(c.alta(enlaceGastado));
        c.reloj.avanzar(Duration.ofHours(49));

        List<String> mensajes = new java.util.ArrayList<>();
        for (String malo : List.of("inventado", letraCambiada, enlaceAnulado, enlaceVencido, enlaceGastado, "", "   ")) {
            InvitacionInvalida error = assertThrows(InvitacionInvalida.class,
                    () -> c.aceptar().crearCuentaYAceptar(c.alta(malo)), "enlace: " + malo);
            mensajes.add(error.getMessage());
        }
        assertEquals(1, mensajes.stream().distinct().count(), "todos dicen exactamente lo mismo");
        assertEquals(InvitacionInvalida.MENSAJE, mensajes.getFirst());
    }

    @Test
    @DisplayName("I13 [abuso]: el enlace es la credencial: la huella de otra invitación no abre esta")
    void i13_unEnlaceNoAbreLaOtra() {
        String enlaceDeAna = invitarEmpleada();
        c.invitarComo(dueno.id(), "luis@correo.com", "empleado", NEGOCIO_X);

        c.aceptar().crearCuentaYAceptar(c.alta(enlaceDeAna));

        assertTrue(c.usuarios.buscarPorCorreo(new Correo("luis@correo.com")).isEmpty(),
                "el enlace de Ana solo crea la cuenta de Ana");
    }

    @Test
    @DisplayName("I13 [abuso]: si quien invitó dejó de ser dueño antes del clic, el enlace ya no vale (mismo rechazo)")
    void i13_siElInvitadorPierdeElPermisoElEnlaceNoVale() {
        String enlace = invitarEmpleada();
        AsignacionDeRol rolDelDueno = c.roles.vigentesDe(dueno.id(), c.reloj.ahora()).getFirst();
        rolDelDueno.revocar(c.reloj.ahora());
        c.roles.guardar(rolDelDueno);

        assertThrows(InvitacionInvalida.class, () -> c.aceptar().crearCuentaYAceptar(c.alta(enlace)));
        assertTrue(c.usuarios.buscarPorCorreo(new Correo("ana@correo.com")).isEmpty());
    }

    // ---- I18, I19: persona que ya tiene cuenta -------------------------------------------------

    @Test
    @DisplayName("I18: quien ya tiene cuenta no recibe el rol solo por abrir el enlace: 409 INVITACION_REQUIERE_SESION y no se gasta")
    void i18_conCuentaHayQueIniciarSesion() {
        Usuario ana = c.sembrarUsuario("ana@correo.com");
        String enlace = invitarEmpleada();

        assertThrows(InvitacionRequiereSesion.class, () -> c.aceptar().crearCuentaYAceptar(c.alta(enlace)));

        assertAll(
                () -> assertEquals(0, c.roles.vigentesDe(ana.id(), c.reloj.ahora()).size(), "el rol no se da solo"),
                () -> assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.todas().getFirst().estado()),
                () -> assertEquals(3, c.usuarios.cuantos(), "dueño, admin y ana: no se creó otra cuenta"));
    }

    @Test
    @DisplayName("I18: con la sesión de esa persona, aceptar le da el rol (efecto de POST /v1/roles)")
    void i18_conSesionSeDaElRol() {
        Usuario ana = c.sembrarUsuario("ana@correo.com");
        String enlace = invitarEmpleada();

        InvitacionAceptada aceptada = c.aceptar().aceptarConSesion(c.conSesion(ana.id(), enlace));

        List<AsignacionDeRol> roles = c.roles.vigentesDe(ana.id(), c.reloj.ahora());
        assertAll(
                () -> assertFalse(aceptada.cuentaNueva()),
                () -> assertEquals(1, roles.size()),
                () -> assertEquals(Rol.EMPLEADO, roles.getFirst().rol()),
                () -> assertEquals(NEGOCIO_X, roles.getFirst().negocioId().orElseThrow()),
                () -> assertEquals(dueno.id().valor(), roles.getFirst().asignadoPor().orElseThrow()),
                () -> assertEquals(EstadoInvitacion.ACEPTADA, c.invitaciones.todas().getFirst().estado()));
    }

    @Test
    @DisplayName("I19 [abuso]: la sesión de OTRA persona no sirve con el enlace de ana: mismo rechazo genérico y el enlace sigue siendo de ana")
    void i19_laSesionDeOtraPersonaSeRechaza() {
        Usuario ana = c.sembrarUsuario("ana@correo.com");
        Usuario intrusa = c.sembrarUsuario("intrusa@correo.com");
        String enlace = invitarEmpleada();

        InvitacionInvalida error = assertThrows(InvitacionInvalida.class,
                () -> c.aceptar().aceptarConSesion(c.conSesion(intrusa.id(), enlace)));

        assertAll(
                () -> assertEquals(InvitacionInvalida.MENSAJE, error.getMessage(), "no revela de quién era"),
                () -> assertEquals(0, c.roles.vigentesDe(intrusa.id(), c.reloj.ahora()).size()),
                () -> assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.todas().getFirst().estado(),
                        "el intento ajeno no gasta el enlace"));
        c.aceptar().aceptarConSesion(c.conSesion(ana.id(), enlace));
        assertEquals(1, c.roles.vigentesDe(ana.id(), c.reloj.ahora()).size());
    }

    @Test
    @DisplayName("I19 [abuso]: una sesión de una cuenta que no existe es SesionInvalida, nunca un rol")
    void i19_unaSesionInexistente() {
        String enlace = invitarEmpleada();

        assertThrows(mx.rutaluvianos.identidad.domain.error.SesionInvalida.class,
                () -> c.aceptar().aceptarConSesion(c.conSesion(
                        mx.rutaluvianos.identidad.domain.valor.UsuarioId.generar(), enlace)));
    }

    @Test
    @DisplayName("I18 [abuso]: una cuenta suspendida no acepta (el rol se da solo a quien puede operar)")
    void i18_unaCuentaSuspendidaNoAcepta() {
        Usuario ana = c.sembrarUsuario("ana@correo.com");
        ana.suspender("revisión", c.reloj.ahora());
        c.usuarios.guardar(ana);
        String enlace = invitarEmpleada();

        assertThrows(UsuarioNoActivo.class, () -> c.aceptar().aceptarConSesion(c.conSesion(ana.id(), enlace)));
        assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.todas().getFirst().estado());
    }

    @Test
    @DisplayName("I18: quien ya tiene ese rol en ese negocio recibe 409 ROL_YA_ASIGNADO y el enlace no se gasta")
    void i18_yaTieneElRol() {
        Usuario ana = c.sembrarConRol("ana@correo.com", Rol.EMPLEADO, NEGOCIO_X);
        String enlace = invitarEmpleada();

        assertThrows(RolYaAsignado.class, () -> c.aceptar().aceptarConSesion(c.conSesion(ana.id(), enlace)));
        assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.todas().getFirst().estado());
    }

    // ---- I20: personal de plataforma ----------------------------------------------------------

    @Test
    @DisplayName("I20: aceptar un rol de plataforma crea la cuenta y avisa que hay que activar el segundo paso")
    void i20_plataformaRequiereSegundoPaso() {
        c.invitarComo(admin.id(), "luis@plataforma.com", "soporte", null);

        InvitacionAceptada aceptada = c.aceptar().crearCuentaYAceptar(c.alta(c.ultimoEnlace()));

        Usuario luis = cuenta("luis@plataforma.com");
        List<AsignacionDeRol> roles = c.roles.vigentesDe(luis.id(), c.reloj.ahora());
        assertAll(
                () -> assertTrue(aceptada.requiereSegundoPaso()),
                () -> assertEquals(Rol.SOPORTE, roles.getFirst().rol()),
                () -> assertTrue(roles.getFirst().negocioId().isEmpty(), "sin negocio"),
                () -> assertTrue(mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio
                        .aplicaA(roles, c.reloj.ahora()), "el login lo va a exigir: lo dicta la base"));
    }

    @Test
    @DisplayName("I20: quien ya tenía cuenta y acepta un rol de plataforma pierde sus sesiones vivas (sus accesos no traen la marca)")
    void i20_seCierranLasSesionesVivas() {
        Usuario luis = c.sembrarUsuario("luis@plataforma.com");
        SesionId s1 = SesionId.generar();
        SesionId s2 = SesionId.generar();
        c.sesionesVivas.sembrar(luis.id(), s1, s2);
        c.invitarComo(admin.id(), "luis@plataforma.com", "soporte", null);

        InvitacionAceptada aceptada = c.aceptar().aceptarConSesion(c.conSesion(luis.id(), c.ultimoEnlace()));

        assertAll(
                () -> assertTrue(aceptada.requiereSegundoPaso()),
                () -> assertTrue(c.revocadas.estaRevocada(s1)),
                () -> assertTrue(c.revocadas.estaRevocada(s2)));
    }

    @Test
    @DisplayName("un rol de negocio NO cierra las sesiones vivas de quien lo acepta")
    void unRolDeNegocioNoCierraSesiones() {
        Usuario ana = c.sembrarUsuario("ana@correo.com");
        SesionId s1 = SesionId.generar();
        c.sesionesVivas.sembrar(ana.id(), s1);
        String enlace = invitarEmpleada();

        c.aceptar().aceptarConSesion(c.conSesion(ana.id(), enlace));

        assertFalse(c.revocadas.estaRevocada(s1));
    }

    @Test
    @DisplayName("S22: quien ya es de plataforma y acepta sin la marca del segundo paso recibe SegundoPasoRequerido y no se gasta el enlace")
    void s22_unAdminSinMarcaNoAcepta() {
        Usuario operador = c.sembrarConRol("luis@plataforma.com", Rol.OPERADOR, null);
        c.invitarComo(admin.id(), "luis@plataforma.com", "soporte", null);
        String enlace = c.ultimoEnlace();

        assertThrows(SegundoPasoRequerido.class, () -> c.aceptar().aceptarConSesion(
                new SolicitudDeAceptacionConSesion(operador.id(), enlace, false, null, null)));
        assertEquals(EstadoInvitacion.PENDIENTE, c.invitaciones.todas().getFirst().estado());
    }

    // ---- I22: rastro --------------------------------------------------------------------------

    @Test
    @DisplayName("I22: aceptar deja una fila OK: quién invitó, a quién (enmascarado), con qué rol, y cuándo se invitó y se aceptó; sin el enlace ni la contraseña")
    void i22_aceptarDejaRastro() {
        String enlace = invitarEmpleada();
        c.libreta.auditorias.clear();

        c.aceptar().crearCuentaYAceptar(c.alta(enlace));

        assertEquals(1, c.libreta.auditorias.size());
        EventoDeAuditoria evento = c.libreta.auditorias.getFirst();
        String todo = evento.toString();
        assertAll(
                () -> assertEquals("ACEPTAR_INVITACION", evento.accion()),
                () -> assertEquals(ResultadoDeAuditoria.OK, evento.resultado()),
                () -> assertEquals(cuenta("ana@correo.com").id().valor(), evento.usuarioId()),
                () -> assertEquals(NEGOCIO_X, evento.negocioId()),
                () -> assertEquals("empleado", evento.datosDespues().get("rol")),
                () -> assertEquals("an***@correo.com", evento.datosDespues().get("correo")),
                () -> assertEquals(dueno.id().valor().toString(), evento.datosDespues().get("invitadoPor")),
                () -> assertEquals(ContextoDeInvitaciones.INICIO.toString(), evento.datosDespues().get("invitadaEn")),
                () -> assertEquals(ContextoDeInvitaciones.INICIO.toString(), evento.datosDespues().get("aceptadaEn")),
                () -> assertFalse(todo.contains(enlace), "ni el enlace"),
                () -> assertFalse(todo.contains(CONTRASENA), "ni la contraseña"),
                () -> assertFalse(todo.contains("ana@correo.com"), "el correo va enmascarado"));
    }

    @Test
    @DisplayName("I22 / U2: un enlace que existe pero ya no sirve deja una fila NEGADO (sin el enlace); uno inventado NO deja ninguna (H-04)")
    void i22_unRechazoDejaRastro() {
        String enlace = invitarEmpleada();
        c.aceptar().crearCuentaYAceptar(c.alta(enlace));
        c.libreta.auditorias.clear();

        assertThrows(InvitacionInvalida.class, () -> c.aceptar().crearCuentaYAceptar(c.alta(enlace)));
        assertEquals(1, c.libreta.auditorias.size());
        EventoDeAuditoria evento = c.libreta.auditorias.getFirst();
        assertAll(
                () -> assertEquals("ACEPTAR_INVITACION", evento.accion()),
                () -> assertEquals(ResultadoDeAuditoria.NEGADO, evento.resultado()),
                () -> assertEquals("InvitacionInvalida", evento.datosDespues().get("motivo")),
                () -> assertFalse(evento.toString().contains(enlace)));

        for (int i = 0; i < 50; i++) {
            int n = i;
            String inventado = "inventado-%d".formatted(i);
            assertThrows(InvitacionInvalida.class, () -> c.aceptar().crearCuentaYAceptar(c.alta(inventado)));
            assertThrows(InvitacionInvalida.class, () -> c.aceptar().aceptarConSesion(
                    c.conSesion(c.sembrarUsuario("x%d@correo.com".formatted(n)).id(), inventado)));
        }
        assertEquals(1, c.libreta.auditorias.size(), "100 intentos con enlaces inventados no agregan filas");
    }

    @Test
    @DisplayName("I22 / U2: el rechazo de otra persona con sesión queda atado a quien lo intentó")
    void i22_elRechazoQuedaAtadoAQuienLoIntento() {
        c.sembrarUsuario("ana@correo.com");
        Usuario intrusa = c.sembrarUsuario("intrusa@correo.com");
        String enlace = invitarEmpleada();
        c.libreta.auditorias.clear();

        assertThrows(InvitacionInvalida.class, () -> c.aceptar().aceptarConSesion(c.conSesion(intrusa.id(), enlace)));

        EventoDeAuditoria evento = c.libreta.auditorias.getFirst();
        assertAll(
                () -> assertEquals(ResultadoDeAuditoria.NEGADO, evento.resultado()),
                () -> assertEquals(intrusa.id().valor(), evento.usuarioId()),
                () -> assertEquals(c.invitaciones.todas().getFirst().id().valor(), evento.entidadId()));
    }

    @Test
    @DisplayName("decisión 254: si la auditoría del éxito falla, se lanza el fallo (la transacción real lo deshace: ver InvitacionApiTest)")
    void d254_siFallaLaAuditoriaSePropaga() {
        String enlace = invitarEmpleada();
        c.libreta.fallaAlAuditar = new IllegalStateException("auditoría caída");

        assertThrows(RuntimeException.class, () -> c.aceptar().crearCuentaYAceptar(c.alta(enlace)));
        assertEquals(0, c.publicador.publicados().size(), "no se publica nada de una cuenta que no quedó");
    }

    @Test
    @DisplayName("I11 [abuso] perder la carrera: si otra aceptación gastó el enlace entre leer y gastar, se rechaza igual y NO queda cuenta ni rol")
    void i11_perderLaCarreraNoCreaNada() {
        String enlace = invitarEmpleada();
        var real = c.invitaciones;
        var perdedora = new mx.rutaluvianos.identidad.application.port.salida.RepositorioInvitaciones() {
            public void guardar(mx.rutaluvianos.identidad.domain.modelo.Invitacion i) { real.guardar(i); }
            public java.util.Optional<mx.rutaluvianos.identidad.domain.modelo.Invitacion> buscarPorId(mx.rutaluvianos.identidad.domain.valor.InvitacionId id) { return real.buscarPorId(id); }
            public java.util.Optional<mx.rutaluvianos.identidad.domain.modelo.Invitacion> buscarPorHuella(String h) { return real.buscarPorHuella(h); }
            public int cerrarPendientes(Correo co, Rol r, UUID n, java.time.Instant a) { return real.cerrarPendientes(co, r, n, a); }
            public boolean gastar(mx.rutaluvianos.identidad.domain.valor.InvitacionId id, mx.rutaluvianos.identidad.domain.valor.UsuarioId q, java.time.Instant a) { return false; }
            public boolean anular(mx.rutaluvianos.identidad.domain.valor.InvitacionId id, java.time.Instant a) { return real.anular(id, a); }
        };
        var servicio = new ServicioAceptarInvitacion(perdedora, c.usuarios, c.roles, c.servicioHash, c.generadorId,
                c.publicador, c.sesionesVivas, c.revocadas, c.auditada, c.reloj, ContextoDeInvitaciones.VIGENCIA_DEL_ACCESO);
        Usuario ana = c.sembrarUsuario("ana2@correo.com");
        c.invitarComo(dueno.id(), "ana2@correo.com", "empleado", NEGOCIO_X);
        String enlaceDeAna2 = c.ultimoEnlace();

        assertThrows(InvitacionInvalida.class, () -> servicio.crearCuentaYAceptar(c.alta(enlace)));
        assertThrows(InvitacionInvalida.class, () -> servicio.aceptarConSesion(c.conSesion(ana.id(), enlaceDeAna2)));

        assertAll(
                () -> assertTrue(c.usuarios.buscarPorCorreo(new Correo("ana@correo.com")).isEmpty()),
                () -> assertEquals(0, c.roles.vigentesDe(ana.id(), c.reloj.ahora()).size()),
                () -> assertEquals(0, c.publicador.publicados().size()));
    }

    @Test
    @DisplayName("doble invitación: dos personas distintas con enlaces propios no se pisan")
    void dosInvitacionesIndependientes() {
        String deAna = invitarEmpleada();
        c.invitarComo(dueno.id(), "luis@correo.com", "empleado", NEGOCIO_X);
        String deLuis = c.ultimoEnlace();

        c.aceptar().crearCuentaYAceptar(new SolicitudDeAltaPorInvitacion(deLuis, "Luis", "Invitado",
                "7099988877", CONTRASENA, null, null));
        c.aceptar().crearCuentaYAceptar(c.alta(deAna));

        assertEquals(UUID.class, cuenta("luis@correo.com").id().valor().getClass());
        assertEquals(2, c.roles.todas().stream().filter(r -> r.rol() == Rol.EMPLEADO).count());
    }
}
