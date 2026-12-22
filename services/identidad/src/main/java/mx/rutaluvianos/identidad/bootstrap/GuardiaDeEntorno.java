package mx.rutaluvianos.identidad.bootstrap;

import java.util.Arrays;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * El perfil {@code qa} no puede arrancar en producción (docs/70 §2, decisión 192).
 *
 * <p>El perfil {@code qa} existe para una sola cosa: que el token de acceso dure <strong>12 horas</strong>
 * en vez de 15 minutos, para poder probar la app sin volver a entrar. Ese mismo cambio en producción
 * sería exactamente el agujero que la decisión 192 quiso cerrar, así que el arranque se niega.</p>
 *
 * <p>Se comprueban las dos cosas juntas: el perfil activo y el entorno declarado
 * ({@code rutaluvianos.entorno}, que sale de la variable {@code ENTORNO}). Si alguien copia el
 * comando de QA al servidor de producción, el servicio no levanta y el mensaje dice por qué. Es la
 * misma lógica que ya protege a CORS de {@code *}: fallar al arrancar, no fallar en silencio.</p>
 *
 * <p>Vive en {@code bootstrap/} porque es cableado de arranque: no es un caso de uso ni un adaptador
 * de negocio. No tiene estado y no expone nada.</p>
 */
@Configuration
public class GuardiaDeEntorno {

    /** Perfil que alarga la vida del token (application-qa.yml). */
    private static final String PERFIL_QA = "qa";

    /** Entorno del despliegue en el que `qa` está prohibido. */
    private static final String ENTORNO_PRODUCCION = "produccion";

    public GuardiaDeEntorno(Environment entorno,
            @Value("${rutaluvianos.entorno:desarrollo}") String nombreDelEntorno,
            @Value("${rutaluvianos.segundo-paso.habilitado:true}") boolean segundoPasoHabilitado) {
        boolean qaActivo = Arrays.asList(entorno.getActiveProfiles()).stream()
                .anyMatch(perfil -> PERFIL_QA.equalsIgnoreCase(perfil));
        boolean produccion = ENTORNO_PRODUCCION.equals(
                nombreDelEntorno == null ? "" : nombreDelEntorno.trim().toLowerCase(Locale.ROOT));
        if (qaActivo && produccion) {
            throw new IllegalStateException("""
                    El perfil 'qa' no puede arrancar con ENTORNO=produccion: alarga el token de \
                    acceso a 12 horas y en produccion tiene que durar 15 minutos (docs/70 §2). \
                    Quita 'qa' de SPRING_PROFILES_ACTIVE o corrige ENTORNO antes de arrancar.""");
        }
        // Apagar el segundo paso deja a admin, operador, soporte y cobranza con solo la contraseña
        // (decisiones 64 y 231). Sirve para desarrollar; en producción sería un agujero (docs/83 S1).
        if (produccion && !segundoPasoHabilitado) {
            throw new IllegalStateException("""
                    IDENTIDAD_SEGUNDO_PASO_HABILITADO=false no puede arrancar con ENTORNO=produccion: \
                    el personal de plataforma entraria solo con contraseña (decisiones 64 y 231). \
                    Quita la variable o ponla en true antes de arrancar.""");
        }
    }
}
