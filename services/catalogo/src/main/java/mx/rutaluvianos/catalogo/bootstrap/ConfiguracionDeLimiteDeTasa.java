package mx.rutaluvianos.catalogo.bootstrap;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.adapter.in.rest.ResolvedorDeIp;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.FiltroDeLimiteDeBusquedaPorIp;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.FiltroDeLimiteDeTasaPorIp;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.FiltroDeTamanoDeCuerpo;
import mx.rutaluvianos.catalogo.adapter.out.limitedetasa.LimitadorDeTasaEnMemoria;
import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;

/**
 * Los topes del límite de tasa y de la auditoría de rechazos.
 *
 * <p><strong>Ningún número está escrito en el código:</strong> todos salen de
 * {@code rutaluvianos.limite-de-tasa.*} y {@code rutaluvianos.auditoria.*} (variables
 * {@code CATALOGO_LIMITE_*} y {@code CATALOGO_AUDITORIA_*}, con sus valores por defecto en
 * {@code application.yml}). Un valor sin sentido (cero, negativo) hace fallar el arranque en {@link TopeDeTasa}:
 * un límite mal puesto no se queda apagado en silencio.</p>
 */
@Configuration
public class ConfiguracionDeLimiteDeTasa {

    @Bean
    LimitadorDeTasa limitadorDeTasa(Reloj reloj, @Value("${rutaluvianos.limite-de-tasa.max-llaves}") int maxLlaves) {
        return new LimitadorDeTasaEnMemoria(reloj, maxLlaves);
    }

    @Bean
    ResolvedorDeIp resolvedorDeIp(@Value("${rutaluvianos.limite-de-tasa.proxy-confiable}") boolean proxyConfiable) {
        return new ResolvedorDeIp(proxyConfiable);
    }

    /** Peticiones por IP a toda la API. */
    @Bean
    TopeDeTasa topeDeTasaPorIp(
            @Value("${rutaluvianos.limite-de-tasa.por-ip.maximo}") int maximo,
            @Value("${rutaluvianos.limite-de-tasa.por-ip.ventana}") Duration ventana) {
        return new TopeDeTasa(maximo, ventana);
    }

    /** Búsquedas públicas por IP (docs/93 B19), además del tope general por IP. */
    @Bean
    TopeDeTasa topeDeBusquedaPorIp(
            @Value("${rutaluvianos.limite-de-tasa.busqueda-por-ip.maximo}") int maximo,
            @Value("${rutaluvianos.limite-de-tasa.busqueda-por-ip.ventana}") Duration ventana) {
        return new TopeDeTasa(maximo, ventana);
    }

    /** Peticiones por usuario (el {@code sub} del token). */
    @Bean
    TopeDeTasa topeDeTasaPorUsuario(
            @Value("${rutaluvianos.limite-de-tasa.por-usuario.maximo}") int maximo,
            @Value("${rutaluvianos.limite-de-tasa.por-usuario.ventana}") Duration ventana) {
        return new TopeDeTasa(maximo, ventana);
    }

    /** Llamadas entre servicios ({@code /interno/**}) por servicio (el {@code sub} del token de servicio). */
    @Bean
    TopeDeTasa topeDeTasaPorServicio(
            @Value("${rutaluvianos.limite-de-tasa.por-servicio.maximo}") int maximo,
            @Value("${rutaluvianos.limite-de-tasa.por-servicio.ventana}") Duration ventana) {
        return new TopeDeTasa(maximo, ventana);
    }

    /** Un mismo rechazo (usuario, negocio, acción, motivo) se audita como máximo una vez por ventana. */
    @Bean
    TopeDeTasa topeDeRechazoRepetido(
            @Value("${rutaluvianos.auditoria.rechazo-repetido.ventana}") Duration ventana) {
        return new TopeDeTasa(1, ventana);
    }

    /** Rechazos que se anotan en la auditoría por usuario y ventana, sin importar el negocio. */
    @Bean
    TopeDeTasa topeDeRechazosPorUsuario(
            @Value("${rutaluvianos.auditoria.rechazos-por-usuario.maximo}") int maximo,
            @Value("${rutaluvianos.auditoria.rechazos-por-usuario.ventana}") Duration ventana) {
        return new TopeDeTasa(maximo, ventana);
    }

    /**
     * El filtro por IP, después del de traza (para tener su id) y antes que Spring Security: una petición pasada
     * del tope no llega a validar tokens ni a la base.
     */
    @Bean
    FilterRegistrationBean<FiltroDeLimiteDeTasaPorIp> filtroDeLimiteDeTasaPorIp(LimitadorDeTasa limitador,
            @Qualifier("topeDeTasaPorIp") TopeDeTasa tope, ResolvedorDeIp resolvedor, ObjectMapper json) {
        FilterRegistrationBean<FiltroDeLimiteDeTasaPorIp> registro =
                new FilterRegistrationBean<>(new FiltroDeLimiteDeTasaPorIp(limitador, tope, resolvedor, json));
        registro.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        registro.addUrlPatterns("/*");
        return registro;
    }

    /** El tope propio de la búsqueda pública, entre el general por IP y el del cuerpo. */
    @Bean
    FilterRegistrationBean<FiltroDeLimiteDeBusquedaPorIp> filtroDeLimiteDeBusquedaPorIp(LimitadorDeTasa limitador,
            @Qualifier("topeDeBusquedaPorIp") TopeDeTasa tope, ResolvedorDeIp resolvedor, ObjectMapper json) {
        FilterRegistrationBean<FiltroDeLimiteDeBusquedaPorIp> registro =
                new FilterRegistrationBean<>(new FiltroDeLimiteDeBusquedaPorIp(limitador, tope, resolvedor, json));
        registro.setOrder(Ordered.HIGHEST_PRECEDENCE + 25);
        registro.addUrlPatterns("/*");
        return registro;
    }

    /** El tope del cuerpo, justo después del límite por IP y antes de Spring Security. */
    @Bean
    FilterRegistrationBean<FiltroDeTamanoDeCuerpo> filtroDeTamanoDeCuerpo(
            @Value("${rutaluvianos.peticion.cuerpo-maximo-bytes}") long maximo,
            @Value("${rutaluvianos.imagenes.peticion-maxima-bytes}") long maximoDeFotos, ObjectMapper json) {
        FilterRegistrationBean<FiltroDeTamanoDeCuerpo> registro =
                new FilterRegistrationBean<>(new FiltroDeTamanoDeCuerpo(maximo, maximoDeFotos, json));
        registro.setOrder(Ordered.HIGHEST_PRECEDENCE + 30);
        registro.addUrlPatterns("/*");
        return registro;
    }
}
