package mx.rutaluvianos.identidad.domain.valor;

import mx.rutaluvianos.identidad.domain.error.ContrasenaDebil;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Contrasena en claro, solo para validar en el momento del registro o del cambio.
 *
 * <p><strong>El dominio no guarda este valor ni lo hashea:</strong> el hash lo produce el
 * adaptador ServicioHash (Argon2id) y lo unico que persiste el agregado es el hash
 * (invariante 8 de docs/50 seccion 3.3).</p>
 */
public final class Contrasena {

    private static final int LONGITUD_MINIMA = 10;

    /** Separadores que la gente escribe en el telefono: se ignoran al comparar. */
    private static final Pattern SEPARADORES = Pattern.compile("[\\s\\-._()]");

    private final String valor;

    public Contrasena(String valor) {
        String limpio = valor == null ? "" : valor;
        if (limpio.length() < LONGITUD_MINIMA || limpio.isBlank()) {
            throw new ContrasenaDebil("Mínimo 10 caracteres");
        }
        this.valor = limpio;
    }

    public static Contrasena de(String valor) {
        return new Contrasena(valor);
    }

    /** La contrasena no puede ser el correo ni el telefono del propio usuario. */
    public void validarDistintaDe(Correo correo, Telefono telefono) {
        Objects.requireNonNull(correo, "El correo es obligatorio para validar la contraseña");
        String clave = comparable(valor);
        if (clave.equals(comparable(correo.valor()))) {
            throw new ContrasenaDebil("La contraseña no puede ser igual a tu correo");
        }
        if (telefono != null
                && (clave.equals(comparable(telefono.valor())) || clave.equals(comparable(telefono.nacional())))) {
            throw new ContrasenaDebil("La contraseña no puede ser igual a tu teléfono");
        }
    }

    /**
     * Quita espacios, guiones, puntos y parentesis y pasa a minusculas antes de comparar:
     * "789-123-4567" y "789 123 4567" son el mismo telefono que "7891234567".
     */
    private static String comparable(String texto) {
        return SEPARADORES.matcher(texto).replaceAll("").toLowerCase(Locale.ROOT);
    }

    /** Compara sin distinguir mayusculas; nunca se usa para autenticar (eso lo hace el hash). */
    public boolean esIgualA(String otro) {
        return otro != null && valor.equalsIgnoreCase(otro.trim());
    }

    public int longitud() {
        return valor.length();
    }

    /** El texto en claro no se imprime nunca: ni en logs ni en mensajes de error. */
    @Override
    public String toString() {
        return "Contrasena[oculta]";
    }
}
