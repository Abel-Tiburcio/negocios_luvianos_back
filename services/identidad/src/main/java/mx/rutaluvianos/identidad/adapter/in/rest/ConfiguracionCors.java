package mx.rutaluvianos.identidad.adapter.in.rest;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS restringido a orígenes conocidos (docs/59 §4 y docs/70 §4).
 *
 * <p>Los orígenes salen de {@code rutaluvianos.cors.origenes} (lista separada por comas) y por
 * defecto son los dos de desarrollo. <strong>Nunca {@code *}</strong>: si la configuración trae un
 * comodín, el servicio no arranca en vez de abrirse a cualquiera. En producción esa propiedad se fija
 * con las variables de entorno del despliegue.</p>
 *
 * <p><strong>Dos salidas, un solo juego de reglas.</strong> Desde la entrega 7b-1 la que manda es la
 * cadena de seguridad, que recibe este bean {@link CorsConfigurationSource}
 * ({@code ConfiguracionDeSeguridad}); sin él, el {@code OPTIONS} de una ruta protegida daría 401 y el
 * navegador no llegaría ni a la petición. El registro de MVC se conserva porque las pruebas de
 * rebanada ({@code @WebMvcTest}) no cargan seguridad: sin él, media suite dejaría de ver CORS. Las
 * dos salidas leen <strong>el mismo objeto</strong> {@link CorsConfiguration}, así que no hay dos
 * listas de orígenes que se puedan desincronizar.</p>
 */
@Configuration
public class ConfiguracionCors implements WebMvcConfigurer {

    /** Cabeceras que el navegador puede mandar; la traza y el Bearer son las que hacen falta. */
    private static final List<String> CABECERAS_PERMITIDAS =
            List.of("Content-Type", "Authorization", FiltroDeTraza.CABECERA);

    private static final List<String> METODOS = List.of("GET", "POST", "DELETE", "OPTIONS");

    private final List<String> origenes;
    private final CorsConfiguration reglas;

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
        this.reglas = reglas();
    }

    /**
     * El bean que consume la cadena de seguridad (docs/70 §4). Es la fuente de verdad del preflight:
     * se aplica antes de autorizar, así que un {@code OPTIONS} no necesita token.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/**", reglas);
        return fuente;
    }

    /**
     * La misma configuración, para el procesamiento de CORS de Spring MVC (rebanadas de prueba y
     * respuestas que no pasan por la cadena de seguridad).
     */
    @Override
    public void addCorsMappings(CorsRegistry registro) {
        registro.addMapping("/**")
                .allowedOrigins(origenes.toArray(String[]::new))
                .allowedMethods(METODOS.toArray(String[]::new))
                .allowedHeaders(CABECERAS_PERMITIDAS.toArray(String[]::new))
                .exposedHeaders(FiltroDeTraza.CABECERA)
                .maxAge(3600);
    }

    /** Las reglas, en un solo objeto que no se modifica después de construirse. */
    private CorsConfiguration reglas() {
        CorsConfiguration configuracion = new CorsConfiguration();
        configuracion.setAllowedOrigins(origenes);
        configuracion.setAllowedMethods(METODOS);
        configuracion.setAllowedHeaders(CABECERAS_PERMITIDAS);
        configuracion.setExposedHeaders(List.of(FiltroDeTraza.CABECERA));
        configuracion.setMaxAge(3600L);
        return configuracion;
    }
}
