package mx.rutaluvianos.identidad.application;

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
import mx.rutaluvianos.identidad.application.port.PublicadorEventos;
import mx.rutaluvianos.identidad.domain.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.CodigoId;
import mx.rutaluvianos.identidad.domain.Contrasena;
import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.NombrePersona;
import mx.rutaluvianos.identidad.domain.Telefono;
import mx.rutaluvianos.identidad.domain.TipoCodigo;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.UsuarioId;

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
    final GeneradorTokenFijo generadorToken = new GeneradorTokenFijo();
    final RepositorioSesionesEnMemoria sesiones = new RepositorioSesionesEnMemoria();
    final RepositorioIntentosLoginEnMemoria intentos = new RepositorioIntentosLoginEnMemoria();
    final RelojFijo reloj = new RelojFijo(INICIO);
    final TransaccionDirecta transaccion = new TransaccionDirecta();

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
        return new IniciarSesion(usuarios, sesiones, intentos, servicioHash, generadorToken, reloj,
                transaccion);
    }

    CerrarSesion cerrarSesion() {
        return new CerrarSesion(sesiones, reloj);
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
