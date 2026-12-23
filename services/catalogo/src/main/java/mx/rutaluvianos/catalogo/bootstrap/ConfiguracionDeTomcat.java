package mx.rutaluvianos.catalogo.bootstrap;

import org.apache.catalina.core.StandardHost;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import mx.rutaluvianos.catalogo.adapter.in.rest.ValvulaDeErroresDeTomcat;

/** Los errores que corta Tomcat antes de Spring salen en el formato de la plataforma (RFC 7807), no en HTML. */
@Configuration
public class ConfiguracionDeTomcat {

    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> erroresDeTomcatEnProblemJson() {
        return fabrica -> fabrica.addContextCustomizers(contexto -> {
            if (contexto.getParent() instanceof StandardHost anfitrion) {
                anfitrion.setErrorReportValveClass(ValvulaDeErroresDeTomcat.class.getName());
            }
        });
    }
}
