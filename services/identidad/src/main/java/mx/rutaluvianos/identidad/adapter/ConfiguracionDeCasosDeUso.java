package mx.rutaluvianos.identidad.adapter;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import mx.rutaluvianos.identidad.application.caso.RegistrarUsuario;
import mx.rutaluvianos.identidad.application.caso.SolicitarCodigo;
import mx.rutaluvianos.identidad.application.port.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.GeneradorCodigo;
import mx.rutaluvianos.identidad.application.port.GeneradorId;
import mx.rutaluvianos.identidad.application.port.PublicadorEventos;
import mx.rutaluvianos.identidad.application.port.Reloj;
import mx.rutaluvianos.identidad.application.port.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.ServicioHash;
import mx.rutaluvianos.identidad.application.port.Transaccion;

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
}
