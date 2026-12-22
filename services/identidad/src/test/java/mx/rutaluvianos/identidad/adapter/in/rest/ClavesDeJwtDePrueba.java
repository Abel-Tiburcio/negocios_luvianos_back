package mx.rutaluvianos.identidad.adapter.in.rest;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

/**
 * Pares de claves RSA para las pruebas (docs/70, decisión 241).
 *
 * <p><strong>Solo existe en {@code src/test} y no hay ninguna clave escrita en el repositorio:</strong>
 * cada ejecución de la JVM genera su par al vuelo. Así no hay una clave fija «de prueba» que alguien
 * pueda copiar a un servidor. Las pruebas necesitan que el par sea el mismo dentro de la JVM (para
 * firmar y verificar contra el contexto de la aplicación), por eso se genera una vez.</p>
 */
public final class ClavesDeJwtDePrueba {

    private static final KeyPair DE_LA_APLICACION = generar();

    private ClavesDeJwtDePrueba() {
    }

    /** La clave privada que se le da a la aplicación, en PEM PKCS#8 (lo que pide la propiedad). */
    public static String pem() {
        return pemDe(DE_LA_APLICACION);
    }

    /** La pública del par de la aplicación. */
    public static RSAPublicKey publica() {
        return (RSAPublicKey) DE_LA_APLICACION.getPublic();
    }

    /** La privada del par de la aplicación (para fabricar tokens válidos a mano). */
    public static java.security.PrivateKey privada() {
        return DE_LA_APLICACION.getPrivate();
    }

    /** Un par nuevo y distinto: «la clave de otro» en los casos de abuso. */
    public static KeyPair otroPar() {
        return generar();
    }

    public static KeyPair generar() {
        return generar(2048);
    }

    public static KeyPair generar(int bits) {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
            generador.initialize(bits);
            return generador.generateKeyPair();
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    /** PEM PKCS#8 con líneas de 64 caracteres, como lo escribe {@code openssl genpkey}. */
    public static String pemDe(KeyPair par) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .encodeToString(par.getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + base64 + "\n-----END PRIVATE KEY-----\n";
    }
}
