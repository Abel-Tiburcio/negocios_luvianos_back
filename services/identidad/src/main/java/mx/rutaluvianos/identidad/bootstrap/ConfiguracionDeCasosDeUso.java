package mx.rutaluvianos.identidad.bootstrap;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import mx.rutaluvianos.identidad.application.caso.AsignarRol;
import mx.rutaluvianos.identidad.application.caso.CerrarSesion;
import mx.rutaluvianos.identidad.application.caso.ConfirmarTelefono;
import mx.rutaluvianos.identidad.application.caso.ConsultarRoles;
import mx.rutaluvianos.identidad.application.caso.DarDeBajaUsuario;
import mx.rutaluvianos.identidad.application.caso.IniciarSesion;
import mx.rutaluvianos.identidad.application.caso.RegistrarUsuario;
import mx.rutaluvianos.identidad.application.caso.RevocarRol;
import mx.rutaluvianos.identidad.application.caso.ServicioCambiarContrasena;
import mx.rutaluvianos.identidad.application.caso.ServicioCompletarCambioDeContrasena;
import mx.rutaluvianos.identidad.application.caso.ServicioCrearPrimerAdmin;
import mx.rutaluvianos.identidad.application.caso.ServicioRestablecerContrasena;
import mx.rutaluvianos.identidad.application.dto.TopeDeTasa;
import mx.rutaluvianos.identidad.application.port.entrada.CambiarContrasena;
import mx.rutaluvianos.identidad.application.port.entrada.CompletarCambioDeContrasena;
import mx.rutaluvianos.identidad.application.port.entrada.RestablecerContrasena;
import mx.rutaluvianos.identidad.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.identidad.application.soporte.CierreDeSesiones;
import mx.rutaluvianos.identidad.application.soporte.CierreDeSesionesBasico;
import mx.rutaluvianos.identidad.application.caso.ServicioAceptarInvitacion;
import mx.rutaluvianos.identidad.application.caso.ServicioAnularInvitacion;
import mx.rutaluvianos.identidad.application.caso.ServicioInvitarPersona;
import mx.rutaluvianos.identidad.application.port.entrada.AceptarInvitacion;
import mx.rutaluvianos.identidad.application.port.entrada.AnularInvitacion;
import mx.rutaluvianos.identidad.application.port.entrada.InvitarPersona;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorDeInvitaciones;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeTokenDeInvitacion;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioInvitaciones;
import mx.rutaluvianos.identidad.application.port.entrada.CrearPrimerAdmin;
import mx.rutaluvianos.identidad.application.port.salida.ControlDelPrimerAdmin;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeContrasenaTemporal;
import mx.rutaluvianos.identidad.application.caso.ServicioCompletarSegundoPaso;
import mx.rutaluvianos.identidad.application.caso.ServicioConfigurarSegundoPaso;
import mx.rutaluvianos.identidad.application.caso.ServicioPrepararDesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.application.caso.ServicioConsultarPerfil;
import mx.rutaluvianos.identidad.application.caso.ServicioRefrescarSesion;
import mx.rutaluvianos.identidad.application.caso.SolicitarCodigo;
import mx.rutaluvianos.identidad.application.caso.VerificarCorreo;
import mx.rutaluvianos.identidad.application.dto.VigenciasDelRefresco;
import mx.rutaluvianos.identidad.application.port.entrada.CompletarSegundoPaso;
import mx.rutaluvianos.identidad.application.port.entrada.ConfigurarSegundoPaso;
import mx.rutaluvianos.identidad.application.port.entrada.ConsultarPerfil;
import mx.rutaluvianos.identidad.application.port.entrada.PrepararDesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.application.port.entrada.RefrescarSesion;
import mx.rutaluvianos.identidad.application.port.salida.AvisadorDeSeguridad;
import mx.rutaluvianos.identidad.application.port.salida.CifradorDeSecretos;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeSecretosDeSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigosDeRecuperacion;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeRefresco;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorId;
import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioIntentosLogin;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.application.port.salida.SesionesVivas;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.application.soporte.CodigosDeSegundoPasoPorCorreo;
import mx.rutaluvianos.identidad.application.soporte.CodigosDeSegundoPasoPorCorreoBasico;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditadaTransaccional;
import mx.rutaluvianos.identidad.domain.politica.PoliticaDelSegundoPaso;

/**
 * Borde de composición de los casos de uso de la API (entrega 6b, docs/59 §5).
 *
 * <p>Los casos de uso son Java puro y no llevan {@code @Component}: si lo llevaran, Spring
 * entraría en {@code application/} y la regla 3 de la arquitectura se rompería. Aquí, en
 * {@code adapter/}, se declaran como beans y se les inyectan los puertos que implementan los
 * adaptadores de salida. Es el único lugar que conoce a la vez el núcleo y la infraestructura.</p>
 */
@Configuration
public class ConfiguracionDeCasosDeUso {

    @Bean
    RegistrarUsuario registrarUsuario(RepositorioUsuarios usuarios,
            RepositorioCodigos codigos,
            ServicioHash servicioHash,
            EnviadorCodigo enviador,
            Reloj reloj,
            GeneradorId generadorId,
            GeneradorCodigo generadorCodigo,
            PublicadorEventos publicador,
            Transaccion transaccion) {
        return new RegistrarUsuario(usuarios, codigos, servicioHash, enviador, reloj,
                generadorId, generadorCodigo, publicador, transaccion);
    }

    @Bean
    SolicitarCodigo solicitarCodigo(RepositorioUsuarios usuarios,
            RepositorioCodigos codigos,
            ServicioHash servicioHash,
            EnviadorCodigo enviador,
            Reloj reloj,
            GeneradorCodigo generadorCodigo,
            Transaccion transaccion) {
        return new SolicitarCodigo(usuarios, codigos, servicioHash, enviador, reloj,
                generadorCodigo, transaccion);
    }

    /** CU-02: verificar el correo (docs/54 §3). Dos escrituras dentro de una transacción. */
    @Bean
    VerificarCorreo verificarCorreo(RepositorioUsuarios usuarios,
            RepositorioCodigos codigos,
            ServicioHash servicioHash,
            Reloj reloj,
            PublicadorEventos publicador,
            Transaccion transaccion) {
        return new VerificarCorreo(usuarios, codigos, servicioHash, reloj, publicador, transaccion);
    }

    /** CU-03: confirmar el teléfono (docs/54 §3). Dos escrituras dentro de una transacción. */
    @Bean
    ConfirmarTelefono confirmarTelefono(RepositorioUsuarios usuarios,
            RepositorioCodigos codigos,
            ServicioHash servicioHash,
            Reloj reloj,
            PublicadorEventos publicador,
            Transaccion transaccion) {
        return new ConfirmarTelefono(usuarios, codigos, servicioHash, reloj, publicador,
                transaccion);
    }

    /**
     * CU-04: entrar (docs/55 §5, docs/70 §5). Los casos de uso existentes se quedan como clases
     * (172).
     *
     * <p>Las dos vigencias del refresco llegan de {@code application.yml} (docs/70 §2): el núcleo no
     * lee YAML, así que aquí se convierten en el DTO {@code VigenciasDelRefresco}. El token de acceso
     * tiene su propia vigencia ({@code acceso-ttl}) y la aplica el adaptador que firma.</p>
     */
    @Bean
    IniciarSesion iniciarSesion(RepositorioUsuarios usuarios,
            RepositorioSesiones sesiones,
            RepositorioIntentosLogin intentos,
            RepositorioRoles roles,
            ServicioHash servicioHash,
            GeneradorDeRefresco generadorDeRefresco,
            EmisorDeTokens emisorDeTokens,
            Reloj reloj,
            Transaccion transaccion,
            PrepararDesafioDeSegundoPaso desafios,
            OperacionAuditada auditada,
            @Value("${rutaluvianos.jwt.refresco-ttl}") Duration vigenciaRefresco,
            @Value("${rutaluvianos.jwt.refresco-recordarme-ttl}") Duration vigenciaRecordarme) {
        return new IniciarSesion(usuarios, sesiones, intentos, roles, servicioHash,
                generadorDeRefresco,
                emisorDeTokens, new VigenciasDelRefresco(vigenciaRefresco, vigenciaRecordarme),
                reloj, transaccion, desafios, auditada);
    }

    // ------------------------------------------------------------------
    // Segundo paso del personal de plataforma (cambio S). Los tiempos y límites salen de la
    // configuración (rutaluvianos.segundo-paso.*): ninguno está fijo en el código.
    // ------------------------------------------------------------------

    @Bean
    PoliticaDelSegundoPaso politicaDelSegundoPaso(
            @Value("${rutaluvianos.segundo-paso.codigo-correo-vigencia}") Duration vigenciaCodigoCorreo,
            @Value("${rutaluvianos.segundo-paso.intentos-maximos}") int intentosMaximos,
            @Value("${rutaluvianos.segundo-paso.bloqueo}") Duration bloqueo,
            @Value("${rutaluvianos.segundo-paso.espera-reenvio}") Duration esperaEntreReenvios,
            @Value("${rutaluvianos.segundo-paso.codigos-de-recuperacion}") int codigosDeRecuperacion,
            @Value("${rutaluvianos.segundo-paso.ventana-totp}") int ventanaTotp,
            @Value("${rutaluvianos.segundo-paso.paso-totp}") Duration pasoTotp,
            @Value("${rutaluvianos.segundo-paso.envios-por-hora}") int enviosPorHora,
            @Value("${rutaluvianos.segundo-paso.envios-por-dia}") int enviosPorDia) {
        return new PoliticaDelSegundoPaso(vigenciaCodigoCorreo, intentosMaximos, bloqueo,
                esperaEntreReenvios, codigosDeRecuperacion, ventanaTotp, pasoTotp, enviosPorHora,
                enviosPorDia);
    }

    @Bean
    CodigosDeSegundoPasoPorCorreo codigosDeSegundoPasoPorCorreo(RepositorioCodigos codigos,
            ServicioHash servicioHash, GeneradorCodigo generadorCodigo, EnviadorCodigo enviador,
            PoliticaDelSegundoPaso politica) {
        return new CodigosDeSegundoPasoPorCorreoBasico(codigos, servicioHash, generadorCodigo, enviador,
                politica);
    }

    @Bean
    PrepararDesafioDeSegundoPaso prepararDesafioDeSegundoPaso(
            @Value("${rutaluvianos.segundo-paso.habilitado}") boolean habilitado,
            RepositorioSegundoPaso segundoPasos, EmisorDeTokens emisorDeTokens,
            CodigosDeSegundoPasoPorCorreo codigosPorCorreo, OperacionAuditada auditada) {
        return new ServicioPrepararDesafioDeSegundoPaso(habilitado, segundoPasos, emisorDeTokens,
                codigosPorCorreo, auditada);
    }

    @Bean
    ConfigurarSegundoPaso configurarSegundoPaso(
            @Value("${rutaluvianos.segundo-paso.habilitado}") boolean habilitado,
            RepositorioUsuarios usuarios, RepositorioRoles roles, RepositorioSegundoPaso segundoPasos,
            RepositorioCodigosDeRecuperacion recuperacion, CifradorDeSecretos cifrador,
            GeneradorDeSecretosDeSegundoPaso generador, ServicioHash servicioHash,
            CodigosDeSegundoPasoPorCorreo codigosPorCorreo, OperacionAuditada auditada, Reloj reloj,
            PoliticaDelSegundoPaso politica,
            @Value("${rutaluvianos.segundo-paso.emisor-totp}") String emisorTotp) {
        return new ServicioConfigurarSegundoPaso(habilitado, usuarios, roles, segundoPasos, recuperacion,
                cifrador, generador, servicioHash, codigosPorCorreo, auditada, reloj, politica,
                emisorTotp);
    }

    @Bean
    CompletarSegundoPaso completarSegundoPaso(
            @Value("${rutaluvianos.segundo-paso.habilitado}") boolean habilitado,
            RepositorioUsuarios usuarios, RepositorioRoles roles, RepositorioSegundoPaso segundoPasos,
            RepositorioCodigosDeRecuperacion recuperacion, RepositorioCodigos codigos,
            RepositorioSesiones sesiones, ServicioHash servicioHash, CifradorDeSecretos cifrador,
            GeneradorDeRefresco generadorDeRefresco, EmisorDeTokens emisorDeTokens,
            SesionesRevocadas desafiosGastados, RegistroDeAuditoria auditoria,
            OperacionAuditada auditada, AvisadorDeSeguridad avisador,
            Reloj reloj, PoliticaDelSegundoPaso politica,
            @Value("${rutaluvianos.jwt.refresco-ttl}") Duration vigenciaRefresco,
            @Value("${rutaluvianos.jwt.refresco-recordarme-ttl}") Duration vigenciaRecordarme) {
        return new ServicioCompletarSegundoPaso(habilitado, usuarios, roles, segundoPasos, recuperacion,
                codigos, sesiones, servicioHash, cifrador, generadorDeRefresco, emisorDeTokens,
                new VigenciasDelRefresco(vigenciaRefresco, vigenciaRecordarme), desafiosGastados,
                auditoria, auditada, avisador, reloj, politica);
    }

    /**
     * CU-07: refrescar con rotacion y deteccion de reuso (docs/71 §2, entrega 7b-2). Nace como
     * interfaz (decision 173), asi que se declara el bean con el tipo del puerto.
     */
    @Bean
    RefrescarSesion refrescarSesion(RepositorioSesiones sesiones,
            RepositorioUsuarios usuarios,
            RepositorioRoles roles,
            GeneradorDeRefresco generadorDeRefresco,
            EmisorDeTokens emisorDeTokens,
            Reloj reloj,
            Transaccion transaccion) {
        return new ServicioRefrescarSesion(sesiones, usuarios, roles, generadorDeRefresco,
                emisorDeTokens, reloj, transaccion);
    }

    /**
     * CU-05: cerrar la sesión del token (docs/55 §6). Se cierra por {@code sid}, no por el token.
     *
     * <p>La vigencia del acceso entra como parámetro para la lista negra (decisión 194): el
     * {@code sid} se recuerda hasta {@code ahora + acceso-ttl}.</p>
     */
    @Bean
    CerrarSesion cerrarSesion(RepositorioSesiones sesiones,
            SesionesRevocadas revocadas,
            Reloj reloj,
            @Value("${rutaluvianos.jwt.acceso-ttl}") Duration vigenciaDelAcceso) {
        return new CerrarSesion(sesiones, revocadas, reloj, vigenciaDelAcceso);
    }

    /** CU-06: consultar el perfil propio (docs/59 §3.7). Nace como interfaz (decisión 173). */
    @Bean
    ConsultarPerfil consultarPerfil(RepositorioUsuarios usuarios,
            RepositorioRoles roles,
            Reloj reloj) {
        return new ServicioConsultarPerfil(usuarios, roles, reloj);
    }

    /**
     * 7a: dar un rol (docs/69 §7). Sin transacción propia: es una sola escritura y el índice parcial
     * de la base resuelve la carrera de dos peticiones idénticas.
     */
    @Bean
    AsignarRol asignarRol(RepositorioUsuarios usuarios, RepositorioRoles roles, Reloj reloj,
            SesionesVivas sesionesVivas, SesionesRevocadas revocadas, Transaccion transaccion,
            @Value("${rutaluvianos.jwt.acceso-ttl}") Duration vigenciaDelAcceso) {
        return new AsignarRol(usuarios, roles, reloj, sesionesVivas, revocadas, transaccion,
                vigenciaDelAcceso);
    }

    /**
     * Cambio I: invitar por correo (docs/83 I1 a I10). La vigencia del enlace es configuración
     * ({@code rutaluvianos.invitaciones.vigencia}, 48 h por decisión 257).
     */
    @Bean
    InvitarPersona invitarPersona(RepositorioInvitaciones invitaciones, RepositorioRoles roles,
            RepositorioUsuarios usuarios, GeneradorDeTokenDeInvitacion generadorDeToken,
            EnviadorDeInvitaciones enviador, OperacionAuditada auditada, Reloj reloj,
            LimitadorDeTasa limitador,
            @Qualifier("topeDeInvitaciones") TopeDeTasa topeDeInvitaciones,
            @Value("${rutaluvianos.invitaciones.vigencia}") Duration vigencia) {
        return new ServicioInvitarPersona(invitaciones, roles, usuarios, generadorDeToken, enviador,
                auditada, reloj, vigencia, limitador, topeDeInvitaciones);
    }

    /** Cambio I: anular una invitación pendiente (docs/83 I14). */
    @Bean
    AnularInvitacion anularInvitacion(RepositorioInvitaciones invitaciones, RepositorioRoles roles,
            OperacionAuditada auditada, Reloj reloj) {
        return new ServicioAnularInvitacion(invitaciones, roles, auditada, reloj);
    }

    /** Cambio I: aceptar una invitación, con o sin cuenta (docs/83 I11 a I13, I16 a I22). */
    @Bean
    AceptarInvitacion aceptarInvitacion(RepositorioInvitaciones invitaciones, RepositorioUsuarios usuarios,
            RepositorioRoles roles, ServicioHash servicioHash, GeneradorId generadorId,
            PublicadorEventos publicador, SesionesVivas sesionesVivas, SesionesRevocadas revocadas,
            OperacionAuditada auditada, Reloj reloj,
            @Value("${rutaluvianos.jwt.acceso-ttl}") Duration vigenciaDelAcceso) {
        return new ServicioAceptarInvitacion(invitaciones, usuarios, roles, servicioHash, generadorId,
                publicador, sesionesVivas, revocadas, auditada, reloj, vigenciaDelAcceso);
    }

    /**
     * 7a: revocar un rol y matar la sesión en el acto (docs/69 §9 bis, decisión 197).
     *
     * <p>La vigencia del acceso es la del mismo {@code acceso-ttl} que usa el cierre de sesión: el
     * {@code sid} se recuerda en la lista negra hasta cuando habría vivido su JWT.</p>
     */
    @Bean
    RevocarRol revocarRol(RepositorioRoles roles,
            SesionesVivas sesionesVivas,
            SesionesRevocadas revocadas,
            Reloj reloj,
            Transaccion transaccion,
            @Value("${rutaluvianos.jwt.acceso-ttl}") Duration vigenciaDelAcceso) {
        return new RevocarRol(roles, sesionesVivas, revocadas, reloj, transaccion,
                vigenciaDelAcceso);
    }

    /** 7a: ver los roles propios y los de un negocio (docs/69 §7). */
    @Bean
    ConsultarRoles consultarRoles(RepositorioRoles roles, Reloj reloj) {
        return new ConsultarRoles(roles, reloj);
    }

    /**
     * 7a: dar de baja una cuenta, revocar sus roles y cerrar sus sesiones vivas en la misma
     * transacción (docs/69 §6, regla 8, decisión 204).
     *
     * <p>No tiene endpoint en esta entrega: el panel de administración llega en 7c. El caso existe ya
     * para que la regla 8 no dependa de que alguien se acuerde de encadenar las dos escrituras, y para
     * que la baja mate en el acto las sesiones abiertas, con la misma vigencia de acceso que usa
     * {@code revocarRol}.</p>
     */
    @Bean
    DarDeBajaUsuario darDeBajaUsuario(RepositorioUsuarios usuarios,
            RepositorioRoles roles,
            SesionesVivas sesionesVivas,
            SesionesRevocadas revocadas,
            Reloj reloj,
            PublicadorEventos publicador,
            Transaccion transaccion,
            @Value("${rutaluvianos.jwt.acceso-ttl}") Duration vigenciaDelAcceso) {
        return new DarDeBajaUsuario(usuarios, roles, sesionesVivas, revocadas, reloj, publicador,
                transaccion, vigenciaDelAcceso);
    }

    /**
     * Cambio U (decisiones 253 y 254): el mecanismo para que una operacion sensible y su auditoria
     * vayan juntas. Todavia ningun caso de uso existente lo usa; se conectan en sus propios cambios.
     */
    @Bean
    OperacionAuditada operacionAuditada(Transaccion transaccion, RegistroDeAuditoria auditoria) {
        return new OperacionAuditadaTransaccional(transaccion, auditoria);
    }

    /**
     * Cambio A (decisiones 135 y 259): crear al primer admin. Solo lo llama el comando de consola
     * {@code crear-admin} (adapter/in/comando); no hay ruta HTTP que lo invoque.
     */
    @Bean
    CrearPrimerAdmin crearPrimerAdmin(RepositorioUsuarios usuarios, RepositorioRoles roles,
            ControlDelPrimerAdmin control, ServicioHash servicioHash,
            GeneradorDeContrasenaTemporal generadorDeContrasena, GeneradorId generadorId, Reloj reloj,
            OperacionAuditada auditada,
            @Value("${rutaluvianos.contrasena-temporal.vigencia}") Duration vigenciaDeLaTemporal) {
        return new ServicioCrearPrimerAdmin(usuarios, roles, control, servicioHash, generadorDeContrasena,
                generadorId, reloj, auditada, vigenciaDeLaTemporal);
    }

    // ------------------------------------------------------------------
    // Cambio P: contraseña (restablecer, cambiar, temporal) y límite de tasa. Los topes salen de
    // ConfiguracionDeLimiteDeTasa; ninguno está escrito aquí.
    // ------------------------------------------------------------------

    /** Cierra sesiones al cambiar la contraseña: refresco en la base y acceso en la lista negra (decisión 204). */
    @Bean
    CierreDeSesiones cierreDeSesiones(RepositorioSesiones sesiones, SesionesVivas sesionesVivas,
            SesionesRevocadas revocadas,
            @Value("${rutaluvianos.jwt.acceso-ttl}") Duration vigenciaDelAcceso) {
        return new CierreDeSesionesBasico(sesiones, sesionesVivas, revocadas, vigenciaDelAcceso);
    }

    /** Restablecer la contraseña olvidada con el código RECUPERAR (docs/85 §2). */
    @Bean
    RestablecerContrasena restablecerContrasena(RepositorioUsuarios usuarios, RepositorioCodigos codigos,
            RepositorioIntentosLogin intentos, ServicioHash servicioHash, CierreDeSesiones cierre,
            AvisadorDeSeguridad avisador, OperacionAuditada auditada, LimitadorDeTasa limitador,
            @Qualifier("topeDeRestablecimientos") TopeDeTasa topeDeRestablecimientos, Reloj reloj) {
        return new ServicioRestablecerContrasena(usuarios, codigos, intentos, servicioHash, cierre, avisador,
                auditada, limitador, topeDeRestablecimientos, reloj);
    }

    /** Cambiar la contraseña con la sesión abierta (docs/85 §3). */
    @Bean
    CambiarContrasena cambiarContrasena(RepositorioUsuarios usuarios, RepositorioRoles roles,
            RepositorioIntentosLogin intentos, ServicioHash servicioHash, CierreDeSesiones cierre,
            AvisadorDeSeguridad avisador, OperacionAuditada auditada, Reloj reloj) {
        return new ServicioCambiarContrasena(usuarios, roles, intentos, servicioHash, cierre, avisador,
                auditada, reloj);
    }

    /** Cambiar la contraseña temporal con el acceso intermedio (docs/85 §4). */
    @Bean
    CompletarCambioDeContrasena completarCambioDeContrasena(RepositorioUsuarios usuarios,
            ServicioHash servicioHash, CierreDeSesiones cierre, SesionesRevocadas intermediosGastados,
            AvisadorDeSeguridad avisador, OperacionAuditada auditada, Reloj reloj) {
        return new ServicioCompletarCambioDeContrasena(usuarios, servicioHash, cierre, intermediosGastados,
                avisador, auditada, reloj);
    }
}
