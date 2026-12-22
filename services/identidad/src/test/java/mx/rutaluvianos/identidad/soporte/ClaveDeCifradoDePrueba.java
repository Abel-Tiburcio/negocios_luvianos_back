package mx.rutaluvianos.identidad.soporte;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Pone, SOLO en las pruebas, una clave de cifrado del segundo paso aleatoria por ejecución.
 *
 * <p>La clave de verdad no tiene valor por defecto ni está en el repositorio (docs/83 S6): sin ella el
 * servicio no arranca. Para que las demás pruebas de Spring sigan arrancando sin tener que traer una
 * clave escrita, este procesador la genera al vuelo; no se guarda en ningún archivo y cambia en cada
 * ejecución. Solo actúa si no hay clave definida.</p>
 */
public class ClaveDeCifradoDePrueba implements EnvironmentPostProcessor, Ordered {

    /** Una prueba que quiere ver el arranque SIN clave pone esta propiedad en {@code true}. */
    public static final String SIN_CLAVE = "prueba.sin-clave-de-cifrado";
    private static final String PROPIEDAD = "rutaluvianos.segundo-paso.clave-de-cifrado";

    private static final String CLAVE = generar();

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment entorno, SpringApplication aplicacion) {
        if (entorno.getProperty(SIN_CLAVE, Boolean.class, false)) {
            return;
        }
        // application.yml deja la clave vacía por defecto y esa fuente le gana a una añadida al final:
        // por eso solo se añade al principio cuando de verdad no hay ninguna clave definida.
        String actual = entorno.getProperty(PROPIEDAD);
        if (actual == null || actual.isBlank()) {
            entorno.getPropertySources().addFirst(new MapPropertySource("claveDeCifradoDePrueba",
                    Map.of(PROPIEDAD, CLAVE)));
        }
    }

    @Override
    public int getOrder() {
        // Después de que se haya leído application.yml.
        return Ordered.LOWEST_PRECEDENCE;
    }

    /** La misma clave dentro de una JVM: las pruebas pueden descifrar lo que el servicio cifró. */
    public static String clave() {
        return CLAVE;
    }

    private static String generar() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
