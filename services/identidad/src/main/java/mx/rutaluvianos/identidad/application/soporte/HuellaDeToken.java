package mx.rutaluvianos.identidad.application.soporte;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * SHA-256 del token de sesion (docs/55 seccion 5, paso 7: "ServicioHash.hash o SHA-256 directo").
 *
 * <p>Se usa SHA-256 y no {@code ServicioHash} (Argon2id) a proposito: el hash de la contrasena
 * lleva sal y por eso no se puede buscar por el; el del token tiene que ser <strong>determinista</strong>
 * para que {@code buscarPorTokenHash} encuentre la fila (docs/55 seccion 4).</p>
 *
 * <p>No es un puerto: es una funcion pura de la aplicacion, sin base, sin reloj y sin estado. Desde
 * la decision 192 la usa {@code IniciarSesion} para guardar el hash del <strong>refresco</strong> (el
 * acceso es un JWT y no se guarda) y la usara la renovacion de 7b-2 para buscarlo, de modo que el
 * hash con el que se guarda una sesion sea exactamente el mismo con el que se busca despues.</p>
 */
public final class HuellaDeToken {

    private static final String ALGORITMO = "SHA-256";

    private HuellaDeToken() {
    }

    /** Huella en hexadecimal minuscula; el token en claro no sale de aqui. */
    public static String de(String token) {
        Objects.requireNonNull(token, "El token es obligatorio");
        try {
            byte[] resumen = MessageDigest.getInstance(ALGORITMO)
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen);
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Esta máquina no tiene " + ALGORITMO, imposible);
        }
    }
}
