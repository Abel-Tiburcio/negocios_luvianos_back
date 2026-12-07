package mx.rutaluvianos.identidad.adapter.out.seguridad;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;

/**
 * Implementación de {@link ServicioHash} con <strong>Argon2id</strong> (docs/10 §1 bis,
 * docs/50 §5, docs/39 §4.1).
 *
 * <p>Parámetros de OWASP para Argon2id: 19 MiB de memoria, 2 iteraciones y paralelismo 1. Cada
 * contraseña lleva su propia sal aleatoria de 16 bytes; el hash guardado incluye el algoritmo,
 * la versión y los parámetros, así que se puede verificar sin configuración externa y subir el
 * costo más adelante sin invalidar hashes viejos.</p>
 *
 * <p>Formato guardado:</p>
 * <pre>$argon2id$v=19$m=19456,t=2,p=1$&lt;sal en base64&gt;$&lt;hash en base64&gt;</pre>
 *
 * <p><strong>Nunca se registra</strong> ni la contraseña ni el hash. La comparación usa
 * {@link MessageDigest#isEqual} para no filtrar por tiempo cuántos bytes coincidieron. Un hash
 * con formato desconocido o parámetros fuera de rango se rechaza (no se intenta adivinar), para
 * que una fila manipulada no provoque una reserva de memoria arbitraria.</p>
 */
@Component
public class ServicioHashArgon2id implements ServicioHash {

    private static final int VERSION = Argon2Parameters.ARGON2_VERSION_13;
    private static final int MEMORIA_KB = 19_456;
    private static final int ITERACIONES = 2;
    private static final int PARALELISMO = 1;
    private static final int BYTES_SAL = 16;
    private static final int BYTES_HASH = 32;

    /** Cotas al leer un hash guardado: evitan que una fila manipulada pida 4 GB de memoria. */
    private static final int MEMORIA_MAXIMA_KB = 262_144;
    private static final int ITERACIONES_MAXIMAS = 10;
    private static final int PARALELISMO_MAXIMO = 4;

    private static final String PREFIJO = "$argon2id$";
    private static final String VERSION_ESPERADA = "v=19";
    /** Formato exacto del hash guardado: mismo texto que antes, sin salto de línea final. */
    private static final String FORMATO_HASH = """
            %s%s$m=%d,t=%d,p=%d$%s$%s""";

    private final SecureRandom azar = new SecureRandom();

    @Override
    public String hash(String contrasena) {
        if (contrasena == null) {
            throw new IllegalArgumentException("La contraseña es obligatoria para calcular el hash");
        }
        byte[] sal = new byte[BYTES_SAL];
        azar.nextBytes(sal);
        byte[] derivado = derivar(contrasena, sal, MEMORIA_KB, ITERACIONES, PARALELISMO);
        Base64.Encoder base64 = Base64.getEncoder().withoutPadding();
        return FORMATO_HASH.formatted(PREFIJO, VERSION_ESPERADA, MEMORIA_KB, ITERACIONES,
                PARALELISMO, base64.encodeToString(sal), base64.encodeToString(derivado));
    }

    @Override
    public boolean coincide(String contrasena, String hash) {
        if (contrasena == null || hash == null || !hash.startsWith(PREFIJO)) {
            return false;
        }
        String[] partes = hash.split("\\$", -1);
        if (partes.length != 6 || !VERSION_ESPERADA.equals(partes[2])) {
            return false;
        }
        try {
            Parametros parametros = Parametros.de(partes[3]);
            byte[] sal = Base64.getDecoder().decode(partes[4]);
            byte[] esperado = Base64.getDecoder().decode(partes[5]);
            if (sal.length < 8 || esperado.length == 0) {
                return false;
            }
            byte[] derivado = derivar(contrasena, sal, parametros.memoriaKb(),
                    parametros.iteraciones(), parametros.paralelismo());
            return MessageDigest.isEqual(derivado, esperado);
        } catch (IllegalArgumentException formatoInvalido) {
            return false;
        }
    }

    private static byte[] derivar(String contrasena, byte[] sal, int memoriaKb, int iteraciones,
            int paralelismo) {
        Argon2Parameters parametros = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(VERSION)
                .withSalt(sal)
                .withMemoryAsKB(memoriaKb)
                .withIterations(iteraciones)
                .withParallelism(paralelismo)
                .build();
        Argon2BytesGenerator generador = new Argon2BytesGenerator();
        generador.init(parametros);
        byte[] resultado = new byte[BYTES_HASH];
        generador.generateBytes(contrasena.toCharArray(), resultado);
        return resultado;
    }

    /** Parámetros leídos del propio hash, ya validados contra las cotas. */
    private record Parametros(int memoriaKb, int iteraciones, int paralelismo) {

        static Parametros de(String texto) {
            int memoria = -1;
            int iteraciones = -1;
            int paralelismo = -1;
            for (String trozo : texto.split(",")) {
                String[] claveValor = trozo.split("=", 2);
                if (claveValor.length != 2) {
                    throw new IllegalArgumentException("Parámetros argon2 ilegibles");
                }
                int valor = Integer.parseInt(claveValor[1]);
                switch (claveValor[0]) {
                    case "m" -> memoria = valor;
                    case "t" -> iteraciones = valor;
                    case "p" -> paralelismo = valor;
                    default -> throw new IllegalArgumentException("Parámetro argon2 desconocido");
                }
            }
            if (memoria < 8 * Math.max(paralelismo, 1) || memoria > MEMORIA_MAXIMA_KB
                    || iteraciones < 1 || iteraciones > ITERACIONES_MAXIMAS
                    || paralelismo < 1 || paralelismo > PARALELISMO_MAXIMO) {
                throw new IllegalArgumentException("Parámetros argon2 fuera de rango");
            }
            return new Parametros(memoria, iteraciones, paralelismo);
        }
    }

    /** Solo para pruebas de formato: el largo del texto no revela la contraseña. */
    @Override
    public String toString() {
        return "ServicioHashArgon2id[argon2id, memoria=" + MEMORIA_KB + " KiB, iteraciones="
                + ITERACIONES + ", paralelismo=" + PARALELISMO + "]";
    }
}
