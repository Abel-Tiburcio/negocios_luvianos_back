package mx.rutaluvianos.identidad.adapter.in.comando;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Arranca el servicio en <strong>modo comando</strong>: sin abrir ningun puerto, con poco ruido
 * en la terminal, y termina el proceso con el codigo del comando (docs/83 cambio A, A8 y A10).
 *
 * <p>Sin puerto a proposito ({@code server.port=-1}): no puede haber ninguna ruta HTTP alcanzable
 * mientras corre, y no choca con el puerto del servicio que ya este corriendo en la misma maquina.
 * (No se usa {@code WebApplicationType.NONE} porque la seguridad del servicio es de la pila web y el
 * contexto no levantaria; con -1 el contexto es el mismo de siempre, pero sin escuchar.)</p>
 *
 * <p>Si el contexto no levanta (no hay base, falta una clave obligatoria, etc.) no se imprime la pila
 * de Spring: se dice en una linea que no se creo nada y que revise la configuracion. Spring ya dejo
 * en el registro la razon concreta, sin contraseñas (las del servicio nunca se imprimen).</p>
 */
public final class ArranqueDeComando {

    /** Codigo de salida cuando el servicio no pudo ni arrancar (base inaccesible, configuracion rota). */
    public static final int NO_ARRANCO = 4;

    private static final String PREFIJO = "--" + ComandoCrearPrimerAdmin.PROPIEDAD + "=";

    private ArranqueDeComando() {
    }

    /** ¿Se pidio un comando por argumento? Es lo unico que decide el modo; el entorno no cuenta. */
    public static boolean pideComando(String[] argumentos) {
        for (String argumento : argumentos) {
            if (argumento.startsWith(PREFIJO)) {
                return true;
            }
        }
        return false;
    }

    /** El valor de {@code --rutaluvianos.comando=...} (el primero); vacio si no vino. */
    static String comandoPedido(String[] argumentos) {
        for (String argumento : argumentos) {
            if (argumento.startsWith(PREFIJO)) {
                return argumento.substring(PREFIJO.length()).trim();
            }
        }
        return "";
    }

    /** Corre el comando y devuelve el codigo de salida del proceso; no llama a {@code System.exit}. */
    public static int ejecutar(Class<?> aplicacion, String[] argumentos) {
        String pedido = comandoPedido(argumentos);
        if (!ComandoCrearPrimerAdmin.NOMBRE.equals(pedido)) {
            // Sin esto, un comando mal escrito arrancaria todo el servicio sin hacer nada y saldria con 0.
            System.err.println("Comando desconocido: «%s». El unico comando es «%s». No se hizo nada."
                    .formatted(pedido, ComandoCrearPrimerAdmin.NOMBRE));
            return 2;
        }
        SpringApplication spring = new SpringApplication(aplicacion);
        spring.setDefaultProperties(Map.of(
                "spring.main.banner-mode", "off",
                "spring.main.log-startup-info", "false",
                "logging.level.root", "WARN",
                // Si no arranca, Spring imprimiria la pila entera (cientos de lineas) ademas de nuestro mensaje.
                "logging.level.org.springframework.boot.SpringApplication", "OFF",
                "logging.level.org.springframework.context", "OFF",
                "logging.level.org.springframework.boot.web.servlet.context", "OFF",
                // Sin base, que falle en segundos y no en los 30 s de espera normales del servicio.
                "spring.datasource.hikari.connection-timeout", "10000"));
        try (ConfigurableApplicationContext contexto = spring.run(conPuertoCerrado(argumentos))) {
            return SpringApplication.exit(contexto);
        } catch (RuntimeException noArranco) {
            System.err.println(mensajeDeFallo(noArranco));
            return NO_ARRANCO;
        }
    }

    /**
     * {@code server.port=-1}: el servidor web NO abre ningun puerto (ni 8070), asi que ninguna ruta HTTP es
     * alcanzable mientras corre el comando y no choca con el servicio que ya este corriendo en la maquina.
     * Va como <em>argumento</em> (y no como propiedad por defecto) porque {@code application.yml} le gana a
     * las propiedades por defecto; un {@code --server.port} que traiga quien lo lance se descarta.
     */
    static String[] conPuertoCerrado(String[] argumentos) {
        List<String> resultado = new ArrayList<>();
        for (String argumento : argumentos) {
            if (!argumento.startsWith("--server.port")) {
                resultado.add(argumento);
            }
        }
        resultado.add("--server.port=-1");
        return resultado.toArray(String[]::new);
    }

    /**
     * Lo que se le dice al operador cuando el servicio no arranco. Si la causa raiz es una
     * {@link IllegalStateException} de configuracion (clave JWT o del segundo paso mal formada) se muestra su
     * mensaje: esos mensajes estan escritos a mano y nunca traen el valor de la clave. Con cualquier otra
     * causa solo se da el nombre de la clase (un error del driver podria traer la direccion de la base).
     */
    static String mensajeDeFallo(Throwable noArranco) {
        Throwable raiz = causaRaiz(noArranco);
        String detalle = raiz instanceof IllegalStateException && raiz.getMessage() != null
                ? raiz.getMessage() : raiz.getClass().getSimpleName();
        return """
                El comando no pudo arrancar el servicio: NO se creó nada. Revisa la conexión a la base \
                (IDENTIDAD_DB_URL, IDENTIDAD_DB_USUARIO, IDENTIDAD_DB_CONTRASENA) y el resto de la \
                configuración del servicio. Causa: %s""".formatted(detalle);
    }

    private static Throwable causaRaiz(Throwable fallo) {
        Throwable actual = fallo;
        while (actual.getCause() != null && actual.getCause() != actual) {
            actual = actual.getCause();
        }
        return actual;
    }
}
