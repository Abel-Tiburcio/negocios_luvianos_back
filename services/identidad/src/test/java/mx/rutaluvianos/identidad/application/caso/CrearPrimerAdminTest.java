package mx.rutaluvianos.identidad.application.caso;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dobles.ControlDelPrimerAdminFalso;
import mx.rutaluvianos.identidad.application.dobles.GeneradorDeContrasenaTemporalFijo;
import mx.rutaluvianos.identidad.application.dobles.GeneradorIdFijo;
import mx.rutaluvianos.identidad.application.dobles.LibretaEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import mx.rutaluvianos.identidad.application.dobles.RepositorioRolesEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RepositorioUsuariosEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.ServicioHashFalso;
import mx.rutaluvianos.identidad.application.dto.OrigenDelComando;
import mx.rutaluvianos.identidad.application.dto.PrimerAdminCreado;
import mx.rutaluvianos.identidad.application.dto.SolicitudDePrimerAdmin;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditadaTransaccional;
import mx.rutaluvianos.identidad.domain.error.CorreoDeAdminYaEnUso;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.NombreInvalido;
import mx.rutaluvianos.identidad.domain.error.PrimerAdminYaExiste;
import mx.rutaluvianos.identidad.domain.error.TelefonoInvalido;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Cambio A (docs/83 §5, casos A1 a A5, A9) en Java puro, sin base. Escrita desde la columna
 * «Entonces» de docs/83, no desde el codigo. La carrera real (A4), el rollback real y el primer
 * inicio de sesion estan en {@code CrearPrimerAdminIntegracionTest} y {@code CrearAdminScriptTest}.
 */
class CrearPrimerAdminTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");
    private static final SolicitudDePrimerAdmin DUENO =
            new SolicitudDePrimerAdmin("Rafael", "Vega Torres", "dueno@rutaluvianos.com", "7221234567");
    private static final OrigenDelComando ORIGEN = new OrigenDelComando("rafa", "servidor-casa", null);

    private static final java.time.Duration VIGENCIA_DE_LA_TEMPORAL = java.time.Duration.ofDays(7);

    private final List<String> bitacora = new ArrayList<>();
    private final RepositorioUsuariosEnMemoria usuarios = new RepositorioUsuariosEnMemoria();
    private final RepositorioRolesEnMemoria roles = new RepositorioRolesEnMemoria();
    private final ControlDelPrimerAdminFalso control = new ControlDelPrimerAdminFalso(bitacora);
    private final LibretaEnMemoria libreta = new LibretaEnMemoria();

    /** El caso de uso real, con puertos falsos y la auditoria transaccional de verdad (sobre la libreta). */
    private ServicioCrearPrimerAdmin caso() {
        return caso(usuarios);
    }

    private ServicioCrearPrimerAdmin caso(RepositorioUsuarios repositorio) {
        return new ServicioCrearPrimerAdmin(repositorio, roles, control, new ServicioHashFalso(),
                new GeneradorDeContrasenaTemporalFijo(), new GeneradorIdFijo(), new RelojFijo(AHORA),
                new OperacionAuditadaTransaccional(libreta.transaccion(), libreta.registro()),
                VIGENCIA_DE_LA_TEMPORAL);
    }

    private static Usuario cuentaExistente(String correo, String telefono) {
        return Usuario.registrar(UsuarioId.generar(), new NombrePersona("Ana", "López"), new Correo(correo),
                new Telefono(telefono), new Contrasena("una frase muy larga 2026"), "hash:x", null, false, AHORA);
    }

    // ------------------------------------------------------------------
    // A1
    // ------------------------------------------------------------------

    @Test
    @DisplayName("T1: la cuenta nace con la contrasena temporal marcada y caduca a los 7 dias (cierra A7)")
    void t1_laContrasenaQuedaTemporalConCaducidad() {
        PrimerAdminCreado creado = caso().ejecutar(DUENO, ORIGEN);

        Usuario guardado = usuarios.buscarPorId(creado.id()).orElseThrow();
        assertAll(
                () -> assertTrue(guardado.tieneContrasenaTemporal(), "marcada como temporal"),
                () -> assertEquals(AHORA.plus(VIGENCIA_DE_LA_TEMPORAL), guardado.contrasenaTemporalVenceEn().orElseThrow()),
                () -> assertTrue(guardado.contrasenaTemporalVigente(AHORA)),
                () -> assertTrue(guardado.contrasenaTemporalVencida(AHORA.plus(VIGENCIA_DE_LA_TEMPORAL).plusSeconds(1))));
    }

    @Test
    @DisplayName("A1: sin ningun admin crea un usuario ACTIVO, con correo y telefono verificados y rol admin")
    void a1_creaAdminActivoYVerificado() {
        PrimerAdminCreado creado = caso().ejecutar(DUENO, ORIGEN);

        Usuario guardado = usuarios.buscarPorId(creado.id()).orElseThrow();
        List<AsignacionDeRol> rolesDelAdmin = roles.vigentesDe(creado.id(), AHORA);
        assertAll(
                () -> assertEquals(EstadoUsuario.ACTIVO, guardado.estado()),
                () -> assertTrue(guardado.estaCorreoVerificado(), "correo ya verificado"),
                () -> assertTrue(guardado.estaTelefonoConfirmado(), "telefono ya verificado"),
                () -> assertEquals("dueno@rutaluvianos.com", guardado.correo().valor()),
                () -> assertEquals("+527221234567", guardado.telefono().valor()),
                () -> assertEquals(1, rolesDelAdmin.size()),
                () -> assertEquals(Rol.ADMIN, rolesDelAdmin.getFirst().rol()),
                () -> assertTrue(rolesDelAdmin.getFirst().negocioId().isEmpty(), "rol de plataforma, sin negocio"),
                () -> assertTrue(rolesDelAdmin.getFirst().asignadoPor().isEmpty(), "lo da el sistema, no una persona"),
                () -> assertTrue(SegundoPasoObligatorio.aplicaA(rolesDelAdmin, AHORA),
                        "con rol admin el cambio S le exige el segundo paso (requiere2FA)"));
    }

    @Test
    @DisplayName("A1: valida nombre, correo y telefono con las MISMAS reglas del registro y no crea nada")
    void a1_datosInvalidosSeRechazanComoEnElRegistro() {
        ServicioCrearPrimerAdmin caso = caso();
        assertAll(
                () -> assertThrows(NombreInvalido.class, () -> caso.ejecutar(
                        new SolicitudDePrimerAdmin("R2", "Vega", "a@b.com", "7221234567"), ORIGEN)),
                () -> assertThrows(NombreInvalido.class, () -> caso.ejecutar(
                        new SolicitudDePrimerAdmin("Rafael", " ", "a@b.com", "7221234567"), ORIGEN)),
                () -> assertThrows(CorreoInvalido.class, () -> caso.ejecutar(
                        new SolicitudDePrimerAdmin("Rafael", "Vega", "sin-arroba", "7221234567"), ORIGEN)),
                () -> assertThrows(TelefonoInvalido.class, () -> caso.ejecutar(
                        new SolicitudDePrimerAdmin("Rafael", "Vega", "a@b.com", "123"), ORIGEN)),
                () -> assertThrows(TelefonoInvalido.class, () -> caso.ejecutar(
                        new SolicitudDePrimerAdmin("Rafael", "Vega", "a@b.com", "0000000000"), ORIGEN)));
        assertEquals(0, usuarios.cuantos(), "ningun intento invalido deja una cuenta");
        assertTrue(libreta.operaciones.isEmpty());
    }

    // ------------------------------------------------------------------
    // A2 y A6: la contraseña
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A2/A6: la contraseña se guarda solo como hash y no aparece en la auditoria ni en toString")
    void a2_laContrasenaSoloExisteEnElResultado() {
        PrimerAdminCreado creado = caso().ejecutar(DUENO, ORIGEN);
        String contrasena = GeneradorDeContrasenaTemporalFijo.CONTRASENA;

        Usuario guardado = usuarios.buscarPorId(creado.id()).orElseThrow();
        String auditoria = libreta.auditorias.toString() + libreta.auditorias.getFirst().datosDespues();
        assertAll(
                () -> assertEquals(contrasena, creado.contrasenaTemporal(), "se le entrega a quien lo corrio"),
                () -> assertNotNull(guardado.contrasenaHash()),
                () -> assertEquals(ServicioHashFalso.PREFIJO + contrasena, guardado.contrasenaHash(),
                        "lo guardado es el hash que produjo el servicio de hash"),
                () -> assertFalse(creado.toString().contains(contrasena), "ni el toString del resultado"),
                () -> assertFalse(auditoria.contains(contrasena), "ni la auditoria"),
                () -> assertFalse(libreta.auditorias.getFirst().datosDespues().toString().contains("hash")));
    }

    // ------------------------------------------------------------------
    // A3 y A4: se niega si ya hay admin; el candado va primero
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A3 [abuso]: si ya existe un admin se niega, no cambia nada y deja rastro NEGADO")
    void a3_siYaHayAdminSeNiega() {
        control.hayAdmin = true;

        assertThrows(PrimerAdminYaExiste.class, () -> caso().ejecutar(DUENO, ORIGEN));

        assertAll(
                () -> assertEquals(0, usuarios.cuantos(), "no se crea ninguna cuenta"),
                () -> assertTrue(roles.vigentesDe(UsuarioId.de("00000000-0000-0000-0000-000000000001"), AHORA)
                        .isEmpty(), "ni ningun rol"),
                () -> assertEquals(1, libreta.auditorias.size()),
                () -> assertEquals(ResultadoDeAuditoria.NEGADO, libreta.auditorias.getFirst().resultado()),
                () -> assertEquals("CREAR_PRIMER_ADMIN", libreta.auditorias.getFirst().accion()));
    }

    @Test
    @DisplayName("A4: el candado se toma ANTES de preguntar si hay admin, y antes de guardar nada")
    void a4_elCandadoVaPrimero() {
        RepositorioUsuarios espia = new RepositorioUsuariosEspia(usuarios, bitacora);

        caso(espia).ejecutar(DUENO, ORIGEN);

        assertEquals(List.of("candado", "existeAdmin", "existeCorreo", "existeTelefono", "guardarUsuario"),
                bitacora, "sin el candado primero, dos corridas podrian pasar la pregunta a la vez");
    }

    // ------------------------------------------------------------------
    // A5: ninguna cuenta se convierte
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A5 [abuso]: si el correo ya es de CUALQUIER cuenta se niega y esa cuenta no se convierte en admin")
    void a5_correoDeUnaCuentaExistenteSeNiega() {
        Usuario cliente = cuentaExistente("dueno@rutaluvianos.com", "7229999999");
        usuarios.guardar(cliente);

        assertThrows(CorreoDeAdminYaEnUso.class, () -> caso().ejecutar(DUENO, ORIGEN));
        // Misma cuenta escrita con otras mayusculas y espacios: sigue siendo la misma.
        assertThrows(CorreoDeAdminYaEnUso.class, () -> caso().ejecutar(
                new SolicitudDePrimerAdmin("Rafael", "Vega", "  DUENO@RutaLuvianos.com ", "7221234567"), ORIGEN));

        assertAll(
                () -> assertEquals(1, usuarios.cuantos(), "no se creo otra cuenta"),
                () -> assertTrue(roles.vigentesDe(cliente.id(), AHORA).isEmpty(),
                        "la cuenta existente NO recibio el rol admin"),
                () -> assertEquals(2, libreta.auditorias.stream()
                        .filter(e -> e.resultado() == ResultadoDeAuditoria.NEGADO).count(),
                        "cada rechazo deja su rastro"));
    }

    @Test
    @DisplayName("A5 [abuso]: un telefono ya usado por otra cuenta tambien se niega")
    void a5_telefonoYaUsadoSeNiega() {
        usuarios.guardar(cuentaExistente("otra@persona.com", "7221234567"));

        assertThrows(TelefonoYaRegistrado.class, () -> caso().ejecutar(DUENO, ORIGEN));

        assertEquals(1, usuarios.cuantos());
    }

    // ------------------------------------------------------------------
    // A9: auditoria
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A9: deja la auditoria «primer admin creado» con quien lo corrio y desde donde, sin datos sensibles")
    void a9_auditoriaConQuienYDesde() {
        PrimerAdminCreado creado = caso().ejecutar(DUENO, new OrigenDelComando("rafa", "servidor-casa", "ana"));

        EventoDeAuditoria evento = libreta.auditorias.getFirst();
        String todo = evento.toString();
        assertAll(
                () -> assertEquals(1, libreta.auditorias.size()),
                () -> assertEquals("CREAR_PRIMER_ADMIN", evento.accion()),
                () -> assertEquals(ResultadoDeAuditoria.OK, evento.resultado()),
                () -> assertEquals(OrigenDeAuditoria.SISTEMA, evento.origen()),
                () -> assertEquals(creado.id().valor(), evento.entidadId(), "sobre la cuenta creada"),
                () -> assertNull(evento.usuarioId(), "no hay persona de la plataforma: lo corrio el sistema"),
                () -> assertEquals("rafa", evento.datosDespues().get("usuario_del_sistema")),
                () -> assertEquals("servidor-casa", evento.datosDespues().get("host")),
                () -> assertEquals("ana", evento.datosDespues().get("via_sudo_de")),
                () -> assertEquals("admin", evento.datosDespues().get("rol")),
                () -> assertEquals("du***@rutaluvianos.com", evento.datosDespues().get("correo"),
                        "el correo va enmascarado"),
                () -> assertFalse(todo.contains("7221234567"), "sin telefono"),
                () -> assertFalse(todo.contains("dueno@rutaluvianos.com"), "sin correo completo"),
                () -> assertFalse(todo.contains(GeneradorDeContrasenaTemporalFijo.CONTRASENA), "sin contraseña"),
                () -> assertFalse(todo.contains("OCULTO"), "no hay claves secretas que tapar: no se intento guardar ninguna"));
    }

    @Test
    @DisplayName("A9 [abuso]: si la auditoria no se puede escribir, la operacion falla y no queda rastro de exito")
    void a9_sinAuditoriaNoHayOperacion() {
        libreta.fallaAlAuditar = new IllegalStateException("base caida");

        assertThrows(IllegalStateException.class, () -> caso().ejecutar(DUENO, ORIGEN));

        assertTrue(libreta.auditorias.isEmpty(), "no quedo ninguna fila de exito");
    }

    @Test
    @DisplayName("El origen del comando no deja pasar saltos de linea ni textos enormes a la auditoria")
    void elOrigenSeLimpia() {
        OrigenDelComando origen = new OrigenDelComando("ra\nfa\u0000", "host\r\n" + "x".repeat(500), "  ");

        assertAll(
                () -> assertEquals("rafa", origen.usuarioDelSistema()),
                () -> assertFalse(origen.host().contains("\n")),
                () -> assertEquals(100, origen.host().length()),
                () -> assertNull(origen.viaSudoDe()));
        assertEquals("desconocido", new OrigenDelComando("", "h", null).usuarioDelSistema());
    }

    /** Anota en que orden se llama cada operacion de usuarios que importa para la carrera. */
    private record RepositorioUsuariosEspia(RepositorioUsuarios real, List<String> bitacora)
            implements RepositorioUsuarios {

        @Override
        public Optional<Usuario> buscarPorCorreo(Correo correo) {
            return real.buscarPorCorreo(correo);
        }

        @Override
        public Optional<Usuario> buscarPorTelefono(Telefono telefono) {
            return real.buscarPorTelefono(telefono);
        }

        @Override
        public Optional<Usuario> buscarPorId(UsuarioId id) {
            return real.buscarPorId(id);
        }

        @Override
        public void guardar(Usuario usuario) {
            bitacora.add("guardarUsuario");
            real.guardar(usuario);
        }

        @Override
        public boolean existeCorreo(Correo correo) {
            bitacora.add("existeCorreo");
            return real.existeCorreo(correo);
        }

        @Override
        public boolean existeTelefono(Telefono telefono) {
            bitacora.add("existeTelefono");
            return real.existeTelefono(telefono);
        }
    }
}
