package mx.rutaluvianos.identidad.adapter.in.rest;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS restringido a orígenes conocidos (docs/59 §4).
 *
 * <p>Los orígenes salen de {@code rutaluvianos.cors.origenes} (lista separada por comas) y por
 * defecto son los dos de desarrollo. <strong>Nunca {@code *}</strong>: si la configuración trae
 * un comodín, el servicio no arranca en vez de abrirse a cualquiera. En producción esa propiedad
 * se fija con las variables de entorno del despliegue.</p>
 */
@Configuration
public class ConfiguracionCors implements WebMvcConfigurer {

    private final List<String> origenes;

    public ConfiguracionCors(
            @Value("${rutaluvianos.cors.origenes:http://localhost:4200,http://localhost:3000}")
            String origenesConfigurados) {
        this.origenes = Arrays.stream(origenesConfigurados.split(","))
                .map(String::trim)
                .filter(origen -> !origen.isEmpty())
                .toList();
        if (this.origenes.isEmpty()) {
            throw new IllegalStateException(
                    "rutaluvianos.cors.origenes no puede quedar vacío: sin orígenes no hay CORS");
        }
        if (this.origenes.contains("*")) {
            throw new IllegalStateException(
                    "rutaluvianos.cors.origenes no admite '*': enumera los orígenes permitidos");
        }
    }

    @Override
    public void addCorsMappings(CorsRegistry registro) {
        registro.addMapping("/**")
                .allowedOrigins(origenes.toArray(String[]::new))
                .allowedMethods("GET", "POST", "DELETE", "OPTIONS")
                .allowedHeaders("Content-Type", "Authorization", FiltroDeTraza.CABECERA)
                .exposedHeaders(FiltroDeTraza.CABECERA)
                .maxAge(3600);
    }
}
