package mx.rutaluvianos.identidad.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import mx.rutaluvianos.identidad.application.dobles.EnviadorDeInvitacionesFalso;
import mx.rutaluvianos.identidad.application.dobles.GeneradorDeTokenDeInvitacionFijo;
import mx.rutaluvianos.identidad.application.dobles.GeneradorIdFijo;
import mx.rutaluvianos.identidad.application.dobles.LibretaEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.PublicadorEventosFalso;
import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import mx.rutaluvianos.identidad.application.dobles.RepositorioInvitacionesEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RepositorioRolesEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RepositorioUsuariosEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.ServicioHashFalso;
import mx.rutaluvianos.identidad.application.dobles.SesionesRevocadasFalsas;
import mx.rutaluvianos.identidad.application.dobles.SesionesVivasEnMemoria;
import mx.rutaluvianos.identidad.application.dto.InvitacionCreada;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAceptacionConSesion;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAltaPorInvitacion;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAnulacionDeInvitacion;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeInvitacion;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditadaTransaccional;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Arma los tres casos de uso de la invitación con dobles en memoria (sin base). Es apoyo de pruebas:
 * cada prueba dice solo lo suyo. La atomicidad real (carrera de dos aceptaciones, auditoría que falla)
 * se prueba contra PostgreSQL en {@code InvitacionApiTest}.
 */
final class ContextoDeInvitaciones {

    static final Instant INICIO = Instant.parse("2026-12-22T10:00:00Z");
    static final Duration VIGENCIA = Duration.ofHours(48);
    static final Duration VIGENCIA_DEL_ACCESO = Duration.ofMinutes(15);
    static final UUID NEGOCIO_X = UUID.fromString("11111111-1111-1111-1111-111111111111");
    static final UUID NEGOCIO_Y = UUID.fromString("22222222-2222-2222-2222-222222222222");
    static final String CONTRASENA = "una frase muy larga 2026";

    final RelojFijo reloj = new RelojFijo(INICIO);
    final RepositorioUsuariosEnMemoria usuarios = new RepositorioUsuariosEnMemoria();
    final RepositorioRolesEnMemoria roles = new RepositorioRolesEnMemoria();
    final RepositorioInvitacionesEnMemoria invitaciones = new RepositorioInvitacionesEnMemoria();
    final EnviadorDeInvitacionesFalso enviador = new EnviadorDeInvitacionesFalso();
    final GeneradorDeTokenDeInvitacionFijo generadorDeToken = new GeneradorDeTokenDeInvitacionFijo();
    final GeneradorIdFijo generadorId = new GeneradorIdFijo();
    final ServicioHashFalso servicioHash = new ServicioHashFalso();
    final PublicadorEventosFalso publicador = new PublicadorEventosFalso();
    final SesionesVivasEnMemoria sesionesVivas = new SesionesVivasEnMemoria();
    final SesionesRevocadasFalsas revocadas = new SesionesRevocadasFalsas(reloj);
    /** Tope por defecto de docs/85 (20 por hora); las pruebas del límite lo cambian con otro limitador. */
    static final mx.rutaluvianos.identidad.application.dto.TopeDeTasa TOPE_POR_INVITADOR =
            new mx.rutaluvianos.identidad.application.dto.TopeDeTasa(20, Duration.ofHours(1));
    final mx.rutaluvianos.identidad.adapter.out.limitedetasa.LimitadorDeTasaEnMemoria limitador =
            new mx.rutaluvianos.identidad.adapter.out.limitedetasa.LimitadorDeTasaEnMemoria(reloj, 1000);
    final LibretaEnMemoria libreta = new LibretaEnMemoria();
    final OperacionAuditada auditada =
            new OperacionAuditadaTransaccional(libreta.transaccion(), libreta.registro());

    private int telefonos;

    ServicioInvitarPersona invitar() {
        return invitarConVigencia(VIGENCIA);
    }

    ServicioInvitarPersona invitarConVigencia(Duration vigencia) {
        return new ServicioInvitarPersona(invitaciones, roles, usuarios, generadorDeToken, enviador,
                auditada, reloj, vigencia, limitador, TOPE_POR_INVITADOR);
    }

    ServicioAnularInvitacion anular() {
        return new ServicioAnularInvitacion(invitaciones, roles, auditada, reloj);
    }

    ServicioAceptarInvitacion aceptar() {
        return new ServicioAceptarInvitacion(invitaciones, usuarios, roles, servicioHash, generadorId,
                publicador, sesionesVivas, revocadas, auditada, reloj, VIGENCIA_DEL_ACCESO);
    }

    /** Una persona ACTIVA (correo y teléfono verificados). */
    Usuario sembrarUsuario(String correo) {
        Instant ahora = reloj.ahora();
        Usuario usuario = Usuario.registrar(UsuarioId.generar(), new NombrePersona("Ana", "Prueba"),
                new Correo(correo), new Telefono("70000%05d".formatted(++telefonos)),
                new Contrasena(CONTRASENA), "hash:" + CONTRASENA, null, false, ahora);
        usuario.verificarCorreo(ahora);
        usuario.confirmarTelefono(ahora);
        usuario.activar(ahora);
        usuarios.guardar(usuario);
        return usuario;
    }

    /** Una persona ACTIVA con un rol vigente ya sembrado (como lo haría una migración de arranque). */
    Usuario sembrarConRol(String correo, Rol rol, UUID negocio) {
        Usuario usuario = sembrarUsuario(correo);
        darRol(usuario.id(), rol, negocio);
        return usuario;
    }

    void darRol(UsuarioId usuario, Rol rol, UUID negocio) {
        roles.sembrar(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), usuario, negocio, rol, null,
                reloj.ahora().minusSeconds(60), null));
    }

    // ---- solicitudes --------------------------------------------------------------------------

    SolicitudDeInvitacion pedir(UsuarioId quien, String correo, String rol, UUID negocio) {
        return new SolicitudDeInvitacion(quien, correo, rol, negocio, true, "192.168.1.20", "pruebas");
    }

    InvitacionCreada invitarComo(UsuarioId quien, String correo, String rol, UUID negocio) {
        return invitar().ejecutar(pedir(quien, correo, rol, negocio));
    }

    SolicitudDeAltaPorInvitacion alta(String token) {
        return new SolicitudDeAltaPorInvitacion(token, "Ana", "Invitada", "7011122233", CONTRASENA,
                "192.168.1.30", "pruebas");
    }

    SolicitudDeAceptacionConSesion conSesion(UsuarioId quien, String token) {
        return new SolicitudDeAceptacionConSesion(quien, token, true, "192.168.1.30", "pruebas");
    }

    SolicitudDeAnulacionDeInvitacion anulacion(UsuarioId quien, InvitacionId invitacion) {
        return new SolicitudDeAnulacionDeInvitacion(quien, invitacion, true, "192.168.1.20", "pruebas");
    }

    /** El valor del enlace de la última invitación mandada por correo. */
    String ultimoEnlace() {
        return enviador.ultimo().token();
    }
}
