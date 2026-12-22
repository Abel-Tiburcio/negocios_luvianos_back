package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfigurationSource;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * La cadena de Spring Security (docs/70 §4, decisión 192).
 *
 * <p>Hay <strong>cuatro cadenas</strong> y el orden importa:</p>
 *
 * <ol>
 *   <li><strong>El segundo paso</strong> ({@link #cadenaDelSegundoPaso}, orden 0):
 *       {@code /v1/sesiones/segundo-paso/**}. Solo acepta el <em>acceso intermedio</em> (docs/83 S3, S4):
 *       el token de un solo propósito que nace de la contraseña correcta de quien exige segundo paso.</li>
 *   <li><strong>El cambio de la contraseña temporal</strong> ({@link #cadenaDelCambioDeContrasena}):
 *       {@code /v1/sesiones/cambio-contrasena}, solo con el acceso intermedio de ese propósito.</li>
 *   <li><strong>Rutas públicas</strong> ({@link #cadenaDeRutasPublicas}): registro, códigos, las dos
 *       verificaciones, {@code POST /v1/sesiones}, {@code POST /v1/sesiones/refrescar} —que llega en
 *       7b-2— y {@code GET /actuador/salud}. Se resuelven <strong>sin mirar la cabecera</strong>.</li>
 *   <li><strong>El resto</strong> ({@link #cadenaDeLaApi}): {@code anyRequest().authenticated()} y
 *       {@code oauth2ResourceServer().jwt()}.</li>
 * </ol>
 *
 * <p><strong>¿Por qué dos y no una sola con {@code permitAll()}?</strong> Porque el resource server
 * autentica en cuanto ve un {@code Authorization: Bearer}, y si el token está vencido corta con 401
 * <em>antes</em> de llegar a la regla {@code permitAll}. El resultado sería el fallo que la revisión
 * de 6d ya había corregido: una persona con el token viejo guardado en el teléfono no podría volver
 * a entrar (docs/59 §3.6 bis, punto 0) ni pedir un código. Las pruebas
 * {@code tokenVencidoNoImpideEntrar} y {@code tokenVencidoNoImpidePedirCodigo} lo vigilan.</p>
 *
 * <p>Los cinco puntos delicados del documento, resueltos aquí:</p>
 *
 * <ul>
 *   <li><strong>CORS dentro de la cadena:</strong> {@code cors(c -> c.configurationSource(cors))} en
 *       las dos cadenas, con el bean {@code CorsConfigurationSource} de {@code ConfiguracionCors}; si
 *       no, el {@code OPTIONS} daría 401 y el navegador no llegaría ni a la petición.</li>
 *   <li><strong>Sin CSRF:</strong> {@code csrf.disable()}, porque la API no usa cookies.</li>
 *   <li><strong>Sin sesión de servlet:</strong> {@code STATELESS}; el estado va en el JWT.</li>
 *   <li><strong>401 y 403 con el cuerpo RFC 7807:</strong> {@link PuntoDeEntradaNoAutenticado} y
 *       {@link ManejadorDeAccesoDenegado}, nunca el HTML ni el JSON de Spring.</li>
 *   <li><strong>La traza existe también en los 401:</strong> {@code FiltroDeTraza} corre en
 *       {@code HIGHEST_PRECEDENCE}, antes que esta cadena (que va en {@code -100}); el 401 lleva su
 *       {@code X-Traza} y su {@code traza} en el cuerpo.</li>
 * </ul>
 *
 * <p><strong>Lo que esta cadena NO decide:</strong> permisos de negocio ni estado de la cuenta. El
 * JWT dice quién es y hasta cuándo vale; {@code puedeComprar}, {@code puedeVender} y el estado los
 * sigue decidiendo el dominio (docs/55 §5). El claim {@code rol} se convierte en autoridades desde
 * ya, pero ninguna regla las exige todavía: eso es la entrega 7a.</p>
 */
@Configuration
public class ConfiguracionDeSeguridad {

    /**
     * Rutas públicas por método y ruta exactos (docs/70 §4). El método no es adorno: {@code POST} y
     * {@code GET} sobre la misma ruta no significan lo mismo.
     */
    private static final String[] PUBLICAS_POST = {
            "/v1/usuarios",
            "/v1/codigos",
            "/v1/usuarios/correo/verificacion",
            "/v1/usuarios/telefono/verificacion",
            "/v1/sesiones",
            "/v1/sesiones/refrescar",
            // Aceptar una invitación sin cuenta: el enlace (en el cuerpo) es la credencial.
            "/v1/invitaciones/aceptar",
            // Restablecer la contraseña olvidada: el código que llegó al correo es la credencial.
            "/v1/contrasena/restablecimiento"};

    /** El JWKS (decisión 241): la clave pública con la que otros servicios validan el acceso. */
    private static final String[] PUBLICAS_GET = {"/actuador/salud", "/.well-known/jwks.json"};

    /**
     * Prefijo de las rutas de administración de plataforma. Hoy no hay ninguna (llegan con M1 a M13);
     * la regla ya está para que la primera que se escriba nazca protegida.
     */
    private static final String RUTAS_DE_ADMINISTRACION = "/v1/admin/**";

    /**
     * Cerrar sesion es idempotente (docs/59 §3.6): se resuelve <strong>sin exigir</strong> token, para
     * que cerrar dos veces —o con el token ya vencido— siga devolviendo 204. El controlador verifica la
     * firma con un decodificador tolerante y revoca lo que haya.
     */
    private static final String[] PUBLICAS_DELETE = {"/v1/sesiones/actual"};

    /**
     * Cadena 0: las rutas del segundo paso. Autentican <strong>solo</strong> con el acceso intermedio
     * ({@code prp=segundo-paso}); un acceso completo no sirve aquí, y el intermedio no sirve en ninguna
     * otra cadena (lo rechaza el decodificador principal). Es lo que hace que «el acceso intermedio no
     * sirva para nada más que completar el paso».
     */
    @Bean
    @Order(0)
    SecurityFilterChain cadenaDelSegundoPaso(HttpSecurity http,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource cors,
            @Qualifier("decodificadorIntermedio") JwtDecoder decodificadorIntermedio,
            ObjectMapper json) throws Exception {
        PuntoDeEntradaNoAutenticado noAutenticado = new PuntoDeEntradaNoAutenticado(json);
        ManejadorDeAccesoDenegado sinPermiso = new ManejadorDeAccesoDenegado(json);
        return http
                .securityMatcher("/v1/sesiones/segundo-paso/**")
                .cors(c -> c.configurationSource(cors))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .oauth2ResourceServer(recurso -> recurso
                        .authenticationEntryPoint(noAutenticado)
                        .jwt(jwt -> jwt.decoder(decodificadorIntermedio)))
                .exceptionHandling(excepciones -> excepciones
                        .authenticationEntryPoint(noAutenticado)
                        .accessDeniedHandler(sinPermiso))
                .build();
    }

    /**
     * Cadena 1: la ruta del cambio de contraseña temporal (decisión 270, docs/85 T2 a T4). Autentica
     * <strong>solo</strong> con el acceso intermedio de propósito {@code cambio-contrasena}: ni un acceso
     * completo ni el intermedio del segundo paso sirven aquí, y este intermedio no sirve en ninguna otra
     * ruta (el decodificador principal lo rechaza por llevar {@code prp}).
     */
    @Bean
    @Order(1)
    SecurityFilterChain cadenaDelCambioDeContrasena(HttpSecurity http,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource cors,
            @Qualifier("decodificadorDeCambioDeContrasena") JwtDecoder decodificadorDeCambio,
            ObjectMapper json) throws Exception {
        PuntoDeEntradaNoAutenticado noAutenticado = new PuntoDeEntradaNoAutenticado(json);
        ManejadorDeAccesoDenegado sinPermiso = new ManejadorDeAccesoDenegado(json);
        return http
                .securityMatcher("/v1/sesiones/cambio-contrasena")
                .cors(c -> c.configurationSource(cors))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .oauth2ResourceServer(recurso -> recurso
                        .authenticationEntryPoint(noAutenticado)
                        .jwt(jwt -> jwt.decoder(decodificadorDeCambio)))
                .exceptionHandling(excepciones -> excepciones
                        .authenticationEntryPoint(noAutenticado)
                        .accessDeniedHandler(sinPermiso))
                .build();
    }

    /**
     * Cadena 2: lo público se resuelve sin token, aunque llegue un Bearer viejo o roto.
     *
     * <p>Sin resource server a propósito: aquí no se valida credencial ninguna, así que un token
     * vencido no puede impedir volver a entrar.</p>
     */
    @Bean
    @Order(2)
    SecurityFilterChain cadenaDeRutasPublicas(HttpSecurity http,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource cors)
            throws Exception {
        return http
                .securityMatchers(rutas -> rutas
                        .requestMatchers(HttpMethod.POST, PUBLICAS_POST)
                        .requestMatchers(HttpMethod.GET, PUBLICAS_GET)
                        .requestMatchers(HttpMethod.DELETE, PUBLICAS_DELETE))
                .cors(c -> c.configurationSource(cors))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }

    /**
     * Cadena 3: todo lo demás exige un JWT válido y lo valida el resource server.
     *
     * <p>Al 401 y al 403 se les da el mismo tratamiento: cuerpo RFC 7807 con la traza de la petición.
     * El punto de entrada se declara dos veces porque el filtro del Bearer tiene el suyo propio
     * ({@code oauth2ResourceServer}) y el resto de denegaciones pasan por {@code exceptionHandling}.</p>
     */
    @Bean
    @Order(3)
    SecurityFilterChain cadenaDeLaApi(HttpSecurity http,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource cors,
            ObjectMapper json, JwtAuthenticationConverter conversorDeRoles) throws Exception {
        PuntoDeEntradaNoAutenticado noAutenticado = new PuntoDeEntradaNoAutenticado(json);
        ManejadorDeAccesoDenegado sinPermiso = new ManejadorDeAccesoDenegado(json);
        return http
                .cors(c -> c.configurationSource(cors))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Rutas de administración de plataforma (M1 a M13, docs/79): siempre con la marca
                        // del segundo paso, sea cual sea el rol que diga el token (docs/83 S22).
                        .requestMatchers(RUTAS_DE_ADMINISTRACION)
                        .access(AutorizacionDeSegundoPaso.exigirSiempre())
                        // El resto exige token y, si el token trae un rol de plataforma, la marca también:
                        // así las rutas compartidas con los dueños (roles) no dejan pasar a un admin sin
                        // segundo paso, y los dueños no notan nada.
                        .anyRequest().access(AutorizacionDeSegundoPaso.exigirSiTraeRolDePlataforma()))
                .oauth2ResourceServer(recurso -> recurso
                        .authenticationEntryPoint(noAutenticado)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(conversorDeRoles)))
                .exceptionHandling(excepciones -> excepciones
                        .authenticationEntryPoint(noAutenticado)
                        .accessDeniedHandler(sinPermiso))
                .build();
    }

    /**
     * Convierte el claim {@code rol} en autoridades (docs/70 §3.1 y §7).
     *
     * <p>El claim ya viene con la forma {@code dueno:<negocioId>} (docs/69 §7 y docs/70 §3.1), así que
     * no se le pone prefijo: lo que el token diga es lo que se comprueba. Desde la entrega 7a el claim
     * lleva los roles vigentes de verdad; las reglas de «quién puede qué» de estos endpoints las aplican
     * los casos de uso ({@code AsignarRol}, {@code RevocarRol}, {@code ConsultarRoles}) contra la base,
     * no el token: un rol revocado no debe sobrevivir en un JWT (decisión 197). El conversor queda aquí
     * para que un {@code hasAuthority(...)} futuro no dependa de cambiar el contrato del token.</p>
     */
    @Bean
    JwtAuthenticationConverter conversorDeRoles() {
        JwtGrantedAuthoritiesConverter autoridades = new JwtGrantedAuthoritiesConverter();
        autoridades.setAuthoritiesClaimName("rol");
        autoridades.setAuthorityPrefix("");
        JwtAuthenticationConverter conversor = new JwtAuthenticationConverter();
        conversor.setJwtGrantedAuthoritiesConverter(autoridades);
        return conversor;
    }
}
