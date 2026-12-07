package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;

/**
 * Cableado del filtro del token (docs/59 seccion 5).
 *
 * <p>El filtro se declara <strong>aqui y no con {@code @Component}</strong> para que las pruebas
 * de rebanada web ({@code @WebMvcTest}) no lo carguen sin sus dependencias (repositorio y reloj).
 * Spring Boot registra cualquier bean {@code Filter} en la cadena de servlets; el orden lo fija
 * {@code @Order} en {@link FiltroDeToken}, siempre despues de {@code FiltroDeTraza}.</p>
 */
@Configuration
public class ConfiguracionDeSeguridad {

    @Bean
    FiltroDeToken filtroDeToken(RepositorioSesiones sesiones, Reloj reloj, ObjectMapper json) {
        return new FiltroDeToken(sesiones, reloj, json);
    }
}
