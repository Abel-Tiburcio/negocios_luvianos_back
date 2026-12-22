package mx.rutaluvianos.identidad.bootstrap;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.adapter.in.rest.ResolvedorDeIp;
import mx.rutaluvianos.identidad.adapter.in.rest.seguridad.FiltroDeLimiteDeTasa;
import mx.rutaluvianos.identidad.application.dto.TopeDeTasa;
import mx.rutaluvianos.identidad.application.port.salida.LimitadorDeTasa;

/**
 * Los topes del límite de tasa (decisiones 271 a 274, docs/85 §5 y R13).
 *
 * <p><strong>Ningún número está escrito en el código:</strong> todos salen de
 * {@code rutaluvianos.limite-de-tasa.*} (variables {@code IDENTIDAD_LIMITE_*}, con los valores por defecto de
 * docs/85 en {@code application.yml}). Un valor sin sentido (cero, negativo) hace fallar el arranque en
 * {@link TopeDeTasa}: un límite mal puesto no se queda apagado en silencio.</p>
 */
@Configuration
public class ConfiguracionDeLimiteDeTasa {

    /** Peticiones por IP en las rutas públicas: 30 por minuto por defecto (decisión 271). */
    @Bean
    TopeDeTasa topeDeTasaPorIp(
            @Value("${rutaluvianos.limite-de-tasa.por-ip.maximo}") int maximo,
            @Value("${rutaluvianos.limite-de-tasa.por-ip.ventana}") Duration ventana) {
        return new TopeDeTasa(maximo, ventana);
    }

    /** Invitaciones por persona que invita: 20 por hora por defecto (decisión 272). */
    @Bean
    TopeDeTasa topeDeInvitaciones(
            @Value("${rutaluvianos.limite-de-tasa.invitaciones.maximo}") int maximo,
            @Value("${rutaluvianos.limite-de-tasa.invitaciones.ventana}") Duration ventana) {
        return new TopeDeTasa(maximo, ventana);
    }

    /** Restablecimientos por correo: 10 por hora por defecto, exista o no la cuenta (decisión 272). */
    @Bean
    TopeDeTasa topeDeRestablecimientos(
            @Value("${rutaluvianos.limite-de-tasa.restablecimientos.maximo}") int maximo,
            @Value("${rutaluvianos.limite-de-tasa.restablecimientos.ventana}") Duration ventana) {
        return new TopeDeTasa(maximo, ventana);
    }

    /**
     * El filtro por IP, después del de traza (para tener su id) y antes que Spring Security (-100): una
     * petición pasada del tope no llega a validar tokens ni a la base.
     */
    @Bean
    FilterRegistrationBean<FiltroDeLimiteDeTasa> filtroDeLimiteDeTasa(LimitadorDeTasa limitador,
            @Qualifier("topeDeTasaPorIp") TopeDeTasa topePorIp, ResolvedorDeIp resolvedor,
            ObjectMapper json) {
        FilterRegistrationBean<FiltroDeLimiteDeTasa> registro =
                new FilterRegistrationBean<>(new FiltroDeLimiteDeTasa(limitador, topePorIp, resolvedor, json));
        registro.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        registro.addUrlPatterns("/*");
        return registro;
    }
}
