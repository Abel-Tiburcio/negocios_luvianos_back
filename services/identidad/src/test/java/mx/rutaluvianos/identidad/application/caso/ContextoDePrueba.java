package mx.rutaluvianos.identidad.application.caso;

import mx.rutaluvianos.identidad.application.dobles.EmisorDeTokensFijo;
import mx.rutaluvianos.identidad.application.dobles.EnviadorCodigoFalso;
import mx.rutaluvianos.identidad.application.dobles.GeneradorCodigoFijo;
import mx.rutaluvianos.identidad.application.dobles.GeneradorIdFijo;
import mx.rutaluvianos.identidad.application.dobles.GeneradorRefrescoFijo;
import mx.rutaluvianos.identidad.application.dobles.PublicadorEventosFalso;
import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import mx.rutaluvianos.identidad.application.dobles.RepositorioCodigosEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RepositorioIntentosLoginEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RepositorioRolesEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RepositorioSesionesEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RepositorioUsuariosEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.ServicioHashFalso;
import mx.rutaluvianos.identidad.application.dobles.SesionesRevocadasFalsas;
import mx.rutaluvianos.identidad.application.dobles.TransaccionDirecta;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import mx.rutaluvianos.identidad.application.caso.CerrarSesion;
import mx.rutaluvianos.identidad.application.caso.ConfirmarTelefono;
import mx.rutaluvianos.identidad.application.caso.IniciarSesion;
import mx.rutaluvianos.identidad.application.caso.RegistrarUsuario;
import mx.rutaluvianos.identidad.application.caso.SolicitarCodigo;
import mx.rutaluvianos.identidad.application.caso.VerificarCorreo;
import mx.rutaluvianos.identidad.application.dto.SolicitudInicio;
import mx.rutaluvianos.identidad.application.dto.SolicitudRegistro;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.application.dto.VigenciasDelRefresco;
import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Arma los tres casos de uso con dobles en memoria, para que cada prueba diga solo lo suyo.
 * No es un caso de uso: es apoyo de pruebas.
 */
final class ContextoDePrueba {

    static final Instant INICIO = Instant.parse("2026-12-05T10:00:00Z");
    static final String CORREO = "maria@correo.com";
    static final String TELEFONO = "7891234567";
    static final String CONTRASENA = "contrasena-larga-2026";
    static final String CONTRASENA_MALA = "no-es-mi-contrasena";
    static final String DISPOSITIVO = "Chrome en Android";
    static final String IP = "192.168.1.20";
    static final LocalDate NACIMIENTO = LocalDate.of(1990, 5, 20);

    final RepositorioUsuariosEnMemoria usuarios = new RepositorioUsuariosEnMemoria();
    final RepositorioCodigosEnMemoria codigos = new RepositorioCodigosEnMemoria();
    final ServicioHashFalso servicioHash = new ServicioHashFalso();
    final EnviadorCodigoFalso enviador = new EnviadorCodigoFalso();
    final PublicadorEventosFalso publicador = new PublicadorEventosFalso();
    final GeneradorIdFijo generadorId = new GeneradorIdFijo();
    final GeneradorCodigoFijo generadorCodigo = new GeneradorCodigoFijo();
    final GeneradorRefrescoFijo generadorRefresco = new GeneradorRefrescoFijo();
    final EmisorDeTokensFijo emisorDeTokens = new EmisorDeTokensFijo();
    /** Las mismas vigencias que application.yml: 12 h y 30 días (docs/70 §2). */
    final VigenciasDelRefresco vigencias =
            new VigenciasDelRefresco(Duration.ofHours(12), Duration.ofDays(30));
    final RepositorioSesionesEnMemoria sesiones = new RepositorioSesionesEnMemoria();
    final RepositorioRolesEnMemoria roles = new RepositorioRolesEnMemoria();
    final RepositorioIntentosLoginEnMemoria intentos = new RepositorioIntentosLoginEnMemoria();
    final RelojFijo reloj = new RelojFijo(INICIO);
    final SesionesRevocadasFalsas revocadas = new SesionesRevocadasFalsas(reloj);
    final TransaccionDirecta transaccion = new TransaccionDirecta();
    final mx.rutaluvianos.identidad.application.dobles.LibretaEnMemoria libreta =
            new mx.rutaluvianos.identidad.application.dobles.LibretaEnMemoria();

    RegistrarUsuario registrarUsuario() {
        return registrarCon(publicador);
    }

    /** Para probar el orden: el publicador puede mirar el repositorio en el momento de publicar. */
    RegistrarUsuario registrarCon(PublicadorEventos otroPublicador) {
        return new RegistrarUsuario(usuarios, codigos, servicioHash, enviador, reloj,
                generadorId, generadorCodigo, otroPublicador, transaccion);
    }

    VerificarCorreo verificarCorreo() {
        return new VerificarCorreo(usuarios, codigos, servicioHash, reloj, publicador, transaccion);
    }

    ConfirmarTelefono confirmarTelefono() {
        return new ConfirmarTelefono(usuarios, codigos, servicioHash, reloj, publicador,
                transaccion);
    }

    SolicitarCodigo solicitarCodigo() {
        return new SolicitarCodigo(usuarios, codigos, servicioHash, enviador, reloj,
                generadorCodigo, transaccion);
    }

    SolicitudRegistro solicitud() {
        return new SolicitudRegistro("María", "López Ramírez", CORREO, TELEFONO,
                CONTRASENA, NACIMIENTO, false);
    }

    UsuarioCreado registrar() {
        return registrarUsuario().ejecutar(solicitud());
    }

    Usuario usuario(UsuarioId id) {
        return usuarios.buscarPorId(id).orElseThrow();
    }

    /** Verifica correo y telefono y activa la cuenta, para probar a alguien que ya puede operar. */
    Usuario activar(UsuarioId id) {
        Usuario usuario = usuario(id);
        Instant ahora = reloj.ahora();
        usuario.verificarCorreo(ahora);
        usuario.confirmarTelefono(ahora);
        usuario.activar(ahora);
        usuarios.guardar(usuario);
        return usuario;
    }

    IniciarSesion iniciarSesion() {
        return new IniciarSesion(usuarios, sesiones, intentos, roles, servicioHash,
                generadorRefresco, emisorDeTokens, vigencias, reloj, transaccion,
                new mx.rutaluvianos.identidad.application.dobles.SinSegundoPaso(),
                new mx.rutaluvianos.identidad.application.soporte.OperacionAuditadaTransaccional(
                        libreta.transaccion(), libreta.registro()));
    }

    CerrarSesion cerrarSesion() {
        return new CerrarSesion(sesiones, revocadas, reloj, EmisorDeTokensFijo.VIGENCIA);
    }

    /** Entrada normal: la cuenta de la prueba, sin "recordarme", con dispositivo e IP. */
    SolicitudInicio solicitudInicio() {
        return solicitudInicio(CORREO, CONTRASENA, false);
    }

    SolicitudInicio solicitudInicio(String correo, String contrasena, boolean recordarme) {
        return new SolicitudInicio(correo, contrasena, recordarme, DISPOSITIVO, IP);
    }

    /** Deja una cuenta ya guardada, para probar correo o telefono repetidos. */
    Usuario sembrarUsuario(String correo, String telefono) {
        Usuario usuario = Usuario.registrar(
                generadorId.generar(),
                new NombrePersona("Otra", "Persona"),
                new Correo(correo),
                new Telefono(telefono),
                new Contrasena(CONTRASENA),
                servicioHash.hash(CONTRASENA),
                null,
                false,
                INICIO);
        usuarios.guardar(usuario);
        return usuario;
    }

    /**
     * Deja un codigo vigente listo para usarse. Hace falta para el telefono: el registro de
     * CU-01 solo crea el codigo del correo (docs/54 seccion 3).
     */
    void sembrarCodigo(UsuarioId usuarioId, TipoCodigo tipo, String codigo) {
        codigos.guardar(CodigoAcceso.generar(
                CodigoId.generar(), usuarioId, tipo, servicioHash.hash(codigo), reloj.ahora()));
    }
}
