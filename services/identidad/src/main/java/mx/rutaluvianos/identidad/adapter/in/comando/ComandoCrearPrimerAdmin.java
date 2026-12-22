package mx.rutaluvianos.identidad.adapter.in.comando;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.nio.charset.Charset;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.dto.OrigenDelComando;
import mx.rutaluvianos.identidad.application.port.entrada.CrearPrimerAdmin;

/**
 * Conecta {@link ConsolaDelPrimerAdmin} al arranque (docs/52 §2, docs/83 cambio A).
 *
 * <p><strong>Solo existe si se pide a proposito:</strong> el bean se crea unicamente con la propiedad
 * {@code rutaluvianos.comando=crear-admin}, y ademas esa propiedad tiene que venir como
 * <em>argumento de linea de comandos</em> ({@code --rutaluvianos.comando=crear-admin}), que es lo que
 * pone {@code infra/scripts/crear-admin.sh}. Una variable de entorno o un archivo de configuracion
 * olvidados <strong>no</strong> lo activan: el servidor falla al arrancar en vez de convertirse en
 * un comando a medias. El servicio web normal nunca lo ejecuta.</p>
 *
 * <p>El proceso termina al acabar: {@link ArranqueDeComando} cierra el contexto y sale con el codigo
 * que guarda este bean ({@link ExitCodeGenerator}).</p>
 */
@Component
@ConditionalOnProperty(name = ComandoCrearPrimerAdmin.PROPIEDAD, havingValue = ComandoCrearPrimerAdmin.NOMBRE)
public class ComandoCrearPrimerAdmin implements ApplicationRunner, ExitCodeGenerator {

    public static final String PROPIEDAD = "rutaluvianos.comando";
    public static final String NOMBRE = "crear-admin";
    public static final String PROPIEDAD_ENTORNO = "rutaluvianos.entorno";
    public static final String PROPIEDAD_SIN_TERMINAL = "rutaluvianos.comando-permitir-sin-terminal";

    private final CrearPrimerAdmin caso;
    private final String entorno;
    private final boolean permitirSinTerminal;
    private int codigoDeSalida = ConsolaDelPrimerAdmin.FALLO_TECNICO;

    public ComandoCrearPrimerAdmin(CrearPrimerAdmin caso, ApplicationArguments argumentos) {
        var delArgumento = argumentos.getOptionValues(PROPIEDAD);
        if (delArgumento == null || !delArgumento.contains(NOMBRE)) {
            throw new IllegalStateException("""
                    El comando crear-admin solo se activa con el argumento --rutaluvianos.comando=crear-admin \
                    (lo pone infra/scripts/crear-admin.sh). Quita la propiedad o la variable de entorno que \
                    lo activó y vuelve a arrancar el servicio.""");
        }
        this.caso = caso;
        // H-05: ni el entorno ni el permiso de «sin terminal» se leen de variables de entorno ni de archivos
        // (el enlace relajado RUTALUVIANOS_ENTORNO / RUTALUVIANOS_COMANDO_PERMITIR_SIN_TERMINAL los fijaria
        // sin que nadie lo pida): solo valen como argumento de linea de comandos, igual que el comando.
        this.entorno = valorDeArgumento(argumentos, PROPIEDAD_ENTORNO);
        this.permitirSinTerminal = "true".equalsIgnoreCase(valorDeArgumento(argumentos, PROPIEDAD_SIN_TERMINAL));
    }

    static String valorDeArgumento(ApplicationArguments argumentos, String nombre) {
        var valores = argumentos.getOptionValues(nombre);
        return valores == null || valores.isEmpty() ? "" : valores.getLast().trim();
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        // H-07: con terminal de verdad Java 21 devuelve una consola; con la entrada o la salida redirigidas, null.
        // OJO: a partir de Java 22 System.console() devuelve una consola AUN sin terminal (JEP 457/JLine); si se
        // sube la version de Java hay que cambiar esto por System.console().isTerminal(). Lo vigila
        // ArranqueDeComandoTest.laDeteccionDeTerminalEsLaDeJava21.
        boolean hayTerminal = System.console() != null;
        BufferedReader entrada = new BufferedReader(new InputStreamReader(System.in, Charset.defaultCharset()));
        codigoDeSalida = new ConsolaDelPrimerAdmin(caso, entrada, System.out, System.err, entorno, hayTerminal,
                permitirSinTerminal, origenDeEsteProceso()).ejecutar();
    }

    @Override
    public int getExitCode() {
        return codigoDeSalida;
    }

    /** Usuario del sistema operativo y host de quien lo corre; con {@code sudo}, tambien el usuario real. */
    private static OrigenDelComando origenDeEsteProceso() {
        return new OrigenDelComando(System.getProperty("user.name", "desconocido"), nombreDelHost(),
                System.getenv("SUDO_USER"));
    }

    private static String nombreDelHost() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (java.io.IOException | RuntimeException noSePudo) {
            String delEntorno = System.getenv("HOSTNAME");
            return delEntorno == null || delEntorno.isBlank() ? "desconocido" : delEntorno;
        }
    }
}
