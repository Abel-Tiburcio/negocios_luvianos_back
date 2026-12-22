package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.LimitadorDeTasa;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * La cadena de Spring Security de `catalogo`. Dos cadenas, en este orden:
 *
 * <ol>
 *   <li><strong>Salud</strong> ({@code GET /actuator/health}): sin credenciales y <em>sin resource server</em>,
 *       así un Bearer viejo no impide que el monitor la consulte.</li>
 *   <li><strong>Todo lo demás</strong>: exige un JWT válido (RS256 de `identidad`, por JWKS). Sin sesión de
 *       servlet, sin CSRF (no hay cookies) y con el 401/403 en el cuerpo RFC 7807 de la plataforma.</li>
 * </ol>
 *
 * <p>Esta cadena solo dice «quién es». Quién puede hacer qué <em>en cada negocio</em> lo decide el dominio
 * ({@code PoliticaDeAcceso}) con los roles del token, y la base lo refuerza con RLS.</p>
 */
@Configuration
public class ConfiguracionDeSeguridad {

    @Bean
    @Order(0)
    SecurityFilterChain cadenaDeSalud(HttpSecurity http) throws Exception {
        return http
                .securityMatchers(rutas -> rutas.requestMatchers(HttpMethod.GET, "/actuator/health"))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }

    @Bean
    @Order(1)
    SecurityFilterChain cadenaDeLaApi(HttpSecurity http, JwtDecoder decodificadorDeAcceso, ObjectMapper json,
            LimitadorDeTasa limitador, @Qualifier("topeDeTasaPorUsuario") TopeDeTasa topePorUsuario)
            throws Exception {
        PuntoDeEntradaNoAutenticado noAutenticado = new PuntoDeEntradaNoAutenticado(json);
        ManejadorDeAccesoDenegado sinPermiso = new ManejadorDeAccesoDenegado(json);
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .oauth2ResourceServer(recurso -> recurso
                        .authenticationEntryPoint(noAutenticado)
                        .jwt(jwt -> jwt.decoder(decodificadorDeAcceso)))
                .exceptionHandling(excepciones -> excepciones
                        .authenticationEntryPoint(noAutenticado)
                        .accessDeniedHandler(sinPermiso))
                // Tras autenticar el token y antes de cualquier controlador: el tope por usuario.
                .addFilterAfter(new FiltroDeLimiteDeTasaPorUsuario(limitador, topePorUsuario, json),
                        BearerTokenAuthenticationFilter.class)
                .build();
    }
}
