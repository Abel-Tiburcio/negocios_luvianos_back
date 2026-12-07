package mx.rutaluvianos.identidad.bootstrap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import mx.rutaluvianos.identidad.application.caso.CerrarSesion;
import mx.rutaluvianos.identidad.application.caso.ConfirmarTelefono;
import mx.rutaluvianos.identidad.application.caso.IniciarSesion;
import mx.rutaluvianos.identidad.application.caso.RegistrarUsuario;
import mx.rutaluvianos.identidad.application.caso.ServicioConsultarPerfil;
import mx.rutaluvianos.identidad.application.caso.ServicioRefrescarSesion;
import mx.rutaluvianos.identidad.application.caso.SolicitarCodigo;
import mx.rutaluvianos.identidad.application.caso.VerificarCorreo;
import mx.rutaluvianos.identidad.application.dto.VigenciasDelRefresco;
import mx.rutaluvianos.identidad.application.port.entrada.ConsultarPerfil;
import mx.rutaluvianos.identidad.application.port.entrada.RefrescarSesion;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeRefresco;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorId;
import mx.rutaluvianos.identidad.application.port.salida.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioIntentosLogin;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;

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
            ServicioHash servicioHash,
            GeneradorDeRefresco generadorDeRefresco,
            EmisorDeTokens emisorDeTokens,
            Reloj reloj,
            Transaccion transaccion,
            @Value("${rutaluvianos.jwt.refresco-ttl}") Duration vigenciaRefresco,
            @Value("${rutaluvianos.jwt.refresco-recordarme-ttl}") Duration vigenciaRecordarme) {
        return new IniciarSesion(usuarios, sesiones, intentos, servicioHash, generadorDeRefresco,
                emisorDeTokens, new VigenciasDelRefresco(vigenciaRefresco, vigenciaRecordarme),
                reloj, transaccion);
    }

    /**
     * CU-07: refrescar con rotacion y deteccion de reuso (docs/71 §2, entrega 7b-2). Nace como
     * interfaz (decision 173), asi que se declara el bean con el tipo del puerto.
     */
    @Bean
    RefrescarSesion refrescarSesion(RepositorioSesiones sesiones,
            RepositorioUsuarios usuarios,
            GeneradorDeRefresco generadorDeRefresco,
            EmisorDeTokens emisorDeTokens,
            Reloj reloj,
            Transaccion transaccion) {
        return new ServicioRefrescarSesion(sesiones, usuarios, generadorDeRefresco,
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
    ConsultarPerfil consultarPerfil(RepositorioUsuarios usuarios) {
        return new ServicioConsultarPerfil(usuarios);
    }
}
