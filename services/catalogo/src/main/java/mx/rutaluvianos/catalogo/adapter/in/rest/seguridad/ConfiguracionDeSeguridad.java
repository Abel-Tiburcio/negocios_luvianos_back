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
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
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
 *   <li><strong>Todo lo demás</strong>: salvo {@code GET /v1/catalogo/categorias} (pública), exige un JWT válido (RS256 de `identidad`, por JWKS). Sin sesión de
 *       servlet, sin CSRF (no hay cookies) y con el 401/403 en el cuerpo RFC 7807 de la plataforma.</li>
 * </ol>
 *
 * <p>Esta cadena solo dice «quién es». Quién puede hacer qué <em>en cada negocio</em> lo decide el dominio
 * ({@code PoliticaDeAcceso}) con los roles del token, y la base lo refuerza con RLS.</p>
 */
@Configuration
public class ConfiguracionDeSeguridad {

    /** La única ruta pública de este paso. */
    static final String RUTA_PUBLICA_DE_CATEGORIAS = "/v1/catalogo/categorias";
    static final String RUTA_PUBLICA_DE_NEGOCIOS = "/v1/catalogo/negocios/*";
    /** La ficha pública de un producto y los archivos de sus fotos (docs/90 F18 y F19). */
    static final String RUTA_PUBLICA_DE_PRODUCTOS = "/v1/catalogo/productos/*";
    static final String RUTA_PUBLICA_DE_IMAGENES = "/v1/catalogo/imagenes/*/*";
    /** La búsqueda pública de productos (docs/93): sin sesión y sin leer el token. */
    static final String RUTA_PUBLICA_DE_BUSQUEDA = RutaDeBusquedaPublica.RUTA;

    /** Prefijo de las rutas de administración de plataforma. */
    static final String RUTAS_DE_ADMINISTRACION = "/v1/admin/**";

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
                .authorizeHttpRequests(auth -> auth
                        // El árbol de categorías abiertas lo lee cualquiera, sin sesión (docs/84 §5.1).
                        // HEAD y OPTIONS también: el preflight de CORS no lleva sesión y no debe recibir 401.
                        .requestMatchers(HttpMethod.GET, RUTA_PUBLICA_DE_CATEGORIAS).permitAll()
                        .requestMatchers(HttpMethod.HEAD, RUTA_PUBLICA_DE_CATEGORIAS).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, RUTA_PUBLICA_DE_CATEGORIAS).permitAll()
                        // La ficha de un negocio aprobado también es pública (docs/84 §5.1; docs/87 N21).
                        .requestMatchers(HttpMethod.GET, RUTA_PUBLICA_DE_NEGOCIOS).permitAll()
                        .requestMatchers(HttpMethod.HEAD, RUTA_PUBLICA_DE_NEGOCIOS).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, RUTA_PUBLICA_DE_NEGOCIOS).permitAll()
                        .requestMatchers(HttpMethod.GET, RUTA_PUBLICA_DE_PRODUCTOS, RUTA_PUBLICA_DE_IMAGENES, RUTA_PUBLICA_DE_BUSQUEDA).permitAll()
                        .requestMatchers(HttpMethod.HEAD, RUTA_PUBLICA_DE_PRODUCTOS, RUTA_PUBLICA_DE_IMAGENES, RUTA_PUBLICA_DE_BUSQUEDA).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, RUTA_PUBLICA_DE_PRODUCTOS, RUTA_PUBLICA_DE_IMAGENES, RUTA_PUBLICA_DE_BUSQUEDA).permitAll()
                        // Administración de plataforma: siempre admin con segundo paso (docs/59, docs/86 K5 y K6).
                        .requestMatchers(RUTAS_DE_ADMINISTRACION)
                        .access(AutorizacionDeAdministracion.exigirAdminConSegundoPaso())
                        .anyRequest().authenticated())
                .oauth2ResourceServer(recurso -> recurso
                        // La búsqueda pública no lee el token: con uno malo, caducado o de otro rol da lo mismo que sin él
                        // (docs/93 B17). El resto de las rutas sigue validándolo.
                        .bearerTokenResolver(lectorDeToken())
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

    /** El lector normal de {@code Authorization: Bearer}, salvo en la búsqueda pública, donde no hay token que leer. */
    private static BearerTokenResolver lectorDeToken() {
        DefaultBearerTokenResolver normal = new DefaultBearerTokenResolver();
        return peticion -> RutaDeBusquedaPublica.es(peticion) ? null : normal.resolve(peticion);
    }
}
